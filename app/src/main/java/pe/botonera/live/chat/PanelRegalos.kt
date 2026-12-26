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

/** La pestaña Regalos: la lista de TikTok y, al costado de cada uno, su audio. */
class PanelRegalos(private val a: Activity, private val elige: (Regalo) -> Unit, private val edita: (Regalo) -> Unit,
                   private val exporta: () -> Unit) {

    private val imagenes = Imagenes(a)
    private var visibles: List<Regalo> = emptyList()
    private var conAudio: Set<Long> = emptySet()
    private var titulos: Set<String> = emptySet()
    private var soloAudio = false
    /** Para qué tipo de live son los audios que se ven. */
    var tipo = TipoLive.CLASICO; private set
    private val tipos = ArrayList<TextView>()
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

    private fun marca() { for ((i, v) in tipos.withIndex()) { val si = TipoLive.values()[i] == tipo; v.isSelected = si; v.setTextColor(if (si) Tema.SOBRE_MENTA else Tema.TEXTO)
        v.background = toque(forma(if (si) Tema.MENTA else Tema.PIEZA_ALTA, a.dp(14)), a.dp(14)) } }

    init {
        val cuales = a.fila()
        for (t in TipoLive.values()) { val n = if (t == TipoLive.CLASICO) "Siempre" else t.nombre
            tipos.add(cuales.pon(ficha(n) { muestra(t); refresca() }.apply { contentDescription = "Audios: $n" }, -2, 44, izquierda = if (tipos.isEmpty()) 0 else 6)) }
        vista.pon(android.widget.HorizontalScrollView(a).apply { addView(cuales); isHorizontalScrollBarEnabled = false })
        marca()
        val busca = vista.pon(a.campoTexto("", "Buscar regalo") { texto = it; filtra() }, arriba = 8)
        busca.setSingleLine(true)
        val f = vista.pon(a.fila(), arriba = 8)
        todos = f.pon(ficha("Todos") { soloAudio = false; filtra() }, -2, 48)
        audio = f.pon(ficha("Con audio") { soloAudio = true; filtra() }, -2, 48, izquierda = 8)
        f.pon(View(a), 0, 1, 1f)
        otra = f.pon(ficha("Actualizar") { Motor.catalogo.actualiza(true) }, -2, 48)
        aviso = vista.pon(a.letra("", 14f, Tema.SUAVE), arriba = 8)
        lista.divider = null
        lista.isVerticalScrollBarEnabled = true
        lista.addHeaderView(precios, null, false)
        lista.adapter = adaptador
        lista.clipToPadding = false
        lista.setPadding(0, a.dp(8), 0, a.dp(24))
        vista.pon(lista, -1, 0, 1f)
    }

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

    /** Arriba de la lista: un audio para todos los regalos de cierto precio. */
    private fun pintaPrecios() {
        precios.removeAllViews()
        guardado = null; exportar = null
        if (texto.isNotEmpty()) return
        val c = precios.pon(a.tarjeta())
        c.pon(a.letra("Audio por precio", 17f, Tema.TEXTO, true))
        c.pon(a.letra(if (tipo == TipoLive.CLASICO) "Suena con los regalos que no tienen un audio propio." else "Solo en ${tipo.nombre}. Lo que dejes vacío usa los audios de siempre." +
            if (tipo == TipoLive.CHUPI) " Los regalos de menos de 100 monedas ya suenan a botella destapándose." else "", 14f, Tema.SUAVE), arriba = 4)
        for (g in Sonidos.RANGOS.reversed()) {
            val r = Regalo(g.id, g.nombre, 0, "")
            val s = suyo(g.id)
            val f = c.pon(a.fila().apply { minimumHeight = a.dp(60); background = toque(null, a.dp(14)); setOnClickListener { edita(r) } }, arriba = 4)
            val t = a.columna()
            t.pon(a.letra(g.nombre, 16f))
            t.pon(a.letra(s?.titulo ?: "Sin audio", 13f, if (s != null) Tema.MENTA else Tema.SUAVE).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, arriba = 2)
            f.pon(t, 0, -2, 1f)
            f.pon(a.icono(if (s != null) R.drawable.ic_leer else R.drawable.ic_mas, if (s != null) "Escuchar: ${g.nombre}" else "Poner audio: ${g.nombre}", Tema.MENTA) {
                if (s != null) Motor.pruebaRegalo(r, tipo) else elige(r)
            }, 48, 48)
        }
        if (tipo != TipoLive.CLASICO) { precios.pon(View(a), 1, 12); return }
        c.pon(a.interruptor("Sumar regalos seguidos", "Así, 100 Rosas seguidas cuentan como 100 monedas.", Motor.ajustes.sumaRachas) { Motor.ajustes.sumaRachas = it }, arriba = 4)
        val propios = Motor.sonidos.propios().size
        if (propios > 0 || Motor.sonidos.hayFabrica) {
            val m = precios.pon(a.tarjeta(), arriba = 12)
            m.pon(a.letra("Audios de la app y tuyos", 17f, Tema.TEXTO, true))
            if (Motor.sonidos.hayFabrica) m.pon(a.interruptor("Usar los audios de Estrimea", "Los tuyos siempre tienen prioridad.", Motor.ajustes.deFabrica) {
                Motor.ajustes.deFabrica = it; olvida(); lista.post { refresca() }
            }, arriba = 4)
            val repetidos = Motor.sonidos.repetidos()
            if (repetidos.isNotEmpty()) m.pon(a.boton("Cambiar los míos por los de Estrimea") {
                android.app.AlertDialog.Builder(a).setTitle("¿Cambiar ${if (repetidos.size == 1) "1 audio" else "${repetidos.size} audios"}?")
                    .setMessage("Se borran tus audios de los regalos que ya traen uno de Estrimea. Los demás se quedan como están.")
                    .setPositiveButton("Cambiar") { _, _ -> for (id in repetidos) Motor.sonidos.restaura(id); olvida(); refresca() }
                    .setNegativeButton("Cancelar", null).show()
            }, arriba = 10)
            if (propios > 0) {
                m.pon(a.letra(if (propios == 1) "Pusiste 1 audio." else "Pusiste $propios audios.", 14f, Tema.SUAVE), arriba = 6)
                exportar = m.pon(a.boton("Exportar mis audios") { exporta() }, arriba = 10)
                guardado = m.pon(a.letra("", 14f, Tema.MENTA), arriba = 10)
                pintaExportar()
            }
        }
        precios.pon(View(a), 1, 12)
    }

    private fun avisa() {
        val c = Motor.catalogo
        aviso.text = when {
            c.bajando -> "Descargando los regalos de TikTok"
            c.error.isNotEmpty() && visibles.isEmpty() -> c.error
            soloAudio && conAudio.none { it > 0 } -> "Todavía ningún regalo tiene audio. Toca el + de uno para ponerle el suyo."
            visibles.isEmpty() && texto.isNotEmpty() -> "Ningún regalo coincide con la búsqueda."
            visibles.isEmpty() -> "Toca Actualizar para descargar los regalos."
            else -> "${visibles.size} regalos, del más barato al más caro"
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
