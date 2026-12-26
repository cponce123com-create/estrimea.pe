package pe.botonera.live.chat

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors

/** Reproduce el audio generado, uno a la vez. Suena como música, igual que un video en el celular. */
class Parlante {
    private val hilo = Handler(Looper.getMainLooper())
    private val cola = Executors.newSingleThreadExecutor { r -> Thread(r, "parlante") }
    @Volatile private var turno = 0

    /** Algo que suena: un audio ya listo, o uno que se carga justo antes de tocarlo. */
    class Parte(val volumen: Float, val carga: () -> VozNatural.Audio?)

    /** Milisegundos que van sonando de la parte actual. */
    @Volatile var posicionMs = 0; private set

    /** Baja o sube lo que está sonando, de 0 a 1. Se pregunta veinte veces por segundo y el cambio es gradual. */
    var nivel: (() -> Float)? = null
    @Volatile var ocupado = false; private set

    /** [alTerminar] se llama en el hilo principal, tanto si terminó como si se cortó. */
    // Con [repite], vuelve a empezar hasta que alguien lo corte, dos minutos como máximo.
    fun suena(partes: List<Parte>, repite: Boolean = false, alTerminar: () -> Unit = {}) {
        val mio = ++turno
        cola.execute {
            ocupado = mio == turno
            for (p in partes) {
                if (mio != turno) break
                try { p.carga()?.let { a -> val fin = System.nanoTime() + 120_000_000_000L; do toca(a, p.volumen, mio) while (repite && mio == turno && a.muestras.isNotEmpty() && System.nanoTime() < fin) } } catch (_: Exception) { }
            }
            ocupado = false
            hilo.post { alTerminar() }
        }
    }

    fun corta() { turno++ }

    private fun toca(a: VozNatural.Audio, volumen: Float, mio: Int) {
        if (mio != turno || a.muestras.isEmpty()) return
        posicionMs = 0
        val trozo = a.hz / 20
        val minimo = AudioTrack.getMinBufferSize(a.hz, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val pista = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(a.hz).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(maxOf(minimo, trozo * 4))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        try {
            var va = nivel?.invoke() ?: 1f
            pista.setVolume(volumen * va)
            pista.play()
            var i = 0
            while (i < a.muestras.size) {
                if (mio != turno) {
                    // La música se apaga en un tercio de segundo, para que no suene a corte.
                    if (nivel != null) for (k in 7 downTo 0) { pista.setVolume(volumen * va * k / 8); Thread.sleep(40) }
                    pista.pause(); pista.flush(); return
                }
                nivel?.invoke()?.let { meta -> if (meta != va) { va = if (meta > va) minOf(meta, va + 0.08f) else maxOf(meta, va - 0.2f); pista.setVolume(volumen * va) } }
                val n = pista.write(a.muestras, i, minOf(trozo, a.muestras.size - i))
                if (n <= 0) return
                i += n
                posicionMs = (pista.playbackHeadPosition.toLong() * 1000 / a.hz).toInt()
            }
            pista.stop()
            // Lo último escrito todavía está sonando: se espera a que salga.
            val limite = System.nanoTime() + 1_500_000_000L
            while (mio == turno && pista.playbackHeadPosition < a.muestras.size && System.nanoTime() < limite) Thread.sleep(15)
        } finally { pista.release() }
    }
}
