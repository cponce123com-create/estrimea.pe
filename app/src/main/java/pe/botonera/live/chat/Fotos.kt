package pe.botonera.live.chat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.View
import java.io.ByteArrayOutputStream
import java.lang.ref.WeakReference
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** Fotos de perfil del chat. Solo se tienen en memoria: no se guardan en el celular. Se usa desde el hilo principal. */
object Fotos {
    private const val LADO = 160
    private val memoria = LruCache<String, Bitmap>(200)
    private val esperan = HashMap<String, ArrayList<WeakReference<Foto>>>()
    private val falladas = LinkedHashSet<String>()
    private val hilo = Handler(Looper.getMainLooper())
    private val trabajo = Executors.newFixedThreadPool(3)

    /** La foto si ya está; si no, la pide y [v] se actualiza al llegar. */
    fun de(url: String, v: Foto): Bitmap? {
        memoria.get(url)?.let { return it }
        if (!url.startsWith("https://") || url in falladas) return null
        val ya = esperan[url]
        if (ya != null) { ya.add(WeakReference(v)); return null }
        esperan[url] = arrayListOf(WeakReference(v))
        trabajo.execute {
            val b = try { baja(url) } catch (_: Exception) { null }
            hilo.post {
                if (b != null) memoria.put(url, b) else { falladas.add(url); if (falladas.size > 500) falladas.remove(falladas.first()) }
                esperan.remove(url)?.forEach { it.get()?.llego(url, b) }
            }
        }
        return null
    }

    private fun baja(url: String): Bitmap? {
        val c = URL(url).openConnection() as HttpURLConnection
        val datos = try {
            c.connectTimeout = 10_000; c.readTimeout = 15_000
            if (c.responseCode != 200) return null
            val s = ByteArrayOutputStream(); val b = ByteArray(8192)
            c.inputStream.use { e -> while (true) { val n = e.read(b); if (n < 0) break; s.write(b, 0, n); if (s.size() > 3_000_000) return null } }
            s.toByteArray()
        } finally { c.disconnect() }
        val o = BitmapFactory.Options()
        o.inJustDecodeBounds = true
        BitmapFactory.decodeByteArray(datos, 0, datos.size, o)
        if (o.outWidth <= 0) return null
        o.inSampleSize = 1
        while (minOf(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= LADO) o.inSampleSize *= 2
        o.inJustDecodeBounds = false
        return BitmapFactory.decodeByteArray(datos, 0, datos.size, o)
    }
}

/** Una foto redonda, con un aro opcional. Mientras no hay foto, muestra la inicial en el color de la persona. */
class Foto(c: Context) : View(c) {
    private var url = ""
    private var foto: Bitmap? = null
    private var inicial = ""
    private var aro = 0
    private val grosor = c.dp(3).toFloat()
    private val relleno = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fondo = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linea = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = grosor }
    private val letra = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Tema.FONDO; textAlign = Paint.Align.CENTER; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    fun pon(usuario: String, nombre: String, direccion: String) {
        val i = inicial(nombre).ifEmpty { inicial(usuario) }
        val color = Tema.persona(usuario)
        if (direccion == url && i == inicial && fondo.color == color) return
        url = direccion; inicial = i; fondo.color = color
        cambia(if (direccion.isEmpty()) null else Fotos.de(direccion, this))
    }

    /** Color del aro, o 0 para quitarlo. El espacio se reserva siempre, así la foto no salta. */
    fun aro(color: Int) { if (aro != color) { aro = color; invalidate() } }

    fun llego(direccion: String, b: Bitmap?) { if (direccion == url && b != null) cambia(b) }

    private fun cambia(b: Bitmap?) { foto = b; relleno.shader = null; invalidate() }

    override fun onSizeChanged(w: Int, h: Int, w0: Int, h0: Int) { relleno.shader = null }

    override fun onDraw(l: Canvas) {
        val cx = width / 2f; val cy = height / 2f
        val r = minOf(cx, cy)
        if (r <= 0) return
        if (aro != 0) { linea.color = aro; l.drawCircle(cx, cy, r - grosor / 2, linea) }
        val dentro = r - grosor - grosor / 2
        val b = foto
        if (b != null) {
            if (relleno.shader == null) {
                val e = 2 * dentro / minOf(b.width, b.height)
                relleno.shader = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                    setLocalMatrix(Matrix().apply { setScale(e, e); postTranslate(cx - b.width * e / 2, cy - b.height * e / 2) })
                }
            }
            l.drawCircle(cx, cy, dentro, relleno)
        } else {
            l.drawCircle(cx, cy, dentro, fondo)
            letra.textSize = dentro
            l.drawText(inicial, cx, cy - (letra.ascent() + letra.descent()) / 2, letra)
        }
    }

    private companion object {
        /** Primera letra o número: los nombres suelen empezar con emojis. */
        fun inicial(t: String): String = t.firstOrNull { it.isLetterOrDigit() }?.toString()?.uppercase().orEmpty()
    }
}
