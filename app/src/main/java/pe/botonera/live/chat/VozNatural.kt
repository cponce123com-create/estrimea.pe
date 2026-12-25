package pe.botonera.live.chat

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsSupertonicModelConfig
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Voces naturales que se generan en el propio celular, sin internet ni límite de uso.
 * Usa el modelo Supertonic 3 con el motor sherpa-onnx.
 */
class VozNatural(private val contexto: Context, private val ajustes: Ajustes, private val alCambiar: () -> Unit) {

    enum class Estado { APAGADA, PREPARANDO, LISTA, FALLO }

    class Audio(val muestras: ShortArray, val hz: Int)

    private val hilo = Handler(Looper.getMainLooper())
    private val fabrica = Executors.newSingleThreadExecutor { r -> Thread(r, "voces") }
    private var motor: OfflineTts? = null
    @Volatile private var pasos = PASOS_MINIMO

    var estado = Estado.APAGADA; private set
    var motivo = ""; private set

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
                    supertonic = OfflineTtsSupertonicModelConfig(
                        durationPredictor = "$c/duration_predictor.onnx", textEncoder = "$c/text_encoder.onnx",
                        vectorEstimator = "$c/vector_estimator.onnx", vocoder = "$c/vocoder.onnx",
                        ttsJson = "$c/tts.json", unicodeIndexer = "$c/unicode_indexer.bin", voiceStyle = "$c/voces.bin"),
                    numThreads = HILOS)))
                motor = m
                // La primera frase siempre tarda más: se gasta aquí, sin que suene.
                genera("Hola, ya estoy lista.", 0, 1f)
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
                if (falla == null) cambia(Estado.LISTA, "") else cambia(Estado.FALLO, falla)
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
        val frase = if (t.isNotEmpty() && t.last().isLetterOrDigit()) "$t." else t
        // El tono se cambia después, estirando el audio, y eso también cambia la duración: aquí se compensa.
        val tono = Math.pow(2.0, e.tono * grado / 12)
        val ritmo = velocidad * (1 + (e.ritmo - 1) * grado) * (if (grado > 0 && e == Emocion.EUFORICA) 1.12 else 1.0) / tono
        val antes = System.nanoTime()
        val r = m.generateWithConfig(frase, GenerationConfig(silenceScale = 0.2f, speed = ritmo.toFloat().coerceIn(0.6f, 1.8f),
            sid = voz, numSteps = pasos, extra = mapOf("lang" to "es")))
        if (r.samples.isEmpty() || r.sampleRate <= 0) return null
        // Cuánto tarda por cada segundo de voz: si al celular le sobra fuerza, se usa en más calidad.
        val costo = (System.nanoTime() - antes) / 1e9 / (r.samples.size.toDouble() / r.sampleRate)
        if (costo < 0.35 && pasos < PASOS_MAXIMO) pasos++ else if (costo > 0.6 && pasos > PASOS_MINIMO) pasos--
        return Audio(iguala(Habla.tono(r.samples, tono), 1 + (e.fuerza - 1) * grado), r.sampleRate)
    }

    companion object {
        const val MODELO = "supertonic3_1"
        private const val HILOS = 2
        private const val PASOS_MINIMO = 5
        private const val PASOS_MAXIMO = 10
        private val ARCHIVOS = listOf("duration_predictor.onnx", "text_encoder.onnx", "vector_estimator.onnx", "vocoder.onnx",
            "tts.json", "unicode_indexer.bin", "voces.bin")

        /** Del 0 al 9 son las voces del modelo; las demás son mezclas de ellas. El orden sigue a voces.bin. */
        val NOMBRES = listOf(
            "Camila", "Lucía", "Valeria", "Daniela", "Sofía", "Mateo", "Diego", "Andrés", "Bruno", "Javier",
            "Mariana", "Elena", "Paula", "Carmen", "Julia", "Andrea", "Milagros",
            "Renzo", "Martín", "Gabriel", "Hugo", "Álvaro", "Tomás", "Nicolás")
        val MUJERES = (0..4) + (10..16)
        val HOMBRES = (5..9) + (17..23)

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
