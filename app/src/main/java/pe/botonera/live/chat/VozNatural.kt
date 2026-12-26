package pe.botonera.live.chat

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsPocketModelConfig
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Voces naturales que se generan en el propio celular, sin internet ni límite de uso.
 * Usa el modelo Pocket TTS en español con el motor sherpa-onnx. Cada voz viene ya calculada en voz_N.bin (ver herramientas/calcular_voces.py).
 */
class VozNatural(private val contexto: Context, private val ajustes: Ajustes, private val alCambiar: () -> Unit) {

    enum class Estado { APAGADA, PREPARANDO, LISTA, FALLO }

    class Audio(val muestras: ShortArray, val hz: Int)

    private val hilo = Handler(Looper.getMainLooper())
    private val fabrica = Executors.newSingleThreadExecutor { r -> Thread(r, "voces") }
    private var motor: OfflineTts? = null
    private var muestras: List<FloatArray> = emptyList()
    @Volatile private var pasos = 4

    var estado = Estado.APAGADA; private set
    var motivo = ""; private set
    /** Segundos de trabajo por cada segundo de voz. Más de 1: este celular no alcanza a leer al ritmo del chat. */
    @Volatile var costo = 0.0; private set

    fun arranca() {
        if (estado == Estado.PREPARANDO || estado == Estado.LISTA) return
        if (ajustes.cargandoVoces) {
            // La vez pasada la app se cerró justo mientras las cargaba. No se insiste solo, para que siempre pueda abrir.
            ajustes.cargandoVoces = false
            Informe.anotaCierreDeVoces(contexto)
            cambia(Estado.FALLO, "La app se cerró la última vez que las cargó.")
            return
        }
        cambia(Estado.PREPARANDO, "")
        ajustes.cargandoVoces = true
        fabrica.execute {
            var falla: String? = null
            try {
                val c = copia()
                val m = OfflineTts(null, OfflineTtsConfig(model = OfflineTtsModelConfig(
                    pocket = OfflineTtsPocketModelConfig(
                        lmFlow = "$c/lm_flow.int8.onnx", lmMain = "$c/lm_main.int8.onnx", encoder = "$c/encoder.onnx", decoder = "$c/decoder.int8.onnx",
                        textConditioner = "$c/text_conditioner.onnx", vocabJson = "$c/vocab.json", tokenScoresJson = "$c/token_scores.json"),
                    numThreads = HILOS)))
                muestras = NOMBRES.indices.map { i ->
                    val b = java.nio.ByteBuffer.wrap(File(c, "voz_$i.bin").readBytes()).order(java.nio.ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
                    FloatArray(b.capacity()).also { b.get(it) }
                }
                motor = m
                // La primera frase siempre tarda más: se gasta aquí, sin que suene.
                genera("Hola, ya estoy lista.", ajustes.vozInforme.coerceIn(NOMBRES.indices), 1f)
            } catch (e: Throwable) {
                motor = null
                falla = when (e) {
                    is UnsatisfiedLinkError -> "Tu celular no es compatible (${Build.SUPPORTED_ABIS.firstOrNull()})."
                    is OutOfMemoryError -> "No hay memoria suficiente."
                    is java.io.IOException -> "Falta espacio: necesita unos 200 MB libres."
                    else -> "No se pudieron cargar: ${e.message ?: e.javaClass.simpleName}"
                }
            }
            hilo.post {
                ajustes.cargandoVoces = false
                if (falla == null) { cambia(Estado.LISTA, "") } else cambia(Estado.FALLO, falla)
            }
        }
    }

    private fun cambia(e: Estado, m: String) { estado = e; motivo = m; alCambiar() }

    /** Deja el modelo en la memoria interna. Solo copia la primera vez. */
    private fun copia(): String {
        val carpeta = File(contexto.filesDir, "voces")
        val marca = File(carpeta, "listo_$MODELO")
        if (!marca.exists()) {
            carpeta.mkdirs()
            // Las voces de una versión anterior pesan mucho: se borran antes de copiar las nuevas.
            carpeta.listFiles()?.forEach { it.delete() }
            for (n in ARCHIVOS) contexto.assets.open("voces/$n").use { e -> File(carpeta, n).outputStream().use { s -> e.copyTo(s, 1 shl 16) } }
            marca.writeText("ok")
        }
        return carpeta.absolutePath
    }

    /** Genera el audio en segundo plano y lo entrega en el hilo principal. Entrega null si falla. */
    fun prepara(texto: String, voz: Int, velocidad: Float, emocion: Emocion, grado: Double, listo: (Audio?) -> Unit) {
        fabrica.execute {
            val a = try { genera(texto, voz, velocidad, emocion, grado) } catch (_: Throwable) { null }
            hilo.post { listo(a) }
        }
    }

    private fun genera(texto: String, voz: Int, velocidad: Float, e: Emocion = Emocion.NEUTRA, grado: Double = 0.0): Audio? {
        val m = motor ?: return null
        val t = Habla.latina(if (grado > 0) Habla.conAnimo(texto.trim(), e) else texto.trim())
        // El tono se cambia después, estirando el audio, y eso también cambia la duración: el ritmo lo compensa.
        val tono = Math.pow(2.0, e.tono * grado / 12)
        val ritmo = velocidad * (1 + (e.ritmo - 1) * grado) / tono
        val antes = System.nanoTime()
        val r = m.generateWithConfig(Habla.limpia(t), GenerationConfig(silenceScale = 0.4f, referenceAudio = muestras[voz], referenceSampleRate = HZ, numSteps = pasos,
            // Un tope según el largo, por si alguna vez no sabe cuándo terminar. Son 12 cuadros y medio por segundo.
            extra = mapOf("max_frames" to (40 + t.length * 2).coerceAtMost(500).toString())))
        if (r.samples.isEmpty() || r.sampleRate <= 0) return null
        // Cuánto tarda por cada segundo de voz: si al celular le sobra fuerza, se usa en más calidad.
        costo = (System.nanoTime() - antes) / 1e9 / (r.samples.size.toDouble() / r.sampleRate)
        if (costo < 0.35 && pasos < PASOS_MAXIMO) pasos++ else if (costo > 0.7 && pasos > PASOS_MINIMO) pasos--
        Puntos.oye?.invoke("costo %.2f pasos %d voz %d".format(costo, pasos, voz))
        return Audio(iguala(Habla.ritmo(Habla.tono(r.samples, tono), r.sampleRate, ritmo.coerceIn(0.6, 1.9)), 1 + (e.fuerza - 1) * grado), r.sampleRate)
    }

    companion object {
        const val MODELO = "pocket_es_2"
        private const val HILOS = 2
        private const val PASOS_MINIMO = 2
        private const val PASOS_MAXIMO = 8
        private const val HZ = 24000
        private val ARCHIVOS = listOf("lm_main.int8.onnx", "lm_flow.int8.onnx", "encoder.onnx", "decoder.int8.onnx", "text_conditioner.onnx",
            "vocab.json", "token_scores.json") + (0..7).map { "voz_$it.bin" }

        /** El orden es el de los archivos voz_N.bin. Los nombres son inventados. */
        val NOMBRES = listOf("Camila", "Mateo", "Valeria", "Diego", "Lucía", "Bruno", "Daniela", "Renzo")

        /** Deja todas las voces a un volumen parecido y bien audible, sin que lleguen a saturar. */
        fun iguala(x: FloatArray, fuerza: Double = 1.0): ShortArray {
            var suma = 0.0; var n = 0
            for (v in x) if (abs(v) > 0.01f) { suma += v * v; n++ }
            val nivel = if (n > 0) sqrt(suma / n) else 0.0
            val sube = if (nivel > 0.001) ((0.16 / nivel).coerceIn(0.5, 5.0) * fuerza).toFloat() else 1f
            return ShortArray(x.size) { i ->
                val v = x[i] * sube
                val a = abs(v)
                val suave = if (a <= 0.6f) v else (0.6f + 0.38f * tanh((a - 0.6f) / 0.38f)) * (if (v < 0) -1 else 1)
                (suave * 32767f).toInt().toShort()
            }
        }
    }
}
