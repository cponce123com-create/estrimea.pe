package pe.botonera.live.chat

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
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
    private var oculta = false
    private var zonaCerrar: Zona? = null
    private var zonaOcultar: Zona? = null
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
    private var marcador: TextView? = null
    private var jugar: Boton? = null
    private var resumen: Boton? = null
    private var resumiendo = false
    private var cuentas: ScrollView? = null
    private var textoCuentas: TextView? = null
    private var acciones: LinearLayout? = null
    private var accionesDe = ""
    /** Se está eligiendo qué producto enseñar. */
    private var eligiendo = false
    private var juego: ScrollView? = null
    private var comoVa: TextView? = null
    private var corta: View? = null
    private var jugando = false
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
        // La burbuja vuelve al lado y a la altura donde la dejaste.
        val a = Motor.ajustes
        bx = if (a.burbujaIzquierda) dp(8) else ancho() - dp(LADO + 8)
        by = if (a.burbujaAltura < 0) dp(180) else alto() * a.burbujaAltura / 1000
        px = (ancho() - anchoPanel()) / 2; py = dp(90)
        Motor.oye(refresca)
    }

    override fun onStartCommand(i: Intent?, banderas: Int, id: Int): Int {
        // Android exige mostrar la notificación enseguida, incluso si solo es para apagar.
        val n = notificacion()
        try { if (Build.VERSION.SDK_INT >= 29) startForeground(AVISO, n, TIPO_MEDIOS) else startForeground(AVISO, n) }
        catch (e: IllegalStateException) { if (i != null) throw e; stopSelf(); return START_NOT_STICKY }
        // Sin intent, es Android que revive el servicio después de cerrarlo para liberar memoria.
        if (i == null && !Motor.encendido && !Puerta(this).cerrada && Motor.retoma()) notifica()
        when (i?.action) {
            APAGA -> { cierraTodo(); return START_NOT_STICKY }
            PAUSA -> Motor.lector.pausado = !Motor.lector.pausado
            else -> if (oculta) { oculta = false; notifica() }
        }
        if (!Motor.encendido) { stopSelf(); return START_NOT_STICKY }
        if (Settings.canDrawOverlays(this) && !oculta && burbuja == null && panel == null) muestraBurbuja()
        return START_STICKY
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
        mueve(v, v, p, true) { x, y ->
            bx = x; by = y
            Motor.ajustes.burbujaIzquierda = x + lado / 2 < ancho() / 2
            Motor.ajustes.burbujaAltura = y * 1000 / maxOf(1, alto())
        }
        if (agrega(v, p)) { burbuja = v; abierto = false; pinta(); hilo.postDelayed(atenua, 4_000) }
    }

    /** Sin uso, la burbuja se aclara para no tapar el video. */
    private val atenua = Runnable { if (Motor.ajustes.atenuar) burbuja?.animate()?.alpha(0.5f)?.setDuration(400)?.start() }

    private fun despierta() {
        hilo.removeCallbacks(atenua)
        burbuja?.animate()?.alpha(1f)?.setDuration(120)?.start()
    }

    // ---------- Arrastrar para cerrar u ocultar ----------

    /** Una franja que aparece al arrastrar la burbuja. Se enciende cuando el dedo está encima. */
    private class Zona(c: Context, private val arriba: Boolean, dibujo: Int, private val invita: String, private val suelta: String, private val color: Int) : LinearLayout(c) {
        private val pastilla = c.fila()
        private val icono = ImageView(c)
        private val texto = c.letra(invita, 15f, Tema.TEXTO, true)
        private val donde = IntArray(2)
        var encima = false; private set

        init {
            setGravity(Gravity.CENTER)
            background = GradientDrawable(if (arriba) GradientDrawable.Orientation.TOP_BOTTOM else GradientDrawable.Orientation.BOTTOM_TOP,
                intArrayOf(Color.argb(235, 15, 17, 23), Color.argb(170, 15, 17, 23), Color.TRANSPARENT))
            icono.setImageResource(dibujo)
            pastilla.setPadding(c.dp(18), c.dp(12), c.dp(20), c.dp(12))
            pastilla.pon(icono, 24, 24)
            pastilla.pon(texto, -2, -2, izquierda = 10)
            pon(pastilla, -2, -2)
            pinta()
        }

        /** Devuelve verdadero si el dedo acaba de entrar. */
        fun mira(y: Float): Boolean {
            if (!isLaidOut) return false
            getLocationOnScreen(donde)
            val ahora = if (arriba) y < donde[1] + height else y >= donde[1]
            if (ahora == encima) return false
            encima = ahora; pinta()
            return ahora
        }

        private fun pinta() {
            pastilla.background = if (encima) forma(color, context.dp(28)) else forma(Tema.PIEZA_ALTA, context.dp(28))
            val c = if (encima) Tema.FONDO else Tema.TEXTO
            texto.text = if (encima) suelta else invita
            texto.setTextColor(c); icono.imageTintList = ColorStateList.valueOf(c)
        }
    }

    private fun muestraZonas() {
        if (zonaCerrar != null) return
        val c = Zona(this, true, R.drawable.ic_cerrar, "Cerrar Strimea.pe", "Suelta para cerrar", Tema.ROJO)
        val o = Zona(this, false, R.drawable.ic_ocultar, "Ocultar y seguir leyendo", "Suelta para ocultar", Tema.MENTA)
        if (agregaZona(c, Gravity.TOP)) zonaCerrar = c
        if (agregaZona(o, Gravity.BOTTOM)) zonaOcultar = o
    }

    private fun agregaZona(z: Zona, lado: Int): Boolean {
        val p = WindowManager.LayoutParams(-1, dp(112), VENTANA_ENCIMA,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT)
        p.gravity = lado
        p.windowAnimations = android.R.style.Animation_Toast
        return agrega(z, p)
    }

    private fun quitaZonas() {
        for (z in listOfNotNull(zonaCerrar, zonaOcultar)) try { ventanas.removeView(z) } catch (_: Exception) {}
        zonaCerrar = null; zonaOcultar = null
    }

    private fun oculta() {
        oculta = true
        quitaTodo()
        notifica()
        aviso("Sigo leyendo. Abre Strimea.pe para verla otra vez.")
    }

    /** Desconecta, quita la burbuja y la notificación, y cierra también la app. */
    private fun cierraTodo() {
        Motor.para()
        quitaTodo()
        try { for (t in (getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).appTasks) t.finishAndRemoveTask() } catch (_: Exception) {}
        stopSelf()
        aviso("Strimea.pe se cerró")
    }

    /** Permite arrastrar [ventana] desde [asa]. Un toque corto cuenta como clic. */
    @SuppressLint("ClickableViewAccessibility")
    private fun mueve(asa: View, ventana: View, p: WindowManager.LayoutParams, alBorde: Boolean, guarda: (Int, Int) -> Unit) {
        val margen = ViewConfiguration.get(this).scaledTouchSlop
        var x0 = 0; var y0 = 0; var tx = 0f; var ty = 0f; var arrastra = false
        asa.setOnTouchListener { v, m ->
            when (m.actionMasked) {
                MotionEvent.ACTION_DOWN -> { if (alBorde) despierta(); x0 = p.x; y0 = p.y; tx = m.rawX; ty = m.rawY; arrastra = false }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(m.rawX - tx) > margen || abs(m.rawY - ty) > margen) { if (!arrastra && alBorde) muestraZonas(); arrastra = true }
                    if (arrastra) {
                        p.x = (x0 + (m.rawX - tx).toInt()).coerceIn(0, maxOf(0, ancho() - ventana.width))
                        p.y = (y0 + (m.rawY - ty).toInt()).coerceIn(0, maxOf(0, alto() - ventana.height))
                        if (ventana.isAttachedToWindow) ventanas.updateViewLayout(ventana, p)
                        val entro = zonaCerrar?.mira(m.rawY) == true
                        if (zonaOcultar?.mira(m.rawY) == true || entro) v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val soltado = m.actionMasked == MotionEvent.ACTION_UP
                    val cierra = soltado && zonaCerrar?.encima == true
                    val esconde = soltado && zonaOcultar?.encima == true
                    quitaZonas()
                    if (cierra) cierraTodo()
                    else if (esconde) oculta()
                    else {
                        if (!arrastra) { if (soltado) v.performClick() }
                        else {
                            val x = if (!alBorde) p.x else if (p.x + ventana.width / 2 < ancho() / 2) dp(8) else ancho() - ventana.width - dp(8)
                            guarda(x, p.y)
                            if (x != p.x) desliza(ventana, p, x)
                        }
                        if (alBorde) { hilo.removeCallbacks(atenua); hilo.postDelayed(atenua, 4_000) }
                    }
                }
            }
            true
        }
    }

    private fun desliza(ventana: View, p: WindowManager.LayoutParams, x: Int) {
        ValueAnimator.ofInt(p.x, x).apply {
            duration = 180
            addUpdateListener { if (ventana.isAttachedToWindow) { p.x = it.animatedValue as Int; ventanas.updateViewLayout(ventana, p) } }
            start()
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
        marcador = c.pon(letra("", 15f, Tema.MENTA, true).apply { gravity = Gravity.CENTER; setPadding(dp(12), dp(6), dp(12), dp(8)); muestra(false) })
        c.pon(View(this).apply { setBackgroundColor(Tema.PIEZA_ALTA) }, -1, 1)
        juego = c.pon(ScrollView(this).apply { addView(vistaJuegos()); isVerticalScrollBarEnabled = false; muestra(false) }, -1, 0, 1f)
        cuentas = c.pon(ScrollView(this).apply { addView(vistaResumen()); isVerticalScrollBarEnabled = false; muestra(false) }, -1, 0, 1f)
        jugando = false; resumiendo = false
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
        jugar = barra.pon(Boton(this, R.drawable.ic_jugar, "Acciones") { jugando = !jugando; resumiendo = false; pintada = -1; pinta() }, 0, 56, 1f)
        resumen = barra.pon(Boton(this, R.drawable.ic_resumen, "Resumen") { resumiendo = !resumiendo; jugando = false; pintada = -1; pinta() }, 0, 56, 1f)
        barra.pon(Boton(this, R.drawable.ic_app, "Abrir app") { abreApp(MainActivity.CUENTA) }, 0, 56, 1f)
        val p = lugar(anchoPanel(), altoPanel(), px, py)
        mueve(cabeza, c, p, false) { x, y -> px = x; py = y }
        if (agrega(c, p)) { panel = c; abierto = true; pintada = -1; pinta() }
    }

    private fun quitaTodo() {
        hilo.removeCallbacks(atenua)
        quitaZonas()
        burbuja?.let { try { ventanas.removeView(it) } catch (_: Exception) {} }
        panel?.let { try { ventanas.removeView(it) } catch (_: Exception) {} }
        burbuja = null; panel = null
        foto = null; titulo = null; estado = null; nota = null; pausa = null; filas.clear(); marcador = null; jugar = null; juego = null; comoVa = null; corta = null; resumen = null; cuentas = null; textoCuentas = null; acciones = null; accionesDe = ""; eligiendo = false; lista = null; rollo = null; vacio = null
    }

    /** Los juegos, para lanzarlos sin salir de TikTok. */
    private fun vistaJuegos(): View {
        val c = columna(14)
        comoVa = c.pon(letra("", 14f, Tema.MENTA).apply { setPadding(0, 0, 0, dp(10)); muestra(false) })
        corta = c.pon(boton("Terminar el juego") { Motor.terminaJuego(); pinta() })
        acciones = c.pon(columna())
        return c
    }

    /** Arriba, lo que propone este tipo de live; abajo, los dibujos para cambiar de tipo. */
    private fun pintaAcciones() {
        val t = Motor.ajustes.tipoLive
        val c = acciones ?: return
        val productos = if (t == TipoLive.VENTA && eligiendo) Motor.tienda.productos else emptyList()
        val canciones = if (t == TipoLive.ROCKOLA && eligiendo) Motor.rockola.canciones else emptyList()
        if (productos.isEmpty() && canciones.isEmpty()) eligiendo = false
        val como = "$t " + productos.joinToString { "${it.id}${it.nombre}${it.hay}${it.queda()}" } + Motor.tienda.enPantalla?.id + if (t == TipoLive.ROCKOLA) "${canciones.size} ${Motor.rockola.suena?.id} ${Motor.musicaEnPausa}" else ""
        if (accionesDe == como) return
        accionesDe = como
        c.removeAllViews()
        fun lanza(e: String?) { if (e != null) aviso(e) else pinta() }
        if (canciones.isNotEmpty()) {
            val f = c.pon(fila())
            f.pon(icono(R.drawable.ic_volver, "Volver a las acciones") { eligiendo = false; pinta() }, 44, 44)
            f.pon(letra("¿Cuál pones?", 15f, Tema.TEXTO, true), 0, -2, 1f, izquierda = 4)
            for ((i, x) in canciones.withIndex()) c.pon(letra("${i + 1}. ${x.nombre}", 14f, if (Motor.rockola.suena?.id == x.id) Tema.MENTA else Tema.TEXTO, true).apply {
                maxLines = 2; gravity = Gravity.CENTER_VERTICAL; minHeight = dp(46); setPadding(dp(12), dp(6), dp(12), dp(6)); background = toque(forma(Tema.PIEZA_ALTA, dp(12)), dp(12))
                setOnClickListener { eligiendo = false; Motor.tocaDeLaLista(x.id)?.let { m -> aviso(m) }; pinta() } }, arriba = 5)
            return
        }
        if (eligiendo) {
            val f = c.pon(fila())
            f.pon(icono(R.drawable.ic_volver, "Volver a las acciones") { eligiendo = false; pinta() }, 44, 44)
            f.pon(letra("¿Qué estás mostrando?", 15f, Tema.TEXTO, true), 0, -2, 1f, izquierda = 4)
            c.rejilla(productos.map { p -> fichaProducto(p, p.id == Motor.tienda.enPantalla?.id) { lanza(Motor.muestra(p)) } }, 2, 6, 6)
            return
        }
        val musica = if (t != TipoLive.ROCKOLA) emptyList() else listOf(PantallaRockola.pausa(this, 56) { pinta() }, ficha(R.drawable.ic_saltar, "Siguiente", t.color, 56) { Motor.siguienteCancion(); pinta() },
            ficha(R.drawable.ic_rockola, "Poner", t.color, 56) { if (Motor.rockola.canciones.isEmpty()) aviso("Primero elige tus canciones en la app") else { eligiendo = true; pinta() } })
        val cosas = musica + t.acciones.map { x -> ficha(x.dibujo, x.nombre, t.color, 56) { if (x == Accion.PRODUCTO && Motor.tienda.productos.isNotEmpty()) { eligiendo = true; pinta() } else lanza(Motor.lanza(x)) } } +
            ficha(R.drawable.ic_trivia, "Trivia", Tema.TEXTO, 56) { lanza(Motor.lanzaTrivia(1)) } + ficha(R.drawable.ic_votacion, "Votación", Tema.TEXTO, 56) { lanza(Motor.lanzaVotacion()) }
        c.rejilla(cosas, if (cosas.size > 6) 4 else 3, 4, 0)
        c.pon(letra(t.nombre, 14f, t.color, true).apply { gravity = Gravity.CENTER }, arriba = 12)
        val f = fila()
        for ((i, x) in TipoLive.values().withIndex()) f.pon(dibujoTipo(x, x == t) { Motor.ponTipo(x); pinta() }, 54, 48, izquierda = if (i > 0) 5 else 0)
        val r = c.pon(android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(f) }, arriba = 6)
        r.post { r.scrollTo(dp(59) * t.ordinal - dp(100), 0) }
    }

    /** Las cuentas del live, solo para quien transmite: se ven en la pantalla y no se dicen. */
    private fun vistaResumen(): View {
        val c = columna(14)
        textoCuentas = c.pon(letra("", 15f, Tema.TEXTO).apply { setLineSpacing(0f, 1.25f) })
        c.pon(boton("Decirlo en voz alta") { if (!Motor.informaYa()) aviso("Primero conéctate a un live") }, arriba = 12)
        c.pon(letra(if (Motor.ajustes.vozMonedas) "Tu público también lo oirá, con las monedas." else "Tu público también lo oirá, pero sin las monedas.", 12f, Tema.SUAVE), arriba = 6)
        return c
    }

    /** Un botón de la barra de abajo: dibujo y nombre. */
    private class Boton(c: Context, dibujo: Int, nombre: String, alTocar: () -> Unit) : LinearLayout(c) {
        private val icono = ImageView(c)
        private val texto = c.letra(nombre, 11f).apply { setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 11f) }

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
        val color = Motor.color()
        val texto = Motor.comoVa()
        val suena = Motor.lector.leyendo
        // La burbuja muestra a quien se está leyendo y, en los silencios, la cuenta del live.
        burbuja?.apply { if (suena != null) pon(suena.usuario, suena.nombre, suena.foto) else pon(Motor.cuenta, Motor.cuenta, Motor.foto); aro(color) }
        foto?.apply { pon(Motor.cuenta, Motor.cuenta, Motor.foto); aro(color) }
        titulo?.text = "@${Motor.cuenta}"
        val gente = Motor.viendo()
        val que = if (suena != null) "Leyendo a ${suena.nombre}" else texto
        estado?.text = if (Motor.fase == Fase.EN_VIVO && gente >= 0) "${Numeros.cifra(gente)} viendo · $que" else que
        pausa?.cambia(if (pausado) R.drawable.ic_leer else R.drawable.ic_pausa, if (pausado) "Seguir" else "Pausar")
        val ahora = System.currentTimeMillis()
        marcador?.apply {
            val m = Motor.narrador.marcador(ahora)
            muestra(m.isNotEmpty()); text = m
            setTextColor(if (m.startsWith("Perdiendo")) Tema.ROJO else if (m.startsWith("Empate")) Tema.AMBAR else Tema.MENTA)
        }
        jugar?.cambia(if (jugando) R.drawable.ic_leer else R.drawable.ic_jugar, if (jugando) "Chat" else "Acciones")
        resumen?.cambia(if (resumiendo) R.drawable.ic_leer else R.drawable.ic_resumen, if (resumiendo) "Chat" else "Resumen")
        juego?.muestra(jugando); cuentas?.muestra(resumiendo)
        if (resumiendo) {
            vacio?.muestra(false); rollo?.muestra(false); if (!Motor.ajustes.noAbre) nota?.muestra(false)
            textoCuentas?.text = Motor.cuentas(ahora)
        } else if (jugando) {
            pintaAcciones()
            vacio?.muestra(false); rollo?.muestra(false); if (!Motor.ajustes.noAbre) nota?.muestra(false)
            val t = listOf(PantallaJuegos.estadoVotos(ahora).ifEmpty { PantallaJuegos.estadoTrivia().ifEmpty { Motor.juegos.ultimo } }, Motor.animador.estado(ahora)).filter { it.isNotEmpty() }.joinToString("\n")
            comoVa?.apply { text = t; muestra(t.isNotEmpty()) }
            corta?.muestra(Motor.juegos.activo || Motor.animador.ocupado)
        } else if (lista != null) pintaChat()
        for ((l, v) in filas) v.suena(suena != null && l.evento === suena)
        if (avisoFase != texto) {
            avisoFase = texto
            notifica()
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

    private fun notifica() { (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(AVISO, notificacion()) }

    private fun notificacion(): Notification {
        val n = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        n.createNotificationChannel(NotificationChannel(CANAL, "Lector de chat", 2 /* baja: sin sonido */))
        val pausado = Motor.lector.pausado
        val abre = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CANAL)
            .setSmallIcon(R.drawable.ic_voz)
            .setContentTitle(Motor.comoVa())
            .setContentText("Chat de @${Motor.cuenta}")
            .setContentIntent(abre)
            .setOngoing(true)
            .addAction(accion(PAUSA, 1, if (pausado) "Seguir" else "Pausar"))
            .apply { if (oculta) addAction(accion(MUESTRA, 3, "Mostrar burbuja")) }
            .addAction(accion(APAGA, 2, "Cerrar"))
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
        private const val MUESTRA = "muestra"
        private const val TIPO_MEDIOS = 2          // FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        private const val VENTANA_ENCIMA = 2038    // TYPE_APPLICATION_OVERLAY
        private val PANEL = Color.argb(248, 15, 17, 23)

        fun enciende(c: Context) { c.startForegroundService(Intent(c, ServicioFlotante::class.java)) }
    }
}
