package pe.botonera.live.chat

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import java.io.File

/** Toca las canciones de la rockola, una a la vez, y baja el volumen mientras habla la voz. Se usa desde el hilo principal. */
class Tocador(private val nivel: () -> Float, private val alTerminar: () -> Unit) {
    private val hilo = Handler(Looper.getMainLooper())
    private var p: MediaPlayer? = null
    private var listo = false
    private var va = 0f

    val suena: Boolean get() = p != null
    val posicion: Int get() = if (listo) try { p?.currentPosition ?: 0 } catch (_: IllegalStateException) { 0 } else 0

    /** En pausa por quien transmite, por una llamada o porque está grabando su voz. */
    var pausada = false
        set(v) {
            if (field == v) return
            field = v
            val x = p ?: return
            if (listo) try { if (v) x.pause() else { va = 0f; x.start(); sube.run() } } catch (_: IllegalStateException) { }
        }

    private val sube = object : Runnable {
        override fun run() {
            hilo.removeCallbacks(this)
            val x = p ?: return
            if (!listo || pausada) return
            val meta = nivel()
            va = if (meta > va) minOf(meta, va + 0.05f) else maxOf(meta, va - 0.12f)
            try { x.setVolume(va, va) } catch (_: IllegalStateException) { return }
            hilo.postDelayed(this, 60)
        }
    }

    fun toca(f: File) {
        corta()
        val x = MediaPlayer()
        p = x; va = 0f
        fun fin() { if (p === x) { suelta(x); p = null; listo = false; alTerminar() } }
        try {
            x.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            x.setDataSource(f.path)
            x.setOnPreparedListener { if (p === x) { listo = true; x.setVolume(0f, 0f); if (!pausada) { x.start(); sube.run() } } }
            x.setOnCompletionListener { fin() }
            // Un archivo dañado no debe trabar la cola: se pasa a la siguiente.
            x.setOnErrorListener { _, _, _ -> hilo.post { fin() }; true }
            x.prepareAsync()
        } catch (_: Exception) { hilo.post { fin() } }
    }

    fun corta() {
        val x = p ?: return
        p = null; listo = false; pausada = false
        hilo.removeCallbacks(sube)
        // Se apaga en un tercio de segundo, para que no suene a corte.
        var v = va
        fun baja() { v -= va / 8; if (v <= 0.01f) suelta(x) else { try { x.setVolume(v, v) } catch (_: IllegalStateException) { }; hilo.postDelayed({ baja() }, 40) } }
        baja()
    }

    private fun suelta(x: MediaPlayer) { try { x.release() } catch (_: Exception) { } }
}
