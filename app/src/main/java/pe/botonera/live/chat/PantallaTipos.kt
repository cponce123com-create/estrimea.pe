package pe.botonera.live.chat

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** La insignia de un equipo: sus dos colores y su inicial, o la imagen que suba la persona. */
class Insignia(c: Context) : View(c) {
    private var equipo: Equipo? = null
    private var foto: Bitmap? = null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    fun pon(e: Equipo?, b: Bitmap?) { equipo = e; foto = b; invalidate() }

    override fun onDraw(l: Canvas) {
        val r = minOf(width, height) / 2f - 2f; val x = width / 2f; val y = height / 2f
        val e = equipo ?: return
        val b = foto
        if (b != null) {
            val k = 2 * r / minOf(b.width, b.height)
            p.shader = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply { setScale(k, k); postTranslate(x - b.width * k / 2, y - b.height * k / 2) }) }
            p.color = -1; l.drawCircle(x, y, r, p); p.shader = null
        } else {
            p.color = e.color; l.drawCircle(x, y, r, p)
            l.save(); l.clipPath(Path().apply { addCircle(x, y, r, Path.Direction.CW) }); p.color = e.color2; l.drawRect(x - r, y + r * 0.42f, x + r, y + r, p); l.restore()
            val claro = (android.graphics.Color.red(e.color) * 3 + android.graphics.Color.green(e.color) * 6 + android.graphics.Color.blue(e.color)) / 10 > 150
            p.color = if (claro) Tema.FONDO else -1; p.textAlign = Paint.Align.CENTER; p.typeface = Typeface.create("sans-serif-black", Typeface.NORMAL); p.textSize = r * 0.95f
            l.drawText(e.nombre.split(' ').let { n -> if (n.size > 1) "${n[0].first()}${n.last().first()}" else n[0].take(1) }.uppercase(), x, y + r * 0.26f, p)
        }
        p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.07f; p.color = 0x66FFFFFF; l.drawCircle(x, y, r - p.strokeWidth / 2, p); p.style = Paint.Style.FILL
    }
}

/** Hinchas, karaoke, trivia, consultas y aventura: lo que se ve en la pantalla principal y sus ajustes. */
class PantallaTipos(private val a: Activity, private val ir: (String) -> Unit, private val otraVez: () -> Unit, private val eligeFoto: (String) -> Unit, private val regalos: () -> Unit) {
    private val s get() = Motor.ajustes
    private val color get() = s.tipoLive.color
    private var tanteo: TextView? = null
    private var vistos = ""

    private fun nota(c: LinearLayout, t: String, arriba: Int = 6) = c.pon(a.letra(t, 14f, Tema.SUAVE), arriba = arriba)

    /** Cuándo hay que volver a armar la pantalla principal. */
    fun clave() = "${Motor.encendido}:${Motor.hinchas.listo}:${Motor.turnos.puestos.size}"
    private fun firma() = Motor.turnos.puestos.joinToString { "${it.usuario}${it.que}${it.pago}" } + Motor.turnos.ahoraVa?.usuario

    fun arma(c: LinearLayout, que: String) { if (que == "hinchas") equipos(c) else turnos(c); vistos = firma() }
    fun pinta(dentro: String) { if (dentro == "turnos" && firma() != vistos) otraVez() }
    fun pintaVivo() { tanteo?.text = goles() }
    private fun goles() = "${Motor.hinchas.goles[0]} - ${Motor.hinchas.goles[1]}"

    // ---------- En la pantalla principal ----------

    fun principal(c: LinearLayout) {
        tanteo = null
        val t = s.tipoLive
        val h = Motor.hinchas
        if (t == TipoLive.HINCHAS) {
            if (!h.listo) {
                c.pon(a.letra("¿De qué equipo eres?", 18f, Tema.TEXTO, true))
                nota(c, "Elige tu equipo y el rival. Después decides qué regalo es para cada uno y qué canción suena.")
                c.pon(a.boton("Elegir equipos", true) { ir("hinchas") }, arriba = 12); return
            }
            val f = c.pon(a.fila().apply { setGravity(Gravity.CENTER); setOnClickListener { ir("hinchas") }; contentDescription = "Marcador" })
            for (lado in 0..1) {
                val x = a.columna().apply { setGravity(Gravity.CENTER_HORIZONTAL) }
                x.pon(insignia(lado), 64, 64)
                x.pon(a.letra(h.equipo(lado)!!.nombre, 14f, Tema.TEXTO, true).apply { gravity = Gravity.CENTER; maxLines = 2 }, arriba = 4)
                if (lado == 1) tanteo = f.pon(a.letra(goles(), 34f, Tema.TEXTO, true).apply { gravity = Gravity.CENTER }, -2, izquierda = 4)
                f.pon(x, 0, -2, 1f)
            }
        }
        if (t == TipoLive.TRIVIA) temas(c)
        val cosas = ArrayList<View>(t.acciones.map { x -> a.ficha(x.dibujo, x.nombre, t.color) { Motor.lanza(x)?.let { e -> a.aviso(e) } } })
        if (t == TipoLive.KARAOKE || t == TipoLive.CONSULTAS) cosas.add(1, a.ficha(R.drawable.ic_cola, "Cola", Tema.AMBAR) { ir("turnos") }.insignia(a, Motor.turnos.puestos.size))
        if (t == TipoLive.HINCHAS) cosas.add(a.ficha(R.drawable.ic_batalla, "Equipos", Tema.AMBAR) { ir("hinchas") })
        cosas.add(a.ficha(R.drawable.ic_ajustes, "Ajustar", Tema.SUAVE) { ir("tipo") })
        c.rejilla(cosas, if (cosas.size > 4) 3 else 4, 6, if (c.childCount > 0) 12 else 0)
    }

    private fun temas(c: LinearLayout) {
        c.pon(a.letra("De qué se pregunta", 14f, Tema.SUAVE, true))
        val f = a.fila()
        for ((i, x) in listOf(0 to "De todo", 1 to "Perú", 2 to "Cultura", 3 to "Inglés", 4 to "Cálculo").withIndex()) f.pon(chip(x.second, s.numeroLive("trivia_tema") == x.first) { s.ponNumeroLive("trivia_tema", x.first); otraVez() }, -2, 46, izquierda = if (i > 0) 6 else 0)
        c.pon(deLado(f), arriba = 8)
    }

    private fun chip(t: String, si: Boolean, al: () -> Unit) = a.letra(t, 15f, if (si) Tema.SOBRE_MENTA else Tema.TEXTO, true).apply {
        gravity = Gravity.CENTER; setPadding(a.dp(16), 0, a.dp(16), 0); isSelected = si; background = toque(forma(if (si) Tema.MENTA else Tema.PIEZA_ALTA, a.dp(14)), a.dp(14)); setOnClickListener { al() } }
    /** Una fila que se desliza y deja a la vista lo elegido. */
    private fun deLado(f: LinearLayout) = HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; addView(f)
        post { (0 until f.childCount).map { f.getChildAt(it) }.firstOrNull { it.isSelected }?.let { scrollTo(it.left - a.dp(60), 0) } } }

    private fun insignia(lado: Int) = Insignia(a).apply { pon(Motor.hinchas.equipo(lado), FotosTienda.abre(a, s.texto("hincha_foto$lado"), 300)) }

    // ---------- Equipos ----------

    private fun equipos(c: LinearLayout) {
        val h = Motor.hinchas
        val pais = s.textoLive("hincha_pais")
        val p = a.fila()
        for ((i, x) in h.paises().withIndex()) p.pon(chip(x, x == pais) { if (x != pais) { s.ponTextoLive("hincha_pais", x); for (l in 0..1) { cambia(l, "") }; otraVez() } }, -2, 46, izquierda = if (i > 0) 6 else 0)
        c.pon(deLado(p))
        for (lado in 0..1) {
            val t = c.pon(a.tarjeta(), arriba = 12)
            t.pon(a.letra(if (lado == 0) "Tu equipo" else "El rival", 17f, Tema.TEXTO, true))
            val actual = h.equipo(lado)?.nombre.orEmpty()
            val otro = h.equipo(1 - lado)?.nombre.orEmpty()
            val lista = h.de(pais).filter { it.nombre != otro }
            t.rejilla(lista.map { e -> a.columna(8).apply {
                setGravity(Gravity.CENTER_HORIZONTAL); isSelected = e.nombre == actual
                background = toque(forma(Tema.PIEZA_ALTA, a.dp(16), if (e.nombre == actual) Tema.MENTA else Tema.PIEZA_ALTA, a.dp(2)), a.dp(16))
                pon(Insignia(a).apply { pon(e, if (e.nombre == actual) FotosTienda.abre(a, s.texto("hincha_foto$lado"), 200) else null) }, 50, 50)
                pon(a.letra(e.nombre, 13f, Tema.TEXTO, true).apply { gravity = Gravity.CENTER; maxLines = 2; minLines = 2 }, arriba = 4)
                contentDescription = "${if (lado == 0) "Mi equipo" else "Rival"}: ${e.nombre}" + if (e.nombre == actual) ", elegido" else ""
                setOnClickListener { if (e.nombre != actual) { cambia(lado, e.nombre); otraVez() } }
            } }, 3, 8, 10)
            t.pon(a.campoTexto(if (lista.none { it.nombre == actual }) actual else "", "Otro equipo") { x -> val n = Producto.limpio(x).take(30); if (n.isNotEmpty() || lista.none { it.nombre == h.equipo(lado)?.nombre }) s.ponTextoLive(if (lado == 0) "hincha_mio" else "hincha_rival", n) }.apply {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS; contentDescription = if (lado == 0) "Otro equipo mío" else "Otro rival" }, arriba = 10)
            if (actual.isNotEmpty()) t.pon(a.boton(if (s.texto("hincha_foto$lado").isEmpty()) "Ponerle mi insignia" else "Quitar mi insignia") {
                if (s.texto("hincha_foto$lado").isEmpty()) eligeFoto("insignia$lado") else { ponFoto(lado, ""); otraVez() } }, arriba = 8)
        }
        if (!h.listo) return
        val t = c.pon(a.tarjeta(), arriba = 12)
        t.pon(a.letra("Los regalos de cada uno", 17f, Tema.TEXTO, true))
        for (lado in 0..1) {
            val f = t.pon(a.fila(), arriba = 10)
            f.pon(insignia(lado), 36, 36)
            val suyos = h.lados().filter { it.value == lado }.keys.map { it.substringAfter(' ').replaceFirstChar { x -> x.uppercase() } }
            f.pon(a.letra(if (suyos.isEmpty()) "Todavía ninguno" else suyos.joinToString(", "), 15f, if (suyos.isEmpty()) Tema.SUAVE else Tema.TEXTO), 0, -2, 1f, izquierda = 10)
        }
        nota(t, "Los demás regalos van para el equipo de quien los manda, si ya lo nombró en el chat, o para el tuyo.", 10)
        t.pon(a.boton("Elegir regalos y canciones", true) { regalos() }, arriba = 12)
        val m = c.pon(a.tarjeta(), arriba = 12)
        m.pon(a.letra("Lo que suena solo", 17f, Tema.TEXTO, true))
        nota(m, "Toca uno para poner tu audio, tu voz u otro efecto.")
        momentos(m, "Hinchas")
    }

    private fun cambia(lado: Int, n: String) { s.ponTextoLive(if (lado == 0) "hincha_mio" else "hincha_rival", n); ponFoto(lado, "") }
    fun ponFoto(lado: Int, nombre: String) { FotosTienda.borra(a, s.texto("hincha_foto$lado")); s.ponTexto("hincha_foto$lado", nombre) }

    /** Los momentos de un grupo, para cambiarles el sonido. */
    fun momentos(t: LinearLayout, grupo: String) = t.rejilla(Sonidos.DE_JUEGOS.filter { it.grupo == grupo }.map { m ->
        a.ficha(m.dibujo, m.nombre, m.color, 56) { a.startActivity(Intent(a, MomentoActivity::class.java).putExtra("id", m.id)) } }, 4, 4, 10)

    // ---------- La cola ----------

    private fun turnos(c: LinearLayout) {
        val q = Motor.turnos
        val canta = s.tipoLive == TipoLive.KARAOKE
        q.ahoraVa?.let { x -> val t = c.pon(a.tarjeta()); t.pon(a.letra(if (canta) "Cantando ahora" else "Atendiendo ahora", 14f, Tema.SUAVE, true)); t.pon(a.letra(x.que, 19f, color, true), arriba = 4); t.pon(a.letra(x.nombre, 14f, Tema.SUAVE), arriba = 2) }
        if (q.puestos.isEmpty()) { nota(c, if (canta) "Cuando alguien pida una canción, aparecerá aquí." else "Cuando alguien pregunte, aparecerá aquí.", if (q.ahoraVa == null) 0 else 14); return }
        nota(c, if (canta) "Toca una para cantarla ahora." else "Toca una para responderla ahora.", if (q.ahoraVa == null) 0 else 14)
        for ((i, x) in q.puestos.withIndex()) {
            val f = c.pon(a.fila().apply { background = toque(forma(Tema.PIEZA, a.dp(14)), a.dp(14)); setPadding(a.dp(12), a.dp(8), a.dp(4), a.dp(8)); minimumHeight = a.dp(60)
                contentDescription = "Atender: ${x.que}"; setOnClickListener { Motor.atiende(x)?.let { e -> a.aviso(e) }; otraVez() } }, arriba = 8)
            f.pon(a.letra("${i + 1}", 18f, color, true).apply { gravity = Gravity.CENTER }, 32)
            val n = f.pon(a.columna(), 0, -2, 1f, izquierda = 8)
            n.pon(a.letra(x.que, 16f, Tema.TEXTO, true).apply { maxLines = 4 })
            n.pon(a.letra(x.nombre + if (x.pago) " · con regalo" else "", 13f, if (x.pago) Tema.AMBAR else Tema.SUAVE), arriba = 1)
            f.pon(a.icono(R.drawable.ic_borrar, "Quitar de la cola", Tema.SUAVE) { q.quita(x); otraVez() }, 46, 46)
        }
        c.pon(a.boton("Vaciar la cola") { AlertDialog.Builder(a).setTitle("¿Vaciar la cola?").setPositiveButton("Vaciar") { _, _ -> q.puestos.clear(); otraVez() }.setNegativeButton("Cancelar", null).show() }, arriba = 14)
    }

    // ---------- Ajustar ----------

    fun ajustes(t: LinearLayout) {
        fun campo(nombre: String, clave: String, pista: String, lineas: Int = 1) {
            t.pon(a.letra(nombre, 16f), arriba = 16)
            t.pon(a.campoTexto(s.textoLive(clave), pista) { s.ponTextoLive(clave, it) }.apply { contentDescription = "$nombre, para escribir"
                if (lineas > 1) { setSingleLine(false); minLines = lineas; gravity = Gravity.TOP; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES } }, arriba = 8)
        }
        fun monedas(nombre: String, clave: String, max: Int = 200) = t.pon(a.deslizador(nombre, 1, max, s.numeroLive(clave).coerceAtMost(max), { if (it == 1) "1 moneda" else "$it monedas" }) { s.ponNumeroLive(clave, it) }, arriba = 14)
        when (s.tipoLive) {
            TipoLive.HINCHAS -> {
                monedas("Para hacer un gol", "hincha_gol")
                t.pon(a.deslizador("Duración del partido", 1, 60, s.numeroLive("hincha_min"), { "$it min" }) { s.ponNumeroLive("hincha_min", it) }, arriba = 14)
                t.pon(a.letra("Castigos si pierde tu equipo", 16f), arriba = 16)
                t.pon(a.campoTexto(s.castigos, "Uno por línea") { s.castigos = it }.apply { setSingleLine(false); minLines = 3; gravity = Gravity.TOP; contentDescription = "Castigos"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE }, arriba = 8)
                nota(t, "El público vota entre los cuatro primeros.")
                t.pon(a.boton("Equipos, regalos y canciones", true) { ir("hinchas") }, arriba = 14)
            }
            TipoLive.KARAOKE -> {
                monedas("Regalo para pedir canción", "kara_min")
                t.pon(a.interruptor("Aceptar pedidos sin regalo", "Escriben «canta» y el nombre de la canción. Van detrás de los que mandaron regalo.", s.numeroLive("kara_gratis") == 1) { s.ponNumeroLive("kara_gratis", if (it) 1 else 0) }, arriba = 10)
                momentos(t, "Karaoke")
            }
            TipoLive.CONSULTAS -> { monedas("Regalo para pasar adelante", "consulta_min"); nota(t, "Las preguntas del chat se anotan solas y se leen cuando les toca."); momentos(t, "Consultas") }
            TipoLive.AVENTURA -> {
                campo("Dónde empiezas", "ruta_lugar", "Oxapampa, camino a la catarata")
                campo("Las paradas, en orden", "ruta_paradas", "Una por línea", 4)
                campo("Por dónde pueden mandarte", "ruta_rumbos", "Uno por línea", 3)
                monedas("Regalo para decidir el camino", "ruta_min")
                momentos(t, "Aventura")
            }
            TipoLive.TRIVIA -> { nota(t, "Un regalo durante la pregunta suelta la pista."); t.pon(a.boton("Escribir mis preguntas") { ir("trivia") }, arriba = 12) }
            else -> {}
        }
    }

    companion object {
        val PANTALLAS = mapOf("hinchas" to "Equipos", "turnos" to "Cola")
        val TIPOS = listOf(TipoLive.HINCHAS, TipoLive.KARAOKE, TipoLive.TRIVIA, TipoLive.CONSULTAS, TipoLive.AVENTURA)
        /** Lo que puede escribir en su chat quien transmite, según el tipo de live. */
        fun ordenes(t: TipoLive): String = "Escribe en tu propio chat: " + when (t) {
            TipoLive.ROCKOLA -> "«siguiente canción», «pausa» o «sigue»"
            TipoLive.VENTA -> "«lanza la publicidad» o «lanza la oferta»"
            TipoLive.HINCHAS -> "«empieza el partido», «la barra» o «marcador»"
            TipoLive.KARAOKE -> "«siguiente canción» o «jurado»"
            TipoLive.CONSULTAS -> "«siguiente»"
            TipoLive.TRIVIA -> "«pregunta» o «ronda»"
            TipoLive.AVENTURA -> "«llegamos» o «rumbo»"
            TipoLive.CHUPI -> "«salud» o «gira la ruleta»"
            TipoLive.PODIO -> "«turno» o «tema»"
            else -> "«sorteo» o «gira la ruleta»"
        } + ". La app solo te obedece a ti."
    }
}
