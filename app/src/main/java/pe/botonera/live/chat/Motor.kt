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
    lateinit var juegos: Juegos; private set
    lateinit var historial: Historial; private set
    lateinit var registro: Registro; private set
    val potenciadores = Potenciadores({ ajustes.potenciadores }, { ajustes.potenciadores = it }, { nombresDelPanel }, { ajustes.potVistos }, { ajustes.potVistos = it })
    /** Los nombres que puso quien administra la app. */
    var nombresDelPanel = ""
    var narrador = nuevoNarrador(); private set
    val metas = Metas()
    lateinit var animador: Animador; private set
    lateinit var contesta: Contesta; private set
    lateinit var tienda: Tienda; private set
    private var temas: List<String> = emptyList()
    private var banco: Map<String, List<Pregunta>> = emptyMap()
    private val TEMAS_TRIVIA = listOf("peru", "cultura", "ingles")
    private var proximaTrivia = 0L
    private var frases = 0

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
        override fun run() { if (encendido) { lector.enLlamada = ajustes.callaLlamadas && hayLlamada(); juega(); hilo.postDelayed(this, 1_000) } }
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
        sonidos = Sonidos(c.applicationContext, { ajustes.montos }, { ajustes.efectos }) { ajustes.deFabrica }
        catalogo = Catalogo(c.applicationContext, ajustes) { avisa() }
        lector = Lector(c.applicationContext, ajustes) { avisa() }
        historial = Historial({ ajustes.batallas }) { ajustes.batallas = it }
        registro = Registro(c.applicationContext.filesDir)
        banco = try { c.applicationContext.assets.open("trivia.txt").use { Pregunta.temas("\n" + String(it.readBytes(), Charsets.UTF_8)) } } catch (_: java.io.IOException) { emptyMap() }
        nombresDelPanel = Puerta(c.applicationContext).potenciadores
        temas = try { c.applicationContext.assets.open("temas.txt").use { String(it.readBytes(), Charsets.UTF_8) }.split('\n').map { it.trim() }.filter { it.isNotEmpty() } } catch (_: java.io.IOException) { emptyList() }
        contesta = Contesta({ k -> (if (k == "cancion" && ajustes.tipoLive == TipoLive.ROCKOLA) rockola.suena?.let { "Suena ${Rockola.voz(it.nombre)}" }.orEmpty() else "").ifEmpty { ajustes.textoLive("resp_$k") }.ifBlank { if (k == "compra" && ajustes.tipoLive == TipoLive.VENTA && tienda.productos.any { it.hay }) "Escribe aquí quiero, y el producto, y te lo anoto" else "" } }) { ajustes.textoLive("respuestas_mias") }
        tienda = Tienda({ ajustes.texto(it) }, { k, v -> ajustes.ponTexto(k, v) }) { Tienda.Rubro.de(ajustes.rubro) }
        animador = Animador({ ajustes.tipoLive }, { ajustes.minutos(it) }, { ajustes.textoLive(it) }, { ajustes.numeroLive(it) },
            { ajustes.textoLive("temas_mios").split('\n').map { it.trim() }.filter { it.isNotEmpty() } + temas }, { n, u -> llama(n, u) },
            { t -> val r = ajustes.reglas(); if (Filtro.tieneGroseria(t, r.groserias)) null else Filtro.habla(Filtro.limpia(t, 80)).takeIf { it.any { c -> c.isLetterOrDigit() } } },
            { dice(it, "live${frases++}") }, { juegos.vota("¿Qué hago ahora?", it, 45, System.currentTimeMillis()) },
            comercial = { comercial() },
            oferta = { ahora -> tienda.producto(ajustes.ofertaId)?.takeIf { it.hay && ajustes.ofertaPrecio > 0 }?.let { tienda.ofrece(it, ajustes.ofertaPrecio, ajustes.ofertaMin, ahora) } },
            alApartar = { u, n, p -> tienda.anota(u, n, listOf(Pedido.Cosa(1, "Producto $p", 0)), System.currentTimeMillis()) },
            vendiendoAhora = { ahora -> listOfNotNull(tienda.enPantalla?.takeIf { ajustes.tipoLive == TipoLive.VENTA }?.let { p -> "Mostrando: ${p.nombre}" + p.queda().let { if (it >= 0) ", quedan $it" else "" } },
                if (tienda.ofertaHasta > ahora) "Oferta: ${tienda.producto(tienda.ofertaId)?.nombre.orEmpty()} a S/ ${Producto.monto(tienda.ofertaPrecio)}, quedan ${Animador.reloj(tienda.ofertaHasta - ahora)}" else null, comoVaLaRockola(true).takeIf { ajustes.tipoLive == TipoLive.ROCKOLA }, comoVaLoPropio(ahora).takeIf { it.isNotEmpty() }).joinToString("\n") },
            rockola = { rockola.anuncio()?.let { Dicho(it) } }, otra = { hace(it) })
        val equipos = try { c.applicationContext.assets.open("equipos.txt").use { Equipo.lista(String(it.readBytes(), Charsets.UTF_8)) } } catch (_: java.io.IOException) { emptyList() }
        hinchas = Hinchas({ ajustes.textoLive(it) }, { ajustes.numeroLive(it) }, equipos, { n, u -> llama(n, u) }, { dice(it, "hinchas${frases++}") }, { id -> if (!golpe.ocupado) dice(Dicho("", id), "barra") }) {
            juegos.termina(); juegos.vota("El público elige el castigo.", ajustes.castigos.split('\n'), 40, System.currentTimeMillis(), Votacion.Clase.CASTIGO) }
        val apta = { t: String -> val r = ajustes.reglas(); if (Filtro.tieneGroseria(t, r.groserias)) null else Filtro.habla(Filtro.limpia(t, 140)).takeIf { it.any { c -> c.isLetterOrDigit() } } }
        turnos = Cola({ ajustes.tipoLive }, { ajustes.numeroLive(it) }, { n, u -> llama(n, u) }, apta) { dice(it, "turnos${frases++}") }
        ruta = Ruta({ ajustes.textoLive(it) }, { ajustes.numeroLive(it) }, { n, u -> llama(n, u) }, { dice(it, "ruta${frases++}") }) { juegos.vota("¿Por dónde vamos?", it, 45, System.currentTimeMillis()) }
        carpeta = java.io.File(c.applicationContext.filesDir, "rockola")
        archivos.clear(); carpeta.list()?.mapNotNullTo(archivos) { it.toIntOrNull() }
        rockola = Rockola({ ajustes.texto(it) }, { k, v -> ajustes.ponTexto(k, v) }, { ajustes.numeroLive("rock_min").let { it..maxOf(it, ajustes.numeroLive("rock_max")) } }, { ajustes.numeroLive("rock_sola") == 1 },
            { regalosDeRockola(2).map { Decir.regalo(it, 1) } }, { it in archivos }, { t -> juntando?.append(' ')?.append(t) ?: dice(Dicho(t), "rockola${frases++}") }, { oyendo = 0; tocador.toca(java.io.File(carpeta, "${it.id}")) }, { tocador.corta() })
        juegos = Juegos({ n, u -> llama(n, u) }, { dice(it, "juego${frases++}") }, { sacaPregunta() })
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
        ajustes.alMencionar = { n -> if (n.equals(cuenta, true) || n.equals(ajustes.nombreDe(cuenta), true)) apodo() else null }
        ajustes.leyendoDesde = System.currentTimeMillis()
        ajustes.leyendoA = quien
        lineas.clear(); version++
        conocidos.clear()
        narrador = nuevoNarrador()
        lector.pausado = false
        fase = Fase.CONECTANDO
        detalle = "Conectando"
        // Todo llega por el hilo principal, y lo que quede de una conexión anterior se descarta.
        val cambia = { f: Fase, t: String -> hilo.post { if (mio == turno) { fase = f; detalle = t; avisa() } }; Unit }
        val sala = { t: String, inicio: Long, f: String -> hilo.post { if (mio == turno) { if (f.isNotEmpty()) foto = f; fuente?.nombre?.let { ajustes.anotaNombre(cuenta, it) }; empiezaSala(t, inicio) } }; Unit }
        val llega = { e: Evento -> hilo.post { if (mio == turno) recibe(e) }; Unit }
        fuente = TikTokLive(cuenta, ajustes.llave, cambia, sala, llega) { m, b -> registro.suma(m, b) }.also { it.empieza() }
        hilo.removeCallbacks(reloj)
        hilo.postDelayed(reloj, 5_000)
        hilo.removeCallbacks(oreja)
        hilo.post(oreja)
        avisa()
    }

    private fun empiezaSala(sala: String, inicio: Long) {
        val mismo = ajustes.ultimaSala == sala
        ajustes.ultimaSala = sala
        catalogo.actualiza()
        // Si solo se cortó la conexión y sigue siendo el mismo live, los conteos continúan.
        if (datos?.sala == sala && datos?.cuenta == cuenta) return
        val ahora = System.currentTimeMillis()
        datos = Estadisticas(cuenta, sala, inicio, ahora)
        resumidor = nuevoResumidor()
        metas.olvida()
        animador.olvida()
        contesta.olvida()
        tienda.olvida(mismo)
        if (!mismo) { rockola.olvida(); turnos.cambia(ajustes.tipoLive); hinchas.olvida(); turnos.olvida(); ruta.olvida() }
        juegos.borraPuntos()
        proximaTrivia = ahora + ajustes.triviaCada * 60_000L
        proximoInforme = ahora + ajustes.cadaMin * 60_000L
    }

    // ---------- Informes ----------

    private fun nuevoResumidor() = Resumidor({ ajustes.informeSin }, { ajustes.vozMonedas }) { Filtro.nombreHablado(it.nombre, it.usuario, ajustes.reglas().groserias) }

    /** Cómo le habla la app a quien transmite. */
    fun apodo(): String = ajustes.apodo.trim().ifEmpty { Filtro.nombreHablado(ajustes.nombreDe(cuenta.ifEmpty { ajustes.usuario }), cuenta.ifEmpty { ajustes.usuario }.ifEmpty { "amigo" }, emptySet()).let { if (it == Filtro.SIN_NOMBRE) "amigo" else it } }

    private fun revisa() {
        val d = datos ?: return
        if (fase != Fase.EN_VIVO || lector.callado) return
        val ahora = System.currentTimeMillis()
        val enBatalla = ajustes.narra && narrador.activa
        if (!(enBatalla && narrador.recta(ahora))) miraMetas(d, ahora)
        // En plena batalla manda el marcador: el informe espera.
        if (!ajustes.informes || enBatalla) return
        val logro = if (ajustes.logros) resumidor.logro(d, ahora, apodo()) else null
        if (logro != null) lector.informa(logro)
        else if (ahora >= proximoInforme) {
            proximoInforme = ahora + ajustes.cadaMin * 60_000L
            lector.informa(resumidor.informe(d, ahora, apodo()))
        }
    }

    // ---------- Batallas y juegos ----------

    private fun llama(nombre: String, usuario: String) = Filtro.nombreHablado(nombre, usuario, ajustes.reglas().groserias)

    private fun nuevoNarrador(): Narrador = Narrador({ cuenta }, { fuente?.numero ?: 0 }, { n, u -> llama(n, u) }, potenciadores, { ajustes.apodo.trim() }) { historial.contra(it) }

    private fun dice(d: Dicho, clave: String) {
        // Un audio prestado solo acompaña: la frase se dice igual.
        if (lector.callado) return
        var alSonar: (() -> Unit)? = null
        val (texto, partes) = monta(d, luego = if (d.aSuTurno) { x -> alSonar = x } else null)
        lector.urgente(texto, clave, partes, Emocion.de(d), alSonar)
    }

    /** La música de los últimos segundos y los efectos cortos suenan aparte, debajo de la voz. */
    private val musica = Parlante().apply { nivel = { if (golpe.ocupado || lector.suenaAlgo) 0.38f else 1f } }
    private val golpe: Parlante by lazy { Parlante().apply { nivel = { if (lector.suenaAlgo) 0.45f else 1f } } }
    private var musicaDeBatalla = false
    private val ultimaToma = HashMap<Long, Long>()

    fun callaEfectos() { musica.corta(); golpe.corta(); musicaDeBatalla = false }

    /** Pone a sonar el efecto de este momento y devuelve lo que falta decir: su voz grabada, si hay, y el texto para la app. */
    private fun monta(d: Dicho, prueba: Boolean = false, luego: ((() -> Unit) -> Unit)? = null): Pair<String, List<Parlante.Parte>> {
        val id = d.sonido
        if (id == 0L) return d.texto to emptyList()
        val s = sonidos.de(id) ?: Sonidos.PRESTADOS[id]?.let { sonidos.de(it) }
        val modo = if (s == null) Sonidos.ANTES else sonidos.modo(id)
        val partes = ArrayList<Parlante.Parte>()
        if (s != null) {
            Puntos.oye?.invoke("efecto ${s.titulo}, modo $modo")
            if (modo == Sonidos.ANTES) partes.add(audio(s))
            else if (id == Narrador.RECTA) { golpe.corta(); musicaDeBatalla = !prueba; musica.suena(listOf(audio(s)), repite = !prueba) }
            else if (luego == null) golpe.suena(listOf(audio(s)))
            else if (modo == Sonidos.SOLO) partes.add(audio(s))
            else luego { Puntos.oye?.invoke("a su turno ${s.titulo}"); golpe.suena(listOf(audio(s))) }
        }
        if (s != null && modo == Sonidos.SOLO) return "" to partes
        // Nunca la misma grabación dos veces seguidas, si hay más de una.
        val tomas = if (id == Tienda.COMERCIAL && !prueba && comercialVa++ % 2 == 1) emptyList() else sonidos.tomas(id)
        val toma = tomas.filter { it != ultimaToma[id] }.ifEmpty { tomas }.randomOrNull() ?: return d.texto to partes
        ultimaToma[id] = toma
        Puntos.oye?.invoke("voz grabada $toma")
        partes.add(audio(sonidos.propio(toma)!!))
        return (if (sonidos.completa(id)) d.resto else "") to partes
    }

    private fun narra(d: Dicho) {
        val ahora = System.currentTimeMillis()
        when (d.que) {
            Dicho.Que.EMPIEZA -> {
                juegos.termina()
                if (!ajustes.narra) return
                dice(d, "batalla!")
                if (ajustes.predice && !lector.callado && narrador.queda(ahora).let { it < 0 || it > 100_000 })
                    juegos.vota("¿Quién gana?", listOf("nosotros", narrador.rival.ifEmpty { "el rival" }), 40, ahora, Votacion.Clase.PREDICCION)
            }
            Dicho.Que.TERMINA -> {
                callaEfectos()
                val f = narrador.fin
                val acierto = if (f != null) juegos.revela(f.gano) else { juegos.termina(); "" }
                if (f != null) historial.suma(f, ahora)
                if (!ajustes.narra) return
                dice(Dicho("${d.texto} $acierto".trim(), d.sonido, resto = "${d.resto} $acierto".trim()), "batalla!")
                if (f != null && f.gano < 0 && ajustes.castiga && !lector.callado)
                    juegos.vota("El público elige el castigo.", ajustes.castigos.split('\n'), 40, ahora, Votacion.Clase.CASTIGO)
            }
            Dicho.Que.NADA -> if (ajustes.narra) dice(d, "batalla")
        }
    }

    /** Una vez por segundo: el reloj de la batalla y de los juegos. */
    private fun juega() {
        val ahora = System.currentTimeMillis()
        if (lector.callado || (musicaDeBatalla && !narrador.activa)) callaEfectos()
        for (d in narrador.tic(ahora)) narra(d)
        juegos.tic(ahora)
        if (fase == Fase.EN_VIVO) when (ajustes.tipoLive) { TipoLive.HINCHAS -> hinchas.tic(ahora); TipoLive.KARAOKE, TipoLive.CONSULTAS -> turnos.tic(ahora); else -> {} }
        if (ajustes.tipoLive == TipoLive.ROCKOLA && encendido) {
            tocador.pausada = musicaEnPausa || lector.enLlamada || lector.grabando
            if (!tocador.pausada && ajustes.ultimaSala.isNotEmpty() && datos != null) rockola.tic(ahora)
        }
        if (fase == Fase.EN_VIVO) tienda.tic(ahora)?.let { dice(it, "oferta") }
        // El comercial espera a que termine de leer y contestar, pero no más de dos minutos.
        if (lector.tranquilo) calmaMs = ahora
        val calma = ajustes.tipoLive != TipoLive.VENTA || lector.tranquilo || ahora - calmaMs > 120_000
        animador.tic(ahora, datos, fase == Fase.EN_VIVO && !lector.callado && !juegos.activo && !narrador.activa && calma && !turnos.calificando)
        if (ajustes.triviaCada > 0 && ajustes.tipoLive != TipoLive.TRIVIA && ahora >= proximaTrivia && fase == Fase.EN_VIVO && !lector.callado && !juegos.activo && !narrador.activa && !animador.ocupado) {
            proximaTrivia = ahora + ajustes.triviaCada * 60_000L
            juegos.trivia(ahora, 1)
        }
        if (narrador.activa || juegos.activo || animador.ocupado || ajustes.tipoLive != TipoLive.CLASICO) avisa()
    }

    private var calmaMs = 0L
    private var comercialVa = 0

    private fun comercial(): Dicho? = tienda.comercial(ajustes.textoLive("trato"), ajustes.textoLive("anuncio"), listOf("pago", "envio").map { ajustes.textoLive("resp_$it") })

    // ---------- Ensayo: la tienda contesta a quien vende, sin live y sin anotar pedidos de verdad ----------

    /** Lo que cambia el ensayo, sin tocar la tienda de verdad. */
    private val deEnsayo = HashMap<String, String>()
    private val ensayo by lazy { Tienda({ deEnsayo[it] ?: if (it == "pedidos" || it == "dudas") "" else ajustes.texto(it) }, { k, v -> deEnsayo[k] = v }) { Tienda.Rubro.de(ajustes.rubro) } }

    /** Lo que diría la app si un cliente escribe esto, o null si no sabría contestar. En vivo no suena, para que no lo oiga el público. */
    fun ensaya(mensaje: String): String? {
        ensayo.sinEspera(); contesta.olvida()
        val ahora = System.currentTimeMillis()
        val t = ensayo.llega("cliente", "Rosa", mensaje, ahora)?.dice ?: contesta.responde(mensaje, "Rosa", ahora)
        if (!encendido) { callaEfectos(); if (t != null) lector.pruebaMomento(t, emptyList(), Emocion.ALEGRE) }
        return t
    }
    fun empiezaEnsayo() { ensayo.olvida(); deEnsayo.clear() }

    /** Suena para probarlo antes del live. Falso: todavía no hay nada que anunciar. */
    fun pruebaComercial(): Boolean { val d = comercial() ?: return false; callaEfectos(); val (t, partes) = monta(d, true); lector.pruebaMomento(t, partes, Emocion.de(d)); return true }

    // ---------- Rockola ----------

    lateinit var rockola: Rockola; private set
    private lateinit var carpeta: java.io.File
    /** Los archivos que están de verdad en el celular. */
    private val archivos = HashSet<Int>()
    private var juntando: StringBuilder? = null
    /** La canción que se escucha para probarla, fuera de la cola. */
    var oyendo = 0; private set
    var musicaEnPausa = false
        set(v) { field = v; tocador.pausada = v || lector.enLlamada || lector.grabando; avisa() }

    private val tocador: Tocador by lazy { Tocador({ ajustes.numeroLive("rock_volumen") / 100f * if (lector.suenaAlgo || golpe.ocupado) 0.28f else 1f }) {
        if (oyendo != 0) oyendo = 0 else { rockola.termino(); if (encendido && ajustes.tipoLive == TipoLive.ROCKOLA) rockola.tic(System.currentTimeMillis()) }
        avisa()
    } }

    fun rangoDeMonedas() = "${ajustes.numeroLive("rock_min")} a ${maxOf(ajustes.numeroLive("rock_min"), ajustes.numeroLive("rock_max"))} monedas"

    /** Los regalos que sirven para pedir, primero los de siempre. */
    fun regalosDeRockola(cuantos: Int): List<String> = ajustes.numeroLive("rock_min").let { de -> catalogo.lista.filter { it.monedas in de..maxOf(de, ajustes.numeroLive("rock_max")) } }
        .sortedBy { it.id }.map { comoSeDice(it) }.distinct().take(cuantos)

    /** Guarda una canción ya copiada. Se llama en el hilo principal. */
    fun agregaCancion(temporal: java.io.File, nombre: String, ms: Int) {
        val id = (archivos.maxOrNull() ?: 0) + 1
        carpeta.mkdirs()
        if (!temporal.renameTo(java.io.File(carpeta, "$id"))) return
        archivos.add(id)
        rockola.agrega(id, nombre.ifEmpty { "Canción ${rockola.canciones.size + 1}" }, ms)
    }

    fun borraCancion(id: Int) { if (oyendo == id) { oyendo = 0; tocador.corta() }; rockola.quita(id); archivos.remove(id); java.io.File(carpeta, "$id").delete(); avisa() }

    /** Se tocó una canción de la lista: sin live, se escucha; en vivo, suena o queda como la siguiente. */
    fun tocaDeLaLista(id: Int): String? {
        if (encendido && ajustes.tipoLive == TipoLive.ROCKOLA && datos != null) {
            musicaEnPausa = false
            return if (rockola.pon(id)) null else "Suena apenas termine esta"
        }
        if (oyendo == id) { oyendo = 0; tocador.corta() } else { oyendo = id; tocador.toca(java.io.File(carpeta, "$id")) }
        avisa(); return null
    }

    fun siguienteCancion() { musicaEnPausa = false; rockola.salta(); if (encendido && datos != null) rockola.tic(System.currentTimeMillis()); avisa() }

    fun pruebaRockola() { rockola.anuncio()?.let { lector.pruebaMomento(it, emptyList(), Emocion.ALEGRE) } }

    fun comoVaLaRockola(corto: Boolean): String {
        val r = ArrayList<String>()
        val x = rockola.suena
        if (x == null) r.add(if (rockola.cola.isEmpty()) "Nada sonando. Esperando un pedido" else "Esperando que elijan")
        else r.add("♪ ${rockola.numero(x.id)}. ${x.nombre}\n${Rockola.reloj(tocador.posicion)} de ${Rockola.reloj(x.ms)}" + (rockola.pidio?.nombre?.takeIf { it.isNotEmpty() }?.let { " · la pidió $it" } ?: "") + if (musicaEnPausa) " · en pausa" else "")
        val l = rockola.cola
        l.filter { it.cancion != 0 }.take(if (corto) 2 else 4).forEachIndexed { i, t -> r.add("${if (i == 0) "Sigue" else "Luego"}: ${rockola.numero(t.cancion)}. ${rockola.cancion(t.cancion)?.nombre.orEmpty()}" + if (t.nombre.isNotEmpty()) " (${t.nombre})" else "") }
        val ahora = System.currentTimeMillis()
        l.filter { it.cancion == 0 }.distinctBy { it.usuario }.take(2).forEach { r.add("${it.nombre} está eligiendo, ${Animador.reloj(maxOf(0, it.hasta - ahora))}") }
        return r.joinToString("\n")
    }

    /** Quien vende vio el pago: en vivo se le agradece a quien compró. */
    fun confirmaPago(p: Pedido) {
        tienda.cambia(p, p.con(pagado = true, avisado = false))
        if (fase == Fase.EN_VIVO) dice(Dicho("¡Pago confirmado! Gracias por tu compra, ${p.nombre}."), "pago${frases++}")
    }

    /** Quien transmite le enseñó a la app qué contestar: se lo dice también a quien preguntó. */
    fun contestaA(d: Duda, r: String) = lector.contesta("${d.nombre}, sobre tu pregunta: $r")

    /** Lo que la tienda entendió de un comentario. Verdadero si era un pedido, que no se lee aparte. */
    private fun vende(e: Evento, ahora: Long): Boolean {
        val n = llama(e.nombre, e.usuario)
        val r = tienda.llega(e.usuario, n, e.texto, ahora)
        if (r != null) {
            if (r.dice.isEmpty()) return r.pedido
            if (r.clave == "pedido") dice(Dicho(r.dice, Tienda.PEDIDO, resto = r.dice), "pedido${frases++}")
            else if (r.pedido || ajustes.responde) porDecir = r.dice
            return r.pedido
        }
        if (!contesta.conoce(e.texto) && Contesta.esDuda(e.texto)) tienda.duda(Duda(e.usuario, n, e.texto, ahora))
        return false
    }
    /** La respuesta sale después de leer la pregunta. */
    private var porDecir = ""

    fun reprogramaTrivia() { proximaTrivia = System.currentTimeMillis() + ajustes.triviaCada * 60_000L }

    private fun miraMetas(d: Estadisticas, ahora: Long) {
        val recien = ahora - d.conectadoMs < 45_000
        for (clave in Metas.NOMBRES.keys) {
            val v = valorMeta(d, clave)
            if (v < 0) continue
            metas.mira(clave, v, ajustes.meta(clave).toLong(), ajustes.metaSube, ajustes.metaPremio, ahora, recien)?.let { dice(it, "meta"); return }
        }
    }

    /** Lo que va de una meta, o -1 si no se sabe. */
    fun valorMeta(d: Estadisticas?, clave: String): Long = if (d == null) -1 else when (clave) {
        "seguidores" -> d.siguieron.size.toLong(); "taps" -> d.taps; "compartidos" -> d.compartidas
        else -> if (d.hayPublico) d.viendo else -1
    }

    private fun sacaPregunta(): Pregunta? {
        val mias = Pregunta.lista(ajustes.preguntas)
        val tema = if (ajustes.tipoLive == TipoLive.TRIVIA) ajustes.numeroLive("trivia_tema") else 0
        if (tema == 4) return Pregunta.calculo()
        val trae = if (tema > 0) banco[TEMAS_TRIVIA[tema - 1]].orEmpty() else if (ajustes.tipoLive == TipoLive.TRIVIA) banco.values.flatten() else banco.filterKeys { it != "ingles" }.values.flatten()
        val todas = if (ajustes.soloMias && mias.isNotEmpty()) mias else (if (tema == 0) mias else emptyList()) + trae
        if (todas.isEmpty()) return null
        val usadas = ajustes.triviaUsadas
        val clave = { p: Pregunta -> enLlano(p.texto).hashCode().toString() }
        val libres = todas.filter { clave(it) !in usadas }
        val p = libres.ifEmpty { todas }.random()
        ajustes.triviaUsadas = (if (libres.isEmpty()) emptySet() else usadas) + clave(p)
        return p
    }

    /** Por qué no se puede jugar ahora, o null si se puede. */
    private fun noSePuede(): String? = when {
        fase != Fase.EN_VIVO -> "Primero conéctate a un live"
        lector.callado -> "Quita la pausa primero"
        else -> null
    }

    fun lanzaTrivia(cuantas: Int): String? = noSePuede() ?: run {
        juegos.cierraVotacion(); juegos.termina()
        if (juegos.trivia(System.currentTimeMillis(), cuantas)) { avisa(); null } else "No hay preguntas"
    }

    lateinit var hinchas: Hinchas; private set
    /** La cola de canciones por cantar o de consultas por responder. */
    lateinit var turnos: Cola; private set
    lateinit var ruta: Ruta; private set

    /** Lo que hace cada tipo de live con lo suyo. Nulo si salió bien. */
    private fun hace(a: Accion): String? {
        val ahora = System.currentTimeMillis()
        return when (a) {
            Accion.PARTIDO -> hinchas.partido(ahora)
            Accion.BARRA -> hinchas.alienten(ahora)
            Accion.ATIENDE -> turnos.siguiente()
            Accion.CALIFICA -> turnos.califica(ahora)
            Accion.PREGUNTA, Accion.RONDA -> { juegos.cierraVotacion(); juegos.termina(); if (juegos.trivia(ahora, if (a == Accion.RONDA) 5 else 1)) null else "No hay preguntas" }
            Accion.RUMBO -> ruta.rumbo()
            Accion.PARADA -> ruta.llega()
            Accion.DONDE -> ruta.donde(datos?.let { ahora - it.dura(ahora) } ?: 0, ahora)
            else -> "No está en este tipo de live"
        }
    }

    fun comoVaLoPropio(ahora: Long): String = when (ajustes.tipoLive) { TipoLive.HINCHAS -> hinchas.estado(ahora); TipoLive.KARAOKE, TipoLive.CONSULTAS -> turnos.estado(ahora); TipoLive.AVENTURA -> ruta.estado(); else -> "" }

    fun atiende(p: Cola.Puesto): String? = noSePuede() ?: turnos.atiende(p).also { avisa() }

    /** Quien transmite escribió una orden en su chat. Verdadero si lo era, aunque no se pudiera cumplir. */
    private fun ordena(mensaje: String): Boolean {
        val o = Ordenes.lee(mensaje) ?: return false
        val rock = ajustes.tipoLive == TipoLive.ROCKOLA
        when (o.orden) {
            Ordenes.Orden.SIGUIENTE -> if (rock) siguienteCancion() else if (ajustes.tipoLive == TipoLive.KARAOKE || ajustes.tipoLive == TipoLive.CONSULTAS) lanza(Accion.ATIENDE) else return false
            Ordenes.Orden.PAUSA -> if (rock) musicaEnPausa = true else return false
            Ordenes.Orden.SIGUE -> if (rock) musicaEnPausa = false else return false
            Ordenes.Orden.HAZ -> lanza(o.accion!!)
        }
        Puntos.oye?.invoke("orden $mensaje")
        return true
    }

    fun lanza(a: Accion): String? = if (a == Accion.MARCADOR && ajustes.tipoLive == TipoLive.HINCHAS) noSePuede() ?: hinchas.comoVamos() else if (a == Accion.MARCADOR) diceComoVamos() else noSePuede() ?: animador.lanza(a, System.currentTimeMillis(), datos).also { avisa() }

    /** Enseña un producto en el live, o deja de enseñarlo si ya era ese. */
    fun muestra(p: Producto): String? = noSePuede() ?: run {
        if (tienda.enPantalla?.id == p.id) tienda.esconde() else dice(tienda.muestra(p), "muestra")
        avisa(); null
    }

    /** Cambia todo de una vez: cronómetros, botones, audios y retos. */
    fun ponTipo(t: TipoLive) {
        if (t == ajustes.tipoLive) return
        if (ajustes.tipoLive == TipoLive.ROCKOLA) { rockola.corta(); musicaEnPausa = false }
        if (ajustes.tipoLive == TipoLive.TRIVIA) juegos.termina()
        ajustes.tipoLive = t
        ajustes.usaTipo(t)
        animador.cambia(); hinchas.corta(); turnos.cambia(t); ruta.corta()
        version++
        avisa()
    }

    fun lanzaVotacion(): String? = noSePuede() ?: run {
        juegos.termina()
        if (juegos.vota(ajustes.votaPregunta.trim().ifEmpty { "¿Qué eligen?" }, ajustes.votaOpciones.split('\n'), ajustes.votaSeg, System.currentTimeMillis())) { avisa(); null }
        else "Escribe al menos dos opciones en la pestaña Juegos"
    }

    fun terminaJuego() { animador.corta(); if (juegos.votacion != null) juegos.cierraVotacion() else juegos.termina(); avisa() }

    fun diceComoVamos(): String? = noSePuede() ?: run {
        val t = if (narrador.activa) narrador.comoVa(System.currentTimeMillis()) else juegos.tabla()
        if (t == null) "Todavía no hay puntos" else { dice(Dicho(t), "comovamos"); null }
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
    fun perfil(): Perfil = perfil ?: Perfil(ajustes, sonidos) { catalogo.busca(Sonidos.base(it)) }.also { perfil = it }

    /** Después de recuperar un perfil, para usar las voces y los audios nuevos. */
    /** Escucha cómo se anunciará un potenciador. */
    fun pruebaPotenciador(t: Potenciadores.Tipo) {
        val d = Dicho(Narrador.fraseDe(t, potenciadores.nombre(t), true, "María", 5, 10), t.sonido, resto = "Fue María.")
        callaEfectos()
        val (x, partes) = monta(d, true)
        lector.pruebaMomento(x, partes, Emocion.de(d))
    }

    fun cambioTodo() { version++; lector.enciende(); avisa() }

    /** El resumen del live para leerlo en la pantalla, con las monedas. Nunca se dice en voz alta. */
    fun cuentas(ahora: Long): String {
        val d = datos ?: return "Aparecerá cuando te conectes a un live."
        val n = { x: Long -> Numeros.cifra(x) }
        val v = ArrayList<String>()
        if (ajustes.tipoLive == TipoLive.VENTA) {
            val p = tienda.pedidos.filter { !it.entregado }
            if (p.isNotEmpty()) v.add("Pedidos por entregar: ${p.size}\n" + p.takeLast(15).reversed().joinToString("\n") { "${Filtro.nombreEscrito(it.nombre, it.usuario)}: " + it.escrito().replace("\n", ", ") + if (it.avisado) " (dice que ya pagó)" else "" } + "\n")
            if (tienda.dudas.isNotEmpty()) v.add("Sin responder\n" + tienda.dudas.takeLast(6).reversed().joinToString("\n") { "${Filtro.nombreEscrito(it.nombre, it.usuario)}: ${it.texto}" } + "\n")
        }
        val r = v; r.addAll(listOf("Llevas ${Numeros.tiempo(d.dura(ahora))} en vivo"))
        if (d.hayPublico) r.add("Viéndote: ${n(d.viendo)} · máximo ${n(d.pico)}")
        r.add("Monedas: ${n(d.monedas)} en ${n(d.regalos)} ${if (d.regalos == 1L) "regalo" else "regalos"}")
        r.add("Seguidores nuevos: ${n(d.siguieron.size.toLong())}")
        r.add("Taps: ${n(d.taps)} · Compartidos: ${n(d.compartidas)}")
        for ((t, m) in listOf("Más monedas" to d.porRegalar, "Más taps" to d.porTaps, "Más compartidos" to d.porCompartir)) {
            val l = d.primeros(m, 3)
            if (l.isNotEmpty()) r.add("\n$t\n" + l.withIndex().joinToString("\n") { (i, x) -> "${i + 1}. ${x.nombre}: ${n(x.cuanto)}" })
        }
        if (animador.apartados.isNotEmpty()) r.add("\nApartados\n" + animador.apartados.takeLast(30).joinToString("\n") { "Producto ${it.producto}: ${Filtro.nombreEscrito(it.quien, it.usuario)} (@${it.usuario})" + if (it.espera) ", en espera" else "" })
        if (d.llegoTarde) r.add("\nLos rankings y las monedas cuentan desde que se conectó la app.")
        return r.joinToString("\n")
    }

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
        if (this::lector.isInitialized) { lector.limpia(); lector.enLlamada = false; callaEfectos() }
        if (this::juegos.isInitialized) juegos.termina()
        if (this::rockola.isInitialized) { rockola.corta(); tocador.corta(); musicaEnPausa = false; oyendo = 0 }
        narrador = nuevoNarrador()
        avisa()
    }

    private fun recibe(llegado: Evento) {
        if (llegado.tipo == Tipo.BATALLA) {
            llegado.batalla?.tarjeta?.let { potenciadores.anota(it.tipo, System.currentTimeMillis()) }
            for (d in narrador.llega(llegado.batalla ?: return, System.currentTimeMillis())) narra(d)
            avisa()
            return
        }
        datos?.anota(llegado)
        // Quién está en el live, para el sorteo entre todos. No entran quien transmite ni los silenciados.
        if (llegado.usuario.isNotEmpty() && !llegado.usuario.equals(cuenta, true)) { if (llegado.usuario.lowercase() in ajustes.silenciados) animador.seFue(llegado.usuario) else animador.vio(llegado.usuario, llegado.nombre, System.currentTimeMillis()) }
        if (foto.isEmpty() && llegado.foto.isNotEmpty() && llegado.usuario.equals(cuenta, true)) foto = llegado.foto
        if (llegado.tipo == Tipo.TAP || llegado.tipo == Tipo.PUBLICO || llegado.tipo == Tipo.ENTRA) {
            // Llegan muchos por segundo: la pantalla se actualiza como máximo una vez por segundo.
            val t = SystemClock.elapsedRealtime()
            if (t - ultimoAviso > 1000) { ultimoAviso = t; avisa() }
            if (llegado.tipo != Tipo.ENTRA) return
        }
        if (llegado.tipo == Tipo.FIN) {
            val d = datos
            juegos.termina()
            if (d != null && ajustes.informes) lector.informa(resumidor.cierre(d, System.currentTimeMillis(), apodo()))
            return
        }
        if (llegado.usuario.lowercase() in ajustes.silenciados) return
        val e = completa(llegado)
        var frase = filtro.frase(e, ajustes.reglas(), SystemClock.elapsedRealtime())
        if (e.tipo == Tipo.ENTRA && frase == null) return
        if (e.tipo == Tipo.CHAT) {
            val ahora = System.currentTimeMillis()
            // Solo manda la cuenta que transmite, por su usuario: nadie puede hacerse pasar por ella con el nombre.
            if (e.usuario.equals(cuenta, true) && ordena(llegado.texto)) frase = null
            // Las respuestas y los votos se cuentan, pero no se leen uno por uno. Quien transmite no juega en su propio live.
            val juega = !e.usuario.equals(cuenta, true) && (juegos.llega(e.usuario, e.nombre, llegado.texto, ahora) || animador.chat(e.usuario, e.nombre, llegado.texto, ahora) || propio(e, llegado.texto, ahora))
            // Cuenta lo que le escriben a quien vende, con su arroba o sin ella; no lo que se dicen entre ellos.
            val vendio = !juega && ajustes.tipoLive == TipoLive.VENTA && !e.usuario.equals(cuenta, true) && e.respondeA.all { ajustes.alMencionar(it) != null } &&
                !Filtro.tieneGroseria(e.texto, ajustes.reglas().groserias) && vende(e, ahora)
            if (juega || vendio || (ajustes.narra && ajustes.rectaFinal && narrador.recta(ahora))) frase = null
            else if (ajustes.tipoLive == TipoLive.ROCKOLA && !e.usuario.equals(cuenta, true)) {
                if (e.respondeA.all { ajustes.alMencionar(it) != null } && rockola.chat(e.usuario, llama(e.nombre, e.usuario), e.texto, ahora)) frase = null
                else if (ajustes.numeroLive("rock_lee") == 0 && tocador.suena) frase = null
            }
        }
        lineas.addLast(Linea(e, frase != null && !lector.callado))
        while (lineas.size > 40) lineas.removeFirst()
        version++
        if (e.tipo == Tipo.REGALO) {
            val r = regalo(e)
            anotaRegalo(r)
            val monedas = ((if (r.monedas > 0) r.monedas else e.monedas).toLong() * maxOf(1, e.cantidad)).coerceAtMost(1_000_000).toInt()
            val lado = if (ajustes.tipoLive == TipoLive.HINCHAS && !e.usuario.equals(cuenta, true)) hinchas.regalo(e.usuario, e.nombre, r, monedas) else -1
            // La canción que se le puso a ese regalo o, si no tiene, la de su equipo.
            val s = if (lado >= 0 && sonidos.elegido(r, catalogo, ajustes.tipoLive) == null) sonidos.de(if (lado == 0) Hinchas.CANTO_MIO else Hinchas.CANTO_RIVAL) ?: sonidoDe(e) else sonidoDe(e)
            // Primero las gracias y después qué hacer para pedir la canción, todo junto.
            val pide = StringBuilder()
            if (ajustes.tipoLive == TipoLive.ROCKOLA) { juntando = pide; rockola.regalo(e.usuario, llama(e.nombre, e.usuario), regalo(e).monedas.let { if (it > 0) it else e.monedas }, e.cantidad, System.currentTimeMillis()); juntando = null }
            else if (!e.usuario.equals(cuenta, true)) {
                val ahora = System.currentTimeMillis()
                when (ajustes.tipoLive) { TipoLive.KARAOKE, TipoLive.CONSULTAS -> pide.append(turnos.regalo(e.usuario, e.nombre, monedas, ahora)); TipoLive.AVENTURA -> pide.append(ruta.regalo(e.usuario, e.nombre, monedas, ahora)); TipoLive.TRIVIA -> juegos.adelantaPista(ahora); else -> {} }
            }
            lector.regalo(((if (s == null || s.gracias) frase.orEmpty() else "") + pide).trim(), e.usuario, s?.let { audio(it) }, e)
        } else if (frase != null) {
            lector.di(frase, e.usuario, false, e)
            if (porDecir.isEmpty() && e.tipo == Tipo.CHAT && ajustes.responde && e.respondeA.all { ajustes.alMencionar(it) != null } && !e.usuario.equals(cuenta, true))
                contesta.responde(e.texto, llama(e.nombre, e.usuario), System.currentTimeMillis())?.let { lector.contesta(it) }
        }
        if (porDecir.isNotEmpty()) { lector.contesta(porDecir); porDecir = "" }
        avisa()
    }

    /** Lo que se escribe para la barra, la cola o el camino, según el tipo de live. */
    private fun propio(e: Evento, texto: String, ahora: Long): Boolean = when (ajustes.tipoLive) {
        TipoLive.HINCHAS -> hinchas.chat(e.usuario, texto, ahora)
        TipoLive.KARAOKE, TipoLive.CONSULTAS -> e.respondeA.all { ajustes.alMencionar(it) != null } && turnos.chat(e.usuario, e.nombre, e.texto, ahora)
        TipoLive.AVENTURA -> ruta.chat(e.usuario, e.nombre, texto, ahora)
        else -> false
    }

    /** Los que ya te mandaron alguna vez salen entre los principales. */
    private fun anotaRegalo(r: Regalo) { val id = "${r.id}"; if (r.id > 0 && id !in ajustes.regalosVistos) ajustes.regalosVistos = (ajustes.regalosVistos.toList().takeLast(199) + id).toSet() }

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
        return sonidos.para(r, valor, catalogo, ajustes.tipoLive)
    }

    private fun regalo(e: Evento): Regalo = catalogo.busca(e.regalo) ?: Regalo(e.regalo, e.texto, e.monedas, "")

    fun comoSeDice(r: Regalo): String = sonidos.nombre(r.id).ifEmpty { r.nombre }

    private fun audio(s: Sonido) = Parlante.Parte(1f) { sonidos.lee(s) }

    /** Suena tal como sonará en el live. */
    fun pruebaRegalo(r: Regalo, t: TipoLive = TipoLive.CLASICO) {
        val propio = if (r.id > 0) sonidos.para(r, r.monedas, catalogo, t) else sonidos.solo(r.id, t) ?: sonidos.de(r.id)
        val s = propio ?: Sonidos.PRESTADOS[r.id]?.let { sonidos.de(it) }
        val juego = Sonidos.DE_JUEGOS.firstOrNull { it.id == r.id }
        callaEfectos()
        if (juego != null) { val d = Dicho(juego.ejemplo, r.id, resto = juego.resto); val (x, partes) = monta(d, true); lector.pruebaMomento(x, partes, Emocion.de(d)); return }
        val t = if (propio != null && !propio.gracias) "" else if (s == null || s.gracias) "María regaló " + (if (r.id < 0) (sonidos.niveles().firstOrNull { it.id == r.id }?.let { n -> if (n.desde == 1) "un regalo de una moneda" else "un regalo de ${n.desde} monedas" } ?: "un regalo") else Decir.regalo(comoSeDice(r), 1)) + ". ¡Muchas gracias!" else ""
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
