package pe.botonera.live.chat

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface

/** Qué se dibuja: la tienda entera, un producto rebajado o el aviso de un live. */
sealed class Pieza {
    object Catalogo : Pieza()
    /** [precio] en céntimos. Solo se dice «antes» y «ahora» si de verdad es menor. */
    class Oferta(val producto: Producto, val precio: Int, val nota: String) : Pieza()
    class Vivo(val usuario: String, val dia: String, val hora: String) : Pieza()
}

/**
 * El catálogo publicitario: dibuja la tienda en páginas de 1080 por 1920, para compartir como imagen o PDF.
 * Lleva todos los productos disponibles. Si la mitad o más tiene foto, van en tarjetas; si no, como una carta de precios, con las fotos que haya en pequeño.
 */
class Cartel(
    private val nombre: String, private val vende: String, todos: List<Producto>, private val logo: Bitmap?, private val whatsapp: String,
    lugar: String, pago: String, envio: String, private val color: Colores, private val letras: Letras,
    private val foto: (Producto) -> Bitmap?, private val pieza: Pieza = Pieza.Catalogo, private val firma: Boolean = false, private val rubro: (Canvas, RectF, Int) -> Unit
) {
    class Letras(val titulo: Typeface, val texto: Typeface, val fuerte: Typeface)
    class Colores(val nombre: String, val fuerte: Int, val acento: Int, val fondo: Int, val carta: Int, val tinta: Int, val suave: Int, val pie: Int)
    private class Pagina(val productos: List<Producto>, val primera: Boolean)

    private val productos = todos.filter { it.hay }
    private val conFotos = productos.isNotEmpty() && productos.count { it.foto.isNotEmpty() } * 2 >= productos.size
    private val datos = listOf(lugar to 0, pago.trim().trimEnd('.') to 1, envio.trim().trimEnd('.').replace(Regex("^s[ií],? ", RegexOption.IGNORE_CASE), "") to 2)
        .filter { (x, _) -> x.isNotBlank() && !Regex("^(por ahora )?(no|todavia no|aun no) ").containsMatchIn(enLlano(x) + " ") }.map { (x, i) -> x.trim().replaceFirstChar { it.uppercase() } to i }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val altoPie = pie(null, true)
    private val altoPieOtras = pie(null, false)
    private val altoPrimera = cabeza(null, true)
    private val altoOtras = cabeza(null, false)
    /** Cuánto se agranda la carta cuando hay pocos productos, para que no quede vacía. */
    private var escala = 1f
        set(v) {
            field = v; letraNombre = 50f * v
            // Todos los nombres de la carta con la misma letra: la del que menos espacio tiene.
            letraNombre = maxOf(36f * v, productos.minOf { nombres(it).first })
        }
    private var letraNombre = 50f
    private val paginas: List<Pagina> = reparte()
    val cuantas: Int get() = paginas.size

    private fun espacio(primera: Boolean) = ALTO - (if (primera) altoPie + altoPrimera else altoPieOtras + altoOtras) - 2 * BORDE

    // ---------- Repartir ----------

    private fun reparte(): List<Pagina> {
        if (productos.isEmpty() || pieza !is Pieza.Catalogo) return listOf(Pagina(emptyList(), true))
        if (conFotos) {
            fun caben(primera: Boolean) = 2 * maxOf(1, ((espacio(primera) + SEPARA) / (MINIMA + SEPARA)).toInt())
            val a = caben(true); val b = caben(false); val n = productos.size
            if (n <= a) return listOf(Pagina(productos, true))
            val otras = (n - a + b - 1) / b
            // Parejo entre las páginas, para que la última no quede con un producto suelto.
            val r = ArrayList<Pagina>(); var va = 0
            for (i in 0..otras) {
                val capacidad = a + (otras - (if (i == 0) 0 else i - 1)) * b - if (i == 0) 0 else a
                val cabe = if (i == 0) a else b
                var k = if (i == otras) n - va else Math.round((n - va).toFloat() * cabe / capacidad)
                k = k.coerceIn(maxOf(1, n - va - (capacidad - cabe)), minOf(cabe, n - va))
                r.add(Pagina(productos.subList(va, va + k), i == 0)); va += k
            }
            return r
        }
        // Carta: la letra más grande con la que todo cabe en una página; si no cabe ni con la normal, en varias.
        for (e in listOf(1.7f, 1.55f, 1.4f, 1.28f, 1.16f, 1.08f, 1f, 0.92f, 0.86f)) { escala = e; if (productos.sumOf { fila(null, it, 0f).toDouble() } <= espacio(true) - 2 * RELLENO) return listOf(Pagina(productos, true)) }
        // En varias, las menos posibles; y dentro de esas, otra vez la letra más grande que entre.
        var n = 2
        while (true) { for (e in listOf(1.5f, 1.35f, 1.2f, 1.1f, 1f)) { escala = e; enPaginas(n)?.let { return it } }; n++ }
    }

    /** Reparte la carta en [n] páginas parejas, o null si no cabe. */
    private fun enPaginas(n: Int): List<Pagina>? {
        val altos = productos.map { fila(null, it, 0f) }
        val total = altos.sum(); val cabida = espacio(true) + (n - 1) * espacio(false)
        val r = ArrayList<Pagina>(); var va = 0
        for (i in 0 until n) {
            val cabe = espacio(i == 0) - 2 * RELLENO; val meta = total * espacio(i == 0) / cabida
            var alto = 0f; val desde = va
            while (va < altos.size && (alto == 0f || alto + altos[va] <= cabe && (i == n - 1 || alto + altos[va] / 2 <= meta))) alto += altos[va++]
            if (va > desde) r.add(Pagina(productos.subList(desde, va), i == 0))
        }
        return if (va == altos.size) r else null
    }

    // ---------- Dibujar ----------

    fun dibuja(c: Canvas, n: Int) {
        val g = paginas[n]
        rect(c, 0f, 0f, ANCHO, ALTO, color.fondo)
        if (pieza is Pieza.Oferta) { oferta(c, pieza); return }
        if (pieza is Pieza.Vivo) { vivo(c, pieza); return }
        val y = cabeza(c, g.primera)
        val abajo = ALTO - if (g.primera) altoPie else altoPieOtras
        if (g.productos.isNotEmpty()) { if (conFotos) tarjetas(c, g.productos, y + BORDE, abajo - BORDE) else carta(c, g.productos, y + BORDE, abajo - BORDE) }
        pie(c, g.primera)
        if (cuantas > 1) texto(c, "${n + 1} de $cuantas", ANCHO - 30f, (if (g.primera) altoPrimera else altoOtras) - 22f, 28f, letras.texto, 0xCCFFFFFF.toInt(), Paint.Align.RIGHT)
    }

    /** Un solo producto, en grande, con lo que costaba y lo que cuesta. */
    private fun oferta(c: Canvas, o: Pieza.Oferta) {
        val x = o.producto
        val arriba = cabeza(c, false) + BORDE; val abajo = ALTO - altoPie - BORDE
        // Si cada tamaño cuesta distinto, se compara con el más barato: así el descuento nunca se exagera.
        val precios = x.disponibles.map { if (it.precio > 0) it.precio else x.precio }.ifEmpty { listOf(x.precio) }.filter { it > 0 }.distinct()
        val antes = precios.minOrNull() ?: 0
        val rebaja = o.precio in 1 until antes
        val ahora = if (o.precio > 0) "S/ ${Producto.monto(o.precio)}" else precio(x)
        val ancho = ANCHO - 2 * MARGEN
        val (tn, nom) = ajusta(x.nombre, letras.titulo, ancho, 2, 130f, 72f)
        val op = if (o.precio > 0) x.disponibles.joinToString(" · ") { it.nombre } else opciones(x)
        val (to, ops) = if (op.isEmpty()) 0f to emptyList() else ajusta(op, letras.texto, ancho, 2, 44f, 28f)
        val nota = o.nota.trim()
        val textos = nom.size * tn * 1.12f + (if (ops.isEmpty()) 0f else 10f + ops.size * to * 1.25f) + (if (rebaja || nota.isNotEmpty()) 104f else 0f)
        val f = RectF(MARGEN, arriba, ANCHO - MARGEN, abajo - textos - 74f)
        redondo(c, RectF(f.left, f.top + 10f, f.right, f.bottom + 10f), 48f, 0x26000000)
        c.save(); c.clipPath(Path().apply { addRoundRect(f, 48f, 48f, Path.Direction.CW) })
        val b = if (x.foto.isEmpty()) null else foto(x)
        if (b != null) llena(c, b, f) else {
            rect(c, f.left, f.top, f.right, f.bottom, mezcla(color.carta, color.fuerte, 0.16f))
            val lado = minOf(f.width(), f.height()) * 0.42f
            rubro(c, RectF(f.centerX() - lado / 2, f.centerY() - lado / 2, f.centerX() + lado / 2, f.centerY() + lado / 2), mezcla(color.carta, color.fuerte, 0.5f))
        }
        c.restore()
        estallido(c, f.left + 150f, f.top + 150f, 172f, if (rebaja) "¡OFERTA!" else "¡LLÉVALO!", if (rebaja) (antes - o.precio) * 100 / antes else 0)
        if (ahora.isNotEmpty()) etiqueta(c, ahora, f.right - 10f, f.bottom + 54f, if (ahora.length > 9) 150f else 200f)
        var y = f.bottom + 74f
        for (t in nom) { y += tn * 1.12f; texto(c, t, MARGEN, y - tn * 0.12f, tn, letras.titulo, color.tinta) }
        if (ops.isNotEmpty()) y += 10f
        for (t in ops) { y += to * 1.25f; texto(c, t, MARGEN, y - to * 0.3f, to, letras.texto, color.suave) }
        y += 24f
        var izq = MARGEN
        if (rebaja) {
            val t = "Antes ${if (precios.size > 1) "desde " else ""}S/ ${Producto.monto(antes)}"
            texto(c, t, izq, y + 56f, 54f, letras.fuerte, color.suave)
            val w = mide(t, letras.fuerte, 54f)
            pinta(realce()); c.drawPath(Path().apply { moveTo(izq - 6f, y + 48f); lineTo(izq + w + 6f, y + 28f); lineTo(izq + w + 6f, y + 35f); lineTo(izq - 6f, y + 55f); close() }, p)
            izq += w + 34f
        }
        if (nota.isNotEmpty()) {
            val (t, l) = ajusta(nota, letras.fuerte, ANCHO - MARGEN - izq - 56f, 1, 42f, 24f)
            val w = mide(l[0], letras.fuerte, t) + 56f
            redondo(c, RectF(izq, y, izq + w, y + 76f), 38f, color.fuerte); texto(c, l[0], izq + 28f, y + 38f + t * 0.35f, t, letras.fuerte, BLANCO)
        }
        pie(c, true)
    }

    /** La estrella de «oferta», con el descuento si es de diez por ciento o más. */
    private fun estallido(c: Canvas, x: Float, y: Float, r: Float, t: String, menos: Int) {
        fun estrella(dy: Float, k: Int) { pinta(k); c.drawPath(Path().apply { for (i in 0 until 32) { val a = i * Math.PI / 16; val q = if (i % 2 == 0) r else r * 0.86f; val u = x + (q * Math.cos(a)).toFloat(); val v = y + dy + (q * Math.sin(a)).toFloat(); if (i == 0) moveTo(u, v) else lineTo(u, v) }; close() }, p) }
        c.save(); c.rotate(-10f, x, y)
        estrella(8f, 0x40000000); estrella(0f, color.fuerte)
        if (menos >= 10) {
            texto(c, "-$menos%", x, y + 34f, 108f, letras.titulo, color.acento, Paint.Align.CENTER); texto(c, t, x, y + 88f, 44f, letras.titulo, BLANCO, Paint.Align.CENTER)
        } else ajusta(t, letras.titulo, r * 1.5f, 1, 78f, 40f).let { (q, l) -> texto(c, l[0], x, y + q * 0.38f, q, letras.titulo, BLANCO, Paint.Align.CENTER) }
        c.restore()
    }

    /** El aviso del live: cuándo, en qué cuenta y qué va a haber. */
    private fun vivo(c: Canvas, o: Pieza.Vivo) {
        val fin = cabeza(c, true)
        val abajo = ALTO - altoPie
        val medio = ANCHO / 2
        val hoy = enLlano(o.dia) in setOf("hoy", "manana")
        val dia = o.dia.trim()
        var y = fin + 34f
        // «Hoy en vivo», o «En vivo» y la fecha debajo.
        val grande = if (hoy) "${dia.uppercase()} EN VIVO" else "EN VIVO"
        val (tg, lg) = ajusta(grande, letras.titulo, ANCHO - 2 * MARGEN - 90f, 1, 168f, 90f)
        val w = mide(lg[0], letras.titulo, tg)
        y += tg * 1.05f
        circulo(c, medio - w / 2 - 14f, y - tg * 0.43f, 30f, ROJO); circulo(c, medio - w / 2 - 14f, y - tg * 0.43f, 12f, BLANCO)
        texto(c, lg[0], medio + 34f, y, tg, letras.titulo, color.tinta, Paint.Align.CENTER)
        val cuando = listOf(if (hoy) "" else dia, o.hora.trim()).filter { it.isNotEmpty() }.joinToString(" · ")
        if (cuando.isNotEmpty()) {
            val (t, l) = ajusta(cuando.replace(Regex("(?<=\\d) (?=[ap]\\.)"), "\u00A0"), letras.titulo, ANCHO - 2 * MARGEN - 90f, 1, 118f, 56f)
            val q = mide(l[0], letras.titulo, t) + 90f; val h = t * 1.4f
            y += 34f
            c.save(); c.rotate(-2f, medio, y + h / 2)
            redondo(c, RectF(medio - q / 2, y + 8f, medio + q / 2, y + h + 8f), 30f, 0x33000000); redondo(c, RectF(medio - q / 2, y, medio + q / 2, y + h), 30f, color.acento)
            texto(c, l[0], medio, y + h / 2 + t * 0.41f, t, letras.titulo, OSCURO, Paint.Align.CENTER); c.restore()
            y += h
        }
        val u = o.usuario.trim().removePrefix("@")
        if (u.isNotEmpty()) {
            y += 34f
            val (t, l) = ajusta("TikTok:\u00A0@$u", letras.fuerte, ANCHO - 2 * MARGEN - 80f, 1, 60f, 32f)
            val q = mide(l[0], letras.fuerte, t) + 80f; val h = t * 1.75f
            redondo(c, RectF(medio - q / 2, y, medio + q / 2, y + h), h / 2, color.fuerte); texto(c, l[0], medio, y + h / 2 + t * 0.35f, t, letras.fuerte, BLANCO, Paint.Align.CENTER)
            y += h
        }
        y += 36f
        // Con pocas fotos se dicen los nombres, para no esconder lo demás.
        val con = productos.filter { it.foto.isNotEmpty() }.let { if (conFotos || it.size >= 3) it else emptyList() }
        val alto = abajo - BORDE - y
        if (con.isNotEmpty() && alto > 230f) {
            // Hasta seis fotos: en una fila si son tres o menos, o si no hay sitio para dos.
            val n = minOf(con.size, if (alto > 520f) 6 else 3).let { if (it == 4 && alto <= 520f) 3 else it }
            val filas = if (n <= 3) listOf(con.take(n)) else if (n == 4) listOf(con.take(2), con.drop(2).take(2)) else if (n == 5) listOf(con.take(2), con.drop(2).take(3)) else listOf(con.take(3), con.drop(3).take(3))
            val h = (alto - (filas.size - 1) * SEPARA) / filas.size
            for ((k, f) in filas.withIndex()) {
                val a = (ANCHO - 2 * MARGEN - (f.size - 1) * SEPARA) / f.size
                for ((i, x) in f.withIndex()) muestra(c, x, RectF(MARGEN + i * (a + SEPARA), y + k * (h + SEPARA), MARGEN + i * (a + SEPARA) + a, y + k * (h + SEPARA) + h))
            }
        } else if (productos.isNotEmpty() && alto > 120f) {
            val r = RectF(MARGEN, y, ANCHO - MARGEN, abajo - BORDE)
            redondo(c, RectF(r.left, r.top + 8f, r.right, r.bottom + 8f), 44f, 0x1F000000); redondo(c, r, 44f, color.carta)
            val van = productos.take(12)
            val todo = van.joinToString(" · ") { it.nombre.replace(' ', '\u00A0') } + if (productos.size > van.size) " y\u00A0más" else ""
            val sitio = alto - 60f - 74f
            var letra = 76f; var l: Pair<Float, List<String>>
            while (true) { l = ajusta(todo, letras.fuerte, r.width() - 90f, 12, letra, letra); if (l.second.size * letra * 1.3f <= sitio && l.second.none { it.endsWith("…") } || letra < 30f) break; letra *= 0.94f }
            val caben = l.second.take(maxOf(1, (sitio / (letra * 1.3f)).toInt()))
            var z = r.top + 30f + (sitio - caben.size * letra * 1.3f) / 2 + 62f
            texto(c, "Vamos a tener", medio, z - 10f, 44f, letras.texto, color.suave, Paint.Align.CENTER); z += 12f
            for (t in caben) { z += letra * 1.3f; texto(c, t, medio, z - letra * 0.35f, letra, letras.fuerte, color.tinta, Paint.Align.CENTER) }
        }
        pie(c, true)
    }

    /** Una foto con su nombre encima y su precio. */
    private fun muestra(c: Canvas, x: Producto, r: RectF) {
        redondo(c, RectF(r.left, r.top + 8f, r.right, r.bottom + 8f), 32f, 0x1F000000); redondo(c, r, 32f, color.carta)
        val (t, l) = ajusta(x.nombre, letras.fuerte, r.width() - 36f, 1, 36f, 22f)
        val f = RectF(r.left, r.top, r.right, r.bottom - 66f)
        c.save(); c.clipPath(Path().apply { addRoundRect(r, 32f, 32f, Path.Direction.CW) }); c.clipRect(f)
        val b = foto(x); if (b != null) llena(c, b, f) else rect(c, f.left, f.top, f.right, f.bottom, mezcla(color.carta, color.fuerte, 0.16f))
        c.restore()
        texto(c, l[0], r.left + 18f, r.bottom - 22f, t, letras.fuerte, color.tinta)
        val e = precio(x); if (e.isNotEmpty()) etiqueta(c, e, f.right - 12f, f.bottom - 8f, if (e.startsWith("D")) 34f else 48f)
    }

    /** El toldo de la tienda y el nombre. Con [c] nulo solo mide. */
    private fun cabeza(c: Canvas?, primera: Boolean): Float {
        val titulo = nombre.trim().ifEmpty { "Nuestros productos" }
        val toldo = if (primera) 100f else 44f
        val radio = ANCHO / FRANJAS / 2
        val desde = toldo + radio
        val conLogo = primera && logo != null
        val x = if (conLogo) MARGEN + LOGO + 36f else MARGEN
        val ancho = ANCHO - MARGEN - x - if (primera) 0f else 240f
        val (tam, l) = ajusta(titulo, letras.titulo, ancho, if (primera) 2 else 1, if (primera) (if (conLogo) 150f else 190f) else 80f, if (primera) 76f else 44f)
        val (tamV, v) = if (primera && vende.isNotBlank()) ajusta(vende.trim().replaceFirstChar { it.uppercase() }, letras.texto, ancho, 2, 50f, 34f) else 0f to emptyList()
        val altoTexto = l.size * tam * 1.12f + (if (v.isEmpty()) 0f else 18f + v.size * tamV * 1.25f)
        val alto = maxOf(altoTexto, if (conLogo) LOGO else 0f)
        val fin = desde + (if (primera) 26f else 14f) + alto + (if (primera) 34f else 22f)
        if (c == null) return fin
        rect(c, 0f, 0f, ANCHO, fin, color.fuerte)
        for (i in 0 until FRANJAS) {
            val a = i * ANCHO / FRANJAS; val t = if (i % 2 == 0) color.acento else BLANCO
            circulo(c, a + radio, toldo + 8f, radio, 0x33000000); rect(c, a, 0f, a + 2 * radio, toldo, t); circulo(c, a + radio, toldo, radio, t)
        }
        rect(c, 0f, 0f, ANCHO, 16f, 0x26000000)
        var y = desde + (if (primera) 26f else 14f) + (alto - altoTexto) / 2
        val eje = if (conLogo) x else ANCHO / 2; val lado = if (conLogo) Paint.Align.LEFT else Paint.Align.CENTER
        for (r in l) { y += tam * 1.12f; texto(c, r, eje, y - tam * 0.12f, tam, letras.titulo, BLANCO, lado) }
        if (v.isNotEmpty()) y += 18f
        for (r in v) { y += tamV * 1.25f; texto(c, r, eje, y - tamV * 0.25f, tamV, letras.texto, color.acento, lado) }
        if (conLogo) {
            val cy = desde + 26f + alto / 2; val cx = MARGEN + LOGO / 2
            circulo(c, cx, cy, LOGO / 2, BLANCO)
            c.save(); c.clipPath(Path().apply { addCircle(cx, cy, LOGO / 2 - 8f, Path.Direction.CW) }); llena(c, logo!!, RectF(cx - LOGO / 2, cy - LOGO / 2, cx + LOGO / 2, cy + LOGO / 2)); c.restore()
        }
        return fin
    }

    private fun tarjetas(c: Canvas, l: List<Producto>, arriba: Float, abajo: Float) {
        val ancho = ANCHO - 2 * MARGEN; val medio = (ancho - SEPARA) / 2
        // Un producto suelto va a lo ancho, como destacado; con dos, los dos.
        val filas = ArrayList<List<Producto>>(); var i = 0
        if (l.size <= 2) l.forEach { filas.add(listOf(it)) } else { if (l.size % 2 == 1) filas.add(listOf(l[i++])); while (i < l.size) { filas.add(l.subList(i, i + 2)); i += 2 } }
        val alto = (abajo - arriba - (filas.size - 1) * SEPARA) / filas.size
        for ((k, f) in filas.withIndex()) {
            val y = arriba + k * (alto + SEPARA)
            if (f.size == 1) tarjeta(c, f[0], RectF(MARGEN, y, MARGEN + ancho, y + alto), l.size > 1)
            else for ((j, x) in f.withIndex()) (MARGEN + j * (medio + SEPARA)).let { tarjeta(c, x, RectF(it, y, it + medio, y + alto), false) }
        }
    }

    private fun tarjeta(c: Canvas, x: Producto, r: RectF, acostada: Boolean) {
        redondo(c, RectF(r.left, r.top + 8f, r.right, r.bottom + 8f), 36f, 0x1F000000)
        redondo(c, r, 36f, color.carta)
        val grande = r.width() > 700f
        val dentro = if (grande) 44f else 28f
        val anchoTexto = if (acostada) r.width() * 0.5f - 2 * dentro else r.width() - 2 * dentro
        val (tn, nom) = ajusta(x.nombre, letras.fuerte, anchoTexto, 2, if (grande) 68f else 44f, if (grande) 40f else 28f)
        val op = opciones(x)
        val (to, ops) = if (op.isEmpty()) 0f to emptyList() else ajusta(op, letras.texto, anchoTexto, if (acostada) 5 else 3, if (grande) 40f else 30f, 20f)
        val co = combos(x)
        val (tc, com) = if (co.isEmpty()) 0f to emptyList() else ajusta(co, letras.fuerte, anchoTexto, 2, if (grande) 40f else 30f, 22f)
        val altoTexto = nom.size * tn * 1.15f + (if (ops.isEmpty()) 0f else 8f + ops.size * to * 1.25f) + if (com.isEmpty()) 0f else 10f + com.size * tc * 1.25f
        val f = if (acostada) RectF(r.left, r.top, r.left + r.width() * 0.5f, r.bottom) else RectF(r.left, r.top, r.right, r.bottom - altoTexto - 2 * dentro)
        c.save(); c.clipPath(Path().apply { addRoundRect(r, 36f, 36f, Path.Direction.CW) }); c.clipRect(f)
        val b = if (x.foto.isEmpty()) null else foto(x)
        if (b != null) llena(c, b, f) else {
            rect(c, f.left, f.top, f.right, f.bottom, mezcla(color.carta, color.fuerte, 0.16f))
            val lado = minOf(f.width(), f.height()) * 0.42f
            rubro(c, RectF(f.centerX() - lado / 2, f.centerY() - lado / 2, f.centerX() + lado / 2, f.centerY() + lado / 2), mezcla(color.carta, color.fuerte, 0.55f))
        }
        c.restore()
        val tx = if (acostada) f.right + dentro else r.left + dentro
        var y = if (acostada) r.top + (r.height() - altoTexto) / 2 else f.bottom + dentro
        val et = precio(x)
        if (et.isNotEmpty()) {
            val tam = (if (grande) 104f else 66f) * if (et.startsWith("D")) 0.72f else 1f
            etiqueta(c, et, f.right - 18f, f.bottom - (if (acostada) 34f else 14f), tam)
        }
        for (t in nom) { y += tn * 1.15f; texto(c, t, tx, y - tn * 0.25f, tn, letras.fuerte, color.tinta) }
        if (ops.isNotEmpty()) y += 8f
        for (t in ops) { y += to * 1.25f; texto(c, t, tx, y - to * 0.3f, to, letras.texto, color.suave) }
        if (com.isNotEmpty()) y += 10f
        for (t in com) { y += tc * 1.25f; texto(c, t, tx, y - tc * 0.3f, tc, letras.fuerte, realce()) }
    }

    /** El precio, como una etiqueta pegada un poco de lado. [derecha] y [abajo] son su esquina. */
    private fun etiqueta(c: Canvas, t: String, derecha: Float, abajo: Float, tam: Float) {
        p.typeface = letras.titulo; p.textSize = tam
        val w = p.measureText(t) + tam * 0.6f; val h = tam * 1.42f
        c.save(); c.rotate(-4f, derecha - w / 2, abajo - h / 2)
        redondo(c, RectF(derecha - w, abajo - h + 6f, derecha, abajo + 6f), tam * 0.24f, 0x40000000)
        redondo(c, RectF(derecha - w, abajo - h, derecha, abajo), tam * 0.24f, color.acento)
        texto(c, t, derecha - w / 2, abajo - h / 2 + tam * 0.41f, tam, letras.titulo, OSCURO, Paint.Align.CENTER)
        c.restore()
    }

    private fun carta(c: Canvas, l: List<Producto>, arriba: Float, abajo: Float) {
        val alto = l.sumOf { fila(null, it, 0f).toDouble() }.toFloat()
        // Lo que sobra se reparte entre las filas, sin exagerar.
        val aire = ((abajo - arriba - 2 * RELLENO - alto) / l.size).coerceIn(0f, 70f)
        val total = alto + aire * l.size + 2 * RELLENO
        var y = arriba + (abajo - arriba - total) / 2
        redondo(c, RectF(MARGEN, y + 8f, ANCHO - MARGEN, y + total + 8f), 44f, 0x1F000000)
        redondo(c, RectF(MARGEN, y, ANCHO - MARGEN, y + total), 44f, color.carta)
        y += RELLENO
        for ((i, x) in l.withIndex()) {
            y += fila(c, x, y + aire / 2) + aire
            if (i < l.size - 1) for (k in 0 until 60) circulo(c, MARGEN + 52f + k * (ANCHO - 2 * MARGEN - 104f) / 59, y, 2.4f, mezcla(color.carta, color.suave, 0.5f))
        }
    }

    /** El ancho que ocupa la foto pequeña de una fila, con su espacio. */
    private fun mini(x: Producto) = if (x.foto.isEmpty()) 0f else 132f * escala + 26f

    private fun nombres(x: Producto): Pair<Float, List<String>> {
        val et = precio(x); val tp = (if (et.startsWith("D")) 46f else 60f) * escala
        p.typeface = letras.titulo; p.textSize = tp
        return ajusta(x.nombre, letras.fuerte, ANCHO - 2 * MARGEN - 96f - mini(x) - if (et.isEmpty()) 0f else p.measureText(et) + tp * 0.6f + 28f, 2, letraNombre, 32f)
    }

    private fun fila(c: Canvas?, x: Producto, y0: Float): Float {
        val e = escala
        val izq = MARGEN + 48f + mini(x); val der = ANCHO - MARGEN - 48f
        val et = precio(x); val tp = (if (et.startsWith("D")) 46f else 60f) * e
        p.typeface = letras.titulo; p.textSize = tp
        val anchoPrecio = if (et.isEmpty()) 0f else p.measureText(et) + tp * 0.6f + 28f
        val ancho = der - izq - anchoPrecio
        val (tn, nom) = nombres(x)
        val op = opciones(x); val co = combos(x)
        val (to, ops) = if (op.isEmpty()) 0f to emptyList() else ajusta(op, letras.texto, ancho, 4, 33f * e, 24f)
        val (tc, com) = if (co.isEmpty()) 0f to emptyList() else ajusta(co, letras.fuerte, ancho, 2, 33f * e, 24f)
        val texto = nom.size * tn * 1.15f + (if (ops.isEmpty()) 0f else 4f + ops.size * to * 1.25f) + if (com.isEmpty()) 0f else 4f + com.size * tc * 1.25f
        val lado = if (x.foto.isEmpty()) 0f else 132f * e
        val alto = maxOf(texto, lado, if (et.isEmpty()) 0f else tp * 1.42f) + 34f * e
        if (c == null) return alto
        if (lado > 0) foto(x)?.let { b ->
            val q = RectF(MARGEN + 48f, y0 + (alto - lado) / 2, MARGEN + 48f + lado, y0 + (alto + lado) / 2)
            c.save(); c.clipPath(Path().apply { addRoundRect(q, 24f, 24f, Path.Direction.CW) }); llena(c, b, q); c.restore()
        }
        var y = y0 + (alto - texto) / 2
        for (t in nom) { y += tn * 1.15f; texto(c, t, izq, y - tn * 0.25f, tn, letras.fuerte, color.tinta) }
        if (ops.isNotEmpty()) y += 4f
        for (t in ops) { y += to * 1.25f; texto(c, t, izq, y - to * 0.3f, to, letras.texto, color.suave) }
        if (com.isNotEmpty()) y += 4f
        for (t in com) { y += tc * 1.25f; texto(c, t, izq, y - tc * 0.3f, tc, letras.fuerte, realce()) }
        if (et.isNotEmpty()) etiqueta(c, et, der, y0 + alto / 2 + tp * 0.71f, tp)
        return alto
    }

    /** Cómo pedir. El WhatsApp va en todas las páginas, porque la gente comparte una sola; lo demás, en la primera. */
    private fun pie(c: Canvas?, primera: Boolean): Float {
        val hay = whatsapp.any { it.isDigit() }
        val lineas = (if (primera) datos else datos.filter { !hay }).map { (t, i) -> ajusta(t, letras.texto, ANCHO - 2 * MARGEN - 60f, 2, 34f, 28f) to i }
        val alto = 30f + (if (hay) 92f else 66f) + (if (lineas.isEmpty()) 0f else 12f) + lineas.sumOf { (x, _) -> (x.second.size * x.first * 1.25f + 8f).toDouble() }.toFloat() + if (firma) 50f else 34f
        if (c == null) return alto
        var y = ALTO - alto
        rect(c, 0f, y, ANCHO, ALTO, color.pie); rect(c, 0f, y, ANCHO, y + 10f, color.acento)
        if (firma) texto(c, "Hecho con Strimea.pe", ANCHO - MARGEN, ALTO - 20f, 25f, letras.texto, 0xB3FFFFFF.toInt(), Paint.Align.RIGHT)
        y += 30f
        if (hay) {
            texto(c, "Haz tu pedido", MARGEN, y + 40f, 38f, letras.fuerte, BLANCO); texto(c, "por WhatsApp", MARGEN, y + 82f, 38f, letras.fuerte, BLANCO)
            val (t, l) = ajusta(telefono(whatsapp).replace(' ', '\u00A0'), letras.titulo, ANCHO - 2 * MARGEN - 300f, 1, 98f, 50f)
            texto(c, l[0], ANCHO - MARGEN, y + 84f, t, letras.titulo, color.acento, Paint.Align.RIGHT); y += 92f
        } else { texto(c, "¡Haz tu pedido!", MARGEN, y + 50f, 56f, letras.titulo, color.acento); y += 66f }
        if (lineas.isNotEmpty()) y += 12f
        for ((x, i) in lineas) {
            y += 8f
            simbolo(c, i, MARGEN + 18f, y + x.first * 0.62f)
            for (t in x.second) { y += x.first * 1.25f; texto(c, t, MARGEN + 60f, y - x.first * 0.3f, x.first, letras.texto, BLANCO) }
        }
        return alto
    }

    /** Un punto en el mapa, un billete y un camión, de 36 de lado. */
    private fun simbolo(c: Canvas, cual: Int, x: Float, y: Float) {
        val a = color.acento
        when (cual) {
            0 -> { circulo(c, x, y - 5f, 13f, a); relleno(c, a, x - 12f, y, x + 12f, y, x, y + 18f); circulo(c, x, y - 5f, 5f, color.pie) }
            1 -> { redondo(c, RectF(x - 18f, y - 12f, x + 18f, y + 12f), 5f, a); circulo(c, x, y, 6.5f, color.pie) }
            else -> { redondo(c, RectF(x - 19f, y - 13f, x + 4f, y + 8f), 3f, a); redondo(c, RectF(x + 6f, y - 5f, x + 19f, y + 8f), 3f, a); for (k in listOf(-10f, 11f)) { circulo(c, x + k, y + 10f, 7f, color.pie); circulo(c, x + k, y + 10f, 4.5f, a) } }
        }
    }

    // ---------- Textos ----------

    private fun precio(x: Producto): String {
        val otros = x.disponibles.map { if (it.precio > 0) it.precio else x.precio }.filter { it > 0 }.distinct()
        return when { otros.size > 1 -> "Desde S/ ${Producto.monto(otros.minOrNull()!!)}"; otros.size == 1 -> "S/ ${Producto.monto(otros[0])}"; x.precio > 0 -> "S/ ${Producto.monto(x.precio)}"; else -> "" }
    }
    private fun opciones(x: Producto): String {
        val o = x.disponibles; val varios = o.map { if (it.precio > 0) it.precio else x.precio }.distinct().size > 1
        return o.joinToString(" · ") { it.nombre + if (varios) (if (it.precio > 0) it.precio else x.precio).let { v -> if (v > 0) "\u00A0S/\u00A0${Producto.monto(v)}" else "" } else "" }
    }
    private fun combos(x: Producto): String = if (x.precio <= 0) "" else x.combos.joinToString(" · ") { if (it.cadaUno) "Desde ${it.cuantos}, a S/\u00A0${Producto.monto(it.precio)}\u00A0c/u" else "${it.cuantos} por S/\u00A0${Producto.monto(it.precio)}" }

    /** Los combos: el color fuerte, salvo que no se lea sobre la tarjeta. */
    private fun realce() = if (brillo(color.carta) < 0.4f) color.acento else color.fuerte

    /** Parte en renglones con la letra más grande que entra; si ni la menor entra, corta con puntos suspensivos. */
    private fun ajusta(t: String, f: Typeface, ancho: Float, renglones: Int, mayor: Float, menor: Float): Pair<Float, List<String>> {
        // Mejor un renglón, si la letra no se achica demasiado.
        if (renglones > 1 && f !== letras.texto) { p.typeface = f; p.textSize = mayor; val w = p.measureText(t); if (w > ancho && w * 0.66f <= ancho) return ajusta(t, f, ancho, 1, mayor, mayor * 0.6f) }
        p.typeface = f
        var tam = mayor
        while (true) {
            p.textSize = tam
            val l = ArrayList<String>(); var cabe = true; var va = ""
            // En Android «\s» también corta los espacios duros, y esos están para que «chica S/ 35» no se separe.
            for (w in t.split(' ', '\n', '\t').filter { it.isNotEmpty() }) {
                if (p.measureText(w) > ancho) cabe = false
                val x = if (va.isEmpty()) w else "$va $w"
                if (va.isEmpty() || p.measureText(x) <= ancho) va = x else { l.add(va); va = w }
            }
            if (va.isNotEmpty()) l.add(va)
            if (cabe && l.size <= renglones) return tam to l.map { it.removePrefix("· ").removeSuffix(" ·") }
            if (tam <= menor) return tam to l.take(renglones).mapIndexed { i, x -> var y = x; if (i == renglones - 1 && l.size > renglones || p.measureText(y) > ancho) { while (y.isNotEmpty() && p.measureText("$y…") > ancho) y = y.dropLast(1); "${y.trimEnd(' ', '·', ',')}…" } else y }
            tam = maxOf(menor, tam * 0.95f)
        }
    }

    // ---------- Trazos ----------

    private fun pinta(c: Int) { p.color = c; p.style = Paint.Style.FILL }
    private fun rect(c: Canvas, l: Float, t: Float, r: Float, b: Float, k: Int) { pinta(k); c.drawRect(l, t, r, b, p) }
    private fun redondo(c: Canvas, r: RectF, radio: Float, k: Int) { pinta(k); c.drawRoundRect(r, radio, radio, p) }
    private fun circulo(c: Canvas, x: Float, y: Float, r: Float, k: Int) { pinta(k); c.drawCircle(x, y, r, p) }
    private fun relleno(c: Canvas, k: Int, vararg q: Float) { pinta(k); c.drawPath(Path().apply { moveTo(q[0], q[1]); for (i in 2 until q.size step 2) lineTo(q[i], q[i + 1]); close() }, p) }
    private fun mide(t: String, f: Typeface, tam: Float): Float { p.typeface = f; p.textSize = tam; return p.measureText(t) }
    private fun texto(c: Canvas, t: String, x: Float, y: Float, tam: Float, f: Typeface, k: Int, a: Paint.Align = Paint.Align.LEFT) { pinta(k); p.typeface = f; p.textSize = tam; p.textAlign = a; c.drawText(t, x, y, p); p.textAlign = Paint.Align.LEFT }

    /** La foto cubre todo el recuadro, recortando lo que sobra por los lados. */
    private fun llena(c: Canvas, b: Bitmap, r: RectF) {
        val e = maxOf(r.width() / b.width, r.height() / b.height)
        val w = (r.width() / e).toInt().coerceIn(1, b.width); val h = (r.height() / e).toInt().coerceIn(1, b.height)
        val x = (b.width - w) / 2; val y = (b.height - h) / 2
        pinta(BLANCO); c.drawBitmap(b, Rect(x, y, x + w, y + h), r, p)
    }

    companion object {
        const val ANCHO = 1080f
        const val ALTO = 1920f
        private const val MARGEN = 52f
        private const val SEPARA = 28f
        private const val BORDE = 40f
        private const val RELLENO = 22f
        /** Lo menos que mide una tarjeta con foto. */
        private const val MINIMA = 345f
        private const val LOGO = 230f
        private const val FRANJAS = 9
        private const val BLANCO = -1
        private const val ROJO = 0xFFFF2D46.toInt()
        private const val OSCURO = 0xFF231815.toInt()

        val COLORES = listOf(
            Colores("Rojo", 0xFFD7263D.toInt(), 0xFFFFC93C.toInt(), 0xFFFFF4E0.toInt(), BLANCO, 0xFF2B1B17.toInt(), 0xFF7A655E.toInt(), 0xFF8C1226.toInt()),
            Colores("Verde", 0xFF0B7A55.toInt(), 0xFFFFC23D.toInt(), 0xFFEEF6E9.toInt(), BLANCO, 0xFF14271F.toInt(), 0xFF5E7168.toInt(), 0xFF064A35.toInt()),
            Colores("Azul", 0xFF2146C7.toInt(), 0xFFFFD23F.toInt(), 0xFFEBF1FF.toInt(), BLANCO, 0xFF141B33.toInt(), 0xFF5D6685.toInt(), 0xFF122A80.toInt()),
            Colores("Rosado", 0xFFE0387C.toInt(), 0xFFFFD84D.toInt(), 0xFFFFEEF4.toInt(), BLANCO, 0xFF331322.toInt(), 0xFF85606F.toInt(), 0xFF971B50.toInt()),
            Colores("Noche", 0xFF1B1726.toInt(), 0xFFF0B94D.toInt(), 0xFF262133.toInt(), 0xFF342D45.toInt(), 0xFFFFFFFF.toInt(), 0xFFBDB4CF.toInt(), 0xFF110E19.toInt())
        )

        fun telefono(t: String): String { val d = t.filter { it.isDigit() }.let { if (it.length == 11 && it.startsWith("51")) it.drop(2) else it }; return if (d.length == 9) d.chunked(3).joinToString(" ") else t.trim() }
        private fun canal(c: Int, k: Int) = c shr k and 255
        fun mezcla(a: Int, b: Int, n: Float): Int {
            fun m(k: Int): Int = (canal(a, k) + (canal(b, k) - canal(a, k)) * n).toInt() shl k
            return (255 shl 24) or m(16) or m(8) or m(0)
        }
        private fun brillo(c: Int) = (0.3f * canal(c, 16) + 0.59f * canal(c, 8) + 0.11f * canal(c, 0)) / 255
    }
}
