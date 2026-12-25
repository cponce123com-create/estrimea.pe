package pe.botonera.live.chat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** Carga las imágenes de los regalos y las guarda para no volver a descargarlas. */
class Imagenes(contexto: Context) {
    private val carpeta = File(contexto.cacheDir, "regalos").also { it.mkdirs() }
    private val memoria = LruCache<Long, Bitmap>(250)
    private val hilo = Handler(Looper.getMainLooper())
    private val trabajo = Executors.newFixedThreadPool(4)
    private val lado = contexto.dp(48)

    fun pon(v: ImageView, r: Regalo) {
        v.tag = r.id
        val m = memoria.get(r.id)
        v.setImageBitmap(m)
        if (m != null || !r.imagen.startsWith("https://")) return
        trabajo.execute {
            // Si ya se desplazó la lista y esa fila muestra otro regalo, no hace falta.
            if (v.tag != r.id) return@execute
            val b = try { lee(r) } catch (_: Exception) { null } ?: return@execute
            hilo.post { memoria.put(r.id, b); if (v.tag == r.id) v.setImageBitmap(b) }
        }
    }

    fun cierra() { trabajo.shutdownNow() }

    private fun lee(r: Regalo): Bitmap? {
        val f = File(carpeta, r.id.toString())
        if (!f.exists()) {
            val c = URL(r.imagen).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 10_000; c.readTimeout = 15_000
                if (c.responseCode != 200) return null
                val t = File(carpeta, "${r.id}.${Thread.currentThread().id}")
                c.inputStream.use { e -> t.outputStream().use { e.copyTo(it) } }
                t.renameTo(f)
            } finally { c.disconnect() }
        }
        val o = BitmapFactory.Options()
        o.inJustDecodeBounds = true
        BitmapFactory.decodeFile(f.path, o)
        if (o.outWidth <= 0) { f.delete(); return null }
        o.inSampleSize = 1
        while (minOf(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= lado) o.inSampleSize *= 2
        o.inJustDecodeBounds = false
        return BitmapFactory.decodeFile(f.path, o)
    }
}
