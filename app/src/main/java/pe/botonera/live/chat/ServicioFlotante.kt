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
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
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
    private var burbuja: Foto? = null
    private var panel: LinearLayout? = null
    private var abierto = false
    private var bx = 0
    private var by = 0
    private var px = 0
    private var py = 0

    private val hilo = Handler(Looper.getMainLooper())
    private var foto: Foto? = null
    private var titulo: TextView? = null
    private var estado: TextView? = null
    private var nota: TextView? = null
    private var pausa: Boton? = null
    private val filas = LinkedHashMap<Motor.Linea, FilaChat>()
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
        hilo.removeCallbacksAndMessages(null)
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
    private fun anchoPanel() = minOf(dp(340), ancho() - dp(24))
    private fun altoPanel() = minOf(dp(420), alto() - dp(120))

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
        val v = Foto(this).apply {
            background = forma(PANEL, dp(LADO))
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
        val cabeza = fila().apply { setPadding(dp(10), dp(8), dp(4), dp(8)) }
        foto = cabeza.pon(Foto(this), 48, 48)
        val textos = cabeza.pon(columna(), 0, -2, 1f, izquierda = 10)
        titulo = textos.pon(letra("", 15f, Tema.TEXTO, true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        estado = textos.pon(letra("", 13f, Tema.SUAVE).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }, arriba = 1)
        cabeza.pon(icono(R.drawable.ic_minimizar, "Volver a la burbuja") { quitaTodo(); muestraBurbuja() }, 48, 48)
        c.pon(cabeza)
        c.pon(View(this).apply { setBackgroundColor(Tema.PIEZA_ALTA) }, -1, 1)
        vacio = c.pon(letra("Los comentarios aparecerán aquí.", 14f, Tema.SUAVE).apply { gravity = Gravity.CENTER; setPadding(dp(24), dp(24), dp(24), dp(24)) }, -1, 0, 1f)
        lista = columna(6)
        rollo = c.pon(ScrollView(this).apply { addView(lista); isVerticalScrollBarEnabled = false }, -1, 0, 1f)
        val a = Motor.ajustes
        nota = c.pon(letra("Toca un mensaje para repetirlo. Mantén presionado para silenciar a esa persona.", 12f, Tema.SUAVE)
            .apply { setPadding(dp(14), dp(6), dp(14), dp(8)); muestra(a.pistas < 4) })
        if (a.pistas < 4) a.pistas++
        c.pon(View(this).apply { setBackgroundColor(Tema.PIEZA_ALTA) }, -1, 1)
        val barra = c.pon(fila().apply { setPadding(dp(4), dp(4), dp(4), dp(4)) })
        pausa = barra.pon(Boton(this, R.drawable.ic_pausa, "Pausar") { Motor.lector.pausado = !Motor.lector.pausado }, 0, 56, 1f)
        barra.pon(Boton(this, R.drawable.ic_saltar, "Saltar") { Motor.lector.salta() }, 0, 56, 1f)
        barra.pon(Boton(this, R.drawable.ic_cuenta, "Cuenta") { abreApp(MainActivity.CUENTA) }, 0, 56, 1f)
        barra.pon(Boton(this, R.drawable.ic_ajustes, "Ajustes") { abreApp(MainActivity.AJUSTES) }, 0, 56, 1f)
        val p = lugar(anchoPanel(), altoPanel(), px, py)
        mueve(cabeza, c, p, false) { x, y -> px = x; py = y }
        if (agrega(c, p)) { panel = c; abierto = true; pintada = -1; pinta() }
    }

    private fun quitaTodo() {
        burbuja?.let { try { ventanas.removeView(it) } catch (_: Exception) {} }
        panel?.let { try { ventanas.removeView(it) } catch (_: Exception) {} }
        burbuja = null; panel = null
        foto = null; titulo = null; estado = null; nota = null; pausa = null; filas.clear(); lista = null; rollo = null; vacio = null
    }

    /** Un botón de la barra de abajo: dibujo y nombre. */
    private class Boton(c: Context, dibujo: Int, nombre: String, alTocar: () -> Unit) : LinearLayout(c) {
        private val icono = ImageView(c)
        private val texto = c.letra(nombre, 12f)

        init {
            orientation = VERTICAL
            setGravity(Gravity.CENTER)
            background = toque(null, c.dp(14))
            icono.imageTintList = ColorStateList.valueOf(Tema.TEXTO)
            texto.maxLines = 1
            pon(icono, 24, 24)
            pon(texto, -2, -2, arriba = 2)
            setOnClickListener { alTocar() }
            cambia(dibujo, nombre)
        }

        fun cambia(dibujo: Int, nombre: String) { icono.setImageResource(dibujo); texto.text = nombre; contentDescription = nombre }
    }

    /** Vuelve a la app. Algunos celulares (Xiaomi, por ejemplo) lo bloquean sin avisar: por eso se comprueba. */
    private fun abreApp(donde: String) {
        try { startActivity(Intent(this, MainActivity::class.java).putExtra(MainActivity.IR, donde).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
        hilo.removeCallbacksAndMessages(null)
        hilo.postDelayed({ compruebaApp(12) }, 300)
    }

    private fun compruebaApp(quedan: Int) {
        if (panel == null) return
        if (MainActivity.alFrente) { Motor.ajustes.noAbre = false; quitaTodo(); muestraBurbuja() }
        else if (quedan > 0) hilo.postDelayed({ compruebaApp(quedan - 1) }, 300)
        else {
            Motor.ajustes.noAbre = true
            nota?.apply { text = "Tu celular no dejó abrir la app desde aquí. Ábrela desde su ícono: ahí te digo qué permiso activar."; setTextColor(Tema.AMBAR); muestra(true) }
        }
    }

    private fun pinta() {
        if (!Motor.encendido) { stopSelf(); return }
        val pausado = Motor.lector.pausado
        val color = if (pausado) Tema.AMBAR else Tema.fase(Motor.fase)
        val texto = if (pausado) "En pausa" else Tema.nombre(Motor.fase)
        val suena = Motor.lector.leyendo
        // La burbuja muestra a quien se está leyendo y, en los silencios, la cuenta del live.
        burbuja?.apply { if (suena != null) pon(suena.usuario, suena.nombre, suena.foto) else pon(Motor.cuenta, Motor.cuenta, Motor.foto); aro(color) }
        foto?.apply { pon(Motor.cuenta, Motor.cuenta, Motor.foto); aro(color) }
        titulo?.text = "@${Motor.cuenta}"
        val gente = Motor.viendo()
        val que = if (suena != null) "Leyendo a ${suena.nombre}" else texto
        estado?.text = if (Motor.fase == Fase.EN_VIVO && gente >= 0) "${Numeros.cifra(gente)} viendo · $que" else que
        pausa?.cambia(if (pausado) R.drawable.ic_leer else R.drawable.ic_pausa, if (pausado) "Seguir" else "Pausar")
        if (lista != null) pintaChat()
        for ((l, v) in filas) v.suena(suena != null && l.evento === suena)
        if (avisoFase != texto) {
            avisoFase = texto
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(AVISO, notificacion())
        }
    }

    /** Agrega solo los mensajes nuevos. Si subiste a leer los anteriores, no te mueve de ahí. */
    private fun pintaChat() {
        val l = lista ?: return
        val r = rollo ?: return
        if (pintada == Motor.version) return
        pintada = Motor.version
        val abajo = filas.isEmpty() || r.scrollY + r.height >= l.height - dp(40)
        val ahora = Motor.lineas.toList().takeLast(25)
        val i = filas.entries.iterator()
        while (i.hasNext()) { val x = i.next(); if (x.key !in ahora) { l.removeView(x.value); i.remove() } }
        for (m in ahora) if (m !in filas) filas[m] = l.pon(FilaChat(this, m, 14f))
        vacio?.muestra(ahora.isEmpty())
        r.muestra(ahora.isNotEmpty())
        if (abajo) r.post { r.fullScroll(View.FOCUS_DOWN) }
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
        private val PANEL = android.graphics.Color.argb(248, 15, 17, 23)

        fun enciende(c: Context) { c.startForegroundService(Intent(c, ServicioFlotante::class.java)) }
    }
}
