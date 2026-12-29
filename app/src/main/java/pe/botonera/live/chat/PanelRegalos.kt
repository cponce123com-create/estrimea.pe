package pe.botonera.live.chat

import android.app.Activity
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** La sección Sonidos: la botonera por monedas y, como opción avanzada, todos los regalos de TikTok uno por uno. */
class PanelRegalos(private val a: Activity, private val edita: (Regalo) -> Unit,
                   private val exporta: () -> Unit) {

    private val imagenes = Imagenes(a)
    private var visibles: List<Regalo> = emptyList()
    private var conAudio: Set<Long> = emptySet()
    private var titulos: Set<String> = emptySet()
    /** Qué regalos se ven: todos, los que tienen algo elegido o los de un precio. */
    private var filtro = 0
    private val soloAudio get() = filtro == 1
    private var alVolver: (() -> Unit)? = null
    /** Para qué tipo de live son los audios que se ven. */
    var tipo = TipoLive.CLASICO; private set
    private val tipos = ArrayList<ImageView>()
    private val cinta = android.widget.HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false }
    private var texto = ""
    private var pintada: List<Regalo>? = null

    val vista: LinearLayout = a.columna().apply { setPadding(a.dp(16), a.dp(8), a.dp(16), 0) }
    private val aviso: TextView
    private val fichas = ArrayList<TextView>()
    private val campo: TextView
    private val lista = GridView(a)
    private val precios = a.columna()
    private var guardado: TextView? = null
    private var exportar: TextView? = null

    /** Cómo va la exportación. Vacío si no se ha pedido ninguna. */
    private var como = ""
    private var guardando = false
    private var fallo = false

    /** Muestra el avance de la exportación debajo del botón y deja el resultado a la vista. */
    fun exportando(texto: String, sigue: Boolean, mal: Boolean = false) { como = texto; guardando = sigue; fallo = mal; pintaExportar() }

    private fun pintaExportar() {
        exportar?.apply { isEnabled = !guardando; alpha = if (guardando) 0.5f else 1f }
        guardado?.apply { text = como; muestra(como.isNotEmpty()); setTextColor(if (fallo) Tema.ROJO else if (guardando) Tema.AMBAR else Tema.MENTA) }
    }

    private class Celda(val imagen: ImageView, val nombre: TextView, val monedas: TextView, val suena: TextView)

    private val adaptador: BaseAdapter = object : BaseAdapter() {
        override fun getCount() = visibles.size
        override fun getItem(i: Int): Any = visibles[i]
        override fun getItemId(i: Int) = visibles[i].id

        override fun getView(i: Int, vieja: View?, padre: ViewGroup?): View {
            val v = vieja ?: nueva()
            val f = v.tag as Celda
            val r = visibles[i]
            // En claro, lo elegido para este live; más apagado, lo que vale en todos.
            val aqui = Sonidos.clave(r.id, tipo)
            fun que(n: Long, s: Sonido?) = if (Motor.sonidos.callado(n)) "No suena" else s?.titulo
            val suyo = que(aqui, suyo(r.id))
            val vale = suyo ?: que(r.id, Motor.sonidos.propio(r.id))
            imagenes.pon(f.imagen, r)
            val nombre = Motor.comoSeDice(r)
            f.nombre.text = nombre
            f.monedas.text = "${r.monedas}"
            val lado = if (tipo == TipoLive.HINCHAS) Motor.hinchas.ladoDe(r) else -1
            f.suena.text = listOfNotNull(if (lado >= 0) Motor.hinchas.equipo(lado)?.nombre ?: if (lado == 0) "Mi equipo" else "El rival" else null, vale).joinToString(" · ")
            f.suena.setTextColor(if (suyo != null) Tema.MENTA else Tema.SUAVE)
            v.background = toque(forma(Tema.PIEZA, a.dp(16), if (lado == 0) TipoLive.HINCHAS.color else if (lado == 1) TipoLive.BATALLA.color else if (suyo != null) Tema.MENTA else if (vale != null) Tema.SUAVE else Tema.PIEZA, a.dp(2)), a.dp(16))
            v.contentDescription = "$nombre, ${if (r.monedas == 1) "1 moneda" else "${r.monedas} monedas"}" + (if (lado >= 0) ", ${if (lado == 0) "mi equipo" else "el rival"}" else "") + if (vale != null) ", $vale" else ""
            v.setOnClickListener { edita(r) }
            return v
        }
    }

    private fun suyo(id: Long): Sonido? = if (tipo == TipoLive.CLASICO) Motor.sonidos.de(id) else Motor.sonidos.solo(id, tipo)

    /** Muestra los audios de otro tipo de live. */
    fun muestra(t: TipoLive) { tipo = t; olvida(); marca(); acerca() }
    private fun acerca() { cinta.post { cinta.smoothScrollTo(a.dp(64) * tipo.ordinal - a.dp(130), 0) } }

    private fun marca() { for ((i, v) in tipos.withIndex()) { val t = TipoLive.values()[i]; val si = t == tipo; v.isSelected = si; v.alpha = if (si) 1f else 0.6f
        v.background = toque(forma(t.fondo, a.dp(16), if (si) t.color else t.fondo, a.dp(3)), a.dp(16)) } }

    private val botonera = android.widget.ScrollView(a)
    private val buscador = a.columna()

    init {
        val cuales = a.fila().apply { setPadding(0, 0, 0, a.dp(4)) }
        for (t in TipoLive.values()) tipos.add(cuales.pon(ImageView(a).apply {
            setImageResource(t.dibujo); scaleType = ImageView.ScaleType.FIT_CENTER; setPadding(a.dp(3), a.dp(3), a.dp(3), a.dp(3))
            contentDescription = "Botonera: ${t.nombre}"
            setOnClickListener { muestra(t); refresca() }
        }, 58, 54, izquierda = if (tipos.isEmpty()) 0 else 6))
        cinta.addView(cuales); vista.pon(cinta)
        botonera.addView(precios.apply { setPadding(0, a.dp(8), 0, a.dp(24)) })
        vista.pon(botonera, -1, 0, 1f)
        val b = buscador.pon(a.fila(), arriba = 6)
        b.pon(a.icono(R.drawable.ic_volver, "Volver a la botonera") { atras() }, 44, 48)
        campo = b.pon(a.campoTexto("", "Buscar regalo") { texto = it; filtra() }.apply { setSingleLine(true) }, 0, -2, 1f, izquierda = 4)
        b.pon(a.icono(R.drawable.ic_actualizar, "Actualizar la lista", Tema.SUAVE) { Motor.catalogo.actualiza(true) }, 48, 48, izquierda = 4)
        val f = a.fila()
        for ((k, n) in FILTROS.withIndex()) fichas.add(f.pon(ficha(n.first) { filtro = k; filtra(); lista.setSelection(0) }.apply { if (k > 1) {
            contentDescription = "De ${n.first} monedas"
            setCompoundDrawables(a.getDrawable(R.drawable.ic_moneda)?.mutate()?.apply { setTint(Tema.AMBAR); setBounds(0, 0, a.dp(16), a.dp(16)) }, null, null, null); compoundDrawablePadding = a.dp(6)
        } }, -2, 44, izquierda = if (k > 0) 6 else 0))
        buscador.pon(android.widget.HorizontalScrollView(a).apply { isHorizontalScrollBarEnabled = false; addView(f) }, arriba = 8)
        buscador.pon(a.interruptor("Ver todos los regalos", "Apagado, solo los principales y los que ya te mandaron.", Motor.ajustes.numeroLive("regalos_todos") == 1) {
            Motor.ajustes.ponNumeroLive("regalos_todos", if (it) 1 else 0); filtra(); lista.setSelection(0) }, arriba = 4)
        aviso = buscador.pon(a.letra("", 14f, Tema.SUAVE), arriba = 8)
        lista.numColumns = 3; lista.horizontalSpacing = a.dp(8); lista.verticalSpacing = a.dp(8)
        lista.selector = android.graphics.drawable.ColorDrawable(0)
        lista.isVerticalScrollBarEnabled = true
        lista.adapter = adaptador
        lista.clipToPadding = false
        lista.setPadding(0, a.dp(8), 0, a.dp(24))
        buscador.pon(lista, -1, 0, 1f)
        vista.pon(buscador, -1, 0, 1f)
        buscador.muestra(false)
        tipo = Motor.ajustes.tipoLive
        marca(); acerca()
    }

    private fun abreLista(si: Boolean) { if (!si) { val v = alVolver; alVolver = null; if (v != null) { a.window.decorView.post { v() } } }; buscador.muestra(si); botonera.muestra(!si); if (!si) (a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).hideSoftInputFromWindow(vista.windowToken, 0) }

    /** Abre todos los regalos de un tipo de live. Al volver hace [volver]. */
    fun abre(t: TipoLive, volver: () -> Unit) { filtro = 0; campo.text = ""; muestra(t); lista.setSelection(0); alVolver = volver; buscador.muestra(true); botonera.muestra(false); refresca() }

    /** Al tocar la pestaña se empieza por la botonera. */
    fun empieza() { alVolver = null; abreLista(false) }

    /** Vuelve de la lista de regalos a la botonera. Devuelve falso si ya estaba ahí. */
    fun atras(): Boolean { if (buscador.visibility != View.VISIBLE) return false; abreLista(false); return true }

    private fun ficha(t: String, alTocar: () -> Unit) = a.letra(t, 14f, Tema.TEXTO, true).apply {
        gravity = Gravity.CENTER
        setPadding(a.dp(14), 0, a.dp(14), 0)
        setOnClickListener { alTocar() }
    }

    /** Se llama al mostrar la pestaña y cada vez que cambia algo. */
    fun refresca() {
        val c = Motor.catalogo
        val con = Motor.sonidos.elegidos(tipo)
        val vigentes = con.map { "$tipo $it ${suyo(it)?.titulo}" }.toSet()
        if (pintada !== c.lista || con != conAudio || vigentes != titulos) { pintada = c.lista; conAudio = con; titulos = vigentes; filtra() } else avisa()
    }

    /** Para volver a pintar después de cambiar un audio. */
    fun olvida() { pintada = null }

    /** TikTok repite regalos con igual nombre y precio, y suenan igual: se ve uno solo, el que ya tiene algo elegido. */
    private fun unicos(l: List<Regalo>): List<Regalo> {
        val m = LinkedHashMap<String, Regalo>()
        fun vale(r: Regalo) = if (r.id in conAudio) 3 else if (Motor.sonidos.tieneFabrica(r.id)) 2 else if (r.imagen.isNotEmpty()) 1 else 0
        for (r in l) { val k = "${r.monedas} ${r.nombre.lowercase()}"; val x = m[k]; if (x == null || vale(r) > vale(x)) m[k] = r }
        return m.values.toList()
    }

    /** Los de siempre, los que ya te mandaron y los que tienen algo elegido. */
    private fun principales(l: List<Regalo>): List<Regalo> {
        val vistos = Motor.ajustes.regalosVistos
        val si = l.filter { it.id in DE_SIEMPRE || "${it.id}" in vistos || it.id in conAudio || Motor.sonidos.tieneFabrica(it.id) || (tipo == TipoLive.HINCHAS && Motor.hinchas.ladoDe(it) >= 0) }
        // TikTok numera los regalos según los crea: los de número más bajo son los que la gente ya conoce.
        return if (si.size >= 30) si else (si + l.filter { it !in si }.sortedBy { it.id }.take(30 - si.size)).toSet().let { x -> l.filter { it in x } }
    }

    private fun filtra() {
        val b = llano(texto)
        val todos = unicos(Motor.catalogo.lista)
        // Al buscar por nombre se busca entre todos, aunque solo se estén viendo los principales.
        val base = if (b.isNotEmpty() || soloAudio || Motor.ajustes.numeroLive("regalos_todos") == 1) todos else principales(todos)
        visibles = base.filter {
            (if (soloAudio) it.id in conAudio else it.monedas in FILTROS[filtro].second) && (b.isEmpty() || b in llano(it.nombre) || b in llano(Motor.sonidos.nombre(it.id)) || b == it.monedas.toString())
        }
        for ((k, v) in fichas.withIndex()) {
            val si = k == filtro
            v.isSelected = si
            v.setTextColor(if (si) Tema.TEXTO else Tema.SUAVE)
            v.background = toque(forma(if (si) Tema.PIEZA_ALTA else Tema.PIEZA, a.dp(14)), a.dp(14))
        }
        pintaPrecios()
        adaptador.notifyDataSetChanged()
        avisa()
    }

    /** Los botones, del regalo más barato al más caro: cuanto más dan, más alto suena. */
    private fun pintaPrecios() {
        precios.removeAllViews()
        guardado = null; exportar = null
        val f = precios.pon(a.fila())
        val t = f.pon(a.columna(), 0, -2, 1f)
        t.pon(a.letra(tipo.nombre, 20f, tipo.color, true))
        t.pon(a.letra("El público los hace sonar con sus regalos.", 14f, Tema.SUAVE), arriba = 2)
        f.pon(a.icono(R.drawable.ic_editar, "Cambiar las monedas", Tema.SUAVE) { cambiaMontos() }, 48, 48)
        val niveles = Motor.sonidos.niveles()
        precios.rejilla(niveles.withIndex().map { (i, n) -> boton(n, i) } + especial(), 2, 10, 12)
        val propios = Motor.sonidos.propios().size
        if (propios > 0 || Motor.sonidos.hayFabrica) {
            val m = precios.pon(a.tarjeta(), arriba = 16)
            if (Motor.sonidos.hayFabrica) m.pon(a.interruptor("Usar los audios que trae Strimea.pe", "Los tuyos siempre tienen prioridad.", Motor.ajustes.deFabrica) {
                Motor.ajustes.deFabrica = it; olvida(); lista.post { refresca() }
            })
            val repetidos = Motor.sonidos.repetidos()
            if (repetidos.isNotEmpty()) m.pon(a.boton("Cambiar los míos por los de Strimea.pe") {
                android.app.AlertDialog.Builder(a).setTitle("¿Cambiar ${if (repetidos.size == 1) "1 audio" else "${repetidos.size} audios"}?")
                    .setMessage("Se borran tus audios de los regalos que ya traen uno de Strimea.pe. Los demás se quedan como están.")
                    .setPositiveButton("Cambiar") { _, _ -> for (id in repetidos) Motor.sonidos.restaura(id); olvida(); refresca() }
                    .setNegativeButton("Cancelar", null).show()
            }, arriba = 10)
            if (propios > 0) {
                exportar = m.pon(a.boton(if (propios == 1) "Exportar mi audio" else "Exportar mis $propios audios") { exporta() }, arriba = 10)
                guardado = m.pon(a.letra("", 14f, Tema.MENTA), arriba = 10)
                pintaExportar()
            }
        }
    }

    private fun boton(n: Nivel, i: Int): View {
        val color = ESCALA[i]
        val r = Regalo(n.id, n.nombre, n.desde, "")
        val s = suyo(n.id)
        val c = a.columna(10).apply { background = toque(forma(Tema.PIEZA, a.dp(20), if (s != null) color else Tema.PIEZA_ALTA, a.dp(2)), a.dp(20)) }
        val f = c.pon(a.fila())
        f.pon(ImageView(a).apply { setImageResource(R.drawable.ic_moneda); imageTintList = android.content.res.ColorStateList.valueOf(color) }, 22, 22)
        f.pon(a.letra(n.corto, 26f, Tema.TEXTO, true), 0, -2, 1f, izquierda = 6)
        f.pon(a.icono(if (s != null) R.drawable.ic_leer else R.drawable.ic_mas, (if (s != null) "Escuchar: " else "Poner audio: ") + n.nombre, color) {
            if (s != null) Motor.pruebaRegalo(r, tipo) else edita(r)
        }.apply { background = toque(forma(Tema.PIEZA_ALTA, a.dp(22)), a.dp(22)) }, 44, 44)
        // Un dibujo de sonido que crece con el precio.
        val barras = c.pon(a.fila().apply { setGravity(Gravity.BOTTOM) }, -1, 26, arriba = 2)
        val formas = intArrayOf(5, 9, 6, 11, 7, 10, 5, 8, 4)
        for ((k, h) in formas.withIndex()) barras.pon(View(a).apply { background = forma(if (s != null) color else Tema.PIEZA_ALTA, a.dp(3)) }, 5, (h * (i + 3) / 4).coerceIn(4, 26), izquierda = if (k > 0) 4 else 0)
        val vale = if (s != null) s.titulo else heredado(n)
        c.pon(a.letra(vale, 13f, if (s != null) Tema.TEXTO else Tema.SUAVE).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, arriba = 6)
        c.contentDescription = "${n.nombre}: $vale"
        c.setOnClickListener { edita(r) }
        return c
    }

    /** Con qué suena un botón vacío: el de siempre o, si no, el de más abajo. */
    private fun heredado(n: Nivel): String = Motor.sonidos.para(Regalo(0, "", n.desde, ""), n.desde, Motor.catalogo, tipo)?.let { "Usa: ${it.titulo}" } ?: "Sin sonido"

    private fun especial(): View = a.columna(12).apply {
        background = toque(forma(Tema.PIEZA, a.dp(20), Tema.PIEZA_ALTA, a.dp(2)), a.dp(20))
        pon(ImageView(context).apply { setImageResource(R.drawable.ic_sorteo); imageTintList = android.content.res.ColorStateList.valueOf(Tema.AMBAR); scaleType = ImageView.ScaleType.FIT_START }, 40, 40)
        pon(a.letra("Todos los regalos", 16f, Tema.TEXTO, true), arriba = 10)
        pon(a.letra(Motor.sonidos.elegidos(tipo).size.let { if (it == 0) "Avanzado: uno por uno" else if (it == 1) "Avanzado · 1 con sonido" else "Avanzado · $it con sonido" }, 13f, Tema.SUAVE).apply { maxLines = 1 }, arriba = 4)
        contentDescription = "Todos los regalos"
        setOnClickListener { abreLista(true) }
    }

    private fun cambiaMontos() {
        val c = a.columna(20)
        val campos = Motor.sonidos.niveles().withIndex().map { (i, n) ->
            val f = c.pon(a.fila(), arriba = if (i > 0) 6 else 0)
            f.pon(View(a).apply { background = forma(ESCALA[i], a.dp(6)) }, 12, 12)
            f.pon(a.letra("Desde", 15f, Tema.SUAVE), 70, izquierda = 10)
            f.pon(a.campoTexto("${n.desde}", "${Nivel.MONTOS[i]}") {}.apply { inputType = android.text.InputType.TYPE_CLASS_NUMBER; contentDescription = "Botón ${i + 1}: desde cuántas monedas" }, 0, -2, 1f)
        }
        val d = android.app.AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert).setTitle("¿Desde cuántas monedas?")
            .setView(android.widget.ScrollView(a).apply { addView(c) }).setPositiveButton("Guardar", null).setNeutralButton("Los de siempre", null).setNegativeButton("Cancelar", null).create()
        d.window?.setBackgroundDrawable(android.graphics.drawable.InsetDrawable(forma(Tema.PIEZA, a.dp(20)), a.dp(16)))
        d.show()
        d.getButton(android.app.AlertDialog.BUTTON_POSITIVE)?.apply { setTextColor(Tema.MENTA); setOnClickListener {
            val m = campos.map { it.text.toString().toIntOrNull() ?: 0 }
            if (Nivel.sirven(m)) { Motor.ajustes.montos = m; d.dismiss(); pintaPrecios() } else a.aviso("Van de menor a mayor, sin repetir")
        } }
        d.getButton(android.app.AlertDialog.BUTTON_NEUTRAL)?.apply { setTextColor(Tema.SUAVE); setOnClickListener { Motor.ajustes.montos = emptyList(); d.dismiss(); pintaPrecios() } }
        d.getButton(android.app.AlertDialog.BUTTON_NEGATIVE)?.setTextColor(Tema.SUAVE)
    }

    private fun avisa() {
        val c = Motor.catalogo
        aviso.text = when {
            c.bajando -> "Descargando los regalos de TikTok"
            c.error.isNotEmpty() && visibles.isEmpty() -> c.error
            soloAudio && conAudio.isEmpty() -> "Todavía no eliges sonido para ningún regalo. Ve a Todos y toca uno."
            visibles.isEmpty() && (texto.isNotEmpty() || c.lista.isNotEmpty()) -> "Ningún regalo coincide."
            visibles.isEmpty() -> "Todavía no baja la lista de TikTok. Toca la flecha para intentar otra vez."
            else -> if (visibles.size == 1) "1 regalo" else "${visibles.size} regalos, del más barato al más caro"
        }
    }

    private fun llano(t: String) = java.text.Normalizer.normalize(t.trim().lowercase(), java.text.Normalizer.Form.NFD)
        .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }

    private fun nueva(): View {
        val c = a.columna().apply { setGravity(Gravity.CENTER_HORIZONTAL); setPadding(a.dp(6), a.dp(10), a.dp(6), a.dp(8)); layoutParams = android.widget.AbsListView.LayoutParams(-1, a.dp(148)) }
        val imagen = c.pon(ImageView(a).apply { scaleType = ImageView.ScaleType.FIT_CENTER }, 54, 54)
        val nombre = c.pon(a.letra("", 13f, Tema.TEXTO, true).apply { gravity = Gravity.CENTER; maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END; setLineSpacing(0f, 0.95f) }, arriba = 4)
        val f = c.pon(a.fila().apply { setGravity(Gravity.CENTER) }, arriba = 2)
        f.pon(ImageView(a).apply { setImageResource(R.drawable.ic_moneda); imageTintList = android.content.res.ColorStateList.valueOf(Tema.AMBAR) }, 14, 14)
        val monedas = f.pon(a.letra("", 13f, Tema.SUAVE), -2, izquierda = 4)
        val suena = c.pon(a.letra("", 12f, Tema.MENTA).apply { gravity = Gravity.CENTER; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, arriba = 1)
        c.tag = Celda(imagen, nombre, monedas, suena)
        return c
    }

    private companion object {
        val DE_SIEMPRE = setOf(5655L, 5269L, 6064L, 5827L, 5487L, 7934L, 5658L, 5879L, 5659L, 6097L, 6104L, 6427L, 5585L, 5660L, 5509L, 6267L, 7168L, 11046L, 6369L, 5897L, 5978L, 6820L, 5576L, 8913L, 8239L)
        val FILTROS = listOf("Todos" to 0..Int.MAX_VALUE, "Con sonido" to 0..Int.MAX_VALUE, "1 a 9" to 0..9, "10 a 99" to 10..99, "100 a 999" to 100..999, "1000 o más" to 1000..Int.MAX_VALUE)
    }

    fun cierra() = imagenes.cierra()
}
