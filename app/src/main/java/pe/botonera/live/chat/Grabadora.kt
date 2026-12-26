package pe.botonera.live.chat

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import kotlin.math.abs
import kotlin.math.sqrt

/** Graba la voz con el micrófono del celular. Hace falta el permiso antes de llamar a [graba]. */
class Grabadora {
    private val hilo = Handler(Looper.getMainLooper())
    @Volatile private var turno = 0
    val grabando: Boolean get() = activa
    @Volatile private var activa = false

    /** [alNivel] recibe cuánto se oye, de 0 a 1, y los segundos. [alFin], el audio ya limpio o por qué no sirvió. */
    @SuppressLint("MissingPermission")
    fun graba(alNivel: (Float, Int) -> Unit, alFin: (VozNatural.Audio?, String) -> Unit) {
        if (activa) return
        activa = true
        val mio = ++turno
        Thread({
            var micro: AudioRecord? = null
            var hz = 0
            val junto = Audios.Muestras()
            var error = ""
            try {
                val x = Puntos.microfono
                if (x != null) {
                    hz = 44_100
                    for (i in x.indices step hz / 20) { if (mio != turno) break; junto.pon(x.copyOfRange(i, minOf(i + hz / 20, x.size)), minOf(hz / 20, x.size - i)); Thread.sleep(50); hilo.post { if (mio == turno) alNivel(0.5f, junto.cuantas / hz) } }
                } else {
                for (h in intArrayOf(44_100, 48_000, 16_000)) {
                    val minimo = AudioRecord.getMinBufferSize(h, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                    if (minimo <= 0) continue
                    val m = AudioRecord(MediaRecorder.AudioSource.MIC, h, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minimo, h / 5 * 2))
                    if (m.state == AudioRecord.STATE_INITIALIZED) { micro = m; hz = h; break }
                    m.release()
                }
                val m = micro ?: throw IllegalStateException()
                m.startRecording()
                val b = ShortArray(hz / 20)
                while (mio == turno && junto.cuantas < hz * MAXIMO_S) {
                    val n = m.read(b, 0, b.size)
                    if (n <= 0) break
                    junto.pon(b, n)
                    var pico = 0
                    for (i in 0 until n) pico = maxOf(pico, abs(b[i].toInt()))
                    val s = junto.cuantas / hz
                    hilo.post { if (mio == turno) alNivel(sqrt(pico / 32768f), s) }
                }
                }
            } catch (_: Exception) { error = "No se pudo usar el micrófono. Si otra app lo está usando, ciérrala y prueba otra vez." }
            finally { try { micro?.stop() } catch (_: Exception) { }; micro?.release() }
            val r = if (error.isEmpty() && hz > 0) limpia(junto.todas(), hz) else null
            hilo.post { activa = false; alFin(r, if (r != null) "" else error.ifEmpty { "No se escuchó nada. Acércate al micrófono y prueba otra vez." }) }
        }, "grabadora").start()
    }

    fun termina() { turno++ }

    companion object {
        const val MAXIMO_S = 45

        /** Quita el silencio del principio y del final, y deja un volumen parecido al de las demás voces. Null: no hay voz. */
        fun limpia(x: ShortArray, hz: Int): VozNatural.Audio? {
            val trozo = hz / 50
            val n = x.size / trozo
            if (n < 10) return null
            // Algunos micrófonos no descansan en cero.
            val centro = x.fold(0L) { a, v -> a + v } / x.size
            val fuerza = FloatArray(n) { k -> var s = 0.0; for (i in k * trozo until (k + 1) * trozo) { val v = (x[i] - centro) / 32768.0; s += v * v }; sqrt(s / trozo).toFloat() }
            // Los primeros instantes suelen traer el golpe del dedo en la pantalla.
            val orden = fuerza.sortedArray()
            val fondo = orden[n / 10]
            val alto = orden[n * 95 / 100]
            if (alto < 0.006f || alto < fondo * 2.5f) return null
            val corte = maxOf(fondo * 2.2f, alto * 0.09f)
            fun voz(k: Int) = k + 2 < n && fuerza[k] > corte && fuerza[k + 1] > corte && fuerza[k + 2] > corte
            val a = (0 until n).firstOrNull { voz(it) } ?: return null
            val b = (n - 1 downTo 0).first { voz(it) } + 2
            val desde = maxOf(0, (a - 4) * trozo)
            val hasta = minOf(x.size, (b + 9) * trozo)
            // Quien habla lejos del micrófono también debe escucharse.
            val sube = (0.18f / alto).coerceIn(1f, 12f)
            val y = VozNatural.iguala(FloatArray(hasta - desde) { ((x[desde + it] - centro) / 32768f * sube).coerceIn(-1f, 1f) })
            return Audios.corta(VozNatural.Audio(y, hz), 0, (y.size * 1000L / hz).toInt())
        }
    }
}
