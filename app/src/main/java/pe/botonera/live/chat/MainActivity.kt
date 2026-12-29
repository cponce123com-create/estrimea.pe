package pe.botonera.live.chat

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var cuerpo: LinearLayout
    private lateinit var rollo: ScrollView
    private lateinit var regalos: PanelRegalos
    private lateinit var juegos: PantallaJuegos
    private lateinit var puerta: Puerta
    @Volatile private var bloqueada = false
    private val pestanas = ArrayList<LinearLayout>()
    /** La sección de abajo que se ve: VIVO, SONIDOS, VOCES o MAS. */
    private var cual = VIVO
    /** Una pantalla abierta desde un botón, con flecha para volver. Vacío: ninguna. */
    private var dentro = ""
    private lateinit var cabeza: LinearLayout
    private var pideCuenta: View? = null
    private var apodo: android.widget.EditText? = null
    private var ficha: View? = null
    private var pasa: TextView? = null
    private var editando = false

    // Piezas de la pestaña Live que cambian solas.
    private var estado: TextView? = null
    private var detalle: TextView? = null
    private var foto: Foto? = null
    private var campo: EditText? = null
    private var sinAbrir: View? = null
    private var bateria: LinearLayout? = null
    private var comoBateria = ""
    private var eraLibre = false
    private var acciones: View? = null
    private var permiso: View? = null
    private var sinVoz: View? = null
    private var aviso: View? = null
    private var chat: LinearLayout? = null
    private var pintada = -1
    private var botones = ""
    private var informe: View? = null
    private var estadoVoz = ""
    private var tablero: LinearLayout? = null
    private var visto = ""

    private val refresca: () -> Unit = { pinta() }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        puerta = Puerta(this)
        if (puerta.cerrada) { startActivity(Intent(this, PuertaActivity::class.java)); finish(); return }
        Motor.prepara(this)
        val antes = puerta.descarga
        if (b == null) Puerta.aparte({ if (puerta.saluda()) bloqueada = true }) {
            Motor.nombresDelPanel = puerta.potenciadores
            if (!isDestroyed) if (bloqueada) { Motor.para(); startActivity(Intent(this, PuertaActivity::class.java)); finish() } else if (cual == VIVO && dentro.isEmpty() && puerta.descarga != antes) arma()
        }
        volumeControlStream = AudioManager.STREAM_MUSIC
        val todo = columna().apply { setBackgroundColor(Tema.FONDO); fitsSystemWindows = true }
        cabeza = todo.pon(fila().apply { setPadding(dp(16), dp(12), dp(16), dp(6)); minimumHeight = dp(60) })
        cuerpo = columna().apply { setPadding(dp(16), dp(8), dp(16), dp(32)) }
        rollo = todo.pon(ScrollView(this).apply { addView(cuerpo); isFillViewport = true }, -1, 0, 1f)
        regalos = PanelRegalos(this, { abreRegalo(it, regalos.tipo) }, { creaZip("Audios Strimea.pe", EXPORTA_AUDIOS) })
        todo.pon(regalos.vista, -1, 0, 1f)
        rockola = PantallaRockola(this, { ve(VIVO, it) }, { val y = rollo.scrollY; arma(); rollo.post { rollo.scrollTo(0, y) } }) {
            pideArchivo(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), CANCIONES)
        }
        tipos = PantallaTipos(this, { ve(VIVO, it) }, { val y = rollo.scrollY; arma(); rollo.post { rollo.scrollTo(0, y) } }, { para -> fotoPara = para; pideFoto() }) { ve(SONIDOS); regalos.abre(TipoLive.HINCHAS) { ve(VIVO, "hinchas") } }
        venta = PantallaVenta(this, { ve(VIVO, it) }, { val y = rollo.scrollY; arma(); rollo.post { rollo.scrollTo(0, y) } }) { para ->
            fotoPara = para
            pideFoto()
        }
        juegos = PantallaJuegos(this, { edita(it, false) }, { val y = rollo.scrollY; val aqui = it == dentro; ve(cual, it); if (aqui) rollo.post { rollo.scrollTo(0, y) } }, { rockola.ajustes(it) }, { tipos.ajustes(it) }) {
            val hoy = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
            pideArchivo(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain").putExtra(Intent.EXTRA_TITLE, "Batallas Strimea.pe $hoy.txt"), EXPORTA_BATALLAS)
        }
        val barra = todo.pon(fila().apply { background = forma(Tema.PIEZA, 0); setPadding(dp(8), dp(6), dp(8), dp(6)) })
        for ((k, x) in listOf(R.drawable.ic_vivo to "En vivo", R.drawable.ic_sonidos to "Sonidos", R.drawable.ic_voces to "Voces", R.drawable.ic_apps to "Más").withIndex())
            pestanas.add(barra.pon(columna().apply {
                setGravity(Gravity.CENTER)
                pon(android.widget.ImageView(context).apply { setImageResource(x.first) }, 26, 26)
                pon(letra(x.second, 12f, Tema.SUAVE, true).apply { setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 12f); maxLines = 1 }, -2, arriba = 2)
                contentDescription = x.second
                setOnClickListener { if (k == SONIDOS) regalos.empieza(); ve(k) }
            }, 0, 58, 1f, izquierda = if (k > 0) 4 else 0))
        setContentView(todo)
        cual = b?.getInt("cual") ?: VIVO
        dentro = b?.getString("dentro").orEmpty()
        fotoPara = b?.getString("fotoPara").orEmpty()
        if (b != null || !va(intent)) arma()
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); if (this::rollo.isInitialized) va(i) }

    /** Abre la parte que se pidió desde la ventana flotante. */
    private fun va(i: Intent?): Boolean {
        when (i?.getStringExtra(IR)) {
            CUENTA -> ve(VIVO)
            else -> return false
        }
        return true
    }

    override fun onPause() { alFrente = false; super.onPause() }

    override fun onSaveInstanceState(b: Bundle) { super.onSaveInstanceState(b); b.putInt("cual", cual); b.putString("dentro", dentro); b.putString("fotoPara", fotoPara) }

    private fun pideFoto() = pideArchivo(if (android.os.Build.VERSION.SDK_INT >= 33) Intent("android.provider.action.PICK_IMAGES").setType("image/*") else Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), FOTO)
    private lateinit var tipos: PantallaTipos
    /** Se ven todos los tipos de live, no solo los que usas. */
    private var verTipos = false
    private lateinit var venta: PantallaVenta
    /** De qué es la foto que se está eligiendo: el logo o un producto. */
    private var fotoPara = ""
    private lateinit var rockola: PantallaRockola
    private fun vuelve() { ve(cual, if (dentro == "producto" || dentro == "varios") "catalogo" else if (dentro == "cierre") "pedidos" else "") }
    private fun ve(seccion: Int, pantalla: String = "") { if (dentro == "producto" || dentro == "varios") venta.guardaAlSalir(); cual = seccion; dentro = pantalla; editando = false; escondeTeclado(); arma() }

    @Deprecated("Android antiguo")
    override fun onBackPressed() {
        if (cual == SONIDOS && regalos.atras()) return
        if (dentro.isNotEmpty()) vuelve() else if (cual != VIVO) ve(VIVO) else @Suppress("DEPRECATION") super.onBackPressed()
    }

    override fun onDestroy() { if (this::regalos.isInitialized) regalos.cierra(); super.onDestroy() }

    private fun abreRegalo(r: Regalo, t: TipoLive) {
        startActivity(Intent(this, RegaloActivity::class.java).putExtra("id", r.id).putExtra("nombre", r.nombre).putExtra("monedas", r.monedas).putExtra("imagen", r.imagen).putExtra("tipo", t.numero))
    }

    private fun edita(r: Regalo, elige: Boolean, t: TipoLive = TipoLive.CLASICO) {
        startActivity(Intent(this, SonidoActivity::class.java).putExtra("id", r.id).putExtra("nombre", r.nombre)
            .putExtra("monedas", r.monedas).putExtra("imagen", r.imagen).putExtra("elige", elige).putExtra("tipo", t.numero))
    }

    override fun onStart() { super.onStart(); Motor.oye(refresca) }
    override fun onStop() { Motor.deja(refresca); super.onStop() }

    override fun onResume() {
        super.onResume()
        alFrente = true
        // Al volver de Ajustes, puede haber cambiado el permiso, la batería o las voces instaladas.
        val libre = Cuidado.libre(this)
        if (dentro == "lectura" && libre != eraLibre) { val y = rollo.scrollY; arma(); rollo.post { rollo.scrollTo(0, y) } }
        eraLibre = libre
        if (faltaVoz()) Motor.lector.sistema.arranca()
        if (Motor.encendido) ServicioFlotante.enciende(this)
        regalos.olvida()
        // Al volver del editor de audio, se muestra el título nuevo.
        if (dentro == "efectos") { val y = rollo.scrollY; arma(); rollo.post { rollo.scrollTo(0, y) } }
        pinta()
    }

    private fun arma() {
        for ((i, t) in pestanas.withIndex()) {
            val activa = i == cual
            t.isSelected = activa
            val color = if (activa) Tema.SOBRE_MENTA else Tema.SUAVE
            (t.getChildAt(0) as? android.widget.ImageView)?.imageTintList = ColorStateList.valueOf(color)
            (t.getChildAt(1) as? TextView)?.setTextColor(color)
            t.background = toque(if (activa) forma(Tema.MENTA, dp(18)) else null, dp(18))
        }
        titulo()
        cuerpo.removeAllViews()
        estado = null; detalle = null; foto = null; campo = null; sinAbrir = null; bateria = null; comoBateria = ""; acciones = null; permiso = null; sinVoz = null; aviso = null; chat = null; informe = null
        pideCuenta = null; apodo = null; ficha = null; pasa = null
        pintada = -1; botones = ""; tablero = null; visto = ""
        estadoVoz = comoVoz()
        val lista = cual == SONIDOS && dentro.isEmpty()
        rollo.muestra(!lista)
        regalos.vista.muestra(lista)
        when {
            dentro == "resumen" -> informes()
            dentro == "lectura" -> filtros()
            dentro == "perfil" -> perfil()
            dentro == "privacidad" -> privacidad()
            dentro in PantallaVenta.PANTALLAS -> venta.arma(cuerpo, dentro)
            dentro in PantallaRockola.PANTALLAS -> rockola.arma(cuerpo, dentro)
            dentro in PantallaTipos.PANTALLAS -> tipos.arma(cuerpo, dentro)
            dentro.isNotEmpty() -> juegos.arma(cuerpo, dentro)
            cual == VIVO -> live()
            cual == SONIDOS -> Motor.catalogo.actualiza()
            cual == VOCES -> voces()
            else -> mas()
        }
        rollo.scrollTo(0, 0)
        pinta()
    }

    private fun titulo() {
        cabeza.removeAllViews()
        if (dentro.isNotEmpty()) {
            cabeza.pon(icono(R.drawable.ic_volver, "Volver") { vuelve() }, 44, 44)
            val n = PantallaVenta.PANTALLAS[dentro] ?: PantallaRockola.PANTALLAS[dentro] ?: PantallaTipos.PANTALLAS[dentro] ?: if (dentro == "tipo") Motor.ajustes.tipoLive.nombre else MENU.firstOrNull { it.clave == dentro }?.nombre.orEmpty()
            cabeza.pon(letra(n, 22f, Tema.TEXTO, true), 0, -2, 1f, izquierda = 6)
        } else cabeza.pon(letra(listOf(getString(R.string.app_name), "Botonera", "Voces", "Más")[cual], 26f, Tema.TEXTO, true), 0, -2, 1f)
    }

    // ---------- Más ----------

    private fun mas() {
        for ((grupo, cosas) in MENU.groupBy { it.grupo }) {
            cuerpo.pon(letra(grupo, 14f, Tema.SUAVE, true), arriba = if (cuerpo.childCount == 0) 0 else 18)
            cuerpo.rejilla(cosas.map { x -> ficha(x.dibujo, x.nombre, x.color, 68) { ve(MAS, x.clave) } }, 3, 8, 6)
        }
        cuerpo.pon(letra("Strimea.pe ${Informe.VERSION}", 13f, Tema.SUAVE).apply { gravity = Gravity.CENTER }, arriba = 24)
    }

    private class Cosa(val grupo: String, val clave: String, val nombre: String, val dibujo: Int, val color: Int)

    // ---------- Live ----------

    private fun live() {
        val a = Motor.ajustes
        if (Informe.texto() != null) informe = cuerpo.pon(avisoError())
        val nueva = puerta.descarga
        if (nueva.isNotEmpty()) cuerpo.pon(tarjeta().apply {
            pon(letra("Hay una versión nueva", 17f, Tema.TEXTO, true))
            pon(letra("Instálala encima de esta. Conservas tus audios y no vuelve a pedir el PIN.", 14f, Tema.SUAVE), arriba = 4)
            pon(boton("Descargar", true) { abreEnlace(nueva) }, arriba = 12)
        }, arriba = if (informe != null) 12 else 0)
        val t = cuerpo.pon(tarjeta(), arriba = if (informe != null || nueva.isNotEmpty()) 12 else 0)
        // Conectado: la foto, cómo va y un botón para parar. Sin conectar: solo el usuario y un botón.
        val f = t.pon(fila())
        ficha = f
        foto = f.pon(Foto(this), 54, 54)
        val textos = f.pon(columna(), 0, -2, 1f, izquierda = 12)
        estado = textos.pon(letra("", 17f, Tema.TEXTO, true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
        detalle = textos.pon(letra("", 14f, Tema.SUAVE).apply { maxLines = 3 }, arriba = 2)
        f.pon(icono(R.drawable.ic_editar, "Cambiar de cuenta", Tema.SUAVE) { editando = !editando; pinta() }, 44, 48)
        f.pon(icono(R.drawable.ic_parar, "Desconectar", Tema.ROJO) { Motor.para() }.apply { background = toque(forma(Tema.PIEZA_ALTA, dp(24)), dp(24)) }, 48, 48, izquierda = 2)
        // El sorteo, el turno o lo próximo del cronómetro: arriba, para verlo sin bajar.
        pasa = t.pon(letra("", 15f, a.tipoLive.color, true).apply { muestra(false) }, arriba = 10)
        val pide = t.pon(columna())
        pideCuenta = pide
        val campo = pide.pon(campoTexto(a.usuario, "@usuario de TikTok") { a.usuario = TikTokLive.limpiaUsuario(it); pinta() }, arriba = 2)
        campo.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_VARIATION_URI
        campo.imeOptions = EditorInfo.IME_ACTION_GO
        campo.setOnEditorActionListener { _, _, _ -> if (otroLive()) conecta() else escondeTeclado(); true }
        this.campo = campo
        pide.pon(letra("¿Cómo quieres que te llamen?", 15f, Tema.SUAVE), arriba = 12)
        apodo = pide.pon(campoTexto(a.apodo, "") { a.apodo = it.take(40) }.apply { setSingleLine(true); contentDescription = "Cómo quieres que te llamen"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS }, arriba = 6)
        acciones = pide.pon(boton("Conectar", true) { conecta() }, arriba = 10)
        aviso = t.pon(letra("Preparando las voces. La primera vez tarda un poco.", 14f, Tema.AMBAR), arriba = 8)

        tipoDeLive()

        permiso = cuerpo.pon(tarjeta().apply {
            pon(letra("Muéstralo encima de TikTok", 17f, Tema.TEXTO, true))
            pon(letra("Activa el permiso para que la burbuja aparezca sobre otras apps. Sin él, la voz funciona igual, pero no verás la burbuja.", 14f, Tema.SUAVE), arriba = 6)
            pon(boton("Dar permiso") {
                abre(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")), Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
            }, arriba = 12)
        }, arriba = 12)

        sinAbrir = cuerpo.pon(tarjeta().apply {
            pon(letra("Vuelve aquí desde la ventana flotante", 17f, Tema.TEXTO, true))
            pon(letra("Tu celular bloqueó el botón Abrir app. En los permisos de la app, activa «Abrir ventanas nuevas mientras se ejecuta en segundo plano». El nombre puede variar un poco.", 14f, Tema.SUAVE), arriba = 6)
            pon(boton("Abrir permisos") {
                abre(Intent("miui.intent.action.APP_PERM_EDITOR").setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity").putExtra("extra_pkgname", packageName),
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }, arriba = 12)
            pon(boton("Ahora no") { a.noAbre = false; this@MainActivity.pinta() }, arriba = 8)
        }, arriba = 12)

        bateria = cuerpo.pon(tarjeta(), arriba = 12)

        sinVoz = cuerpo.pon(avisoVoces(), arriba = 12)

        chat = cuerpo.pon(columna(), arriba = 4)
    }

    /** Un toque y cambian los cronómetros, los botones de la ventana flotante y los sonidos. */
    private fun tipoDeLive() {
        val t = Motor.ajustes.tipoLive
        // Se ven los que más usas; los demás, con un toque.
        val todos = TipoLive.values().toList()
        val cerca = (listOf(t) + Motor.ajustes.tiposUsados + listOf(TipoLive.HINCHAS, TipoLive.CLASICO, TipoLive.BATALLA, TipoLive.VENTA, TipoLive.ROCKOLA, TipoLive.KARAOKE)).distinct().take(6)
        val dibujos = (if (verTipos) todos else todos.filter { it in cerca }).map { x -> tarjetaTipo(x, x == t, 92, 15f) { if (x != t) { Motor.ponTipo(x); val y = rollo.scrollY; arma(); rollo.post { rollo.scrollTo(0, y) } } } }
        // En pleno live se usan los botones, no se cambia de tipo: van primero.
        val vivo = Motor.encendido
        val c = tarjeta()
        // En todos los tipos de live, el mismo acceso y en el mismo sitio.
        fun regalos() = cuerpo.pon(fila().apply {
            background = toque(forma(Tema.PIEZA, dp(20)), dp(20)); setPadding(dp(16), dp(12), dp(12), dp(12))
            pon(android.widget.ImageView(context).apply { setImageResource(R.drawable.ic_sorteo); imageTintList = ColorStateList.valueOf(t.color) }, 30, 30)
            val x = pon(columna(), 0, -2, 1f, izquierda = 14)
            x.pon(letra("Sonido por regalo", 17f, Tema.TEXTO, true))
            x.pon(letra("Avanzado: elige qué suena con cada regalo de TikTok", 14f, Tema.SUAVE), arriba = 2)
            contentDescription = "Sonido por regalo"
            setOnClickListener { val y = rollo.scrollY; ve(SONIDOS); this@MainActivity.regalos.abre(t) { ve(VIVO); rollo.post { rollo.scrollTo(0, y) } } }
        }, arriba = 12)
        if (vivo) { cuerpo.pon(c, arriba = 14); regalos() }
        cuerpo.rejilla(dibujos, 2, 10, 14)
        cuerpo.pon(boton(if (verTipos) "Ver menos" else "Ver los ${todos.size} tipos de live") { verTipos = !verTipos; val y = rollo.scrollY; arma(); rollo.post { rollo.scrollTo(0, y) } }, arriba = 10)
        if (!vivo) { regalos(); cuerpo.pon(c, arriba = 12) }
        accesosDe = cuentaVentas()
        if (t == TipoLive.VENTA) { venta.principal(c); return }
        if (t == TipoLive.ROCKOLA) { rockola.principal(c); return }
        if (t in PantallaTipos.TIPOS) { this.tipos.principal(c); return }
        val cosas = t.acciones.map { x -> ficha(x.dibujo, x.nombre, t.color) { Motor.lanza(x).let { e -> if (e != null) aviso(e) } } } +
            ficha(R.drawable.ic_ajustes, "Ajustar", Tema.SUAVE) { ve(VIVO, "tipo") }
        c.rejilla(cosas, if (cosas.size > 4) 5 else 4, 4, 0)
    }

    private var accesosDe = ""
    private fun cuentaVentas() = Motor.ajustes.tipoLive.name + if (Motor.ajustes.tipoLive == TipoLive.ROCKOLA) rockola.clave() else if (Motor.ajustes.tipoLive in PantallaTipos.TIPOS) tipos.clave() else if (Motor.ajustes.tipoLive != TipoLive.VENTA) "${Motor.encendido}" else "${Motor.tienda.pedidos.count { !it.entregado }}:${Motor.tienda.dudas.size}:${Motor.encendido}"

    /** Aparece la primera vez que se lee un live, y de nuevo si el celular llegó a cortar una lectura. */
    private fun pintaBateria() {
        val t = bateria ?: return
        val a = Motor.ajustes
        val libre = Cuidado.libre(this)
        val hace = a.corte || (!libre && !a.sinConsejo && a.ultimaSala.isNotEmpty())
        val como = "$hace ${a.corte} $libre"
        if (como == comoBateria) return
        comoBateria = como
        t.muestra(hace)
        t.removeAllViews()
        if (!hace) return
        t.pon(letra(if (a.corte) "Tu celular cortó la lectura" else "Que no se corte en pleno live", 17f, Tema.TEXTO, true))
        Cuidado.pinta(this, t)
        t.pon(boton(if (libre) "Listo" else "Ahora no") { a.corte = false; a.sinConsejo = true; this@MainActivity.pinta() }, arriba = 8)
    }

    private fun avisoVoces() = tarjeta().apply {
        pon(letra("Falta la voz en español", 17f, Tema.TEXTO, true))
        pon(letra("Instala las voces en español de tu celular. Son gratis. Al volver, la app las reconoce sola.", 14f, Tema.SUAVE), arriba = 6)
        pon(boton("Instalar voces") { instalaVoces() }, arriba = 12)
    }

    private fun avisoError(): View {
        val c = tarjeta()
        c.pon(letra("La app se cerró por un error", 17f, Tema.TEXTO, true))
        c.pon(letra("Comparte el informe para poder corregirlo. Incluye el modelo de tu celular y el error, nada de tus cuentas.", 14f, Tema.SUAVE), arriba = 6)
        c.pon(boton("Compartir informe") {
            val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, Informe.texto().orEmpty())
            abre(Intent.createChooser(i, "Compartir informe"))
        }, arriba = 12)
        c.pon(boton("Descartar") { Informe.borra(); c.quita() }, arriba = 8)
        return c
    }

    private fun instalaVoces() = abre(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA), Intent("com.android.settings.TTS_SETTINGS"))

    private fun abre(vararg i: Intent) {
        for (x in i) try { startActivity(x); return } catch (_: Exception) {}
        aviso("Tu celular no permite abrirlo desde aquí. Búscalo en Ajustes.")
    }

    private fun conecta() {
        escondeTeclado()
        if (Motor.ajustes.usuario.isEmpty()) { aviso("Escribe un usuario de TikTok"); return }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(AVISOS) != 0) requestPermissions(arrayOf(AVISOS), 1)
        editando = false
        Motor.conecta()
        ServicioFlotante.enciende(this)
    }

    /** Hay un usuario escrito que no es el que ya se está leyendo. */
    private fun otroLive() = !Motor.encendido || (Motor.ajustes.usuario.isNotEmpty() && !Motor.ajustes.usuario.equals(Motor.cuenta, true))

    private fun comoVoz() = Motor.lector.let { "${it.natural.estado} ${it.sistema.estado}" }
    private fun faltaVoz() = Motor.lector.let { l ->
        !(Motor.ajustes.vozNatural && l.natural.estado != VozNatural.Estado.FALLO) &&
            (l.sistema.estado == VozSistema.Estado.SIN_ESPANOL || l.sistema.estado == VozSistema.Estado.SIN_MOTOR)
    }

    private fun pinta() {
        val l = Motor.lector
        if (dentro == "resumen") { pintaTablero(); return }
        if (dentro in PantallaVenta.PANTALLAS) { venta.pinta(dentro); return }
        if (dentro in PantallaRockola.PANTALLAS) { rockola.pinta(); return }
        if (dentro in PantallaTipos.PANTALLAS) { tipos.pinta(dentro); return }
        if (dentro.isNotEmpty()) { juegos.pinta(); return }
        if (cual == VOCES) { if (estadoVoz != comoVoz()) arma(); return }
        if (cual == SONIDOS) { regalos.refresca(); return }
        if (cual != VIVO) return
        // Llegó un pedido o una pregunta: se actualizan los números de los botones.
        if (accesosDe != cuentaVentas()) { accesosDe = cuentaVentas(); val y = rollo.scrollY; arma(); rollo.post { rollo.scrollTo(0, y) }; return }
        tipos.pintaVivo()
        val color = Motor.color()
        foto?.apply { pon(Motor.cuenta, Motor.cuenta, Motor.foto); aro(color) }
        sinAbrir?.muestra(Motor.ajustes.noAbre)
        pintaBateria()
        ficha?.muestra(Motor.encendido)
        estado?.text = "@${Motor.cuenta}"
        val gente = Motor.viendo()
        detalle?.text = if (Motor.fase == Fase.EN_VIVO && gente >= 0) "${Numeros.cifra(gente)} viendo · ${Motor.comoVa().removeSuffix(" el chat")}" else if (Motor.fase == Fase.EN_VIVO) Motor.comoVa() else Motor.detalle
        detalle?.setTextColor(color)
        permiso?.muestra(!Settings.canDrawOverlays(this))
        sinVoz?.muestra(faltaVoz())
        aviso?.muestra(Motor.ajustes.vozNatural && l.natural.estado == VozNatural.Estado.PREPARANDO)
        // Si escribes otro usuario mientras escuchas un live, vuelve a aparecer el botón para conectarte.
        pideCuenta?.muestra(!Motor.encendido || editando)
        acciones?.muestra(otroLive())
        // Vacío: el nombre que ya muestra en TikTok, si la app lo conoce.
        apodo?.apply { val n = Motor.ajustes.nombreDe(Motor.ajustes.usuario); hint = if (n.isEmpty()) "Vacío: tu nombre de TikTok" else n }
        pasa?.apply { val x = if (Motor.encendido) Motor.animador.estado(System.currentTimeMillis()) else ""; text = x; muestra(x.isNotEmpty()) }
        val c = chat ?: return
        if (pintada != Motor.version) {
            pintada = Motor.version
            c.removeAllViews()
            if (Motor.lineas.isNotEmpty()) c.pon(letra("Toca un mensaje para repetirlo. Mantenlo presionado para silenciar a esa persona.", 13f, Tema.SUAVE), arriba = 10)
            for (m in Motor.lineas.toList().asReversed().take(30)) c.pon(FilaChat(this, m, 15f), arriba = 2)
        }
    }

    // ---------- Voces ----------

    private fun voces() {
        val a = Motor.ajustes
        val l = Motor.lector
        val t = cuerpo.pon(tarjeta())
        if (a.vozNatural && l.natural.estado == VozNatural.Estado.PREPARANDO) t.pon(letra("Preparando las voces. La primera vez tarda un poco.", 14f, Tema.AMBAR))
        if (a.vozNatural && l.natural.estado == VozNatural.Estado.FALLO) {
            t.pon(letra("${l.natural.motivo} Mientras tanto se usan las de tu celular.", 14f, Tema.AMBAR))
            t.pon(boton("Volver a intentar") { l.enciende(); arma() }, arriba = 10)
        }
        if (l.usaNatural() && l.natural.costo > 1) t.pon(letra("Tu celular genera estas voces más lento que el chat. Si se atrasa mucho, abajo puedes usar las propias del celular.", 14f, Tema.AMBAR))
        val f = t.pon(fila())
        f.pon(letra("Emoción", 16f), 0, -2, 1f)
        f.pon(icono(R.drawable.ic_leer, "Escuchar la emoción", Tema.MENTA) { val x = EJEMPLOS[ejemplo++ % EJEMPLOS.size]; l.pruebaEmocion(x.first, x.second) }, 48, 48)
        t.pon(elige(listOf(0 to "Nada", 1 to "Normal", 2 to "Mucha"), { a.expresion }) { a.expresion = it }, arriba = 2)
        t.pon(deslizador("Velocidad", 70, 160, a.velocidad, { "%.2f".format(it / 100f) + "×" }) { a.velocidad = it }, arriba = 16)
        t.pon(deslizador("Volumen", 10, 100, a.volumen, { "$it %" }) { a.volumen = it }, arriba = 8)
        t.pon(interruptor("Una voz distinta por persona", null, a.vozPorPersona) { a.vozPorPersona = it })
        if (a.vozNatural && l.natural.estado != VozNatural.Estado.FALLO) {
            if (l.usaNatural()) {
                cuerpo.pon(letra("Toca una voz para usarla o quitarla.", 14f, Tema.SUAVE), arriba = 16)
                cuerpo.rejilla(VozNatural.NOMBRES.indices.map { voz(it) }, 2, 8, 8)
            }
        } else delCelular()
        cuerpo.pon(interruptor("Usar las voces propias del celular", "Suenan más robóticas, pero gastan menos.", !a.vozNatural) { a.vozNatural = !it; l.enciende(); arma() }, arriba = 16)
    }

    private var ejemplo = 0

    /** Una voz: tocarla la usa o la quita, y el triángulo la deja oír. */
    private fun voz(i: Int): View {
        val a = Motor.ajustes
        val f = fila()
        val color = Tema.persona(VozNatural.NOMBRES[i])
        val nombre = letra(VozNatural.NOMBRES[i], 16f, Tema.TEXTO, true)
        fun marca() {
            val si = i.toString() !in a.naturalesApagadas
            f.background = toque(forma(if (si) Tema.PIEZA_ALTA else Tema.FONDO, dp(18), if (si) color else Tema.PIEZA_ALTA, dp(2)), dp(18))
            nombre.setTextColor(if (si) Tema.TEXTO else Tema.SUAVE)
            f.contentDescription = VozNatural.NOMBRES[i] + if (si) ", en uso" else ", apagada"
        }
        f.setPadding(dp(4), dp(4), dp(10), dp(4))
        f.pon(icono(R.drawable.ic_leer, "Escuchar ${VozNatural.NOMBRES[i]}", color) { Motor.lector.pruebaNatural(i) }, 48, 48)
        f.pon(nombre, 0, -2, 1f, izquierda = 2)
        f.setOnClickListener {
            val k = i.toString()
            val quedan = VozNatural.NOMBRES.indices.count { it.toString() !in a.naturalesApagadas }
            if (k in a.naturalesApagadas) a.naturalesApagadas = a.naturalesApagadas - k else if (quedan > 1) a.naturalesApagadas = a.naturalesApagadas + k else aviso("Deja al menos una voz")
            marca()
        }
        marca()
        return f
    }

    private fun delCelular() {
        val a = Motor.ajustes
        val s = Motor.lector.sistema
        if (s.estado == VozSistema.Estado.CARGANDO) { cuerpo.pon(letra("Buscando las voces de tu celular", 14f, Tema.SUAVE), arriba = 20); return }
        if (s.estado != VozSistema.Estado.LISTO) { cuerpo.pon(avisoVoces(), arriba = 12); return }
        cuerpo.pon(letra("Voces de tu celular", 17f, Tema.TEXTO, true), arriba = 20)
        if (s.voces.isEmpty()) {
            cuerpo.pon(letra("Tu celular usa una sola voz y no muestra una lista. Para distinguir a cada persona se cambia el tono.", 14f, Tema.SUAVE), arriba = 4)
            cuerpo.pon(boton("Escuchar") { Motor.lector.pruebaSistema(null) }, arriba = 12)
        } else {
            val v = cuerpo.pon(tarjeta(), arriba = 8)
            for (voz in s.voces) filaVoz(v, s.nombre(voz), voz.name !in a.vocesApagadas, { Motor.lector.pruebaSistema(voz) }) { si ->
                a.vocesApagadas = if (si) a.vocesApagadas - voz.name else a.vocesApagadas + voz.name
            }
        }
        cuerpo.pon(boton("Instalar más voces") { instalaVoces() }, arriba = 12)
    }

    private fun filaVoz(v: LinearLayout, nombre: String, encendida: Boolean, escucha: () -> Unit, alCambiar: (Boolean) -> Unit) {
        val f = v.pon(fila())
        f.pon(icono(R.drawable.ic_leer, "Escuchar $nombre", Tema.MENTA) { escucha() }, 48, 48)
        f.pon(interruptor(nombre, null, encendida) { alCambiar(it) }, 0, -2, 1f, izquierda = 4)
    }

    // ---------- Informes ----------

    private fun informes() {
        val a = Motor.ajustes
        tablero = cuerpo.pon(columna())
        val t = cuerpo.pon(tarjeta(), arriba = 14)
        t.pon(interruptor("Decir informes sola", "Tu público también los oye. Si lo apagas, mira el resumen con el botón Resumen de la ventana flotante.", a.informes) { a.informes = it })
        t.pon(interruptor("Decir regalos y monedas en voz alta", "Apagado, solo los ves tú en la pantalla.", a.vozMonedas) { a.vozMonedas = it })
        t.pon(letra("Cada cuántos minutos", 16f), arriba = 12)
        val f = t.pon(fila(), arriba = 8)
        val opciones = ArrayList<TextView>()
        fun marca() { for (o in opciones) { val si = o.tag == a.cadaMin; o.isSelected = si; o.setTextColor(if (si) Tema.SOBRE_MENTA else Tema.TEXTO)
            o.background = toque(forma(if (si) Tema.MENTA else Tema.PIEZA_ALTA, dp(14)), dp(14)) } }
        for ((i, m) in listOf(5, 10, 15, 20, 30).withIndex()) opciones.add(f.pon(letra("$m", 16f, Tema.TEXTO, true).apply {
            gravity = Gravity.CENTER; tag = m; contentDescription = "Cada $m minutos"
            setOnClickListener { a.cadaMin = m; Motor.reprograma(); marca() }
        }, 0, 48, 1f, izquierda = if (i > 0) 6 else 0))
        marca()
        t.pon(interruptor("Avisar logros al momento", "Por ejemplo, al llegar a 100 personas viéndote.", a.logros) { a.logros = it }, arriba = 8)
        val voz = t.pon(boton("Voz: ${VozNatural.NOMBRES[a.vozInforme]}") {}, arriba = 10)
        voz.setOnClickListener {
            AlertDialog.Builder(this).setTitle("Voz de los informes")
                .setSingleChoiceItems(VozNatural.NOMBRES.toTypedArray(), a.vozInforme) { d, i ->
                    a.vozInforme = i; voz.text = "Voz: ${VozNatural.NOMBRES[i]}"; if (Motor.lector.usaNatural()) Motor.lector.pruebaNatural(i); d.dismiss()
                }.show()
        }
        t.pon(boton("Dar un informe ahora", true) { if (!Motor.informaYa()) aviso("Primero conéctate a un live") }, arriba = 10)

        val q = cuerpo.pon(tarjeta(), arriba = 12)
        q.pon(letra("Qué incluye", 17f, Tema.TEXTO, true))
        for ((clave, nombre, nota) in listOf(
            Triple("publico", "Público y tiempo", "Cuántos te ven, cuántos se unieron y cuánto llevas"),
            Triple("comunidad", "Seguidores y compartidos", "Nuevos seguidores y quién más comparte"),
            Triple("taps", "Taps", "Total y quién más da"),
            Triple("comentarios", "Comentarios", "Quién más participa"),
            Triple("regalos", "Regalos", "Solo si activaste decir regalos y monedas")))
            q.pon(interruptor(nombre, nota, clave !in a.informeSin) { si -> a.informeSin = if (si) a.informeSin - clave else a.informeSin + clave }, arriba = 6)

    }

    private fun pintaTablero() {
        val c = tablero ?: return
        val d = Motor.datos
        if (d == null) { if (visto != "-") { visto = "-"; c.removeAllViews(); c.pon(letra("Aparecerán cuando te conectes a un live.", 14f, Tema.SUAVE)) }; return }
        val n = { x: Long -> Numeros.cifra(x) }
        val datos = listOf("Viéndote ahora" to n(d.viendo), "Punto más alto" to n(d.pico),
            "Se han unido" to n(if (d.pasaron > 0) d.pasaron else d.entraron.size.toLong()), "Nuevos seguidores" to n(d.siguieron.size.toLong()),
            "Taps" to n(d.taps), "Compartidos" to n(d.compartidas), "Comentarios" to n(d.comentarios), "Monedas" to n(d.monedas))
        val listas = listOf("Más taps" to d.porTaps, "Más comentarios" to d.porComentar, "Más compartidos" to d.porCompartir, "Más monedas" to d.porRegalar)
            .map { (t, m) -> t to d.primeros(m, 3) }.filter { it.second.isNotEmpty() }
        val firma = datos.toString() + listas.map { (t, l) -> t + l.map { it.nombre + it.cuanto } }
        if (firma == visto) return
        visto = firma
        c.removeAllViews()
        c.pon(letra("@${d.cuenta}" + if (d.llegoTarde) ". Los seguidores, compartidos y rankings cuentan desde que se conectó la app." else "", 13f, Tema.SUAVE))
        for (par in datos.chunked(2)) {
            val f = c.pon(fila(), arriba = 8)
            for ((i, x) in par.withIndex()) f.pon(columna(14).apply {
                background = forma(Tema.PIEZA, dp(16))
                pon(letra(x.second, 22f, Tema.TEXTO, true)); pon(letra(x.first, 13f, Tema.SUAVE), arriba = 2)
            }, 0, -2, 1f, izquierda = if (i > 0) 8 else 0)
        }
        for ((t, l) in listas) {
            val k = c.pon(tarjeta(), arriba = 8)
            k.pon(letra(t, 16f, Tema.TEXTO, true))
            for ((i, x) in l.withIndex()) {
                val f = k.pon(fila(), arriba = 6)
                f.pon(letra("${i + 1}. ${x.nombre}", 15f, Tema.persona(x.usuario)).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, 0, -2, 1f)
                f.pon(letra(n(x.cuanto), 15f), -2, izquierda = 12)
            }
        }
    }

    // ---------- Perfil ----------

    private fun privacidad() {
        val t = cuerpo.pon(tarjeta(), arriba = 12)
        t.pon(letra("Los comentarios se leen en tu celular y no se guardan.", 14f, Tema.SUAVE), arriba = 4)
        t.pon(boton("Ver qué pasa con los datos") { Privacidad.muestra(this) }, arriba = 12)
    }

    private fun perfil() {
        val t = cuerpo.pon(tarjeta(), arriba = 12)
        t.pon(letra("Al actualizar la app no pierdes nada. Exporta tu perfil si vas a cambiar de celular o a desinstalarla: guarda tus ajustes y los audios de los regalos.", 14f, Tema.SUAVE), arriba = 4)
        t.pon(boton("Exportar mi perfil") { creaZip("Perfil Strimea.pe", EXPORTA) }, arriba = 12)
        t.pon(boton("Recuperar un perfil") {
            pideArchivo(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed")), IMPORTA)
        }, arriba = 8)
        if (puerta.equipo.isNotEmpty()) cuerpo.pon(boton("Unirme al equipo en TikTok") { abreEnlace(puerta.equipo) }, arriba = 12)
        cuerpo.pon(letra("Versión ${Informe.VERSION}. ${Privacidad.CREDITO}", 13f, Tema.SUAVE), arriba = 16)
        cuerpo.pon(letra("Ver la licencia de las voces", 13f, Tema.MENTA).apply {
            minHeight = dp(48); gravity = Gravity.CENTER_VERTICAL; setOnClickListener { abreEnlace(Privacidad.LICENCIA) } })
    }

    private fun creaZip(nombre: String, cual: Int) {
        val hoy = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        pideArchivo(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip")
            .putExtra(Intent.EXTRA_TITLE, "$nombre $hoy.zip"), cual)
    }

    /** Copia las canciones elegidas a la app, para que sigan ahí aunque se borre o se mueva el archivo. */
    private fun copiaCanciones(l: List<android.net.Uri>) {
        val caben = l.take(Rockola.TOPE - Motor.rockola.canciones.size)
        if (caben.isEmpty()) { aviso("Ya tienes ${Rockola.TOPE} canciones"); return }
        var malas = 0
        fun va(t: String) { rockola.copiando = t; if (!isDestroyed && dentro in PantallaRockola.PANTALLAS) rockola.pinta() }
        ve(VIVO, "canciones"); va("Copiando ${caben.size} ${if (caben.size == 1) "canción" else "canciones"}")
        Puerta.aparte({
            for ((i, u) in caben.withIndex()) {
                runOnUiThread { va("Copiando ${i + 1} de ${caben.size}") }
                val f = java.io.File(filesDir, "cancion_$i.tmp")
                try {
                    var archivo = ""
                    contentResolver.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) archivo = it.getString(0).orEmpty() }
                    (contentResolver.openInputStream(u) ?: throw java.io.IOException()).use { x -> f.outputStream().use { x.copyTo(it) } }
                    val m = android.media.MediaMetadataRetriever()
                    m.setDataSource(f.path)
                    fun dato(k: Int) = m.extractMetadata(k)?.trim().orEmpty()
                    val ms = dato(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION).toIntOrNull() ?: 0
                    val tiene = dato(android.media.MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
                    val propio = listOf(dato(android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST), dato(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE)).filter { it.isNotEmpty() && !it.startsWith("<") }
                    m.release()
                    if (ms < 1000 || !tiene) { malas++; f.delete(); continue }
                    val nombre = Rockola.titulo(archivo).ifEmpty { propio.joinToString(" - ") }
                    // Se espera a que quede en la lista antes de seguir: así conservan el orden en que se eligieron.
                    val listo = java.util.concurrent.CountDownLatch(1)
                    runOnUiThread { try { Motor.agregaCancion(f, nombre, ms) } finally { listo.countDown() } }
                    listo.await()
                } catch (_: Exception) { malas++; f.delete() }
            }
        }, "No se pudieron copiar. Revisa si queda espacio.") { e ->
            va("")
            aviso(e ?: when { malas == 0 -> if (caben.size == 1) "Canción agregada" else "${caben.size} canciones agregadas"; malas == caben.size -> "No se pudo abrir ninguna. Usa archivos MP3 o M4A."; else -> "${caben.size - malas} agregadas. $malas no se pudieron abrir." })
        }
    }

    private fun pideArchivo(i: Intent, cual: Int) { try { startActivityForResult(i, cual) } catch (_: Exception) { aviso("Tu celular no tiene un explorador de archivos") } }

    override fun onActivityResult(pedido: Int, resultado: Int, datos: Intent?) {
        super.onActivityResult(pedido, resultado, datos)
        if (pedido == CANCIONES && resultado == RESULT_OK && datos != null) {
            copiaCanciones(datos.clipData?.let { x -> (0 until x.itemCount).mapNotNull { x.getItemAt(it).uri } } ?: listOfNotNull(datos.data)); return
        }
        val u = datos?.data ?: return
        if (resultado != RESULT_OK) return
        if (pedido == FOTO) {
            val para = fotoPara; var nombre = ""
            Puerta.aparte({ nombre = FotosTienda.guarda(this, u) }, "No se pudo abrir esa foto.") { e ->
                if (e != null) aviso(e) else if (para.startsWith("insignia")) tipos.ponFoto(para.last() - '0', nombre) else venta.ponFoto(para, nombre)
                if (!isDestroyed && (dentro in PantallaVenta.PANTALLAS || dentro == "hinchas")) { val y = rollo.scrollY; arma(); rollo.post { rollo.scrollTo(0, y) } }
            }
            return
        }
        val p = Motor.perfil()
        if (pedido == EXPORTA) {
            aviso("Guardando tu perfil. Espera el aviso final.")
            Puerta.aparte({ p.exporta(contentResolver.openOutputStream(u) ?: throw Aviso("No se pudo escribir ahí.")) }, "No se pudo guardar. Revisa si queda espacio.") { aviso(it ?: "Listo, perfil guardado") }
        } else if (pedido == EXPORTA_AUDIOS) {
            regalos.exportando("Preparando tus audios. No cierres la app.", true)
            var n = 0
            Puerta.aparte({
                n = p.entregaAudios({ contentResolver.openOutputStream(u) }, { contentResolver.openInputStream(u) }) { van, son ->
                    runOnUiThread { regalos.exportando("Preparando $van de $son. No cierres la app.", true) }
                }
            }, "No se pudo guardar. Revisa si queda espacio.") {
                regalos.exportando(it ?: if (n == 1) "Listo: se guardó 1 audio. Ya puedes enviar el archivo." else "Listo: se guardaron los $n audios. Ya puedes enviar el archivo.", false, it != null)
            }
        } else if (pedido == EXPORTA_BATALLAS) {
            Puerta.aparte({ Motor.registro.exporta(contentResolver.openOutputStream(u) ?: throw Aviso("No se pudo escribir ahí.")) }, "No se pudo guardar. Revisa si queda espacio.") { aviso(it ?: "Listo, registro guardado") }
        } else if (pedido == IMPORTA) {
            aviso("Abriendo el perfil")
            var n = 0
            Puerta.aparte({ n = p.importa(contentResolver.openInputStream(u) ?: throw Aviso("No se pudo abrir ese archivo.")).audios }, "No se pudo leer ese archivo.") { e ->
                if (e == null) Motor.cambioTodo()
                aviso(e ?: if (n == 1) "Perfil recuperado, con 1 audio" else "Perfil recuperado, con $n audios")
                if (!isDestroyed) arma()
            }
        }
    }

    // ---------- Filtros ----------

    private fun filtros() {
        val a = Motor.ajustes
        val t = cuerpo.pon(tarjeta())
        t.pon(interruptor("Decir el nombre", "“Rosa dice: hola a todos”. Las respuestas con arroba siempre dicen quién le responde a quién.", a.decirNombre) { a.decirNombre = it }, arriba = 6)
        t.pon(interruptor("Agradecer regalos", "“Rosa regaló una Flor. ¡Muchas gracias!”", a.regalos) { a.regalos = it })
        t.pon(interruptor("Seguidores y compartidos", null, a.seguidores) { a.seguidores = it })
        t.pon(interruptor("Saludar a quien entra", "Puede ser mucho si tienes bastante público", a.entradas) { a.entradas = it })
        t.pon(interruptor("Solo mensajes que empiezan con !", "Útil cuando el chat va muy rápido", a.soloConSigno) { a.soloConSigno = it })
        t.pon(deslizador("Largo máximo", 40, 300, a.maximo, { "$it letras" }) { a.maximo = it }, arriba = 10)
        t.pon(deslizador("Comentarios en espera", 1, 20, a.cola, { "$it" }) { a.cola = it }, arriba = 10)
        t.pon(letra("Si llegan más, se saltan los más antiguos para que la voz no se atrase.", 13f, Tema.SUAVE))

        val v = cuerpo.pon(tarjeta(), arriba = 12)
        v.pon(letra("Durante el live", 17f, Tema.TEXTO, true))
        v.pon(interruptor("Callarse en las llamadas", "Sigue sola al colgar. No reconoce las llamadas de WhatsApp ni de otras apps.", a.callaLlamadas) { a.callaLlamadas = it }, arriba = 6)

        val e = cuerpo.pon(tarjeta(), arriba = 12)
        e.pon(letra("Que no se corte en pleno live", 17f, Tema.TEXTO, true))
        Cuidado.pinta(this, e)

        val b = cuerpo.pon(tarjeta(), arriba = 12)
        b.pon(letra("Burbuja flotante", 17f, Tema.TEXTO, true))
        b.pon(letra("Arrástrala hacia arriba para cerrar todo, o hacia abajo para ocultarla y seguir leyendo.", 14f, Tema.SUAVE), arriba = 4)
        b.pon(interruptor("Aclarar cuando no la uso", "Así no tapa el video.", a.atenuar) { a.atenuar = it }, arriba = 8)

        val g = cuerpo.pon(tarjeta(), arriba = 12)
        g.pon(letra("Palabras prohibidas", 17f, Tema.TEXTO, true))
        g.pon(interruptor("Filtro de insultos", "Trae más de cien, y también los reconoce con letras cambiadas o separadas. TikTok te hace responsable de lo que la app lea.", a.filtroFuerte) { a.filtroFuerte = it }, arriba = 6)
        g.pon(letra("Agrega las tuyas, separadas con comas. Un comentario que las tenga no se lee.", 14f, Tema.SUAVE), arriba = 8)
        g.pon(campoTexto(a.groserias, "") { a.groserias = it }.apply {
            setSingleLine(false); minLines = 3; gravity = Gravity.TOP
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }, arriba = 10)

        val s = cuerpo.pon(tarjeta(), arriba = 12)
        s.pon(letra("Personas en silencio", 17f, Tema.TEXTO, true))
        val callados = a.silenciados.sorted()
        if (callados.isEmpty()) s.pon(letra("Nadie. Mantén presionado un mensaje para silenciar a quien lo escribió.", 14f, Tema.SUAVE), arriba = 4)
        for (u in callados) {
            val f = s.pon(fila(), arriba = 4)
            f.pon(letra("@$u", 15f), 0, -2, 1f)
            f.pon(boton("Quitar") { a.silenciados = a.silenciados - u; f.quita() }, -2)
        }

        val k = cuerpo.pon(tarjeta(), arriba = 12)
        k.pon(letra("Llave de Euler Stream (opcional)", 17f, Tema.TEXTO, true))
        k.pon(letra("La app se conecta sin llave. Si te aparece “Muchas conexiones seguidas”, crea una cuenta gratis en eulerstream.com y pega aquí tu llave.", 14f, Tema.SUAVE), arriba = 4)
        k.pon(campoTexto(a.llave, "Pega tu llave") { a.llave = it.trim() }.apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }, arriba = 10)
    }

    private fun escondeTeclado() {
        currentFocus?.let { (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(it.windowToken, 0); it.clearFocus() }
    }

    companion object {
        private const val VIVO = 0
        private const val SONIDOS = 1
        private const val VOCES = 2
        private const val MAS = 3
        private fun c(t: String) = android.graphics.Color.parseColor(t)
        private val MENU = listOf(
            Cosa("Juega con tu público", "trivia", "Trivia", R.drawable.ic_trivia, c("#B07CFF")), Cosa("Juega con tu público", "votacion", "Votación", R.drawable.ic_votacion, c("#5AA9FF")), Cosa("Juega con tu público", "metas", "Metas", R.drawable.ic_metas, c("#3DE0B0")),
            Cosa("Durante el live", "respuestas", "Respuestas", R.drawable.ic_respuestas, c("#FFC83D")), Cosa("Durante el live", "lectura", "Qué se lee", R.drawable.ic_filtros, c("#4FC3E8")), Cosa("Durante el live", "efectos", "Efectos", R.drawable.ic_efectos, c("#FF8A3D")),
            Cosa("En las batallas", "batallas", "Batallas", R.drawable.ic_batalla, c("#FF4D7E")), Cosa("En las batallas", "potenciadores", "Potenciadores", R.drawable.ic_potenciador, c("#FFC83D")),
            Cosa("Tu cuenta", "resumen", "Resumen", R.drawable.ic_resumen, c("#3DE0B0")), Cosa("Tu cuenta", "perfil", "Mi perfil", R.drawable.ic_perfil, c("#B07CFF")), Cosa("Tu cuenta", "privacidad", "Privacidad", R.drawable.ic_candado, c("#A7AEC7")))

        private val EJEMPLOS = listOf(
            Emocion.NEUTRA to "Hoy vamos a conversar un rato con ustedes", Emocion.ALEGRE to "Qué bonito está tu live, muchas felicidades", Emocion.EUFORICA to "Vamos, ganamos la batalla, son los mejores",
            Emocion.TRISTE to "Hoy fue un día difícil, la extraño mucho", Emocion.TIERNA to "Te quiero mucho, un abrazo para tu mamá", Emocion.RISA to "Jajaja, no puedo más, qué risa contigo",
            Emocion.SERIA to "Llevas una hora de transmisión y treinta personas viendo", Emocion.MOLESTA to "Ya basta, eso no me gustó nada")

        private const val AVISOS = "android.permission.POST_NOTIFICATIONS"
        private const val EXPORTA = 21
        private const val IMPORTA = 22
        private const val EXPORTA_AUDIOS = 23
        private const val EXPORTA_BATALLAS = 24
        private const val CANCIONES = 25
        private const val FOTO = 26
        const val IR = "ir"
        const val CUENTA = "cuenta"
        /** La app está en pantalla. */
        var alFrente = false; private set
    }
}
