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
class PantallaVenta(private val a: Activity, private val ir: (String) -> Unit, private val otraVez: () -> Unit, private val eligeFoto: (String) -> Unit) {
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
        when (que) { "catalogo" -> catalogo(c); "varios" -> varios(c); "cartel" -> cartel(c); "negocio" -> negocio(c); "probar" -> probar(c); "producto" -> producto(c); "mostrar" -> mostrar(c); "cierre" -> cierre(c); "pedidos" -> pedidos(c); "dudas" -> dudas(c); else -> oferta(c) }
        vistos = firma()
    }

    private fun firma() = "${tienda.pedidos.count { it.avisado }}:${tienda.enPantalla?.id}:${tienda.pedidos.size}:${tienda.pedidos.sumOf { it.cosas.sumOf { c -> c.cuanto } }}:${tienda.dudas.size}:${tienda.ofertaHasta > 0}"

    /** Llegó un pedido o una pregunta mientras se mira la lista. */
    fun pinta(que: String) { if (que in VIVAS && firma() != vistos) otraVez() }

    /** Lo que se ve en la pantalla principal. Sin live, solo lo que sirve para prepararse; en vivo, lo que sirve para vender. */
    fun principal(c: LinearLayout) {
        val t = TipoLive.VENTA
        val comercial = a.ficha(R.drawable.ic_anuncio, "Comercial", t.color) {
            if (Motor.fase == Fase.EN_VIVO) Motor.lanza(Accion.ANUNCIO)?.let { a.aviso(it) } else if (!Motor.pruebaComercial()) a.aviso("Primero agrega un producto")
        }
        val pedidos = a.ficha(R.drawable.ic_pedidos, "Pedidos", Tema.MENTA) { ir("pedidos") }.insignia(tienda.pedidos.count { !it.entregado })
        val dudas = a.ficha(R.drawable.ic_duda, "Preguntas", Tema.AMBAR) { ir("dudas") }.insignia(tienda.dudas.size)
        val oferta = a.ficha(R.drawable.ic_oferta, "Oferta", TipoLive.BATALLA.color) { ir("oferta") }
        val catalogo = a.ficha(R.drawable.ic_tienda, "Catálogo", t.color) { ir("catalogo") }
        val negocio = a.ficha(R.drawable.ic_mapa, "Mi negocio", TipoLive.PODIO.color) { ir("negocio") }
        val ajustar = a.ficha(R.drawable.ic_ajustes, "Ajustar", Tema.SUAVE) { ir("tipo") }
        if (Motor.encendido) {
            c.rejilla(listOf(catalogo, pedidos, dudas, oferta), 4, 4, 0)
            c.rejilla(listOf(comercial) + t.acciones.filter { it != Accion.OFERTA && it != Accion.ANUNCIO }.map { x -> a.ficha(x.dibujo, x.nombre, t.color) { if (x == Accion.PRODUCTO && tienda.productos.isNotEmpty()) ir("mostrar") else Motor.lanza(x)?.let { a.aviso(it) } } } + ajustar, 5, 4, 6)
            return
        }
        val hay = tienda.productos.isNotEmpty()
        c.pon(a.letra(if (hay) "Tu tienda" else "Prepara tu tienda", 18f, Tema.TEXTO, true))
        nota(c, if (hay) "Pruébala antes de encender el live." else "Primero tu negocio, después tus productos. Toma un par de minutos.")
        if (!hay) { c.pon(a.boton("Empezar", true) { ir("negocio") }, arriba = 12); c.rejilla(listOf(negocio, catalogo, ajustar), 4, 4, 10); return }
        c.rejilla(listOf(catalogo.insignia(tienda.productos.size), negocio, a.ficha(R.drawable.ic_jugar, "Probar", Tema.MENTA) { ir("probar") }, comercial), 4, 4, 10)
        c.rejilla(listOf(pedidos, dudas, oferta, ajustar), 4, 4, 6)
        c.pon(a.boton("Carteles para compartir", true) { ir("cartel") }, arriba = 12)
        if (tienda.pedidos.isNotEmpty()) c.pon(a.boton("Cierre de ventas") { ir("cierre") }, arriba = 8)
        if (tienda.negocio.isEmpty()) c.pon(a.boton("Falta: el nombre de tu negocio") { ir("negocio") }, arriba = 8) else if (!listo()) c.pon(a.boton("Falta: lugar, pagos y envíos") { ir("negocio") }, arriba = 8)
    }

    private fun listo() = listOf("lugar", "pago", "envio").all { s.textoLive("resp_$it").isNotBlank() }

    private fun LinearLayout.insignia(n: Int): LinearLayout = insignia(a, n)

    private fun nota(t: LinearLayout, x: String, arriba: Int = 4) = t.pon(a.letra(x, 14f, Tema.SUAVE), arriba = arriba)

    // ---------- Catálogo ----------

    private fun catalogo(c: LinearLayout) {
        val l = tienda.productos
        if (l.isEmpty() && s.rubro >= 0) {
            val t = c.pon(a.tarjeta())
            t.pon(a.letra("Tus productos", 20f, Tema.TEXTO, true))
            nota(t, "Con ellos la app contesta, anota pedidos y arma tu catálogo para compartir.")
            t.pon(a.boton("Agregar producto", true) { editando = null; ir("producto") }, arriba = 14)
            t.pon(a.boton("Tengo muchos: agregar la lista") { ir("varios") }, arriba = 8)
            return
        }
        if (s.rubro < 0) {
            val t = c.pon(a.tarjeta())
            t.pon(a.letra("¿Qué vendes?", 20f, Tema.TEXTO, true))
            nota(t, "La app contestará y anunciará con lo que pongas aquí.")
            val r = listOf(Tienda.Rubro.COMIDA to R.drawable.ic_comida, Tienda.Rubro.ROPA to R.drawable.ic_ropa, Tienda.Rubro.BELLEZA to R.drawable.ic_belleza, Tienda.Rubro.OTRO to R.drawable.ic_caja)
            t.rejilla(r.map { (x, d) -> a.ficha(d, x.nombre, color, 64) { s.rubro = x.numero; if (tienda.productos.isEmpty()) { editando = null; ir("producto") } else otraVez() } }, 4, 4, 12)
            if (l.isEmpty()) { c.pon(a.boton("Tengo muchos: agregar la lista") { if (s.rubro < 0) s.rubro = 0; ir("varios") }, arriba = 12); return }
        }
        for ((i, p) in l.withIndex()) {
            val t = c.pon(a.tarjeta(), arriba = if (i == 0 && c.childCount == 0) 0 else 10)
            val f = t.pon(a.fila())
            f.pon(foto(p.foto, "Foto de ${p.nombre}") { cambiaFoto(p.foto, "p${p.id}") { tienda.ajusta(p.id) { it.conFoto("") } } }, 58, 58)
            f.pon(a.letra(p.nombre, 18f, if (p.agotado) Tema.SUAVE else Tema.TEXTO, true).apply { maxLines = 2 }, 0, -2, 1f, izquierda = 12)
            if (p.precio > 0) f.pon(a.letra("S/ ${Producto.monto(p.precio)}", 18f, color, true), -2, izquierda = 8)
            f.pon(a.icono(R.drawable.ic_editar, "Editar ${p.nombre}", Tema.SUAVE) { editando = p; ir("producto") }, 44, 44, izquierda = 4)
            if (p.opciones.isNotEmpty()) t.rejilla(p.opciones.map { o -> opcion(p, o) }, 3, 6, 8)
            if (p.combos.isNotEmpty()) t.pon(a.letra("Combo: " + Producto.escribeCombos(p.combos), 14f, Tema.MENTA), arriba = 8)
            if (p.porOpcion || p.stock < 0) t.pon(a.interruptor(if (p.agotado) "Agotado" else "Disponible", null, !p.agotado) { tienda.ajusta(p.id) { x -> x.con(agotado = !it) }; otraVez() }, arriba = 4)
            else {
                val q = t.pon(a.fila(), arriba = 6)
                q.pon(a.letra(if (p.stock == 0) "Agotado" else if (p.stock == 1) "Queda 1" else "Quedan ${p.stock}", 16f, if (p.stock == 0) Tema.AMBAR else Tema.TEXTO), 0, -2, 1f)
                q.pon(a.icono(R.drawable.ic_menos, "Quitar uno: ${p.nombre}", Tema.TEXTO) { tienda.ajusta(p.id) { it.con(stock = maxOf(0, it.stock - 1)) }; otraVez() }, 46, 46)
                q.pon(a.icono(R.drawable.ic_mas, "Sumar uno: ${p.nombre}", Tema.MENTA) { tienda.ajusta(p.id) { it.con(stock = it.stock + 1) }; otraVez() }, 46, 46, izquierda = 4)
            }
        }
        if (l.any { it.opciones.isNotEmpty() }) nota(c, "Toca una opción cuando se acabe. Tócala otra vez cuando haya más. Si lleva stock, al tocarla cambias cuántos quedan.", 10)
        c.pon(a.boton("Agregar producto", true) { editando = null; ir("producto") }, arriba = 14)
        c.pon(a.boton("Agregar varios de una vez") { ir("varios") }, arriba = 8)
        if (l.any { it.hay }) c.pon(a.boton("Probar como cliente") { ir("probar") }, arriba = 8)
        if (l.any { it.hay }) c.pon(a.boton("Catálogo para compartir") { aCartel(Catalogos.TODO) }, arriba = 8)
    }

    /** Un cuadrito con la foto, o con la cámara si todavía no hay. */
    private fun foto(nombre: String, dice: String, al: () -> Unit) = ImageView(a).apply {
        val b = FotosTienda.abre(a, nombre, 200)
        if (b != null) { setImageBitmap(b); scaleType = ImageView.ScaleType.CENTER_CROP } else { setImageResource(R.drawable.ic_foto); imageTintList = android.content.res.ColorStateList.valueOf(Tema.SUAVE); scaleType = ImageView.ScaleType.CENTER }
        background = forma(Tema.PIEZA_ALTA, a.dp(14)); clipToOutline = true; foreground = toque(null, a.dp(14))
        contentDescription = dice + if (b == null) ", agregar" else ", cambiar"
        setOnClickListener { al() }
    }

    private fun cambiaFoto(tiene: String, para: String, quita: () -> Unit) {
        if (tiene.isEmpty()) { eligeFoto(para); return }
        AlertDialog.Builder(a).setItems(arrayOf("Cambiar foto", "Quitar foto")) { _, i -> if (i == 0) eligeFoto(para) else { quita(); FotosTienda.borra(a, tiene); otraVez() } }.show()
    }

    /** Llegó la foto elegida, ya guardada: se pone donde se pidió. */
    fun ponFoto(para: String, nombre: String) {
        if (para == "logo") { FotosTienda.borra(a, s.texto("negocio_logo")); s.ponTexto("negocio_logo", nombre); return }
        val p = para.drop(1).toIntOrNull()?.let { tienda.producto(it) }
        if (p == null) { FotosTienda.borra(a, nombre); return }
        FotosTienda.borra(a, p.foto); tienda.ajusta(p.id) { it.conFoto(nombre) }
    }

    // ---------- Carteles para compartir ----------

    private var armando = 0
    private var pieza = Catalogos.TODO
    private fun aCartel(cual: Int) { pieza = cual; ir("cartel") }

    /** El cartel como lo verá la gente, y los botones para mandarlo: la tienda entera, una oferta o el aviso del live. */
    private fun cartel(c: LinearLayout) {
        val n = tienda.productos.count { it.hay }
        if (n == 0) { c.pon(a.tarjeta()).pon(a.letra("Primero agrega un producto", 18f, Tema.TEXTO, true)); c.pon(a.boton("Agregar mis productos", true) { ir("catalogo") }, arriba = 12); return }
        val cual = pieza
        c.pon(a.elige(listOf(Catalogos.TODO to "Catálogo", Catalogos.OFERTA to "Oferta", Catalogos.VIVO to "Hoy en vivo"), { pieza }) { if (it != pieza) { pieza = it; otraVez() } })
        val hojas = a.columna()
        val van = ArrayList<View>()
        fun marca() { for ((i, v) in van.withIndex()) v.background = Cartel.COLORES[i].let { k -> toque(android.graphics.drawable.GradientDrawable().apply { setShape(android.graphics.drawable.GradientDrawable.OVAL); setColor(k.fuerte); setStroke(a.dp(4), if (s.numeroLive("cartel_color") == i) Tema.TEXTO else k.acento) }, a.dp(26)) }.also { _ -> v.isSelected = s.numeroLive("cartel_color") == i } }
        fun pintaHojas() {
            val yo = ++armando
            if (hojas.childCount == 0) hojas.pon(a.letra("Armando tu cartel", 15f, Tema.SUAVE).apply { gravity = Gravity.CENTER }, arriba = 30)
            var l = emptyList<android.graphics.Bitmap>()
            Puerta.aparte({ val k = Catalogos.cartel(a, cual); l = (0 until minOf(k.cuantas, 12)).map { Catalogos.pagina(k, it, 620) } }, "No se pudo armar el cartel.") { e ->
                if (yo != armando || a.isDestroyed) return@aparte
                hojas.removeAllViews()
                if (e != null) hojas.pon(a.letra(e, 15f, Tema.AMBAR), arriba = 20)
                for ((i, b) in l.withIndex()) hojas.pon(ImageView(a).apply { setImageBitmap(b); adjustViewBounds = true; background = forma(Tema.PIEZA, a.dp(16)); clipToOutline = true
                    contentDescription = when (cual) { Catalogos.OFERTA -> "Cartel de oferta"; Catalogos.VIVO -> "Cartel del live"; else -> "Página ${i + 1} del catálogo" } }, arriba = 12)
            }
        }
        // Al escribir se espera un momento, para no dibujar con cada letra.
        val despues = Runnable { pintaHojas() }
        fun luego() { hojas.removeCallbacks(despues); hojas.postDelayed(despues, 600) }
        if (cual == Catalogos.OFERTA) datosOferta(c, ::luego)
        if (cual == Catalogos.VIVO) datosVivo(c, ::luego)

        val botones = c.pon(a.fila(), arriba = 12)
        botones.pon(a.boton("Enviar imagen", true) { crea("image/jpeg") { Catalogos.imagenes(a, cual) } }, 0, -2, 1f)
        botones.pon(a.boton("Enviar PDF", true) { crea("application/pdf") { listOf(Catalogos.pdf(a, cual)) } }, 0, -2, 1f, izquierda = 8)
        val colores = c.pon(a.fila(), arriba = 12)
        for (i in Cartel.COLORES.indices) { val v = View(a); van.add(v); v.contentDescription = "Color ${Cartel.COLORES[i].nombre}"; v.setOnClickListener { s.ponNumeroLive("cartel_color", i); marca(); pintaHojas() }; colores.pon(v, 46, 46, izquierda = if (i > 0) 10 else 0) }
        marca()
        val falta = listOfNotNull("el nombre de tu negocio".takeIf { tienda.negocio.isEmpty() }, "tu WhatsApp".takeIf { s.texto("negocio_whatsapp").isBlank() })
        if (falta.isNotEmpty()) c.pon(a.boton("Falta: ${falta.joinToString(" y ")}") { ir("negocio") }, arriba = 12)
        if (if (cual == Catalogos.OFERTA) Catalogos.rebajado()?.foto.isNullOrEmpty() else tienda.productos.none { it.foto.isNotEmpty() }) c.pon(a.boton(if (cual == Catalogos.OFERTA) "Ponerle foto a este producto" else "Ponerles foto a mis productos") { ir("catalogo") }, arriba = 8)
        c.pon(hojas); pintaHojas()
        if (android.os.Build.VERSION.SDK_INT >= 29) c.pon(a.boton("Guardar en mi galería") {
            Puerta.aparte({ Catalogos.aLaGaleria(a, Catalogos.imagenes(a, cual)) }, "No se pudo guardar. Revisa si queda espacio.") { a.aviso(it ?: "Guardado en tu galería") }
        }, arriba = 14)
        c.pon(a.interruptor("«Hecho con Strimea.pe»", "Pequeño, al pie del cartel. Ayuda a que más gente conozca la app.", s.numeroLive("cartel_firma") == 1) { s.ponNumeroLive("cartel_firma", if (it) 1 else 0); pintaHojas() }, arriba = 10)
        if (cual == Catalogos.TODO) nota(c, if (tienda.productos.size > n) "Lleva todo lo disponible. Lo agotado no sale." else "Lleva todos tus productos. Si cambias un precio, se actualiza solo.", 10)
    }

    /** Qué producto, a cuánto y hasta cuándo. Es la misma oferta que se lanza en el live. */
    private fun datosOferta(c: LinearLayout, luego: () -> Unit) {
        val l = tienda.productos.filter { it.hay }
        if (l.none { it.id == s.ofertaId }) { s.ofertaId = l[0].id; s.ofertaPrecio = 0 }
        val t = c.pon(a.tarjeta(), arriba = 10)
        if (l.size > 1) {
            val f = a.fila()
            for ((i, p) in l.withIndex()) f.pon(a.fichaProducto(p, p.id == s.ofertaId) { if (p.id != s.ofertaId) { s.ofertaId = p.id; s.ofertaPrecio = 0; otraVez() } }, 128, -1, izquierda = if (i > 0) 8 else 0)
            val r = t.pon(android.widget.HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; addView(f) })
            l.indexOfFirst { it.id == s.ofertaId }.let { i -> r.post { r.scrollTo(a.dp(136 * i - 60), 0) } }
        }
        t.pon(a.letra("Precio de oferta en soles", 16f), arriba = if (l.size > 1) 14 else 0)
        t.pon(a.campoTexto(if (s.ofertaPrecio > 0) Producto.monto(s.ofertaPrecio) else "", "0.80") { s.ofertaPrecio = Producto.centimos(it); luego() }.apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL; contentDescription = "Precio de oferta" }, arriba = 6)
        t.pon(a.campoTexto(s.texto("oferta_nota"), "Solo por hoy") { s.ponTexto("oferta_nota", Producto.limpio(it).take(40)); luego() }.apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES; contentDescription = "Hasta cuándo" }, arriba = 8)
    }

    /** Cuándo es el live y en qué cuenta. */
    private fun datosVivo(c: LinearLayout, luego: () -> Unit) {
        val t = c.pon(a.tarjeta(), arriba = 10)
        val d = s.texto("vivo_dia"); val dia = Catalogos.dia()
        fun ponDia(x: String) { s.ponTexto("vivo_dia", x); otraVez() }
        t.rejilla(listOf(chip("Hoy", dia == "Hoy") { ponDia(Catalogos.fecha(0)) }, chip("Mañana", dia == "Mañana") { ponDia(Catalogos.fecha(1)) },
            chip(if (dia == "Hoy" || dia == "Mañana") "Otro día" else dia, dia != "Hoy" && dia != "Mañana") {
                val k = java.util.Calendar.getInstance()
                d.split('-').mapNotNull { it.toIntOrNull() }.takeIf { it.size == 3 && dia != "Hoy" }?.let { (y, m, x) -> k.set(y, m - 1, x) }
                android.app.DatePickerDialog(a, { _, y, m, x -> ponDia("%04d-%02d-%02d".format(java.util.Locale.US, y, m + 1, x)) }, k.get(java.util.Calendar.YEAR), k.get(java.util.Calendar.MONTH), k.get(java.util.Calendar.DAY_OF_MONTH))
                    .apply { datePicker.minDate = System.currentTimeMillis() - 1000 }.show()
            }), 3, 6, 0)
        t.pon(a.boton(Catalogos.hora().let { if (it.isEmpty()) "¿A qué hora?" else "A las $it" }) {
            val (h, m) = s.texto("vivo_hora").split(':').mapNotNull { it.toIntOrNull() }.takeIf { it.size == 2 } ?: listOf(20, 0)
            android.app.TimePickerDialog(a, { _, x, y -> s.ponTexto("vivo_hora", "$x:$y"); otraVez() }, h, m, false).show()
        }, arriba = 8)
        t.pon(a.campoTexto(Catalogos.usuario(), "Tu usuario de TikTok") { s.ponTexto("vivo_usuario", Producto.limpio(it).removePrefix("@")); luego() }.apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS; contentDescription = "Usuario de TikTok" }, arriba = 8)
    }

    private fun crea(tipo: String, como: () -> List<java.io.File>) {
        var l = emptyList<java.io.File>()
        a.aviso("Preparando tu cartel")
        Puerta.aparte({ l = como() }, "No se pudo crear. Revisa si queda espacio.") { e ->
            if (e != null) a.aviso(e) else try { Catalogos.envia(a, l, tipo) } catch (_: Exception) { a.aviso("No se pudo compartir") }
        }
    }

    private fun opcion(p: Producto, o: Producto.Opcion): View = a.letra(o.nombre + (if (o.precio > 0) " · ${Producto.monto(o.precio)}" else "") + (if (o.stock > 0) "\nquedan ${o.stock}" else ""), 14f, if (o.agotada || p.agotado) Tema.SUAVE else Tema.TEXTO, true).apply {
        gravity = Gravity.CENTER; minHeight = a.dp(44); maxLines = 2; setPadding(a.dp(6), a.dp(4), a.dp(6), a.dp(4))
        if (o.agotada) paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        background = toque(forma(if (o.agotada) Tema.FONDO else Tema.PIEZA_ALTA, a.dp(14), if (o.agotada) Tema.PIEZA_ALTA else color, a.dp(1)), a.dp(14))
        contentDescription = o.nombre + if (o.agotada) ", agotado" else if (o.stock > 0) ", quedan ${o.stock}" else ", disponible"
        setOnClickListener { if (o.stock >= 0) { editando = tienda.producto(p.id); ir("producto") } else tienda.ajusta(p.id) { x -> x.con(opciones = x.opciones.map { if (it.nombre == o.nombre) it.con(fuera = !it.fuera) else it }) }.also { otraVez() } }
    }

    private fun producto(c: LinearLayout) {
        val p = editando
        val r = Tienda.Rubro.de(s.rubro)
        var nombre = p?.nombre.orEmpty(); var precio = if (p != null && p.precio > 0) Producto.monto(p.precio) else ""; var opciones = Producto.escribe(p?.opciones ?: emptyList())
        val tenia = if (p != null && p.stock >= 0) "${p.stock}" else ""; var stock = tenia
        val t = c.pon(a.tarjeta())
        fun campo(titulo: String, valor: String, pista: String, arriba: Int, tipo: Int, al: (String) -> Unit) {
            t.pon(a.letra(titulo, 16f), arriba = arriba)
            t.pon(a.campoTexto(valor, pista, al).apply { inputType = tipo; contentDescription = titulo; if (tipo and InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0) { setSingleLine(false); minLines = 2; gravity = Gravity.TOP; inputType = tipo } }, arriba = 6)
        }
        val letras = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        campo("Producto", nombre, r.ejemplo, 0, letras) { nombre = it }
        campo("Precio en soles", precio, "1.50", 14, InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL) { precio = it }
        val caja = a.columna()
        val deCada = HashMap<String, String>()
        for (o in p?.opciones.orEmpty()) if (o.stock >= 0) deCada[o.nombre.lowercase()] = "${o.stock}"
        val teniaCada = HashMap(deCada)
        // Una casilla por sabor o talla, según se van escribiendo. Quien no lleva esa cuenta puede poner solo el total.
        fun pintaCuantos() {
            caja.removeAllViews()
            val l = Producto.opciones(opciones).take(24)
            var total: android.widget.EditText? = null
            fun numero(titulo: String, dice: String, valor: String, pista: String, al: (String) -> Unit) = a.campoTexto(valor, pista, al).apply { inputType = InputType.TYPE_CLASS_NUMBER; contentDescription = dice; filters = arrayOf(android.text.InputFilter.LengthFilter(4)) }
            fun celda(titulo: String, x: View) = a.columna().apply { pon(a.letra(titulo, 13f, Tema.SUAVE).apply { maxLines = 1 }); pon(x, arriba = 4) }
            fun hayCada() = l.any { deCada[it.nombre.lowercase()].orEmpty().isNotBlank() }
            caja.pon(a.letra(if (l.isEmpty()) "¿Cuántos tienes?" else "¿Cuántos tienes de cada uno?", 16f))
            total = numero("En total", "¿Cuántos tienes?", if (hayCada()) "" else stock, if (l.isEmpty()) "Vacío: sin límite" else "–") { if (total?.isEnabled != false) stock = it }
            if (l.isEmpty()) { caja.pon(total!!, arriba = 6); return }
            fun apaga() { val si = hayCada(); total?.isEnabled = !si; total?.alpha = if (si) 0.35f else 1f }
            caja.rejilla(l.map { o -> val k = o.nombre.lowercase(); celda(o.nombre, numero(o.nombre, "Cuántos: ${o.nombre}", deCada[k].orEmpty(), "–") { deCada[k] = it; apaga() }) } + celda("En total", total!!), 3, 8, 8)
            nota(caja, "Vacío: sin límite.", 6)
            apaga()
        }
        campo(r.opciones, opciones, r.variantes, 14, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE) { val antes = Producto.opciones(opciones).map { o -> o.nombre }; opciones = it; if (Producto.opciones(it).map { o -> o.nombre } != antes) pintaCuantos() }
        nota(t, "Sepáralos con comas. Si uno cuesta distinto, ponle su precio: «grande 15».", 6)
        t.pon(caja, arriba = 14); pintaCuantos()
        var combos = Producto.escribeCombos(p?.combos ?: emptyList())
        val leido = a.letra("", 14f, Tema.MENTA)
        fun leeCombos() {
            val l = Producto.combos(combos); leido.muestra(combos.isNotBlank())
            leido.setTextColor(if (l.isEmpty()) Tema.AMBAR else Tema.MENTA)
            leido.text = if (l.isEmpty()) "Escríbelo así: 3 por 10" else l.joinToString("\n") { if (it.cadaUno) "✓ Desde ${it.cuantos}, a S/ ${Producto.monto(it.precio)} cada uno" else "✓ ${it.cuantos} por S/ ${Producto.monto(it.precio)}" }
        }
        campo("Combo o por mayor", combos, "3 por 10, desde 12 a 8", 14, InputType.TYPE_CLASS_TEXT) { combos = it; leeCombos() }
        t.pon(leido, arriba = 6); leeCombos()
        // También se guarda al salir con la flecha: nadie debe perder lo que escribió.
        alSalir = {
            val n = Producto.limpio(nombre)
            if (n.isNotEmpty()) {
                // Si no se tocó la cantidad, vale la de ahora: pudieron llegar pedidos mientras se escribía.
                val ya = p?.let { tienda.producto(it.id) }
                val hay = if (stock == tenia) ya?.stock ?: -1 else stock.trim().take(4).toIntOrNull() ?: -1
                val l = Producto.opciones(opciones, ya?.opciones ?: emptyList()).map { o ->
                    val k = o.nombre.lowercase(); val x = deCada[k].orEmpty().trim()
                    if (x == teniaCada[k].orEmpty()) o else x.toIntOrNull().let { q -> o.con(fuera = o.fuera && (q ?: 0) <= 0, stock = q ?: -1) }
                }
                tienda.pon(Producto(p?.id ?: 0, n, Producto.centimos(precio), l, (ya?.fuera ?: false) && hay <= 0, if (l.any { it.stock >= 0 }) -1 else hay, Producto.combos(combos), ya?.foto.orEmpty()))
                if (s.rubro < 0) s.rubro = 0
            }
            n.isNotEmpty()
        }
        c.pon(a.boton("Guardar", true) { if (guardaAlSalir()) ir("catalogo") else a.aviso("Escribe el nombre del producto") }, arriba = 14)
        if (p == null) c.pon(a.boton("Guardar y agregar otro") { if (guardaAlSalir()) { a.aviso("Guardado: ${Producto.limpio(nombre)}"); otraVez() } else a.aviso("Escribe el nombre del producto") }, arriba = 8)
        if (p != null) c.pon(a.boton("Eliminar producto") {
            AlertDialog.Builder(a).setTitle("¿Eliminar ${p.nombre}?").setPositiveButton("Eliminar") { _, _ -> alSalir = null; FotosTienda.borra(a, tienda.producto(p.id)?.foto.orEmpty()); tienda.quita(p.id); ir("catalogo") }.setNegativeButton("Cancelar", null).show()
        }, arriba = 8)
    }

    /** Una lista entera, escrita o pegada, un producto por línea. */
    private fun varios(c: LinearLayout) {
        var x = ""
        val t = c.pon(a.tarjeta())
        t.pon(a.letra("Un producto por línea, con su precio", 17f, Tema.TEXTO, true))
        nota(t, "Si tiene sabores, tallas o colores, ponlos después de dos puntos.")
        val leidos = a.letra("", 14f, Tema.MENTA)
        val r = Tienda.Rubro.de(s.rubro)
        t.pon(a.campoTexto("", "${r.ejemplo} 10: ${r.variantes}\nOtro producto 5\nOtro más 3.50") { x = it; val l = Producto.varios(it); leidos.muestra(l.isNotEmpty())
            leidos.text = l.joinToString("\n") { p -> "✓ ${p.nombre}" + (if (p.precio > 0) " · S/ ${Producto.monto(p.precio)}" else " · sin precio") + if (p.opciones.isNotEmpty()) " · ${p.opciones.size} opciones" else "" } }.apply {
            setSingleLine(false); minLines = 5; gravity = Gravity.TOP; contentDescription = "Lista de productos"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES }, arriba = 10)
        t.pon(leidos, arriba = 10); leidos.muestra(false)
        // También se guarda al salir con la flecha.
        alSalir = {
            val l = Producto.varios(x)
            // Si ya existe uno con ese nombre, se actualiza en vez de repetirse.
            for (p in l) { val ya = tienda.productos.firstOrNull { it.nombre.equals(p.nombre, true) }; tienda.pon(Producto(ya?.id ?: 0, p.nombre, p.precio, p.opciones.map { o -> o.con(stock = ya?.opciones?.firstOrNull { it.nombre.equals(o.nombre, true) }?.stock ?: -1) }.ifEmpty { ya?.opciones ?: emptyList() }, false, ya?.stock ?: -1, ya?.combos ?: emptyList(), ya?.foto.orEmpty())) }
            l.isNotEmpty()
        }
        c.pon(a.boton("Agregar", true) { if (guardaAlSalir()) ir("catalogo") else a.aviso("Escribe al menos un producto") }, arriba = 14)
    }

    // ---------- Mi negocio ----------

    private fun negocio(c: LinearLayout) {
        fun campo(t: LinearLayout, clave: String, pista: String) = t.pon(a.campoTexto(s.textoLive("resp_$clave"), pista) { s.ponTextoLive("resp_$clave", it) }.apply { contentDescription = pista }, arriba = 8)
        val letras = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        val n = c.pon(a.tarjeta())
        n.pon(a.letra("¿Cómo se llama tu negocio?", 17f, Tema.TEXTO, true))
        val f = n.pon(a.fila(), arriba = 8)
        f.pon(foto(s.texto("negocio_logo"), "Logo") { cambiaFoto(s.texto("negocio_logo"), "logo") { s.ponTexto("negocio_logo", "") } }, 58, 58)
        f.pon(a.campoTexto(s.textoLive("negocio_nombre"), "Modas Lucía") { s.ponTextoLive("negocio_nombre", Producto.limpio(it)) }.apply { contentDescription = "Nombre del negocio"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS }, 0, -2, 1f, izquierda = 10)
        nota(n, "La cámara es para tu logo, si tienes.", 6)

        val q = c.pon(a.tarjeta(), arriba = 10)
        q.pon(a.letra("¿Qué vendes?", 17f, Tema.TEXTO, true))
        val clases = a.columna(); q.pon(clases)
        val pistas = mapOf(Tienda.Rubro.COMIDA to "Postres y dulces hechos en casa", Tienda.Rubro.ROPA to "Ropa para toda la familia", Tienda.Rubro.BELLEZA to "Maquillaje y cuidado de la piel", Tienda.Rubro.OTRO to "Regalos y artículos para el hogar")
        val vende = q.pon(a.campoTexto(s.textoLive("negocio_vende"), pistas.getValue(Tienda.Rubro.de(s.rubro))) { s.ponTextoLive("negocio_vende", it.replace('\n', ' ').take(90)) }.apply { contentDescription = "Qué vendes"; inputType = letras }, arriba = 10)
        fun pintaClases() {
            clases.removeAllViews()
            clases.rejilla(listOf(Tienda.Rubro.COMIDA, Tienda.Rubro.ROPA, Tienda.Rubro.BELLEZA, Tienda.Rubro.OTRO).map { r -> chip(r.nombre, s.rubro == r.numero) { s.rubro = r.numero; vende.hint = pistas.getValue(r); pintaClases() } }, 4, 6, 10)
        }
        pintaClases()
        nota(q, "Va en tu catálogo, y la app lo dice cuando pregunten qué vendes.", 6)

        // La primera vez, solo esto: lo demás se pide cuando ya hay productos.
        if (tienda.productos.isEmpty()) { c.pon(a.boton("Seguir con mis productos", true) { if (s.rubro < 0) s.rubro = 0; ir("catalogo") }, arriba = 14); return }

        val h = c.pon(a.tarjeta(), arriba = 10)
        h.pon(a.letra("¿Cuál es tu WhatsApp?", 17f, Tema.TEXTO, true))
        h.pon(a.campoTexto(s.texto("negocio_whatsapp"), "987 654 321") { s.ponTexto("negocio_whatsapp", Producto.limpio(it)) }.apply { contentDescription = "WhatsApp del negocio"; inputType = InputType.TYPE_CLASS_PHONE }, arriba = 8)
        nota(h, "Solo sale en tu catálogo. La app no lo dice en el live.", 6)

        val l = c.pon(a.tarjeta(), arriba = 10)
        l.pon(a.letra("¿Dónde estás?", 17f, Tema.TEXTO, true))
        campo(l, "lugar", "San Ramón, Chanchamayo")

        val p = c.pon(a.tarjeta(), arriba = 10)
        p.pon(a.letra("¿Cómo te pagan?", 17f, Tema.TEXTO, true))
        val fichas = a.columna(); p.pon(fichas)
        val texto = campo(p, "pago", "Puedes pagar con Yape o efectivo")
        val formas = listOf("Yape", "Plin", "Efectivo", "Transferencia", "Tarjeta")
        fun pintaFormas() {
            fichas.removeAllViews()
            val hay = formas.filter { it.lowercase() in s.textoLive("resp_pago").lowercase() }
            fichas.rejilla(formas.map { f -> chip(f, f in hay) {
                val n = if (f in hay) hay - f else formas.filter { it in hay || it == f }
                val m = n.map { if (it == "Yape" || it == "Plin") it else it.lowercase() }
                texto.setText(if (m.isEmpty()) "" else "Puedes pagar con " + if (m.size == 1) m[0] else m.dropLast(1).joinToString(", ") + " o " + m.last()); pintaFormas()
            } }, 3, 6, 10)
        }
        pintaFormas()

        val e = c.pon(a.tarjeta(), arriba = 10)
        e.pon(a.letra("¿Haces envíos?", 17f, Tema.TEXTO, true))
        val caja = a.columna(); e.pon(caja)
        val dice = campo(e, "envio", "Sí, enviamos a todo el Perú")
        val envios = listOf("A todo el Perú" to "Sí, enviamos a todo el Perú", "En mi ciudad" to "Sí, hacemos delivery en la ciudad", "No" to "Por ahora no hacemos envíos")
        fun pintaEnvios() { caja.removeAllViews(); caja.rejilla(envios.map { (n, x) -> chip(n, s.textoLive("resp_envio").trim() == x) { dice.setText(x); pintaEnvios() } }, 3, 6, 10) }
        pintaEnvios()

        val w = c.pon(a.tarjeta(), arriba = 10)
        w.pon(a.letra("¿Cómo te compran?", 17f, Tema.TEXTO, true))
        campo(w, "compra", "Escribe quiero y el producto, o mándame un mensaje")

        c.pon(a.boton("Listo, ver mi catálogo", true) { aCartel(Catalogos.TODO) }, arriba = 14)
        nota(c, "Se guarda solo. Lo que dejes vacío, la app no lo contesta.", 10)
    }

    private fun chip(t: String, si: Boolean, al: () -> Unit): View = a.letra(t, 14f, if (si) Tema.SOBRE_MENTA else Tema.TEXTO, true).apply {
        gravity = Gravity.CENTER; minHeight = a.dp(46); setPadding(a.dp(4), a.dp(4), a.dp(4), a.dp(4)); isSelected = si
        background = toque(forma(if (si) Tema.MENTA else Tema.PIEZA_ALTA, a.dp(14)), a.dp(14)); setOnClickListener { al() }
    }

    // ---------- Probar ----------

    private val charla = ArrayList<Pair<String, String?>>()

    /** Quien vende escribe como si fuera un cliente y oye lo que diría la app. */
    private fun probar(c: LinearLayout) {
        charla.clear(); Motor.empiezaEnsayo()
        val hay = tienda.productos.filter { it.hay }
        val t = c.pon(a.tarjeta())
        t.pon(a.letra("Escribe como si fueras un cliente", 17f, Tema.TEXTO, true))
        nota(t, if (Motor.encendido) "Estás en vivo: aquí solo se lee, para que no lo oiga tu público." else "La app te contesta en voz alta. Aquí no se anota ningún pedido.")
        val lista = a.columna()
        fun pinta() {
            lista.removeAllViews()
            for ((dice, r) in charla.takeLast(6).reversed()) {
                val k = lista.pon(a.tarjeta(), arriba = 10)
                k.pon(a.letra(dice, 15f, Tema.SUAVE))
                k.pon(a.letra(r ?: if (Contesta.esDuda(dice)) "No sabría contestar. En el live quedaría en Preguntas." else "No es una pregunta ni un pedido: en el live solo se lee.", 16f, if (r != null) Tema.MENTA else Tema.AMBAR, true).apply { setLineSpacing(0f, 1.1f) }, arriba = 4)
                if (r == null && Contesta.esDuda(dice)) k.pon(marca("Enseñarle la respuesta", R.drawable.ic_respuestas, false) { ensena(Duda("", "", dice, 0)) { charla.remove(dice to null); charla.add(dice to Motor.ensaya(dice)); pinta() } }, -1, 46, arriba = 10)
            }
        }
        fun manda(x: String) { val m = x.trim(); if (m.isNotEmpty()) { charla.add(m to Motor.ensaya(m)); pinta() } }
        var escrito = ""
        val f = t.pon(a.fila(), arriba = 12)
        val campo = f.pon(a.campoTexto("", "¿Qué sabores tienes?".takeIf { s.rubro == 1 } ?: "¿Qué tienes?") { escrito = it }.apply { contentDescription = "Mensaje de prueba" }, 0, -2, 1f)
        val envia = { manda(escrito); campo.setText("") }
        campo.imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND
        campo.setOnEditorActionListener { _, _, _ -> envia(); true }
        f.pon(a.icono(R.drawable.ic_leer, "Enviar", Tema.SOBRE_MENTA) { envia() }.apply { background = toque(forma(Tema.MENTA, a.dp(16)), a.dp(16)) }, 52, 52, izquierda = 8)
        val p = hay.firstOrNull { it.disponibles.isNotEmpty() } ?: hay.firstOrNull()
        val ideas = ArrayList<String>()
        if (p != null) { ideas.add("¿Qué tienes?"); ideas.add("¿A cuánto está?"); ideas.add(tienda.ejemploDePedido(p)) }
        for ((k, x) in listOf("lugar" to "¿De dónde eres?", "pago" to "¿Cómo pago?", "envio" to "¿Hacen envíos?")) if (s.textoLive("resp_$k").isNotBlank()) ideas.add(x)
        t.rejilla(ideas.map { x -> chip(x, false) { manda(x) } }, 2, 6, 10)
        c.pon(lista)
        if (p == null) c.pon(a.boton("Agregar mis productos", true) { ir("catalogo") }, arriba = 14)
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
        c.pon(a.boton("Cierre de ventas", true) { ir("cierre") }, arriba = 10)
        for (p in l.reversed().sortedBy { if (it.avisado && !it.pagado) 0 else if (!it.entregado) 1 else 2 }.take(100)) {
            val t = c.pon(a.tarjeta(), arriba = 10)
            if (p.entregado) t.alpha = 0.6f
            val g = t.pon(a.fila())
            val n = g.pon(a.columna(), 0, -2, 1f)
            n.pon(a.letra(Filtro.nombreEscrito(p.nombre, p.usuario), 17f, Tema.persona(p.usuario), true).apply { maxLines = 1 })
            n.pon(a.letra("@${p.usuario}", 13f, Tema.SUAVE).apply { maxLines = 1 }, arriba = 1)
            if (p.total > 0) g.pon(a.letra("S/ ${Producto.monto(p.total)}", 19f, Tema.TEXTO, true), -2, izquierda = 8)
            t.pon(a.letra(p.escrito(), 15f).apply { setLineSpacing(0f, 1.15f) }, arriba = 8)
            if (p.avisado && !p.pagado) {
                t.pon(a.letra("Dice que ya pagó. Revísalo antes de confirmar.", 14f, Tema.AMBAR, true), arriba = 8)
                val q = t.pon(a.fila(), arriba = 10)
                q.pon(marca("Sí llegó", R.drawable.ic_pago, true) { Motor.confirmaPago(p); otraVez() }.apply { contentDescription = "Confirmar el pago de ${p.nombre}" }, 0, 46, 1f)
                q.pon(marca("No llegó", R.drawable.ic_cerrar, false) { tienda.cambia(p, p.con(avisado = false)); otraVez() }.apply { contentDescription = "No llegó el pago de ${p.nombre}" }, 0, 46, 1f, izquierda = 6)
                continue
            }
            val b = t.pon(a.fila(), arriba = 10)
            b.pon(marca("Pagado", R.drawable.ic_pago, p.pagado) { tienda.cambia(p, p.con(pagado = !p.pagado)); otraVez() }, 0, 46, 1f)
            b.pon(marca("Entregado", R.drawable.ic_listo, p.entregado) { tienda.cambia(p, p.con(entregado = !p.entregado)); otraVez() }, 0, 46, 1f, izquierda = 6)
            b.pon(a.icono(R.drawable.ic_borrar, "Borrar el pedido de ${p.nombre}", Tema.SUAVE) {
                AlertDialog.Builder(a).setTitle("¿Borrar este pedido?").setPositiveButton("Borrar") { _, _ -> tienda.cambia(p, null); otraVez() }.setNegativeButton("Cancelar", null).show()
            }, 44, 46, izquierda = 2)
        }
    }

    // ---------- Cierre de ventas ----------

    /** Solo lo ve quien transmite: nada de esto se dice en el live. */
    private fun cierre(c: LinearLayout) {
        val l = tienda.clientes()
        if (l.isEmpty()) { c.pon(a.tarjeta()).pon(a.letra("Todavía no hay pedidos", 18f, Tema.TEXTO, true)); return }
        val t = c.pon(a.tarjeta())
        t.pon(a.letra("S/ ${Producto.monto(l.sumOf { it.total })}", 34f, Tema.TEXTO, true))
        val debe = l.sumOf { it.debe }
        nota(t, "${l.size} ${if (l.size == 1) "cliente" else "clientes"} · " + if (debe > 0) "por cobrar S/ ${Producto.monto(debe)}" else "todo pagado", 2)
        t.pon(a.boton("Enviar la lista completa", true) { comparte(tienda.cierre()) }, arriba = 14)
        tienda.porAlistar().let { x -> if (x.isNotEmpty()) c.pon(a.tarjeta(), arriba = 10).apply {
            pon(a.letra("Para alistar", 16f, Tema.TEXTO, true))
            pon(a.letra(x.joinToString("\n") { "${it.second} × ${it.first}" }, 15f).apply { setLineSpacing(0f, 1.2f) }, arriba = 6)
        } }
        c.pon(a.letra("Por cliente", 16f, Tema.TEXTO, true), arriba = 18)
        for (x in l) {
            val k = c.pon(a.tarjeta(), arriba = 8)
            val f = k.pon(a.fila())
            val n = f.pon(a.columna(), 0, -2, 1f)
            n.pon(a.letra(Filtro.nombreEscrito(x.nombre, x.usuario), 17f, Tema.persona(x.usuario), true).apply { maxLines = 1 })
            n.pon(a.letra(x.pedidos.joinToString("\n") { it.escrito() }, 14f, Tema.SUAVE).apply { setLineSpacing(0f, 1.15f) }, arriba = 2)
            val m = f.pon(a.columna(), -2, izquierda = 8)
            if (x.total > 0) m.pon(a.letra("S/ ${Producto.monto(x.total)}", 17f, Tema.TEXTO, true), -2)
            if (x.pagado) m.pon(a.letra("pagado", 13f, Tema.MENTA), -2) else if (x.avisado) m.pon(a.letra("por confirmar", 13f, Tema.AMBAR), -2)
            f.pon(a.icono(R.drawable.ic_compartir, "Enviar su cuenta a ${x.nombre}", Tema.MENTA) { comparte(tienda.cuentaDe(x, listOf("pago", "envio").map { s.textoLive("resp_$it") })) }, 46, 46, izquierda = 4)
        }
        c.pon(a.boton("Empezar una lista nueva") {
            val cuantos = tienda.pedidos.size
            AlertDialog.Builder(a).setTitle(if (cuantos == 1) "¿Borrar el pedido?" else "¿Borrar los $cuantos pedidos?").setMessage("No se pueden recuperar. Envía la lista antes. El stock se queda como está.")
                .setPositiveButton("Borrar") { _, _ -> tienda.borraPedidos(); ir("") }.setNegativeButton("Cancelar", null).show()
        }, arriba = 16)
    }

    private fun comparte(t: String) {
        try { a.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), "Enviar por")) } catch (_: Exception) { a.aviso("No se pudo compartir") }
    }

    // ---------- Producto en pantalla ----------

    private fun mostrar(c: LinearLayout) {
        val t = c.pon(a.tarjeta())
        t.pon(a.letra("¿Qué estás mostrando?", 18f, Tema.TEXTO, true))
        nota(t, "La app lo anuncia. Quien pregunte el precio o escriba «mío» se refiere a este producto. Tócalo otra vez para quitarlo.")
        t.rejilla(tienda.productos.map { p -> a.fichaProducto(p, p.id == tienda.enPantalla?.id) { Motor.muestra(p).let { e -> if (e != null) a.aviso(e) else otraVez() } } }, 2, 8, 12)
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
            b.pon(marca("Ya le contesté", R.drawable.ic_listo, false) { tienda.resuelve(d); otraVez() }, 0, 46, 1f)
            b.pon(marca("Enseñar", R.drawable.ic_respuestas, false) { ensena(d) }, 0, 46, 1f, izquierda = 6)
        }
        c.pon(a.boton("Ver todas las respuestas") { ir("respuestas") }, arriba = 14)
    }

    /** La próxima vez que pregunten lo mismo, la app ya sabrá qué decir. */
    private fun ensena(d: Duda, alGuardar: () -> Unit = otraVez) {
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
                tienda.resuelve(d); v.dismiss()
                if (Motor.encendido && d.usuario.isNotEmpty()) Motor.contestaA(d, r)
                alGuardar()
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
        t.rejilla(l.map { p -> a.fichaProducto(p, p.id == s.ofertaId) { s.ofertaId = p.id; s.ofertaPrecio = 0; otraVez() } }, 2, 8, 8)
        t.pon(a.letra("Precio de oferta en soles", 16f), arriba = 16)
        t.pon(a.campoTexto(if (s.ofertaPrecio > 0) Producto.monto(s.ofertaPrecio) else "", "0.80") { s.ofertaPrecio = Producto.centimos(it) }.apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL; contentDescription = "Precio de oferta" }, arriba = 6)
        t.pon(a.letra("Cuánto dura", 16f), arriba = 16)
        t.pon(a.elige(listOf(3 to "3 min", 5 to "5 min", 10 to "10 min"), { s.ofertaMin }) { s.ofertaMin = it }, arriba = 8)
        c.pon(a.boton("Lanzar la oferta", true) { Motor.lanza(Accion.OFERTA).let { e -> if (e != null) a.aviso(e) else otraVez() } }, arriba = 14)
        c.pon(a.boton("Hacer su cartel") { aCartel(Catalogos.OFERTA) }, arriba = 8)
        if (!Motor.encendido) nota(c, "Déjala lista ahora y lánzala cuando estés en vivo.", 10)
    }

    companion object {
        val PANTALLAS = mapOf("catalogo" to "Catálogo", "producto" to "Tu producto", "varios" to "Agregar varios", "cartel" to "Carteles para compartir", "negocio" to "Mi negocio", "probar" to "Probar como cliente", "pedidos" to "Pedidos", "mostrar" to "En pantalla", "cierre" to "Cierre de ventas", "dudas" to "Preguntas sin responder", "oferta" to "Oferta relámpago")
        private val VIVAS = setOf("pedidos", "dudas", "oferta", "catalogo", "mostrar", "cierre")
    }
}
