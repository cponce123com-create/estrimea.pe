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
    private val pestanas = ArrayList<TextView>()
    private var cual = 0

    // Piezas de la pestaña Live que cambian solas.
    private var estado: TextView? = null
    private var detalle: TextView? = null
    private var punto: View? = null
    private var foto: Foto? = null
    private var campo: EditText? = null
    private var sinAbrir: View? = null
    private var bateria: LinearLayout? = null
    private var comoBateria = ""
    private var eraLibre = false
    private var acciones: LinearLayout? = null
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
            if (!isDestroyed) if (bloqueada) { Motor.para(); startActivity(Intent(this, PuertaActivity::class.java)); finish() } else if (cual == 0 && puerta.descarga != antes) arma()
        }
        volumeControlStream = AudioManager.STREAM_MUSIC
        val todo = columna().apply { setBackgroundColor(Tema.FONDO); fitsSystemWindows = true }
        val cabeza = fila().apply { setPadding(dp(20), dp(16), dp(20), dp(8)) }
        val textos = columna()
        textos.pon(letra(getString(R.string.app_name), 24f, Tema.TEXTO, true))
        textos.pon(letra("Lee en voz alta los comentarios de un live", 14f, Tema.SUAVE), arriba = 2)
        cabeza.pon(textos, 0, -2, 1f)
        todo.pon(cabeza)
        val barra = fila().apply { setPadding(dp(12), dp(8), dp(12), dp(8)) }
        for ((i, n) in listOf("Live", "Voces", "Regalos", "Juegos", "Informes", "Ajustes").withIndex()) {
            // En dp y no en sp: con la letra del celular agrandada, seis nombres no caben.
            val t = letra(n, 13f, Tema.TEXTO, true).apply { setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 13f); gravity = Gravity.CENTER; maxLines = 1; setOnClickListener { cual = i; arma() } }
            pestanas.add(barra.pon(t, 0, 48, 1f, izquierda = if (i > 0) 2 else 0))
        }
        todo.pon(barra)
        cuerpo = columna().apply { setPadding(dp(16), dp(8), dp(16), dp(32)) }
        rollo = todo.pon(ScrollView(this).apply { addView(cuerpo); isFillViewport = true }, -1, 0, 1f)
        regalos = PanelRegalos(this, { edita(it, true, regalos.tipo) }, { edita(it, false, regalos.tipo) }, { creaZip("Audios Estrimea", EXPORTA_AUDIOS) })
        todo.pon(regalos.vista, -1, 0, 1f)
        juegos = PantallaJuegos(this, { edita(it, false) }) {
            val hoy = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
            pideArchivo(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain").putExtra(Intent.EXTRA_TITLE, "Batallas Estrimea $hoy.txt"), EXPORTA_BATALLAS)
        }
        setContentView(todo)
        cual = b?.getInt("cual") ?: 0
        if (b != null || !va(intent)) arma()
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); if (this::rollo.isInitialized) va(i) }

    /** Abre la parte que se pidió desde la ventana flotante. */
    private fun va(i: Intent?): Boolean {
        when (i?.getStringExtra(IR)) {
            CUENTA -> {
                cual = 0; arma()
                campo?.apply {
                    requestFocus(); selectAll()
                    postDelayed({ (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(this, 0) }, 250)
                }
            }
            AJUSTES -> { cual = 5; escondeTeclado(); arma() }
            else -> return false
        }
        return true
    }

    override fun onPause() { alFrente = false; super.onPause() }

    override fun onSaveInstanceState(b: Bundle) { super.onSaveInstanceState(b); b.putInt("cual", cual) }

    override fun onDestroy() { if (this::regalos.isInitialized) regalos.cierra(); super.onDestroy() }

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
        if (cual == 5 && libre != eraLibre) { val y = rollo.scrollY; arma(); rollo.post { rollo.scrollTo(0, y) } }
        eraLibre = libre
        if (faltaVoz()) Motor.lector.sistema.arranca()
        if (Motor.encendido) ServicioFlotante.enciende(this)
        regalos.olvida()
        // Al volver del editor de audio, se muestra el título nuevo.
        if (cual == 3) { val y = rollo.scrollY; arma(); rollo.post { rollo.scrollTo(0, y) } }
        pinta()
    }

    private fun arma() {
        for ((i, t) in pestanas.withIndex()) {
            val activa = i == cual
            t.isSelected = activa
            t.setTextColor(if (activa) Tema.TEXTO else Tema.SUAVE)
            t.background = toque(forma(if (activa) Tema.PIEZA_ALTA else Tema.FONDO, dp(14)), dp(14))
        }
        cuerpo.removeAllViews()
        estado = null; detalle = null; punto = null; foto = null; campo = null; sinAbrir = null; bateria = null; comoBateria = ""; acciones = null; permiso = null; sinVoz = null; aviso = null; chat = null; informe = null
        pintada = -1; botones = ""; tablero = null; visto = ""
        estadoVoz = comoVoz()
        rollo.muestra(cual != 2)
        regalos.vista.muestra(cual == 2)
        when (cual) { 0 -> live(); 1 -> voces(); 2 -> { escondeTeclado(); Motor.catalogo.actualiza() }; 3 -> { escondeTeclado(); juegos.arma(cuerpo) }; 4 -> informes(); else -> { filtros(); perfil(); privacidad() } }
        rollo.scrollTo(0, 0)
        pinta()
    }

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
        val f = t.pon(fila())
        punto = f.pon(View(this), 10, 10)
        foto = f.pon(Foto(this), 52, 52)
        estado = f.pon(letra("", 18f, Tema.TEXTO, true), 0, -2, 1f, izquierda = 10)
        detalle = t.pon(letra("", 14f, Tema.SUAVE), arriba = 6)
        aviso = t.pon(letra("Preparando las voces naturales. La primera vez puede tardar un poco.", 14f, Tema.AMBAR), arriba = 6)
        t.pon(letra("Usuario de TikTok", 14f, Tema.SUAVE), arriba = 16)
        val campo = t.pon(campoTexto(a.usuario, "@usuario") { a.usuario = TikTokLive.limpiaUsuario(it); pinta() }, arriba = 6)
        campo.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_VARIATION_URI
        campo.imeOptions = EditorInfo.IME_ACTION_GO
        campo.setOnEditorActionListener { _, _, _ -> if (otroLive()) conecta() else escondeTeclado(); true }
        this.campo = campo
        t.pon(letra("El tuyo o el de cualquier persona que esté en vivo ahora. También puedes pegar el enlace. No hace falta contraseña.", 13f, Tema.SUAVE), arriba = 6)
        acciones = t.pon(columna(), arriba = 16)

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
            pon(letra("Tu celular bloqueó los botones Cuenta y Ajustes. En los permisos de la app, activa «Abrir ventanas nuevas mientras se ejecuta en segundo plano». El nombre puede variar un poco.", 14f, Tema.SUAVE), arriba = 6)
            pon(boton("Abrir permisos") {
                abre(Intent("miui.intent.action.APP_PERM_EDITOR").setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity").putExtra("extra_pkgname", packageName),
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }, arriba = 12)
            pon(boton("Ahora no") { a.noAbre = false; this@MainActivity.pinta() }, arriba = 8)
        }, arriba = 12)

        bateria = cuerpo.pon(tarjeta(), arriba = 12)

        sinVoz = cuerpo.pon(avisoVoces(), arriba = 12)

        cuerpo.pon(letra("Chat", 17f, Tema.TEXTO, true), arriba = 20)
        chat = cuerpo.pon(columna(), arriba = 4)
    }

    /** Un toque y cambian los cronómetros, los botones de la ventana flotante, los retos y los audios. */
    private fun tipoDeLive() {
        val a = Motor.ajustes
        val t = cuerpo.pon(tarjeta(), arriba = 12)
        t.pon(letra("Tipo de live", 17f, Tema.TEXTO, true))
        val para = letra("", 14f, Tema.SUAVE)
        val todos = ArrayList<TextView>()
        fun marca() {
            for (o in todos) { val si = o.tag == a.tipoLive; o.isSelected = si; o.setTextColor(if (si) Tema.SOBRE_MENTA else Tema.TEXTO); o.background = toque(forma(if (si) Tema.MENTA else Tema.PIEZA_ALTA, dp(14)), dp(14)) }
            para.text = a.tipoLive.para
        }
        for (par in TipoLive.values().toList().chunked(3)) {
            val f = t.pon(fila(), arriba = 8)
            for ((i, x) in par.withIndex()) todos.add(f.pon(letra(x.nombre, 14f, Tema.TEXTO, true).apply {
                gravity = Gravity.CENTER; tag = x; maxLines = 2; setOnClickListener { Motor.ponTipo(x); marca() }
            }, 0, 52, 1f, izquierda = if (i > 0) 6 else 0))
        }
        marca()
        t.pon(para, arriba = 10)
        val f = t.pon(fila(), arriba = 10)
        f.pon(boton("Configurarlo") { cual = 3; arma() }, 0, -2, 1f)
        f.pon(boton("Sus audios") { regalos.muestra(a.tipoLive); cual = 2; arma() }, 0, -2, 1f, izquierda = 8)
    }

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
        if (cual == 1) { if (estadoVoz != comoVoz()) arma(); return }
        if (cual == 2) { regalos.refresca(); return }
        if (cual == 3) { juegos.pinta(); return }
        if (cual == 4) { pintaTablero(); return }
        if (cual != 0) return
        val color = Motor.color()
        punto?.background = forma(color, dp(5))
        punto?.muestra(!Motor.encendido)
        foto?.apply { muestra(Motor.encendido); pon(Motor.cuenta, Motor.cuenta, Motor.foto); aro(color) }
        sinAbrir?.muestra(Motor.ajustes.noAbre)
        pintaBateria()
        estado?.text = Motor.comoVa()
        detalle?.text = when {
            !Motor.encendido -> "Escribe el usuario de alguien que esté en vivo para escuchar su chat."
            else -> Motor.detalle
        }
        permiso?.muestra(!Settings.canDrawOverlays(this))
        sinVoz?.muestra(faltaVoz())
        aviso?.muestra(Motor.ajustes.vozNatural && l.natural.estado == VozNatural.Estado.PREPARANDO)
        // Si cambias el usuario mientras escuchas otro live, vuelve a aparecer el botón para conectarte.
        val otro = otroLive()
        val cuales = "${Motor.encendido} $otro"
        if (botones != cuales) {
            botones = cuales
            acciones?.apply {
                removeAllViews()
                if (otro) pon(boton("Leer este chat", true) { conecta() })
                if (Motor.encendido) pon(boton("Desconectar") { Motor.para() }, arriba = if (otro) 8 else 0)
            }
        }
        val c = chat ?: return
        if (pintada != Motor.version) {
            pintada = Motor.version
            c.removeAllViews()
            if (Motor.lineas.isEmpty()) c.pon(letra("Los comentarios aparecerán aquí.", 14f, Tema.SUAVE), arriba = 4)
            else c.pon(letra("Toca un mensaje para repetirlo. Mantén presionado para silenciar a esa persona.", 13f, Tema.SUAVE), arriba = 4)
            for (m in Motor.lineas.toList().asReversed().take(30)) c.pon(FilaChat(this, m, 15f), arriba = 2)
        }
    }

    // ---------- Voces ----------

    private fun voces() {
        val a = Motor.ajustes
        val l = Motor.lector
        val t = cuerpo.pon(tarjeta())
        t.pon(interruptor("Voces naturales", "Se generan en tu celular, sin internet y sin límite.", a.vozNatural) { a.vozNatural = it; l.enciende(); arma() })
        if (a.vozNatural && l.natural.estado == VozNatural.Estado.PREPARANDO)
            t.pon(letra("Preparándolas. La primera vez puede tardar un poco.", 14f, Tema.AMBAR), arriba = 6)
        if (a.vozNatural && l.natural.estado == VozNatural.Estado.FALLO) {
            t.pon(letra("${l.natural.motivo} Mientras tanto se usan las voces de tu celular.", 14f, Tema.AMBAR), arriba = 6)
            t.pon(boton("Volver a intentar") { l.enciende(); arma() }, arriba = 10)
        }
        t.pon(interruptor("Una voz distinta por persona", "Cada cuenta conserva la suya. Si lo apagas, se usa solo la primera voz encendida.", a.vozPorPersona) { a.vozPorPersona = it }, arriba = 8)
        t.pon(deslizador("Velocidad", 70, 160, a.velocidad, { "%.2f".format(it / 100f) + "×" }) { a.velocidad = it }, arriba = 14)
        t.pon(deslizador("Volumen de la voz", 10, 100, a.volumen, { "$it %" }) { a.volumen = it }, arriba = 14)
        t.pon(letra("Emoción al hablar", 16f), arriba = 14)
        t.pon(letra("Según el comentario, la voz suena alegre, emocionada, triste, cariñosa, molesta o con risa.", 14f, Tema.SUAVE), arriba = 2)
        val grados = t.pon(fila(), arriba = 8)
        val botones = ArrayList<TextView>()
        fun marca() { for (b in botones) { val si = b.tag == a.expresion; b.isSelected = si; b.setTextColor(if (si) Tema.SOBRE_MENTA else Tema.TEXTO)
            b.background = toque(forma(if (si) Tema.MENTA else Tema.PIEZA_ALTA, dp(14)), dp(14)) } }
        for ((i, n) in listOf("Nada", "Normal", "Mucha").withIndex()) botones.add(grados.pon(letra(n, 15f, Tema.TEXTO, true).apply {
            gravity = Gravity.CENTER; tag = i; setOnClickListener { a.expresion = i; marca() }
        }, 0, 48, 1f, izquierda = if (i > 0) 6 else 0))
        marca()
        t.pon(letra("Escucha la diferencia", 14f, Tema.SUAVE), arriba = 12)
        for (par in EJEMPLOS.chunked(3)) {
            val f = t.pon(fila(), arriba = 6)
            for ((i, x) in par.withIndex()) f.pon(letra(x.first.nombre, 14f, Tema.TEXTO, true).apply {
                gravity = Gravity.CENTER; background = toque(forma(Tema.PIEZA_ALTA, dp(14)), dp(14)); setOnClickListener { l.pruebaEmocion(x.first, x.second) }
            }, 0, 44, 1f, izquierda = if (i > 0) 6 else 0)
        }
        internet()
        if (l.nube.usable) { porInternet(); return }
        if (a.vozNatural && l.natural.estado != VozNatural.Estado.FALLO) {
            if (l.usaNatural()) { naturales("Mujeres", VozNatural.MUJERES); naturales("Hombres", VozNatural.HOMBRES) }
        } else delCelular()
    }

    /** Voces latinas de Microsoft, con la llave de cada persona. */
    private fun internet() {
        val a = Motor.ajustes
        val n = Motor.lector.nube
        val t = cuerpo.pon(tarjeta(), arriba = 12)
        if (!n.lista) t.pon(letra("Voces latinas por internet", 17f, Tema.TEXTO, true))
        else t.pon(interruptor("Voces latinas por internet", "Si fallan, leen las de tu celular.", a.vozNube) { a.vozNube = it; arma() })
        if (n.lista) {
            t.pon(letra("Este mes llevas ${Numeros.cifra(a.nubeLetras.toLong())} letras. El plan gratis de Microsoft da 500\u00a0000.", 14f, Tema.SUAVE), arriba = 6)
            if (n.motivo.isNotEmpty()) t.pon(letra(n.motivo, 14f, Tema.AMBAR), arriba = 6)
            t.pon(boton("Quitar mi llave") { n.olvida(); arma() }, arriba = 10)
            return
        }
        t.pon(letra("Son las más naturales: voces de Perú, México, Colombia y casi toda Latinoamérica, algunas con emociones propias. Usan una llave gratuita de Microsoft Azure, que es personal: no se la des a nadie.", 14f, Tema.SUAVE), arriba = 4)
        val todo = columna().apply { muestra(false) }
        var abrir: View? = null
        abrir = t.pon(boton("Configurar") { todo.muestra(true); abrir?.quita() }, arriba = 10)
        t.pon(todo)
        val pasos = letra("1. Entra a portal.azure.com y crea una cuenta. Te pedirá una tarjeta para verificar que eres tú.\n2. Toca «Crear un recurso», busca «Speech» (Voz) y elige el de Microsoft.\n3. En «Plan de tarifa» elige Free F0, el gratuito. En región, East US.\n" +
            "4. Al terminar, abre el recurso y entra a «Claves y punto de conexión».\n5. Copia la CLAVE 1 y la región, y pégalas aquí.", 14f)
        todo.pon(pasos, arriba = 14)
        todo.pon(boton("Abrir Azure") { abreEnlace("https://portal.azure.com") }, arriba = 8)
        val llave = campoTexto("", "Clave 1") {}.apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD; contentDescription = "Llave de Azure" }
        val region = campoTexto(a.nubeRegion, "Región, por ejemplo eastus") {}
        todo.pon(llave, arriba = 12)
        todo.pon(region, arriba = 8)
        val dice = todo.pon(letra("", 14f, Tema.AMBAR).apply { muestra(false) }, arriba = 8)
        todo.pon(boton("Comprobar y guardar", true) {
            escondeTeclado()
            dice.text = "Comprobando"; dice.muestra(true)
            n.comprueba(llave.text.toString(), region.text.toString()) { e ->
                if (!isDestroyed) if (e == null) { aviso("Listo: ${n.voces.size} voces latinas"); if (cual == 1) arma() } else dice.text = e
            }
        }, arriba = 10)
    }

    private fun porInternet() {
        val n = Motor.lector.nube
        for ((pais, nombre) in VozNube.PAISES) {
            val v = n.voces.filter { it.pais == pais }
            if (v.isEmpty()) continue
            cuerpo.pon(letra(nombre, 17f, Tema.TEXTO, true), arriba = 20)
            val t = cuerpo.pon(tarjeta(), arriba = 8)
            for (x in v) filaVoz(t, x.nombre + (if (x.alta) " HD" else ""), n.encendida(x), { Motor.lector.pruebaNube(x) }) { si -> n.enciende(x, si) }
        }
        cuerpo.pon(letra("Las HD eligen la emoción por su cuenta y tardan un poco más.", 13f, Tema.SUAVE), arriba = 10)
    }

    private fun naturales(titulo: String, cuales: List<Int>) {
        val a = Motor.ajustes
        cuerpo.pon(letra(titulo, 17f, Tema.TEXTO, true), arriba = 20)
        val v = cuerpo.pon(tarjeta(), arriba = 8)
        for (i in cuales) filaVoz(v, VozNatural.NOMBRES[i], i.toString() !in a.naturalesApagadas, { Motor.lector.pruebaNatural(i) }) { si ->
            a.naturalesApagadas = if (si) a.naturalesApagadas - i.toString() else a.naturalesApagadas + i.toString()
        }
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
        val t = cuerpo.pon(tarjeta())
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
        t.pon(letra("Cómo te llama", 16f), arriba = 10)
        t.pon(campoTexto(a.apodo, Motor.apodo()) { a.apodo = it }.apply { setSingleLine(true) }, arriba = 8)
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

        cuerpo.pon(letra("Datos del live", 17f, Tema.TEXTO, true), arriba = 20)
        tablero = cuerpo.pon(columna(), arriba = 8)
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
        t.pon(letra("Privacidad", 17f, Tema.TEXTO, true))
        t.pon(letra("Los comentarios se leen en tu celular y no se guardan.", 14f, Tema.SUAVE), arriba = 4)
        t.pon(boton("Ver qué pasa con los datos") { Privacidad.muestra(this) }, arriba = 12)
        cuerpo.pon(letra("Estrimea ${Informe.VERSION}", 13f, Tema.SUAVE).apply { gravity = Gravity.CENTER }, arriba = 20)
    }

    private fun perfil() {
        val t = cuerpo.pon(tarjeta(), arriba = 12)
        t.pon(letra("Mi perfil", 17f, Tema.TEXTO, true))
        t.pon(letra("Al actualizar la app no pierdes nada. Exporta tu perfil si vas a cambiar de celular o a desinstalarla: guarda tus ajustes y los audios de los regalos.", 14f, Tema.SUAVE), arriba = 4)
        t.pon(boton("Exportar mi perfil") { creaZip("Perfil Estrimea", EXPORTA) }, arriba = 12)
        t.pon(boton("Recuperar un perfil") {
            pideArchivo(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed")), IMPORTA)
        }, arriba = 8)
        if (puerta.equipo.isNotEmpty()) cuerpo.pon(boton("Unirme al equipo en TikTok") { abreEnlace(puerta.equipo) }, arriba = 12)
        cuerpo.pon(letra("Versión ${Informe.VERSION}. Voces del celular: Supertonic 3, de Supertone Inc., con licencia OpenRAIL-M, que prohíbe usarlas para engañar o dañar a otros. Voces por internet: Azure Speech, de Microsoft.", 13f, Tema.SUAVE), arriba = 16)
        cuerpo.pon(letra("Ver la licencia de las voces", 13f, Tema.MENTA).apply {
            minHeight = dp(48); gravity = Gravity.CENTER_VERTICAL; setOnClickListener { abreEnlace("https://huggingface.co/Supertone/supertonic-3") } })
    }

    private fun creaZip(nombre: String, cual: Int) {
        val hoy = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        pideArchivo(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip")
            .putExtra(Intent.EXTRA_TITLE, "$nombre $hoy.zip"), cual)
    }

    private fun pideArchivo(i: Intent, cual: Int) { try { startActivityForResult(i, cual) } catch (_: Exception) { aviso("Tu celular no tiene un explorador de archivos") } }

    override fun onActivityResult(pedido: Int, resultado: Int, datos: Intent?) {
        super.onActivityResult(pedido, resultado, datos)
        val u = datos?.data ?: return
        if (resultado != RESULT_OK) return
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
        t.pon(letra("Qué se lee", 17f, Tema.TEXTO, true))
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
        private val EJEMPLOS = listOf(
            Emocion.NEUTRA to "Hoy vamos a conversar un rato con ustedes", Emocion.ALEGRE to "Qué bonito está tu live, muchas felicidades", Emocion.EUFORICA to "Vamos, ganamos la batalla, son los mejores",
            Emocion.TRISTE to "Hoy fue un día difícil, la extraño mucho", Emocion.TIERNA to "Te quiero mucho, un abrazo para tu mamá", Emocion.RISA to "Jajaja, no puedo más, qué risa contigo",
            Emocion.SERIA to "Llevas una hora de transmisión y treinta personas viendo", Emocion.MOLESTA to "Ya basta, eso no me gustó nada")

        private const val AVISOS = "android.permission.POST_NOTIFICATIONS"
        private const val EXPORTA = 21
        private const val IMPORTA = 22
        private const val EXPORTA_AUDIOS = 23
        private const val EXPORTA_BATALLAS = 24
        const val IR = "ir"
        const val CUENTA = "cuenta"
        const val AJUSTES = "ajustes"
        /** La app está en pantalla. */
        var alFrente = false; private set
    }
}
