package pe.botonera.live.chat

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/** Une todo: recibe el chat, decide qué se lee y avisa a la app y a la burbuja. */
object Motor {

    class Linea(val evento: Evento, val leida: Boolean)

    private val hilo = Handler(Looper.getMainLooper())
    private val oyentes = LinkedHashSet<() -> Unit>()
    private val filtro = Filtro()
    private var fuente: TikTokLive? = null
    private var turno = 0
    private var avisado = false

    lateinit var ajustes: Ajustes; private set
    lateinit var lector: Lector; private set
    lateinit var catalogo: Catalogo; private set
    lateinit var sonidos: Sonidos; private set

    /** Nombres vistos en el chat, para reconocerlos cuando alguien los nombra con arroba. */
    private val conocidos = LinkedHashSet<String>()

    /** Datos del live actual, o del último que se escuchó. */
    var datos: Estadisticas? = null; private set
    private var resumidor = nuevoResumidor()
    private var proximoInforme = 0L
    private var ultimoAviso = 0L
    private val reloj = object : Runnable {
        override fun run() { if (encendido) { revisa(); hilo.postDelayed(this, 5_000) } }
    }

    private var audio: AudioManager? = null
    /** Android no avisa de las llamadas sin pedir permiso para el teléfono, así que se mira cada segundo si hay una. */
    private val oreja = object : Runnable {
        override fun run() { if (encendido) { lector.enLlamada = ajustes.callaLlamadas && hayLlamada(); hilo.postDelayed(this, 1_000) } }
    }

    // Las llamadas por internet se marcan igual que un live con invitados (modo 3): si se tomaran en cuenta, la app callaría en esos lives.
    private fun hayLlamada(): Boolean = audio?.mode.let { it == AudioManager.MODE_RINGTONE || it == AudioManager.MODE_IN_CALL }

    val lineas = ArrayDeque<Linea>()
    var fase = Fase.APAGADO; private set
    var detalle = ""; private set
    /** Cuenta cuyo chat se está leyendo. */
    var cuenta = ""; private set
    /** Foto de esa cuenta, si TikTok la dio. */
    var foto = ""; private set
    var version = 0; private set
    val encendido: Boolean get() = fuente != null

    fun prepara(c: Context) {
        Informe.vigila(c)
        if (this::ajustes.isInitialized) return
        ajustes = Ajustes(c.applicationContext)
        audio = c.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        // Si la app arranca y había una lectura en marcha, alguien la cortó.
        if (ajustes.leyendoA.isNotEmpty()) {
            if (Informe.texto() == null && Cuidado.corto(c, ajustes.leyendoDesde)) ajustes.corte = true
            interrumpida = ajustes.leyendoA
            ajustes.leyendoA = ""
        }
        sonidos = Sonidos(c.applicationContext)
        catalogo = Catalogo(c.applicationContext, ajustes) { avisa() }
        lector = Lector(c.applicationContext, ajustes) { avisa() }
    }

    /** La cuenta que se estaba leyendo cuando el celular cerró la app. */
    private var interrumpida = ""

    /** Retoma la lectura que cortó el celular. Una vez cada dos minutos como máximo, por si algo la cierra una y otra vez. */
    fun retoma(): Boolean {
        val quien = interrumpida
        interrumpida = ""
        val ahora = System.currentTimeMillis()
        if (encendido || quien.isEmpty() || ahora - ajustes.retomoAl < 120_000) return encendido
        ajustes.retomoAl = ahora
        conecta(quien)
        return true
    }

    fun conecta(quien: String = ajustes.usuario) {
        para()
        interrumpida = ""
        val mio = ++turno
        if (!cuenta.equals(quien, true)) foto = ""
        cuenta = quien
        ajustes.leyendoDesde = System.currentTimeMillis()
        ajustes.leyendoA = quien
        lineas.clear(); version++
        conocidos.clear()
        lector.pausado = false
        fase = Fase.CONECTANDO
        detalle = "Conectando"
        // Todo llega por el hilo principal, y lo que quede de una conexión anterior se descarta.
        val cambia = { f: Fase, t: String -> hilo.post { if (mio == turno) { fase = f; detalle = t; avisa() } }; Unit }
        val sala = { t: String, inicio: Long, f: String -> hilo.post { if (mio == turno) { if (f.isNotEmpty()) foto = f; empiezaSala(t, inicio) } }; Unit }
        val llega = { e: Evento -> hilo.post { if (mio == turno) recibe(e) }; Unit }
        fuente = TikTokLive(cuenta, ajustes.llave, cambia, sala, llega).also { it.empieza() }
        hilo.removeCallbacks(reloj)
        hilo.postDelayed(reloj, 5_000)
        hilo.removeCallbacks(oreja)
        hilo.post(oreja)
        avisa()
    }

    private fun empiezaSala(sala: String, inicio: Long) {
        ajustes.ultimaSala = sala
        catalogo.actualiza()
        // Si solo se cortó la conexión y sigue siendo el mismo live, los conteos continúan.
        if (datos?.sala == sala && datos?.cuenta == cuenta) return
        val ahora = System.currentTimeMillis()
        datos = Estadisticas(cuenta, sala, inicio, ahora)
        resumidor = nuevoResumidor()
        proximoInforme = ahora + ajustes.cadaMin * 60_000L
    }

    // ---------- Informes ----------

    private fun nuevoResumidor() = Resumidor({ ajustes.informeSin }) { Filtro.nombreHablado(it.nombre, it.usuario, ajustes.reglas().groserias) }

    /** Cómo le habla la app a quien transmite. */
    fun apodo(): String = ajustes.apodo.trim().ifEmpty { Filtro.nombreHablado(cuenta.ifEmpty { ajustes.usuario }, "amigo", emptySet()) }

    private fun revisa() {
        val d = datos ?: return
        if (fase != Fase.EN_VIVO || !ajustes.informes || lector.callado) return
        val ahora = System.currentTimeMillis()
        val logro = if (ajustes.logros) resumidor.logro(d, ahora, apodo()) else null
        if (logro != null) lector.informa(logro)
        else if (ahora >= proximoInforme) {
            proximoInforme = ahora + ajustes.cadaMin * 60_000L
            lector.informa(resumidor.informe(d, ahora, apodo()))
        }
    }

    /** Al cambiar cada cuánto se informa, el plazo empieza de nuevo. */
    fun reprograma() { proximoInforme = System.currentTimeMillis() + ajustes.cadaMin * 60_000L }

    fun informaYa(): Boolean {
        val d = datos ?: return false
        if (fase != Fase.EN_VIVO) return false
        lector.informa(resumidor.informe(d, System.currentTimeMillis(), apodo(), 5))
        return true
    }

    private var perfil: Perfil? = null
    fun perfil(): Perfil = perfil ?: Perfil(ajustes, sonidos).also { perfil = it }

    /** Después de recuperar un perfil, para usar las voces y los audios nuevos. */
    fun cambioTodo() { version++; lector.enciende(); avisa() }

    /** Cuánta gente está viendo el live ahora, o -1 si no se sabe. */
    fun viendo(): Long = datos?.let { if (it.cuenta == cuenta && it.hayPublico) it.viendo else -1 } ?: -1

    /** Cómo va la lectura, en pocas palabras, y su color. */
    fun comoVa(): String = when { !encendido -> Tema.nombre(fase); lector.enLlamada -> "En llamada"; lector.pausado -> "En pausa"; else -> Tema.nombre(fase) }
    fun color(): Int = if (encendido && lector.callado) Tema.AMBAR else Tema.fase(fase)

    fun para() {
        turno++
        // Cerrar una conexión toca la red, y eso no se permite en el hilo principal.
        fuente?.let { f -> Thread { f.termina() }.start() }
        fuente = null
        fase = Fase.APAGADO
        detalle = ""
        if (this::ajustes.isInitialized) ajustes.leyendoA = ""
        if (this::lector.isInitialized) { lector.limpia(); lector.enLlamada = false }
        avisa()
    }

    private fun recibe(llegado: Evento) {
        datos?.anota(llegado)
        if (foto.isEmpty() && llegado.foto.isNotEmpty() && llegado.usuario.equals(cuenta, true)) foto = llegado.foto
        if (llegado.tipo == Tipo.TAP || llegado.tipo == Tipo.PUBLICO || llegado.tipo == Tipo.ENTRA) {
            // Llegan muchos por segundo: la pantalla se actualiza como máximo una vez por segundo.
            val t = SystemClock.elapsedRealtime()
            if (t - ultimoAviso > 1000) { ultimoAviso = t; avisa() }
            if (llegado.tipo != Tipo.ENTRA) return
        }
        if (llegado.tipo == Tipo.FIN) {
            val d = datos
            if (d != null && ajustes.informes) lector.informa(resumidor.cierre(d, System.currentTimeMillis(), apodo()))
            return
        }
        if (llegado.usuario.lowercase() in ajustes.silenciados) return
        val e = completa(llegado)
        val frase = filtro.frase(e, ajustes.reglas(), SystemClock.elapsedRealtime())
        if (e.tipo == Tipo.ENTRA && frase == null) return
        lineas.addLast(Linea(e, frase != null && !lector.callado))
        while (lineas.size > 40) lineas.removeFirst()
        version++
        if (e.tipo == Tipo.REGALO) {
            val s = sonidoDe(e)
            lector.regalo(if (s == null || s.gracias) frase.orEmpty() else "", e.usuario, s?.let { audio(it) }, e)
        } else if (frase != null) lector.di(frase, e.usuario, false, e)
        avisa()
    }

    /** Averigua a quién se le responde y cómo se llama el regalo en español. */
    private fun completa(e: Evento): Evento = when (e.tipo) {
        Tipo.CHAT -> {
            val r = if ('@' in e.texto || '＠' in e.texto) Respuestas.separa(e.texto, e.menciones, conocidos) else null
            conocidos.add(e.nombre)
            if (conocidos.size > 2000) conocidos.remove(conocidos.first())
            if (r == null || r.nombres.isEmpty()) e else e.con(texto = r.texto, respondeA = r.nombres)
        }
        Tipo.REGALO -> {
            if (e.regalo != 0L && e.texto.isNotEmpty()) catalogo.aprende(Regalo(e.regalo, e.texto, e.monedas, ""))
            e.con(texto = comoSeDice(regalo(e)))
        }
        else -> e
    }

    private fun sonidoDe(e: Evento): Sonido? {
        val r = regalo(e)
        val precio = if (r.monedas > 0) r.monedas else e.monedas
        val valor = if (ajustes.sumaRachas) (precio.toLong() * e.cantidad).coerceAtMost(Int.MAX_VALUE.toLong()).toInt() else precio
        return sonidos.para(r, valor, catalogo)
    }

    private fun regalo(e: Evento): Regalo = catalogo.busca(e.regalo) ?: Regalo(e.regalo, e.texto, e.monedas, "")

    fun comoSeDice(r: Regalo): String = sonidos.nombre(r.id).ifEmpty { r.nombre }

    private fun audio(s: Sonido): Parlante.Parte { val f = sonidos.corte(s.id); return Parlante.Parte(1f) { Audios.leeWav(f) } }

    /** Suena tal como sonará en el live. */
    fun pruebaRegalo(r: Regalo) {
        val s = sonidos.de(r.id)
        val t = if (s == null || s.gracias) "María regaló " + (if (r.id < 0) "un regalo de ${-r.id} monedas" else Decir.regalo(comoSeDice(r), 1)) + ". ¡Muchas gracias!" else ""
        lector.pruebaRegalo(t, s?.let { audio(it) })
    }

    /** Vuelve a leer un mensaje, aunque ya se haya leído. */
    fun repite(e: Evento) {
        val t = Filtro().frase(e, ajustes.reglas(true), 0)
        if (e.tipo == Tipo.REGALO) {
            val s = sonidoDe(e)
            lector.regalo(if (s == null || s.gracias) t.orEmpty() else "", e.usuario, s?.let { audio(it) }, e)
        } else if (t != null) lector.di(t, e.usuario, true, e)
    }

    fun silencia(e: Evento) {
        ajustes.silenciados = ajustes.silenciados + e.usuario.lowercase()
        lineas.removeAll { it.evento.usuario.equals(e.usuario, true) }
        version++
        avisa()
    }

    fun oye(f: () -> Unit) { oyentes.add(f) }
    fun deja(f: () -> Unit) { oyentes.remove(f) }

    private fun avisa() {
        if (avisado) return
        avisado = true
        hilo.post { avisado = false; for (o in oyentes.toList()) o() }
    }
}
