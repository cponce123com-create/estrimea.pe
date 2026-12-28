package pe.botonera.live.chat

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.File

/** Las fotos de la tienda: el logo y una por producto. Se guardan ya achicadas y derechas. */
object FotosTienda {
    private const val LADO = 1100
    private fun carpeta(c: Context) = File(c.filesDir, "tienda").apply { mkdirs() }

    /** Copia la foto elegida y devuelve su nombre. Tarda: se llama fuera del hilo principal. */
    fun guarda(c: Context, u: Uri): String {
        val t = File(carpeta(c), "nueva.tmp")
        try {
            (c.contentResolver.openInputStream(u) ?: throw Aviso("No se pudo abrir esa foto.")).use { x -> t.outputStream().use { x.copyTo(it) } }
            val b = abre(t, LADO) ?: throw Aviso("No se pudo abrir esa foto.")
            val giro = when (android.media.ExifInterface(t.path).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) { 3 -> 180f; 6 -> 90f; 8 -> 270f; else -> 0f }
            val e = minOf(1f, LADO.toFloat() / maxOf(b.width, b.height))
            val g = Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postScale(e, e); postRotate(giro) }, true)
            // Un logo sin fondo se vería negro al guardarlo: se le pone blanco.
            val f = Bitmap.createBitmap(g.width, g.height, Bitmap.Config.ARGB_8888)
            Canvas(f).apply { drawColor(Color.WHITE); drawBitmap(g, 0f, 0f, null) }
            val n = "f${System.currentTimeMillis()}.jpg"
            File(carpeta(c), n).outputStream().use { f.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            return n
        } finally { t.delete() }
    }

    fun abre(c: Context, nombre: String, lado: Int): Bitmap? = if (nombre.isEmpty()) null else File(carpeta(c), File(nombre).name).let { if (it.exists()) abre(it, lado) else null }
    fun borra(c: Context, nombre: String) { if (nombre.isNotEmpty()) File(carpeta(c), File(nombre).name).delete() }

    private fun abre(f: File, lado: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        if (o.outWidth <= 0) return null
        var n = 1; while (maxOf(o.outWidth, o.outHeight) / (n * 2) >= lado) n *= 2
        return try { BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = n }) } catch (_: OutOfMemoryError) { null }
    }
}

/** Convierte la tienda en páginas para ver, compartir o guardar. Todo tarda: se llama fuera del hilo principal. */
object Catalogos {
    private const val AUTORIDAD = "pe.botonera.live.chat.catalogos"
    fun carpeta(c: Context) = File(c.cacheDir, "catalogos")

    const val TODO = 0
    const val OFERTA = 1
    const val VIVO = 2

    /** El producto del cartel de oferta: el que se eligió, o el primero que haya. */
    fun rebajado(): Producto? = Motor.tienda.productos.filter { it.hay }.let { l -> l.firstOrNull { it.id == Motor.ajustes.ofertaId } ?: l.firstOrNull() }

    /** La fecha de dentro de [dias] días, como se guarda. */
    fun fecha(dias: Int): String = ISO().format(java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_MONTH, dias) }.time)
    private fun ISO() = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)

    /** El día del aviso, en palabras. «Mañana» pasa a ser «Hoy» cuando llega, y una fecha pasada también. */
    fun dia(): String {
        val d = Motor.ajustes.texto("vivo_dia")
        if (d <= fecha(0)) return "Hoy"
        if (d == fecha(1)) return "Mañana"
        val f = try { ISO().parse(d) } catch (_: Exception) { null } ?: return "Hoy"
        return java.text.SimpleDateFormat("EEEE d 'de' MMMM", java.util.Locale("es", "PE")).format(f).replaceFirstChar { it.uppercase() }
    }

    /** «20:30» como «8:30 p. m.». Vacío si no se eligió hora. */
    fun hora(): String {
        val (h, m) = Motor.ajustes.texto("vivo_hora").split(':').mapNotNull { it.toIntOrNull() }.takeIf { it.size == 2 } ?: return ""
        return "${(h + 11) % 12 + 1}:${"%02d".format(m)} ${if (h < 12) "a. m." else "p. m."}"
    }
    fun usuario() = Motor.ajustes.texto("vivo_usuario").ifBlank { Motor.ajustes.usuario }.trim().removePrefix("@")

    private fun pieza(tipo: Int): Pieza {
        val s = Motor.ajustes
        return when (tipo) {
            OFERTA -> rebajado()?.let { Pieza.Oferta(it, if (it.id == s.ofertaId) s.ofertaPrecio else 0, s.texto("oferta_nota")) } ?: Pieza.Catalogo
            VIVO -> Pieza.Vivo(usuario(), dia(), hora())
            else -> Pieza.Catalogo
        }
    }

    fun cartel(c: Context, tipo: Int = TODO): Cartel {
        val s = Motor.ajustes
        fun letra(n: String) = Typeface.createFromAsset(c.assets, "letras/$n.ttf")
        val dibujo = when (Tienda.Rubro.de(s.rubro)) { Tienda.Rubro.COMIDA -> R.drawable.ic_comida; Tienda.Rubro.ROPA -> R.drawable.ic_ropa; Tienda.Rubro.BELLEZA -> R.drawable.ic_belleza; else -> R.drawable.ic_tienda }
        return Cartel(s.textoLive("negocio_nombre"), s.textoLive("negocio_vende"), Motor.tienda.productos, FotosTienda.abre(c, s.texto("negocio_logo"), 460), s.texto("negocio_whatsapp"),
            s.textoLive("resp_lugar"), s.textoLive("resp_pago"), s.textoLive("resp_envio"), Cartel.COLORES[s.numeroLive("cartel_color").coerceIn(Cartel.COLORES.indices)],
            Cartel.Letras(letra("titulo"), letra("texto"), letra("fuerte")), { FotosTienda.abre(c, it.foto, 900) }, pieza(tipo), s.numeroLive("cartel_firma") == 1) { lienzo, r, color ->
            c.getDrawable(dibujo)?.mutate()?.apply { setTint(color); bounds = Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt()); draw(lienzo) }
        }
    }

    /** Una página como imagen, de [ancho] píxeles. */
    fun pagina(k: Cartel, n: Int, ancho: Int): Bitmap {
        val e = ancho / Cartel.ANCHO
        val b = Bitmap.createBitmap(ancho, (Cartel.ALTO * e).toInt(), Bitmap.Config.ARGB_8888)
        k.dibuja(Canvas(b).apply { scale(e, e) }, n)
        return b
    }

    private fun nombre(tipo: Int) = listOf("Catalogo ", "Oferta ", "En vivo ")[tipo] + Producto.limpio(Motor.ajustes.textoLive("negocio_nombre")).map { if (it.isLetterOrDigit() || it == ' ' || it == '-') it else ' ' }.joinToString("").replace(Regex("\\s+"), " ").trim().ifEmpty { "de mi tienda" }
    private fun limpia(c: Context) = carpeta(c).apply { deleteRecursively(); mkdirs() }

    fun imagenes(c: Context, tipo: Int = TODO): List<File> {
        val k = cartel(c, tipo); val d = limpia(c)
        return (0 until k.cuantas).map { i ->
            val b = pagina(k, i, Cartel.ANCHO.toInt())
            File(d, nombre(tipo) + (if (k.cuantas > 1) " ${i + 1}" else "") + ".jpg").also { f -> f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }; b.recycle() }
        }
    }

    fun pdf(c: Context, tipo: Int = TODO): File {
        val k = cartel(c, tipo); val d = PdfDocument()
        try {
            for (i in 0 until k.cuantas) {
                val g = d.startPage(PdfDocument.PageInfo.Builder((Cartel.ANCHO / 2).toInt(), (Cartel.ALTO / 2).toInt(), i + 1).create())
                g.canvas.scale(0.5f, 0.5f); k.dibuja(g.canvas, i); d.finishPage(g)
            }
            return File(limpia(c), nombre(tipo) + ".pdf").also { f -> f.outputStream().use { d.writeTo(it) } }
        } finally { d.close() }
    }

    fun envia(c: Context, l: List<File>, tipo: String) {
        val u = ArrayList(l.map { Uri.Builder().scheme("content").authority(AUTORIDAD).appendPath(it.name).build() })
        val i = if (u.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, u[0]) else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, u)
        i.type = tipo
        i.clipData = android.content.ClipData.newRawUri("", u[0]).apply { for (x in u.drop(1)) addItem(android.content.ClipData.Item(x)) }
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        c.startActivity(Intent.createChooser(i, "Enviar"))
    }

    /** Deja las imágenes en la galería. Desde Android 10 no pide permiso; antes, no se ofrece. */
    fun aLaGaleria(c: Context, l: List<File>) {
        if (Build.VERSION.SDK_INT < 29) return
        for (f in l) {
            val v = ContentValues().apply { put(MediaStore.Images.Media.DISPLAY_NAME, f.name); put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg"); put("relative_path", "Pictures/Estrimea") }
            val u = c.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: throw Aviso("No se pudo guardar.")
            (c.contentResolver.openOutputStream(u) ?: throw Aviso("No se pudo guardar.")).use { x -> f.inputStream().use { it.copyTo(x) } }
        }
    }
}

/** Presta a WhatsApp y a otras apps solo los catálogos que la persona decide enviar, y solo para leerlos. */
class PrestaCatalogos : ContentProvider() {
    private fun archivo(u: Uri): File? { val n = u.lastPathSegment ?: return null; val f = File(Catalogos.carpeta(context!!), File(n).name); return if (f.isFile) f else null }

    override fun onCreate() = true
    override fun getType(u: Uri) = if (u.lastPathSegment.orEmpty().endsWith(".pdf")) "application/pdf" else "image/jpeg"
    override fun openFile(u: Uri, modo: String): ParcelFileDescriptor {
        if (modo != "r") throw SecurityException("Solo lectura")
        return ParcelFileDescriptor.open(archivo(u) ?: throw java.io.FileNotFoundException(), ParcelFileDescriptor.MODE_READ_ONLY)
    }
    override fun query(u: Uri, campos: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor? {
        val f = archivo(u) ?: return null
        val k = campos ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return MatrixCursor(k).apply { addRow(k.map { when (it) { OpenableColumns.DISPLAY_NAME -> f.name; OpenableColumns.SIZE -> f.length(); else -> null } }.toTypedArray()) }
    }
    override fun insert(u: Uri, v: ContentValues?): Uri? = null
    override fun delete(u: Uri, s: String?, a: Array<String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
}
