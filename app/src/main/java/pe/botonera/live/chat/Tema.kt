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
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView

/** Colores y piezas de pantalla. Las usan la app y el panel flotante. */
object Tema {
    val FONDO = Color.parseColor("#0F1117")
    val PIEZA = Color.parseColor("#1A1D27")
    val PIEZA_ALTA = Color.parseColor("#262A37")
    val TEXTO = Color.parseColor("#F3F4F8")
    val SUAVE = Color.parseColor("#A3A9BA")
    val MENTA = Color.parseColor("#5CE6B8")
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
