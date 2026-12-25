package pe.botonera.live.chat

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import kotlin.math.abs

/** Dibujo del audio con dos marcas para recortar. Con dos dedos se acerca; arrastrando fuera de las marcas se desplaza. */
class OndaView(c: Context) : View(c) {
    private var a: VozNatural.Audio? = null
    private var duraMs = 1
    private var bloque = 1
    private var picos = FloatArray(0)

    var desdeMs = 0; private set
    var hastaMs = 0; private set
    /** Parte del audio que se ve. */
    private var ve0 = 0f
    private var ve1 = 1f

    var cursorMs = -1
        set(v) { field = v; invalidate() }
    var alCambiar: () -> Unit = {}

    private val pinta = Paint(Paint.ANTI_ALIAS_FLAG)
    private var arrastra = 0
    private var ultimaX = 0f

    private val lupa = ScaleGestureDetector(c, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            val largo = (ve1 - ve0) / d.scaleFactor
            val ancla = ve0 + (ve1 - ve0) * (d.focusX / width)
            mira(ancla - largo * (d.focusX / width), largo)
            return true
        }
    })

    fun pon(x: VozNatural.Audio, desde: Int, hasta: Int) {
        a = x
        duraMs = maxOf(1, (x.muestras.size.toLong() * 1000 / x.hz).toInt())
        // Un pico cada 5 ms: suficiente para dibujar de cerca sin recorrer todo el audio cada vez.
        bloque = maxOf(1, x.hz / 200)
        picos = FloatArray((x.muestras.size + bloque - 1) / bloque) { i ->
            var m = 0
            for (k in i * bloque until minOf((i + 1) * bloque, x.muestras.size)) m = maxOf(m, abs(x.muestras[k].toInt()))
            m / 32768f
        }
        val tope = picos.maxOrNull() ?: 0f
        if (tope > 0.01f) for (i in picos.indices) picos[i] /= tope
        desdeMs = desde.coerceIn(0, duraMs)
        hastaMs = hasta.coerceIn(desdeMs, duraMs)
        ve0 = 0f; ve1 = duraMs.toFloat()
        invalidate()
    }

    val total: Int get() = duraMs

    fun marca(desde: Int, hasta: Int) {
        val d = desde.coerceIn(0, maxOf(0, duraMs - MINIMO))
        desdeMs = d
        hastaMs = hasta.coerceIn(minOf(d + MINIMO, duraMs), duraMs)
        invalidate()
        alCambiar()
    }

    /** Acerca o aleja, tomando como centro lo marcado. */
    fun acerca(veces: Float) {
        val largo = (ve1 - ve0) / veces
        val centro = (desdeMs + hastaMs) / 2f
        mira(centro - largo / 2, largo)
    }

    private fun mira(desde: Float, largo: Float) {
        val l = largo.coerceIn(minOf(500f, duraMs.toFloat()), duraMs.toFloat())
        ve0 = desde.coerceIn(0f, duraMs - l)
        ve1 = ve0 + l
        invalidate()
    }

    private fun x(ms: Int): Float = (ms - ve0) / (ve1 - ve0) * width
    private fun ms(x: Float): Int = (ve0 + x / width * (ve1 - ve0)).toInt()

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        if (a == null || width == 0) return
        val medio = height / 2f
        val paso = resources.displayMetrics.density * 3
        val d = x(desdeMs); val h = x(hastaMs)
        pinta.color = Tema.PIEZA_ALTA
        c.drawRect(maxOf(0f, d), 0f, minOf(width.toFloat(), h), height.toFloat(), pinta)
        val porMs = 200f / 1000f
        var px = 0f
        while (px < width) {
            val i0 = ((ve0 + px / width * (ve1 - ve0)) * porMs).toInt().coerceIn(0, picos.size - 1)
            val i1 = ((ve0 + (px + paso) / width * (ve1 - ve0)) * porMs).toInt().coerceIn(i0, picos.size - 1)
            var m = 0f
            for (i in i0..i1) if (picos[i] > m) m = picos[i]
            val alto = maxOf(paso / 3, m * medio * 0.86f)
            pinta.color = if (px + paso / 2 in d..h) Tema.MENTA else Tema.SUAVE
            c.drawRect(px, medio - alto, px + paso * 0.6f, medio + alto, pinta)
            px += paso
        }
        val g = resources.displayMetrics.density
        pinta.color = Tema.TEXTO
        for (m in floatArrayOf(d, h)) if (m > -20 * g && m < width + 20 * g) {
            c.drawRect(m - g, 0f, m + g, height.toFloat(), pinta)
            c.drawCircle(m.coerceIn(9 * g, width - 9 * g), if (m == d) 9 * g else height - 9 * g, 9 * g, pinta)
        }
        if (cursorMs >= 0) { pinta.color = Tema.AMBAR; val m = x(cursorMs); c.drawRect(m - g, 0f, m + g, height.toFloat(), pinta) }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (a == null) return false
        lupa.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val cerca = resources.displayMetrics.density * 28
                val d = abs(e.x - x(desdeMs)); val h = abs(e.x - x(hastaMs))
                arrastra = when { d > cerca && h > cerca -> 3; d < h || (d == h && e.x < x(desdeMs)) -> 1; else -> 2 }
                ultimaX = e.x
            }
            MotionEvent.ACTION_POINTER_DOWN -> arrastra = 0
            MotionEvent.ACTION_MOVE -> if (!lupa.isInProgress && e.pointerCount == 1) {
                when (arrastra) {
                    1 -> marca(minOf(ms(e.x), hastaMs - MINIMO), hastaMs)
                    2 -> marca(desdeMs, ms(e.x))
                    3 -> mira(ve0 - (e.x - ultimaX) / width * (ve1 - ve0), ve1 - ve0)
                }
                ultimaX = e.x
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> arrastra = 0
        }
        return true
    }

    private companion object { const val MINIMO = 100 }
}
