package pe.botonera.live.chat

import android.app.Activity
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView

/** La sección Sonidos: la botonera por monedas y, si se quiere, un audio para un regalo en especial. */
class PanelRegalos(private val a: Activity, private val elige: (Regalo) -> Unit, private val edita: (Regalo) -> Unit,
                   private val exporta: () -> Unit) {

    private val imagenes = Imagenes(a)
    private var visibles: List<Regalo> = emptyList()
    private var conAudio: Set<Long> = emptySet()
    private var titulos: Set<String> = emptySet()
    private var soloAudio = false
    /** Para qué tipo de live son los audios que se ven. */
    var tipo = TipoLive.CLASICO; private set
    private val tipos = ArrayList<ImageView>()
    private var texto = ""
    private var pintada: List<Regalo>? = null

    val vista: LinearLayout = a.columna().apply { setPadding(a.dp(16), a.dp(8), a.dp(16), 0) }
    private val aviso: TextView
    private val otra: TextView
    private val todos: TextView
    private val audio: TextView
    private val lista = ListView(a)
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

    private class Fila(val imagen: ImageView, val nombre: TextView, val detalle: TextView, val boton: ImageView)

    private val adaptador: BaseAdapter = object : BaseAdapter() {
        override fun getCount() = visibles.size
        override fun getItem(i: Int): Any = visibles[i]
        override fun getItemId(i: Int) = visibles[i].id

        override fun getView(i: Int, vieja: View?, padre: ViewGroup?): View {
            val v = vieja ?: nueva()
            val f = v.tag as Fila
            val r = visibles[i]
            val propio = suyo(r.id)
            val s = propio ?: if (tipo != TipoLive.CLASICO) Motor.sonidos.de(r.id) else null
            imagenes.pon(f.imagen, r)
            val nombre = Motor.comoSeDice(r)
            f.nombre.text = nombre
            f.detalle.text = (if (r.monedas == 1) "1 moneda" else "${r.monedas} monedas") + (if (propio != null) " · ${propio.titulo}" else if (s != null) " · el de siempre" else "")
            f.detalle.setTextColor(if (propio != null) Tema.MENTA else Tema.SUAVE)
            f.boton.setImageResource(if (propio != null) R.drawable.ic_leer else R.drawable.ic_mas)
            f.boton.contentDescription = if (propio != null) "Escuchar el audio de $nombre" else "Poner audio a $nombre"
            f.boton.setOnClickListener { if (propio != null) Motor.pruebaRegalo(r, tipo) else elige(r) }
            v.setOnClickListener { edita(r) }
            return v
        }
    }

    private fun suyo(id: Long): Sonido? = if (tipo == TipoLive.CLASICO) Motor.sonidos.de(id) else Motor.sonidos.solo(id, tipo)

    /** Muestra los audios de otro tipo de live. */
    fun muestra(t: TipoLive) { tipo = t; olvida(); marca() }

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
        }, 0, 54, 1f, izquierda = if (tipos.isEmpty()) 0 else 6))
        vista.pon(cuales)
        botonera.addView(precios.apply { setPadding(0, a.dp(8), 0, a.dp(24)) })
        vista.pon(botonera, -1, 0, 1f)
        val b = buscador.pon(a.fila(), arriba = 6)
        b.pon(a.icono(R.drawable.ic_volver, "Volver a la botonera") { atras() }, 44, 48)
        b.pon(a.campoTexto("", "Buscar regalo") { texto = it; filtra() }.apply { setSingleLine(true) }, 0, -2, 1f, izquierda = 4)
        val f = buscador.pon(a.fila(), arriba = 8)
        todos = f.pon(ficha("Todos") { soloAudio = false; filtra() }, -2, 48)
        audio = f.pon(ficha("Con audio") { soloAudio = true; filtra() }, -2, 48, izquierda = 8)
        f.pon(View(a), 0, 1, 1f)
        otra = f.pon(ficha("Actualizar") { Motor.catalogo.actualiza(true) }, -2, 48)
        aviso = buscador.pon(a.letra("", 14f, Tema.SUAVE), arriba = 8)
        lista.divider = null
        lista.isVerticalScrollBarEnabled = true
        lista.adapter = adaptador
        lista.clipToPadding = false
        lista.setPadding(0, a.dp(8), 0, a.dp(24))
        buscador.pon(lista, -1, 0, 1f)
        vista.pon(buscador, -1, 0, 1f)
        buscador.muestra(false)
        tipo = Motor.ajustes.tipoLive
        marca()
    }

    private fun abreLista(si: Boolean) { buscador.muestra(si); botonera.muestra(!si); if (!si) (a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).hideSoftInputFromWindow(vista.windowToken, 0) }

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
        val con = Motor.sonidos.con(tipo)
        val vigentes = con.map { "$tipo $it ${suyo(it)?.titulo}" }.toSet()
        if (pintada !== c.lista || con != conAudio || vigentes != titulos) { pintada = c.lista; conAudio = con; titulos = vigentes; filtra() } else avisa()
    }

    /** Para volver a pintar después de cambiar un audio. */
    fun olvida() { pintada = null }

    private fun filtra() {
        val b = llano(texto)
        visibles = Motor.catalogo.lista.filter {
            (!soloAudio || it.id in conAudio) && (b.isEmpty() || b in llano(it.nombre) || b in llano(Motor.sonidos.nombre(it.id)) || b == it.monedas.toString())
        }
        for ((v, si) in listOf(todos to !soloAudio, audio to soloAudio)) {
            v.isSelected = si
            v.setTextColor(if (si) Tema.TEXTO else Tema.SUAVE)
            v.background = toque(forma(if (si) Tema.PIEZA_ALTA else Tema.FONDO, a.dp(14)), a.dp(14))
        }
        otra.background = toque(forma(Tema.FONDO, a.dp(14)), a.dp(14))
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
            if (Motor.sonidos.hayFabrica) m.pon(a.interruptor("Usar los audios que trae Estrimea", "Los tuyos siempre tienen prioridad.", Motor.ajustes.deFabrica) {
                Motor.ajustes.deFabrica = it; olvida(); lista.post { refresca() }
            })
            val repetidos = Motor.sonidos.repetidos()
            if (repetidos.isNotEmpty()) m.pon(a.boton("Cambiar los míos por los de Estrimea") {
                android.app.AlertDialog.Builder(a).setTitle("¿Cambiar ${if (repetidos.size == 1) "1 audio" else "${repetidos.size} audios"}?")
                    .setMessage("Se borran tus audios de los regalos que ya traen uno de Estrimea. Los demás se quedan como están.")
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
            if (s != null) Motor.pruebaRegalo(r, tipo) else elige(r)
        }.apply { background = toque(forma(Tema.PIEZA_ALTA, a.dp(22)), a.dp(22)) }, 44, 44)
        // Un dibujo de sonido que crece con el precio.
        val barras = c.pon(a.fila().apply { setGravity(Gravity.BOTTOM) }, -1, 26, arriba = 2)
        val formas = intArrayOf(5, 9, 6, 11, 7, 10, 5, 8, 4)
        for ((k, h) in formas.withIndex()) barras.pon(View(a).apply { background = forma(if (s != null) color else Tema.PIEZA_ALTA, a.dp(3)) }, 5, (h * (i + 3) / 4).coerceIn(4, 26), izquierda = if (k > 0) 4 else 0)
        val vale = if (s != null) s.titulo else heredado(n)
        c.pon(a.letra(vale, 13f, if (s != null) Tema.TEXTO else Tema.SUAVE).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, arriba = 6)
        c.contentDescription = "${n.nombre}: $vale"
        c.setOnClickListener { if (s != null) edita(r) else elige(r) }
        return c
    }

    /** Con qué suena un botón vacío: el de siempre o, si no, el de más abajo. */
    private fun heredado(n: Nivel): String = Motor.sonidos.para(Regalo(0, "", n.desde, ""), n.desde, Motor.catalogo, tipo)?.let { "Usa: ${it.titulo}" } ?: "Sin sonido"

    private fun especial(): View = a.columna(12).apply {
        background = toque(forma(Tema.PIEZA, a.dp(20), Tema.PIEZA_ALTA, a.dp(2)), a.dp(20))
        pon(ImageView(context).apply { setImageResource(R.drawable.ic_sorteo); imageTintList = android.content.res.ColorStateList.valueOf(Tema.AMBAR); scaleType = ImageView.ScaleType.FIT_START }, 40, 40)
        pon(a.letra("Un regalo en especial", 16f, Tema.TEXTO, true), arriba = 10)
        pon(a.letra(Motor.sonidos.con(tipo).count { it > 0 }.let { if (it == 1) "1 con sonido" else "$it con sonido" }, 13f, Tema.SUAVE).apply { maxLines = 1 }, arriba = 4)
        contentDescription = "Un regalo en especial"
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
            soloAudio && conAudio.none { it > 0 } -> "Todavía ningún regalo tiene audio. Toca el + de uno para ponerle el suyo."
            visibles.isEmpty() && texto.isNotEmpty() -> "Ningún regalo coincide con la búsqueda."
            visibles.isEmpty() -> "Toca Actualizar para descargar los regalos."
            else -> if (visibles.size == 1) "1 regalo" else "${visibles.size} regalos, del más barato al más caro"
        }
    }

    private fun llano(t: String) = java.text.Normalizer.normalize(t.trim().lowercase(), java.text.Normalizer.Form.NFD)
        .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }

    private fun nueva(): View {
        val f = a.fila().apply { setPadding(a.dp(4), a.dp(8), 0, a.dp(8)); background = toque(null, a.dp(14)) }
        val imagen = f.pon(ImageView(a).apply { scaleType = ImageView.ScaleType.FIT_CENTER }, 48, 48)
        val t = a.columna()
        val nombre = t.pon(a.letra("", 16f).apply { maxLines = 2 })
        val detalle = t.pon(a.letra("", 13f, Tema.SUAVE).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, arriba = 2)
        f.pon(t, 0, -2, 1f, izquierda = 12)
        val boton = f.pon(a.icono(R.drawable.ic_mas, "", Tema.MENTA) {}, 48, 48)
        f.tag = Fila(imagen, nombre, detalle, boton)
        return f
    }

    fun cierra() = imagenes.cierra()
}
