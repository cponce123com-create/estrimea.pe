package pe.botonera.live.chat

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs

/** Mantiene la lectura activa mientras usas TikTok y dibuja la burbuja y el panel. */
class ServicioFlotante : Service() {

    private lateinit var ventanas: WindowManager
    private var burbuja: ImageView? = null
    private var panel: LinearLayout? = null
    private var abierto = false
    private var bx = 0
    private var by = 0
    private var px = 0
    private var py = 0

    private var punto: View? = null
    private var titulo: TextView? = null
    private var pausa: ImageView? = null
    private var lista: LinearLayout? = null
    private var rollo: ScrollView? = null
    private var vacio: TextView? = null
    private var pintada = -1
    private var avisoFase: String? = null

    private val refresca: () -> Unit = { pinta() }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Motor.prepara(this)
        ventanas = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        bx = ancho() - dp(LADO + 8); by = dp(180)
        px = (ancho() - anchoPanel()) / 2; py = dp(90)
        Motor.oye(refresca)
    }

    override fun onStartCommand(i: Intent?, banderas: Int, id: Int): Int {
        // Android exige mostrar la notificación enseguida, incluso si solo es para apagar.
        val n = notificacion()
        if (Build.VERSION.SDK_INT >= 29) startForeground(AVISO, n, TIPO_MEDIOS) else startForeground(AVISO, n)
        when (i?.action) {
            APAGA -> { Motor.para(); stopSelf(); return START_NOT_STICKY }
            PAUSA -> Motor.lector.pausado = !Motor.lector.pausado
        }
        if (!Motor.encendido) { stopSelf(); return START_NOT_STICKY }
        if (Settings.canDrawOverlays(this) && burbuja == null && panel == null) muestraBurbuja()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        Motor.deja(refresca)
        quitaTodo()
        super.onDestroy()
    }

    override fun onConfigurationChanged(c: Configuration) {
        super.onConfigurationChanged(c)
        if (burbuja == null && panel == null) return
        val estaba = abierto
        quitaTodo()
        if (estaba) muestraPanel() else muestraBurbuja()
    }

    private fun ancho() = resources.displayMetrics.widthPixels
    private fun alto() = resources.displayMetrics.heightPixels
    private fun anchoPanel() = minOf(dp(320), ancho() - dp(24))
    private fun altoPanel() = minOf(dp(340), alto() - dp(120))

    private fun lugar(w: Int, h: Int, x: Int, y: Int) = WindowManager.LayoutParams(
        w, h, VENTANA_ENCIMA, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply {
        gravity = Gravity.TOP or Gravity.LEFT
        this.x = x.coerceIn(0, maxOf(0, ancho() - w))
        this.y = y.coerceIn(0, maxOf(0, alto() - h))
    }

    private fun agrega(v: View, p: WindowManager.LayoutParams): Boolean = try { ventanas.addView(v, p); true } catch (_: Exception) { false }

    // ---------- Burbuja ----------

    private fun muestraBurbuja() {
        val lado = dp(LADO)
        val v = ImageView(this).apply {
            setImageResource(R.drawable.ic_voz)
            imageTintList = ColorStateList.valueOf(Tema.TEXTO)
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = "Abrir el lector de chat"
            setOnClickListener { quitaTodo(); muestraPanel() }
        }
        val p = lugar(lado, lado, bx, by)
        mueve(v, v, p, true) { x, y -> bx = x; by = y }
        if (agrega(v, p)) { burbuja = v; abierto = false; pinta() }
    }

    /** Permite arrastrar [ventana] desde [asa]. Un toque corto cuenta como clic. */
    @SuppressLint("ClickableViewAccessibility")
    private fun mueve(asa: View, ventana: View, p: WindowManager.LayoutParams, alBorde: Boolean, guarda: (Int, Int) -> Unit) {
        val margen = ViewConfiguration.get(this).scaledTouchSlop
        var x0 = 0; var y0 = 0; var tx = 0f; var ty = 0f; var arrastra = false
        asa.setOnTouchListener { v, m ->
            when (m.actionMasked) {
                MotionEvent.ACTION_DOWN -> { x0 = p.x; y0 = p.y; tx = m.rawX; ty = m.rawY; arrastra = false }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(m.rawX - tx) > margen || abs(m.rawY - ty) > margen) arrastra = true
                    if (arrastra) {
                        p.x = (x0 + (m.rawX - tx).toInt()).coerceIn(0, maxOf(0, ancho() - ventana.width))
                        p.y = (y0 + (m.rawY - ty).toInt()).coerceIn(0, maxOf(0, alto() - ventana.height))
                        if (ventana.isAttachedToWindow) ventanas.updateViewLayout(ventana, p)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (!arrastra) v.performClick()
                    else {
                        if (alBorde) {
                            p.x = if (p.x + ventana.width / 2 < ancho() / 2) dp(8) else ancho() - ventana.width - dp(8)
                            if (ventana.isAttachedToWindow) ventanas.updateViewLayout(ventana, p)
                        }
                        guarda(p.x, p.y)
                    }
                }
            }
            true
        }
    }

    // ---------- Panel ----------

    private fun muestraPanel() {
        val c = columna().apply { background = forma(PANEL, dp(20), Tema.PIEZA_ALTA, dp(1)); clipToOutline = true }
        val cabeza = fila().apply { setPadding(dp(14), dp(4), dp(4), dp(4)) }
        punto = cabeza.pon(View(this), 10, 10)
        titulo = cabeza.pon(letra("", 14f, Tema.TEXTO, true).apply { maxLines = 1 }, 0, -2, 1f, izquierda = 8)
        pausa = cabeza.pon(icono(R.drawable.ic_pausa, "Pausar la lectura") { Motor.lector.pausado = !Motor.lector.pausado }, 48, 48)
        cabeza.pon(icono(R.drawable.ic_saltar, "Saltar este comentario") { Motor.lector.salta() }, 48, 48)
        cabeza.pon(icono(R.drawable.ic_minimizar, "Volver a la burbuja") { quitaTodo(); muestraBurbuja() }, 48, 48)
        c.pon(cabeza)
        c.pon(View(this).apply { setBackgroundColor(Tema.PIEZA_ALTA) }, -1, 1)
        vacio = c.pon(letra("Los comentarios aparecerán aquí.", 14f, Tema.SUAVE).apply { gravity = Gravity.CENTER; setPadding(dp(24), dp(24), dp(24), dp(24)) }, -1, 0, 1f)
        lista = columna(6)
        rollo = c.pon(ScrollView(this).apply { addView(lista); isVerticalScrollBarEnabled = false }, -1, 0, 1f)
        c.pon(letra("Toca un mensaje para repetirlo. Mantén presionado para silenciar a esa persona.", 12f, Tema.SUAVE)
            .apply { setPadding(dp(14), dp(8), dp(14), dp(12)) })
        val p = lugar(anchoPanel(), altoPanel(), px, py)
        mueve(cabeza, c, p, false) { x, y -> px = x; py = y }
        if (agrega(c, p)) { panel = c; abierto = true; pintada = -1; pinta() }
    }

    private fun quitaTodo() {
        burbuja?.let { try { ventanas.removeView(it) } catch (_: Exception) {} }
        panel?.let { try { ventanas.removeView(it) } catch (_: Exception) {} }
        burbuja = null; panel = null
        punto = null; titulo = null; pausa = null; lista = null; rollo = null; vacio = null
    }

    private fun pinta() {
        if (!Motor.encendido) { stopSelf(); return }
        val pausado = Motor.lector.pausado
        val color = if (pausado) Tema.AMBAR else Tema.fase(Motor.fase)
        val texto = if (pausado) "En pausa" else if (Motor.fase == Fase.EN_VIVO) "@${Motor.cuenta}" else Tema.nombre(Motor.fase)
        burbuja?.background = forma(PANEL, dp(LADO), color, dp(3))
        punto?.background = forma(color, dp(5))
        titulo?.text = texto
        pausa?.apply {
            setImageResource(if (pausado) R.drawable.ic_leer else R.drawable.ic_pausa)
            contentDescription = if (pausado) "Seguir leyendo" else "Pausar la lectura"
        }
        val l = lista
        if (l != null && pintada != Motor.version) {
            pintada = Motor.version
            l.removeAllViews()
            for (m in Motor.lineas.toList().takeLast(25)) l.pon(lineaChat(m, 14f))
            vacio?.muestra(Motor.lineas.isEmpty())
            rollo?.muestra(!Motor.lineas.isEmpty())
            rollo?.let { r -> r.post { r.fullScroll(View.FOCUS_DOWN) } }
        }
        if (avisoFase != texto) {
            avisoFase = texto
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(AVISO, notificacion())
        }
    }

    // ---------- Notificación ----------

    private fun notificacion(): Notification {
        val n = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        n.createNotificationChannel(NotificationChannel(CANAL, "Lector de chat", 2 /* baja: sin sonido */))
        val pausado = Motor.lector.pausado
        val abre = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CANAL)
            .setSmallIcon(R.drawable.ic_voz)
            .setContentTitle(if (pausado) "Lectura en pausa" else Tema.nombre(Motor.fase))
            .setContentText("Chat de @${Motor.cuenta}")
            .setContentIntent(abre)
            .setOngoing(true)
            .addAction(accion(PAUSA, 1, if (pausado) "Seguir" else "Pausar"))
            .addAction(accion(APAGA, 2, "Desconectar"))
            .build()
    }

    private fun accion(que: String, codigo: Int, texto: String): Notification.Action {
        val i = PendingIntent.getService(this, codigo, Intent(this, ServicioFlotante::class.java).setAction(que), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Action.Builder(null, texto, i).build()
    }

    companion object {
        private const val AVISO = 7
        private const val CANAL = "lector"
        private const val LADO = 56
        private const val APAGA = "apaga"
        private const val PAUSA = "pausa"
        private const val TIPO_MEDIOS = 2          // FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        private const val VENTANA_ENCIMA = 2038    // TYPE_APPLICATION_OVERLAY
        private val PANEL = android.graphics.Color.argb(238, 15, 17, 23)

        fun enciende(c: Context) { c.startForegroundService(Intent(c, ServicioFlotante::class.java)) }
    }
}
