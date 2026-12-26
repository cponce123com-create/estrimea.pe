package pe.botonera.live.chat

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Paint
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Las pantallas del modo Venta: catálogo, pedidos, preguntas y oferta. [ir] abre otra y [otraVez] vuelve a pintar. */
class PantallaVenta(private val a: Activity, private val ir: (String) -> Unit, private val otraVez: () -> Unit) {
    private val s get() = Motor.ajustes
    private val tienda get() = Motor.tienda
    private val color = TipoLive.VENTA.color
    /** El producto que se está escribiendo; null si es nuevo. */
    private var editando: Producto? = null
    private var vistos = ""
    private var alSalir: (() -> Boolean)? = null

    /** Guarda el producto que se estaba escribiendo, si tenía nombre. */
    fun guardaAlSalir(): Boolean = (alSalir?.invoke() ?: false).also { if (it) alSalir = null }

    fun arma(c: LinearLayout, que: String) {
        when (que) { "catalogo" -> catalogo(c); "producto" -> producto(c); "pedidos" -> pedidos(c); "dudas" -> dudas(c); else -> oferta(c) }
        vistos = firma()
    }

    private fun firma() = "${tienda.pedidos.size}:${tienda.pedidos.sumOf { it.cosas.sumOf { c -> c.cuanto } }}:${tienda.dudas.size}:${tienda.ofertaHasta > 0}"

    /** Llegó un pedido o una pregunta mientras se mira la lista. */
    fun pinta(que: String) { if (que in VIVAS && firma() != vistos) otraVez() }

    /** Los accesos de la pantalla principal. */
    fun accesos(): List<View> {
        val p = tienda.pedidos.count { !it.entregado }
        return listOf(a.ficha(R.drawable.ic_tienda, "Catálogo", color) { ir("catalogo") },
            a.ficha(R.drawable.ic_pedidos, "Pedidos", Tema.MENTA) { ir("pedidos") }.insignia(p),
            a.ficha(R.drawable.ic_duda, "Preguntas", Tema.AMBAR) { ir("dudas") }.insignia(tienda.dudas.size),
            a.ficha(R.drawable.ic_oferta, "Oferta", TipoLive.BATALLA.color) { ir("oferta") })
    }

    private fun LinearLayout.insignia(n: Int): LinearLayout {
        if (n <= 0) return this
        contentDescription = "$contentDescription: $n"
        (getChildAt(0) as FrameLayout).addView(a.letra(if (n > 99) "99+" else "$n", 12f, Tema.SOBRE_MENTA, true).apply {
            gravity = Gravity.CENTER; setPadding(a.dp(6), 0, a.dp(6), 0); minWidth = a.dp(22); background = forma(Tema.MENTA, a.dp(11))
        }, FrameLayout.LayoutParams(-2, a.dp(22), Gravity.TOP or Gravity.END))
        return this
    }

    private fun nota(t: LinearLayout, x: String, arriba: Int = 4) = t.pon(a.letra(x, 14f, Tema.SUAVE), arriba = arriba)

    // ---------- Catálogo ----------

    private fun catalogo(c: LinearLayout) {
        val l = tienda.productos
        if (l.isEmpty() || s.rubro < 0) {
            val t = c.pon(a.tarjeta())
            t.pon(a.letra("¿Qué vendes?", 20f, Tema.TEXTO, true))
            nota(t, "La app contestará y anunciará con lo que pongas aquí.")
            val r = listOf(Tienda.Rubro.COMIDA to R.drawable.ic_comida, Tienda.Rubro.ROPA to R.drawable.ic_ropa, Tienda.Rubro.BELLEZA to R.drawable.ic_belleza, Tienda.Rubro.OTRO to R.drawable.ic_caja)
            t.rejilla(r.map { (x, d) -> a.ficha(d, x.nombre, color, 64) { s.rubro = x.numero; if (tienda.productos.isEmpty()) { editando = null; ir("producto") } else otraVez() } }, 4, 4, 12)
            if (l.isEmpty()) return
        }
        for ((i, p) in l.withIndex()) {
            val t = c.pon(a.tarjeta(), arriba = if (i == 0 && c.childCount == 0) 0 else 10)
            val f = t.pon(a.fila())
            f.pon(a.letra(p.nombre, 18f, if (p.agotado) Tema.SUAVE else Tema.TEXTO, true).apply { maxLines = 2 }, 0, -2, 1f)
            if (p.precio > 0) f.pon(a.letra("S/ ${Producto.monto(p.precio)}", 18f, color, true), -2, izquierda = 8)
            f.pon(a.icono(R.drawable.ic_editar, "Editar ${p.nombre}", Tema.SUAVE) { editando = p; ir("producto") }, 44, 44, izquierda = 4)
            if (p.opciones.isNotEmpty()) t.rejilla(p.opciones.map { o -> opcion(p, o) }, 3, 6, 8)
            t.pon(a.interruptor(if (p.agotado) "Agotado" else "Disponible", null, !p.agotado) { tienda.pon(p.con(agotado = !it)); otraVez() }, arriba = 4)
        }
        if (l.any { it.opciones.isNotEmpty() }) nota(c, "Toca una opción cuando se acabe. Tócala otra vez cuando haya más.", 10)
        c.pon(a.boton("Agregar producto", true) { editando = null; ir("producto") }, arriba = 14)
        if (l.any { it.hay }) c.pon(a.boton("Escuchar el comercial") { Motor.pruebaComercial() }, arriba = 8)
    }

    private fun opcion(p: Producto, o: Producto.Opcion): View = a.letra(o.nombre + if (o.precio > 0) " · ${Producto.monto(o.precio)}" else "", 14f, if (o.agotada || p.agotado) Tema.SUAVE else Tema.TEXTO, true).apply {
        gravity = Gravity.CENTER; minHeight = a.dp(44); maxLines = 2; setPadding(a.dp(6), a.dp(4), a.dp(6), a.dp(4))
        if (o.agotada) paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        background = toque(forma(if (o.agotada) Tema.FONDO else Tema.PIEZA_ALTA, a.dp(14), if (o.agotada) Tema.PIEZA_ALTA else color, a.dp(1)), a.dp(14))
        contentDescription = o.nombre + if (o.agotada) ", agotado" else ", disponible"
        setOnClickListener { tienda.pon(p.con(opciones = p.opciones.map { if (it === o) Producto.Opcion(it.nombre, !it.agotada, it.precio) else it })); otraVez() }
    }

    private fun producto(c: LinearLayout) {
        val p = editando
        val r = Tienda.Rubro.de(s.rubro)
        var nombre = p?.nombre.orEmpty(); var precio = if (p != null && p.precio > 0) Producto.monto(p.precio) else ""; var opciones = Producto.escribe(p?.opciones ?: emptyList())
        val t = c.pon(a.tarjeta())
        fun campo(titulo: String, valor: String, pista: String, arriba: Int, tipo: Int, al: (String) -> Unit) {
            t.pon(a.letra(titulo, 16f), arriba = arriba)
            t.pon(a.campoTexto(valor, pista, al).apply { inputType = tipo; contentDescription = titulo; if (tipo and InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0) { setSingleLine(false); minLines = 2; gravity = Gravity.TOP; inputType = tipo } }, arriba = 6)
        }
        val letras = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        campo("Producto", nombre, r.ejemplo, 0, letras) { nombre = it }
        campo("Precio en soles", precio, "1.50", 14, InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL) { precio = it }
        campo(r.opciones, opciones, r.variantes, 14, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE) { opciones = it }
        nota(t, "Sepáralos con comas. Si uno cuesta distinto, ponle su precio: «grande 15».", 6)
        // También se guarda al salir con la flecha: nadie debe perder lo que escribió.
        alSalir = {
            val n = Producto.limpio(nombre)
            if (n.isNotEmpty()) {
                tienda.pon(Producto(p?.id ?: 0, n, Producto.centimos(precio), Producto.opciones(opciones, p?.opciones ?: emptyList()), p?.agotado ?: false))
                if (s.rubro < 0) s.rubro = 0
            }
            n.isNotEmpty()
        }
        c.pon(a.boton("Guardar", true) { if (guardaAlSalir()) ir("catalogo") else a.aviso("Escribe el nombre del producto") }, arriba = 14)
        if (p != null) c.pon(a.boton("Eliminar producto") {
            AlertDialog.Builder(a).setTitle("¿Eliminar ${p.nombre}?").setPositiveButton("Eliminar") { _, _ -> alSalir = null; tienda.quita(p.id); ir("catalogo") }.setNegativeButton("Cancelar", null).show()
        }, arriba = 8)
    }

    // ---------- Pedidos ----------

    private fun pedidos(c: LinearLayout) {
        val l = tienda.pedidos
        if (l.isEmpty()) {
            val t = c.pon(a.tarjeta())
            t.pon(a.letra("Todavía no hay pedidos", 18f, Tema.TEXTO, true))
            nota(t, "Cuando alguien escriba «quiero 2 de mango», aparecerá aquí con su usuario y el total.")
            return
        }
        val f = c.pon(a.fila())
        for ((i, x) in listOf("${l.size}" to if (l.size == 1) "pedido" else "pedidos", "S/ ${Producto.monto(l.sumOf { it.total })}" to "en total", "S/ ${Producto.monto(l.filter { it.pagado }.sumOf { it.total })}" to "pagado").withIndex())
            f.pon(a.columna(12).apply { background = forma(Tema.PIEZA, a.dp(16)); pon(a.letra(x.first, 19f, if (i == 2) Tema.MENTA else Tema.TEXTO, true).apply { maxLines = 1 }); pon(a.letra(x.second, 13f, Tema.SUAVE), arriba = 2) }, 0, -2, 1f, izquierda = if (i > 0) 8 else 0)
        for (p in l.sortedBy { if (it.entregado) 1 else 0 }.let { (it.filter { x -> !x.entregado }.reversed()) + it.filter { x -> x.entregado }.reversed() }.take(100)) {
            val t = c.pon(a.tarjeta(), arriba = 10)
            if (p.entregado) t.alpha = 0.6f
            val g = t.pon(a.fila())
            val n = g.pon(a.columna(), 0, -2, 1f)
            n.pon(a.letra(Filtro.nombreEscrito(p.nombre, p.usuario), 17f, Tema.persona(p.usuario), true).apply { maxLines = 1 })
            n.pon(a.letra("@${p.usuario}", 13f, Tema.SUAVE).apply { maxLines = 1 }, arriba = 1)
            if (p.total > 0) g.pon(a.letra("S/ ${Producto.monto(p.total)}", 19f, Tema.TEXTO, true), -2, izquierda = 8)
            t.pon(a.letra(p.escrito(), 15f).apply { setLineSpacing(0f, 1.15f) }, arriba = 8)
            val b = t.pon(a.fila(), arriba = 10)
            b.pon(marca("Pagado", R.drawable.ic_pago, p.pagado) { tienda.cambia(p, p.con(pagado = !p.pagado)); otraVez() }, 0, 46, 1f)
            b.pon(marca("Entregado", R.drawable.ic_listo, p.entregado) { tienda.cambia(p, p.con(entregado = !p.entregado)); otraVez() }, 0, 46, 1f, izquierda = 6)
            b.pon(a.icono(R.drawable.ic_borrar, "Borrar el pedido de ${p.nombre}", Tema.SUAVE) {
                AlertDialog.Builder(a).setTitle("¿Borrar este pedido?").setPositiveButton("Borrar") { _, _ -> tienda.cambia(p, null); otraVez() }.setNegativeButton("Cancelar", null).show()
            }, 44, 46, izquierda = 2)
        }
        c.pon(a.boton("Compartir la lista", true) {
            val t = "Pedidos del live\n\n" + l.joinToString("\n\n") { p -> "${p.nombre} (@${p.usuario})" + (if (p.pagado) ", pagado" else "") + (if (p.entregado) ", entregado" else "") + "\n${p.escrito()}" + if (p.total > 0) "\nTotal: S/ ${Producto.monto(p.total)}" else "" }
            try { a.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), "Compartir la lista")) } catch (_: Exception) { a.aviso("No se pudo compartir") }
        }, arriba = 14)
        c.pon(a.boton("Empezar una lista nueva") {
            AlertDialog.Builder(a).setTitle("¿Borrar los ${l.size} pedidos?").setMessage("No se pueden recuperar. Puedes compartir la lista antes.")
                .setPositiveButton("Borrar") { _, _ -> tienda.borraPedidos(); otraVez() }.setNegativeButton("Cancelar", null).show()
        }, arriba = 8)
    }

    private fun marca(t: String, dibujo: Int, si: Boolean, al: () -> Unit) = a.fila().apply {
        setGravity(Gravity.CENTER); background = toque(forma(if (si) Tema.MENTA else Tema.PIEZA_ALTA, a.dp(14)), a.dp(14))
        val x = if (si) Tema.SOBRE_MENTA else Tema.TEXTO
        pon(ImageView(a).apply { setImageResource(dibujo); imageTintList = android.content.res.ColorStateList.valueOf(x) }, 20, 20)
        pon(a.letra(t, 14f, x, true).apply { maxLines = 1 }, -2, izquierda = 6)
        contentDescription = t + if (si) ", sí" else ", no"
        setOnClickListener { al() }
    }

    // ---------- Preguntas sin responder ----------

    private fun dudas(c: LinearLayout) {
        val l = tienda.dudas
        if (l.isEmpty()) {
            val t = c.pon(a.tarjeta())
            t.pon(a.letra("Ninguna pregunta pendiente", 18f, Tema.TEXTO, true))
            nota(t, "Aquí quedan las que la app no supo contestar, para que no pierdas una venta.")
        }
        for (d in l.reversed()) {
            val t = c.pon(a.tarjeta(), arriba = if (c.childCount == 0) 0 else 10)
            t.pon(a.letra(Filtro.nombreEscrito(d.nombre, d.usuario), 14f, Tema.persona(d.usuario), true))
            t.pon(a.letra(d.texto, 17f, Tema.TEXTO, true), arriba = 2)
            val b = t.pon(a.fila(), arriba = 10)
            b.pon(marca("Ya le contesté", R.drawable.ic_listo, false) { l.remove(d); otraVez() }, 0, 46, 1f)
            b.pon(marca("Enseñar", R.drawable.ic_respuestas, false) { ensena(d) }, 0, 46, 1f, izquierda = 6)
        }
        c.pon(a.boton("Ver todas las respuestas") { ir("respuestas") }, arriba = 14)
    }

    /** La próxima vez que pregunten lo mismo, la app ya sabrá qué decir. */
    private fun ensena(d: Duda) {
        val c = a.columna(20)
        var cuando = enLlano(d.texto); var di = ""
        c.pon(a.letra("Cuando escriban", 15f, Tema.SUAVE))
        c.pon(a.campoTexto(cuando, "") { cuando = it }.apply { contentDescription = "Cuando escriban" }, arriba = 6)
        c.pon(a.letra("La app contesta", 15f, Tema.SUAVE), arriba = 12)
        c.pon(a.campoTexto("", "Escribe la respuesta") { di = it }.apply { contentDescription = "La app contesta" }, arriba = 6)
        val v = AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert).setTitle("Enseñar una respuesta").setView(c).setPositiveButton("Guardar", null).setNegativeButton("Cancelar", null).create()
        v.window?.setBackgroundDrawable(android.graphics.drawable.InsetDrawable(forma(Tema.PIEZA, a.dp(20)), a.dp(16)))
        v.show()
        v.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(Tema.SUAVE)
        v.getButton(AlertDialog.BUTTON_POSITIVE)?.apply { setTextColor(Tema.MENTA); setOnClickListener {
            val k = cuando.replace('=', ' ').replace('\n', ' ').trim(); val r = di.replace('\n', ' ').trim()
            if (k.isEmpty() || r.isEmpty()) a.aviso("Completa los dos espacios")
            else {
                s.ponTextoLive("respuestas_mias", (s.textoLive("respuestas_mias").trimEnd() + "\n$k = $r").trim())
                Motor.tienda.dudas.remove(d); v.dismiss()
                if (Motor.encendido) Motor.contestaA(d, r)
                otraVez()
            }
        } }
    }

    // ---------- Oferta ----------

    private fun oferta(c: LinearLayout) {
        val l = tienda.productos.filter { it.hay }
        val t = c.pon(a.tarjeta())
        if (l.isEmpty()) {
            t.pon(a.letra("Primero agrega un producto", 18f, Tema.TEXTO, true))
            t.pon(a.boton("Ir al catálogo", true) { ir("catalogo") }, arriba = 12); return
        }
        if (tienda.ofertaHasta > 0) {
            val p = tienda.producto(tienda.ofertaId)
            t.pon(a.letra("Oferta en marcha", 14f, Tema.MENTA, true))
            t.pon(a.letra("${p?.nombre.orEmpty()} a S/ ${Producto.monto(tienda.ofertaPrecio)}", 20f, Tema.TEXTO, true), arriba = 4)
            t.pon(a.boton("Terminar la oferta") { tienda.cortaOferta(); otraVez() }, arriba = 14); return
        }
        if (l.none { it.id == s.ofertaId }) s.ofertaId = l[0].id
        t.pon(a.letra("¿Qué producto?", 16f))
        t.rejilla(l.map { p ->
            val si = p.id == s.ofertaId
            a.letra(p.nombre + if (p.precio > 0) "\nS/ ${Producto.monto(p.precio)}" else "", 15f, Tema.TEXTO, true).apply {
                gravity = Gravity.CENTER; minHeight = a.dp(56); setPadding(a.dp(6), a.dp(6), a.dp(6), a.dp(6)); isSelected = si
                background = toque(forma(Tema.PIEZA_ALTA, a.dp(14), if (si) color else Tema.PIEZA_ALTA, a.dp(2)), a.dp(14)); setOnClickListener { s.ofertaId = p.id; s.ofertaPrecio = 0; otraVez() }
            }
        }, 2, 8, 8)
        t.pon(a.letra("Precio de oferta en soles", 16f), arriba = 16)
        t.pon(a.campoTexto(if (s.ofertaPrecio > 0) Producto.monto(s.ofertaPrecio) else "", "0.80") { s.ofertaPrecio = Producto.centimos(it) }.apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL; contentDescription = "Precio de oferta" }, arriba = 6)
        t.pon(a.letra("Cuánto dura", 16f), arriba = 16)
        t.pon(a.elige(listOf(3 to "3 min", 5 to "5 min", 10 to "10 min"), { s.ofertaMin }) { s.ofertaMin = it }, arriba = 8)
        c.pon(a.boton("Lanzar la oferta", true) { Motor.lanza(Accion.OFERTA).let { e -> if (e != null) a.aviso(e) else otraVez() } }, arriba = 14)
    }

    companion object {
        val PANTALLAS = mapOf("catalogo" to "Catálogo", "producto" to "Tu producto", "pedidos" to "Pedidos", "dudas" to "Preguntas sin responder", "oferta" to "Oferta relámpago")
        private val VIVAS = setOf("pedidos", "dudas", "oferta")
    }
}
