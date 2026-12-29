package pe.botonera.live.chat

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView

/** Colores y piezas de pantalla. Las usan la app y el panel flotante. */
object Tema {
    val FONDO = Color.parseColor("#0B0D17")
    val PIEZA = Color.parseColor("#151929")
    val PIEZA_ALTA = Color.parseColor("#232941")
    val TEXTO = Color.parseColor("#F3F4F8")
    val SUAVE = Color.parseColor("#A7AEC7")
    val MENTA = Color.parseColor("#3DE0B0")
    val SOBRE_MENTA = Color.parseColor("#06251B")
    val AMBAR = Color.parseColor("#FFC35C")
    val ROJO = Color.parseColor("#FF6F70")
    private val PERSONAS = intArrayOf(
        Color.parseColor("#7FB4FF"), Color.parseColor("#FF9E7D"), Color.parseColor("#C7A2FF"), Color.parseColor("#7FE0E8"),
        Color.parseColor("#FFB0D0"), Color.parseColor("#B9E07A"), Color.parseColor("#F5D26B"))

    fun persona(usuario: String): Int = PERSONAS[Reparto.numero(usuario, PERSONAS.size)]

    fun fase(f: Fase): Int = when (f) {
        Fase.EN_VIVO -> MENTA
        Fase.CONECTANDO, Fase.ESPERANDO, Fase.REINTENTANDO -> AMBAR
        Fase.ERROR -> ROJO
        Fase.APAGADO -> SUAVE
    }

    fun nombre(f: Fase): String = when (f) {
        Fase.EN_VIVO -> "Leyendo el chat"
        Fase.CONECTANDO -> "Conectando"
        Fase.ESPERANDO -> "Esperando el live"
        Fase.REINTENTANDO -> "Reconectando"
        Fase.ERROR -> "No se pudo conectar"
        Fase.APAGADO -> "Desconectado"
    }
}

/** El color, el fondo y el dibujo de cada tipo de live. */
val TipoLive.color: Int get() = Color.parseColor(when (this) { TipoLive.CLASICO -> "#3DE0B0"; TipoLive.BATALLA -> "#FF4D7E"; TipoLive.PODIO -> "#5AA9FF"; TipoLive.CHUPI -> "#FFC83D"; TipoLive.VENTA -> "#B07CFF"; TipoLive.CALLE -> "#FF8A3D"; TipoLive.ROCKOLA -> "#2FE3F5"; TipoLive.HINCHAS -> "#D7F04A"; TipoLive.KARAOKE -> "#FF7AC6"; TipoLive.TRIVIA -> "#9C9BFF"; TipoLive.CONSULTAS -> "#FFB38A"; TipoLive.AVENTURA -> "#58D68D" })
val TipoLive.fondo: Int get() = Color.parseColor(when (this) { TipoLive.CLASICO -> "#10322C"; TipoLive.BATALLA -> "#3A1022"; TipoLive.PODIO -> "#0F2744"; TipoLive.CHUPI -> "#3B2C08"; TipoLive.VENTA -> "#26163F"; TipoLive.CALLE -> "#3D1E0A"; TipoLive.ROCKOLA -> "#0A2F38"; TipoLive.HINCHAS -> "#23340F"; TipoLive.KARAOKE -> "#36122E"; TipoLive.TRIVIA -> "#1B1B45"; TipoLive.CONSULTAS -> "#38200F"; TipoLive.AVENTURA -> "#12331F" })
val TipoLive.dibujo: Int get() = when (this) { TipoLive.CLASICO -> R.drawable.live_clasico; TipoLive.BATALLA -> R.drawable.live_batalla; TipoLive.PODIO -> R.drawable.live_podio; TipoLive.CHUPI -> R.drawable.live_chupi; TipoLive.VENTA -> R.drawable.live_venta; TipoLive.CALLE -> R.drawable.live_calle; TipoLive.ROCKOLA -> R.drawable.live_rockola
    TipoLive.HINCHAS -> R.drawable.live_hinchas; TipoLive.KARAOKE -> R.drawable.live_karaoke; TipoLive.TRIVIA -> R.drawable.live_trivia; TipoLive.CONSULTAS -> R.drawable.live_consultas; TipoLive.AVENTURA -> R.drawable.live_aventura }
val Accion.dibujo: Int get() = when (this) { Accion.SALUD -> R.drawable.ic_brindis; Accion.PEDIDO -> R.drawable.ic_pedido; Accion.COMPARTE -> R.drawable.ic_compartir; Accion.APLAUSO -> R.drawable.ic_aplauso; Accion.TEMA -> R.drawable.ic_tema
    Accion.TURNO -> R.drawable.ic_turno; Accion.PRODUCTO -> R.drawable.ic_mostrar; Accion.ANUNCIO -> R.drawable.ic_anuncio; Accion.OFERTA -> R.drawable.ic_oferta; Accion.ELIGE -> R.drawable.ic_elige; Accion.RULETA -> R.drawable.ic_ruleta; Accion.SORTEO -> R.drawable.ic_sorteo; Accion.MARCADOR -> R.drawable.ic_marcador; Accion.ROCKOLA -> R.drawable.ic_anuncio
    Accion.PARTIDO -> R.drawable.ic_partido; Accion.BARRA -> R.drawable.ic_barra; Accion.ATIENDE -> R.drawable.ic_saltar; Accion.CALIFICA -> R.drawable.ic_nota; Accion.PREGUNTA -> R.drawable.ic_pregunta; Accion.RONDA -> R.drawable.ic_ronda; Accion.RUMBO -> R.drawable.ic_rumbo; Accion.PARADA -> R.drawable.ic_parada; Accion.DONDE -> R.drawable.ic_donde }

val Sonidos.Companion.Momento.dibujo: Int get() = when (id) {
    Narrador.INICIO -> R.drawable.ic_batalla; Narrador.DOS -> R.drawable.ic_turno; Narrador.MINUTO -> R.drawable.ic_reloj; Narrador.RECTA -> R.drawable.ic_fuego; Narrador.ULTIMOS -> R.drawable.ic_tiempo
    Narrador.ADELANTE -> R.drawable.ic_sube; Narrador.ATRAS -> R.drawable.ic_baja; Narrador.GOLPE -> R.drawable.ic_moneda; Narrador.VICTORIA -> R.drawable.ic_copa; Narrador.DERROTA -> R.drawable.ic_triste; Narrador.EMPATE -> R.drawable.ic_empate
    Potenciadores.GUANTES -> R.drawable.ic_potenciador; Potenciadores.NEBLINA -> R.drawable.ic_neblina; Potenciadores.TIEMPO -> R.drawable.ic_tiempo
    Animador.SALUD -> R.drawable.ic_brindis; Animador.PEDIDO -> R.drawable.ic_pedido; Animador.APLAUSO -> R.drawable.ic_aplauso; Animador.TURNO -> R.drawable.ic_turno; Animador.RULETA -> R.drawable.ic_ruleta
    Animador.SORTEO -> R.drawable.ic_sorteo; Animador.GIRA -> R.drawable.ic_ruleta; Metas.CUMPLIDA -> R.drawable.ic_metas; Juegos.ACIERTO -> R.drawable.ic_trivia; Animador.APARTADO -> R.drawable.ic_mano
    Tienda.COMERCIAL -> R.drawable.ic_anuncio; Tienda.OFERTA -> R.drawable.ic_oferta; Tienda.PEDIDO -> R.drawable.ic_pedidos
    Hinchas.CANTO_MIO, Hinchas.CANTO_RIVAL -> R.drawable.ic_pedido; Hinchas.GOL_MIO, Hinchas.GOL_RIVAL -> R.drawable.ic_partido; Hinchas.ALIENTO_MIO, Hinchas.ALIENTO_RIVAL -> R.drawable.ic_barra; Hinchas.SALUDO -> R.drawable.ic_mano; Hinchas.PITAZO -> R.drawable.ic_turno; Hinchas.GANA -> R.drawable.ic_copa; Hinchas.PIERDE -> R.drawable.ic_triste
    Cola.ESCENARIO -> R.drawable.ic_atiende; Cola.REDOBLE -> R.drawable.ic_votacion; Cola.NOTA_ALTA -> R.drawable.ic_nota; Cola.NOTA_BAJA -> R.drawable.ic_triste; Cola.TOCA -> R.drawable.ic_turno_sigue; Ruta.PARADA -> R.drawable.ic_parada; Ruta.RUMBO -> R.drawable.ic_rumbo; else -> R.drawable.ic_efectos }
val Sonidos.Companion.Momento.color: Int get() = when (grupo) { "Batalla" -> TipoLive.BATALLA.color; "Potenciadores" -> Tema.AMBAR; "Venta" -> TipoLive.VENTA.color; "Hinchas" -> if (id == Hinchas.CANTO_RIVAL || id == Hinchas.GOL_RIVAL || id == Hinchas.ALIENTO_RIVAL) TipoLive.BATALLA.color else TipoLive.HINCHAS.color; "Karaoke" -> TipoLive.KARAOKE.color; "Consultas" -> TipoLive.CONSULTAS.color; "Aventura" -> TipoLive.AVENTURA.color; else -> TipoLive.PODIO.color }

/** Colores de la botonera, del regalo más barato al más caro. */
val ESCALA = listOf("#3DE0B0", "#4FC3E8", "#5AA9FF", "#8E8BFF", "#B07CFF", "#FF8A3D", "#FF4D7E").map { Color.parseColor(it) }

fun Context.dp(n: Int): Int = (n * resources.displayMetrics.density + 0.5f).toInt()

fun forma(color: Int, radio: Int, borde: Int = 0, grosor: Int = 0) = GradientDrawable().apply {
    setColor(color); setCornerRadius(radio.toFloat()); if (grosor > 0) setStroke(grosor, borde)
}

fun toque(fondo: Drawable?, radio: Int): Drawable =
    RippleDrawable(ColorStateList.valueOf(Color.argb(50, 255, 255, 255)), fondo, forma(Color.WHITE, radio))

fun Context.letra(t: CharSequence, tam: Float = 15f, color: Int = Tema.TEXTO, fuerte: Boolean = false) = TextView(this).apply {
    text = t; textSize = tam; setTextColor(color)
    if (fuerte) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
}

fun Context.columna(aire: Int = 0) = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; val a = dp(aire); setPadding(a, a, a, a) }

fun Context.fila() = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setGravity(Gravity.CENTER_VERTICAL) }

fun Context.tarjeta() = columna(16).apply { background = forma(Tema.PIEZA, dp(18)) }

fun <T : View> LinearLayout.pon(v: T, ancho: Int = -1, alto: Int = -2, peso: Float = 0f, arriba: Int = 0, izquierda: Int = 0): T {
    addView(v, LinearLayout.LayoutParams(if (ancho > 0) context.dp(ancho) else ancho, if (alto > 0) context.dp(alto) else alto, peso).apply {
        topMargin = context.dp(arriba); leftMargin = context.dp(izquierda)
    })
    return v
}

fun Context.boton(t: String, principal: Boolean = false, alTocar: () -> Unit) =
    letra(t, 16f, if (principal) Tema.SOBRE_MENTA else Tema.TEXTO, true).apply {
        gravity = Gravity.CENTER
        minHeight = dp(52)
        setPadding(dp(16), dp(8), dp(16), dp(8))
        background = toque(forma(if (principal) Tema.MENTA else Tema.PIEZA_ALTA, dp(16)), dp(16))
        setOnClickListener { alTocar() }
    }

fun Context.icono(dibujo: Int, descripcion: String, color: Int = Tema.TEXTO, alTocar: () -> Unit) = ImageView(this).apply {
    setImageResource(dibujo)
    imageTintList = ColorStateList.valueOf(color)
    contentDescription = descripcion
    scaleType = ImageView.ScaleType.CENTER
    background = toque(null, dp(24))
    setOnClickListener { alTocar() }
}

fun Context.interruptor(titulo: String, nota: String?, valor: Boolean, alCambiar: (Boolean) -> Unit): View {
    val f = fila()
    f.minimumHeight = dp(56)
    val textos = columna()
    textos.pon(letra(titulo, 16f))
    if (nota != null) textos.pon(letra(nota, 13f, Tema.SUAVE), arriba = 2)
    f.pon(textos, 0, -2, 1f)
    @Suppress("UseSwitchCompatOrMaterialCode")
    val s = Switch(this).apply {
        isChecked = valor
        contentDescription = titulo
        val estados = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        thumbTintList = ColorStateList(estados, intArrayOf(Tema.MENTA, Tema.SUAVE))
        trackTintList = ColorStateList(estados, intArrayOf(Tema.MENTA, Tema.SUAVE))
        setOnCheckedChangeListener { _, v -> alCambiar(v) }
    }
    f.pon(s, -2, -2, izquierda = 12)
    f.setOnClickListener { s.toggle() }
    return f
}

/** Barra para elegir un número, con su valor al costado. */
fun Context.deslizador(titulo: String, desde: Int, hasta: Int, valor: Int, texto: (Int) -> String, alCambiar: (Int) -> Unit): View {
    val c = columna()
    val f = c.pon(fila())
    f.pon(letra(titulo, 16f), 0, -2, 1f)
    val n = f.pon(letra(texto(valor), 15f, Tema.MENTA, true), -2)
    c.pon(SeekBar(this@deslizador).apply {
        max = hasta - desde
        progress = valor - desde
        contentDescription = titulo
        progressTintList = ColorStateList.valueOf(Tema.MENTA)
        thumbTintList = ColorStateList.valueOf(Tema.MENTA)
        minimumHeight = dp(48)
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) { n.text = texto(desde + p); if (u) alCambiar(desde + p) }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
    })
    return c
}

fun Context.campoTexto(valor: String, pista: String, alEscribir: (String) -> Unit) = EditText(this).apply {
    setText(valor); hint = pista
    textSize = 16f
    setTextColor(Tema.TEXTO); setHintTextColor(Tema.SUAVE)
    setSingleLine(true)
    minHeight = dp(52)
    setPadding(dp(14), dp(12), dp(14), dp(12))
    background = forma(Tema.FONDO, dp(14), Tema.PIEZA_ALTA, dp(1))
    addTextChangedListener(object : TextWatcher {
        override fun afterTextChanged(e: Editable?) { alEscribir(e?.toString().orEmpty()) }
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
    })
}

/** Un mensaje del chat: la foto de quien lo escribió, su nombre en su color y lo que dijo. */
class FilaChat(c: Context, l: Motor.Linea, tam: Float) : LinearLayout(c) {
    private val foto = Foto(c)
    private var marcada = false

    init {
        val e = l.evento
        orientation = HORIZONTAL
        setGravity(Gravity.CENTER_VERTICAL)
        setPadding(c.dp(6), c.dp(4), c.dp(10), c.dp(4))
        minimumHeight = c.dp(48)
        background = toque(null, c.dp(14))
        foto.pon(e.usuario, e.nombre, e.foto)
        pon(foto, 38, 38)
        pon(c.letra(texto(l), tam).apply { maxLines = 4; ellipsize = TextUtils.TruncateAt.END; setLineSpacing(0f, 1.1f) }, 0, -2, 1f, izquierda = 8)
        setOnClickListener { Motor.repite(e) }
        setOnLongClickListener { Motor.silencia(e); c.aviso("${e.nombre} quedó en silencio"); true }
    }

    /** Resalta el mensaje mientras suena. */
    fun suena(si: Boolean) {
        if (si == marcada) return
        marcada = si
        foto.aro(if (si) Tema.MENTA else 0)
        background = toque(if (si) forma(Tema.PIEZA_ALTA, context.dp(14)) else null, context.dp(14))
    }

    private fun texto(l: Motor.Linea): CharSequence {
        val e = l.evento
        val t = SpannableStringBuilder()
        t.append(e.nombre)
        t.setSpan(ForegroundColorSpan(Tema.persona(e.usuario)), 0, t.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        t.setSpan(StyleSpan(Typeface.BOLD), 0, t.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val desde = t.length
        t.append(when (e.tipo) {
            Tipo.CHAT -> (if (e.respondeA.isEmpty()) "  " else "  a " + e.respondeA.joinToString(" y ") + ": ") + e.texto
            Tipo.REGALO -> "  regaló ${Decir.regalo(e.texto, e.cantidad)}"
            Tipo.SIGUE -> "  empezó a seguir la cuenta"
            Tipo.COMPARTE -> "  compartió el live"
            Tipo.ENTRA -> "  entró"
            Tipo.TAP, Tipo.PUBLICO, Tipo.FIN, Tipo.BATALLA -> ""
        })
        val color = when { e.tipo == Tipo.REGALO -> Tema.AMBAR; e.tipo != Tipo.CHAT || !l.leida -> Tema.SUAVE; else -> Tema.TEXTO }
        t.setSpan(ForegroundColorSpan(color), desde, t.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return t
    }
}

fun Context.aviso(t: String) = android.widget.Toast.makeText(this, t, android.widget.Toast.LENGTH_SHORT).show()

fun View.muestra(si: Boolean) { visibility = if (si) View.VISIBLE else View.GONE }

fun View.quita() { (parent as? ViewGroup)?.removeView(this) }

/** Un ícono grande con su nombre debajo. */
fun Context.ficha(dibujo: Int, nombre: String, color: Int, lado: Int = 60, alTocar: () -> Unit) = columna().apply {
    setGravity(Gravity.CENTER_HORIZONTAL)
    val i = ImageView(context)
    i.setImageResource(dibujo); i.imageTintList = ColorStateList.valueOf(color); i.scaleType = ImageView.ScaleType.CENTER
    i.scaleX = 1.25f; i.scaleY = 1.25f
    val marco = FrameLayout(context)
    marco.background = toque(forma(Color.argb(38, Color.red(color), Color.green(color), Color.blue(color)), dp(20)), dp(20))
    marco.addView(i, FrameLayout.LayoutParams(-1, -1))
    pon(marco, lado, lado)
    pon(letra(nombre, 12f, Tema.TEXTO).apply { gravity = Gravity.CENTER; maxLines = 2; setLineSpacing(0f, 0.95f) }, arriba = 6)
    contentDescription = nombre
    marco.isClickable = false
    background = toque(null, dp(16)); setPadding(dp(2), dp(6), dp(2), dp(6))
    setOnClickListener { alTocar() }
}

/** El numerito de una ficha: cuántos hay. */
fun LinearLayout.insignia(a: Context, n: Int): LinearLayout {
    if (n <= 0) return this
    contentDescription = "$contentDescription: $n"
    (getChildAt(0) as FrameLayout).addView(a.letra(if (n > 99) "99+" else "$n", 12f, Tema.SOBRE_MENTA, true).apply {
        gravity = Gravity.CENTER; setPadding(a.dp(6), 0, a.dp(6), 0); minWidth = a.dp(22); background = forma(Tema.MENTA, a.dp(11))
    }, FrameLayout.LayoutParams(-2, a.dp(22), Gravity.TOP or Gravity.END))
    return this
}

/** Un producto para elegirlo de un toque: nombre, precio y cuántos quedan. */
fun Context.fichaProducto(p: Producto, elegido: Boolean, alTocar: () -> Unit) = columna().apply {
    setGravity(Gravity.CENTER); minimumHeight = dp(60); setPadding(dp(6), dp(6), dp(6), dp(6)); isSelected = elegido
    background = toque(forma(Tema.PIEZA_ALTA, dp(14), if (elegido) Tema.MENTA else Tema.PIEZA_ALTA, dp(2)), dp(14))
    pon(letra(p.nombre, 15f, if (p.hay) Tema.TEXTO else Tema.SUAVE, true).apply { gravity = Gravity.CENTER; maxLines = 2 })
    val x = listOfNotNull(if (p.precio > 0) "S/ ${Producto.monto(p.precio)}" else null, if (!p.hay) "agotado" else if (p.queda() > 0) "quedan ${p.queda()}" else null).joinToString(" · ")
    if (x.isNotEmpty()) pon(letra(x, 13f, Tema.SUAVE).apply { gravity = Gravity.CENTER }, arriba = 1)
    contentDescription = p.nombre + (if (x.isEmpty()) "" else ", $x") + if (elegido) ", mostrando" else ""
    setOnClickListener { alTocar() }
}

/** Reparte piezas en filas iguales. */
fun LinearLayout.rejilla(piezas: List<View>, porFila: Int, aire: Int = 8, arriba: Int = 10) {
    for ((k, grupo) in piezas.chunked(porFila).withIndex()) {
        val f = pon(LinearLayout(context).apply { isBaselineAligned = false }, arriba = if (k == 0) arriba else aire)
        for ((i, v) in grupo.withIndex()) f.pon(v, 0, -2, 1f, izquierda = if (i > 0) aire else 0)
        for (i in grupo.size until porFila) f.pon(View(context), 0, 1, 1f, izquierda = aire)
    }
}

/** La tarjeta ilustrada de un tipo de live. */
fun Context.tarjetaTipo(t: TipoLive, elegida: Boolean, alto: Int, tam: Float, alTocar: () -> Unit) = columna().apply {
    background = toque(forma(t.fondo, dp(18), if (elegida) t.color else t.fondo, dp(3)), dp(18))
    setPadding(dp(6), dp(8), dp(6), dp(8))
    pon(ImageView(context).apply { setImageResource(t.dibujo); scaleType = ImageView.ScaleType.FIT_CENTER; alpha = if (elegida) 1f else 0.82f }, -1, alto)
    pon(letra(t.nombre, tam, if (elegida) t.color else Tema.TEXTO, true).apply { gravity = Gravity.CENTER; maxLines = 1 }, arriba = 4)
    contentDescription = t.nombre + if (elegida) ", elegido" else ""
    isSelected = elegida
    setOnClickListener { alTocar() }
}

/** El dibujo solo, para poner los seis tipos en una fila. */
fun Context.dibujoTipo(t: TipoLive, elegida: Boolean, dice: String = t.nombre, alTocar: () -> Unit) = ImageView(this).apply {
    setImageResource(t.dibujo); scaleType = ImageView.ScaleType.FIT_CENTER; adjustViewBounds = false
    setPadding(dp(3), dp(3), dp(3), dp(3)); minimumHeight = dp(50); maxHeight = dp(50)
    background = toque(forma(t.fondo, dp(16), if (elegida) t.color else t.fondo, dp(3)), dp(16))
    alpha = if (elegida) 1f else 0.65f
    contentDescription = dice + if (elegida) ", elegido" else ""
    setOnClickListener { alTocar() }
}

/** Opciones cortas en una fila, de las que se elige una. */
fun Context.elige(valores: List<Pair<Int, String>>, valor: () -> Int, alElegir: (Int) -> Unit): LinearLayout = fila().apply {
    val todas = ArrayList<TextView>()
    fun marca() { for (o in todas) { val si = o.tag == valor(); o.isSelected = si; o.setTextColor(if (si) Tema.SOBRE_MENTA else Tema.TEXTO)
        o.background = toque(forma(if (si) Tema.MENTA else Tema.PIEZA_ALTA, dp(14)), dp(14)) } }
    for ((i, v) in valores.withIndex()) todas.add(pon(letra(v.second, 15f, Tema.TEXTO, true).apply {
        gravity = Gravity.CENTER; tag = v.first; setOnClickListener { alElegir(v.first); marca() }
    }, 0, 46, 1f, izquierda = if (i > 0) 6 else 0))
    marca()
}
