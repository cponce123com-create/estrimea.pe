package pe.botonera.live.chat

/** Qué clase de live es. Cada uno trae sus propios cronómetros, botones y audios. El número se guarda: no lo cambies. */
enum class TipoLive(val numero: Int, val nombre: String, val para: String) {
    CLASICO(0, "Clásico", "Conversar con tu comunidad, con regalos y concursos."),
    BATALLA(1, "Batallas", "Marcador narrado, predicciones y castigos. Entre batalla y batalla, reconoce a quien da más taps."),
    PODIO(2, "Podio", "Subes invitados a conversar: turnos con cronómetro y temas de charla."),
    CHUPI(3, "Chupi Stream", "Brindis con cronómetro, pedidos musicales y regalos que suenan a botella."),
    VENTA(4, "Venta", "Contesta con tu catálogo, anota los pedidos y lanza el comercial."),
    CALLE(5, "En la calle", "El público te hace pasar roche: cada regalo dispara un sonido."),
    ROCKOLA(6, "Rockola", "Tu público pide canciones de tu repertorio con un regalo, y suenan una tras otra."),
    HINCHAS(7, "Hinchas", "Tu equipo contra el rival: los regalos hacen los goles y suena la barra."),
    KARAOKE(8, "Karaoke", "Cantas tú: el público pide la canción y después te pone nota."),
    TRIVIA(9, "Trivia", "Preguntas por temas para aprender jugando, con tabla de puntos."),
    CONSULTAS(10, "Consultas", "Respondes preguntas por turnos. Con un regalo pasan adelante."),
    AVENTURA(11, "Aventura", "Sales de paseo o de campamento: paradas, y el público decide por dónde ir.");

    /** Lo que se puede lanzar desde la ventana flotante en este tipo de live. */
    val acciones: List<Accion> get() = when (this) {
        CLASICO -> listOf(Accion.SORTEO, Accion.RULETA, Accion.PEDIDO, Accion.TEMA)
        BATALLA -> listOf(Accion.MARCADOR, Accion.APLAUSO, Accion.RULETA, Accion.SORTEO)
        PODIO -> listOf(Accion.TURNO, Accion.TEMA, Accion.SORTEO)
        CHUPI -> listOf(Accion.SALUD, Accion.PEDIDO, Accion.RULETA, Accion.SORTEO)
        VENTA -> listOf(Accion.ANUNCIO, Accion.OFERTA, Accion.PRODUCTO, Accion.APLAUSO, Accion.SORTEO)
        CALLE -> listOf(Accion.RULETA, Accion.ELIGE, Accion.PEDIDO, Accion.SORTEO)
        ROCKOLA -> listOf(Accion.ROCKOLA, Accion.APLAUSO, Accion.SORTEO)
        HINCHAS -> listOf(Accion.PARTIDO, Accion.BARRA, Accion.MARCADOR, Accion.APLAUSO)
        KARAOKE -> listOf(Accion.ATIENDE, Accion.CALIFICA, Accion.APLAUSO, Accion.SORTEO)
        TRIVIA -> listOf(Accion.PREGUNTA, Accion.RONDA, Accion.MARCADOR, Accion.SORTEO)
        CONSULTAS -> listOf(Accion.ATIENDE, Accion.TEMA, Accion.APLAUSO, Accion.SORTEO)
        AVENTURA -> listOf(Accion.RUMBO, Accion.PARADA, Accion.DONDE, Accion.APLAUSO)
    }

    companion object { fun de(n: Int): TipoLive = values().firstOrNull { it.numero == n } ?: CLASICO }
}

enum class Accion(val nombre: String) {
    SALUD("Brindis"), PEDIDO("Pedido musical"), COMPARTE("Premiar compartidos"), APLAUSO("Taps"), TEMA("Tema"), TURNO("Turno"),
    PRODUCTO("Mostrar"), ANUNCIO("Comercial"), OFERTA("Oferta"), ELIGE("El público elige"), RULETA("Ruleta"), SORTEO("Sorteo"), MARCADOR("Cómo vamos"), ROCKOLA("Invitar"),
    PARTIDO("Partido"), BARRA("La barra"), ATIENDE("Siguiente"), CALIFICA("Jurado"), PREGUNTA("Pregunta"), RONDA("Ronda de 5"), RUMBO("¿Por dónde?"), PARADA("Llegamos"), DONDE("Dónde vamos")
}

/** Algo que la app hace sola cada cierto tiempo. [defecto] son los minutos en cada tipo de live; si no figura, viene apagado. */
class Reloj(val accion: Accion, val clave: String, val nombre: String, val nota: String, val minimo: Int, private val defecto: Map<TipoLive, Int>) {
    fun defecto(t: TipoLive): Int = defecto[t] ?: 0

    companion object {
        val TODOS = listOf(
            Reloj(Accion.SALUD, "salud", "Brindis", "Uno de cada tres es con agua.", 10, mapOf(TipoLive.CHUPI to 20)),
            Reloj(Accion.PEDIDO, "pedido", "Pedido musical", "Elige la canción quien dio más taps desde el pedido anterior.", 3, mapOf(TipoLive.CHUPI to 15)),
            Reloj(Accion.COMPARTE, "comparte", "Premio a quien más comparte", "También elige una canción.", 3, mapOf(TipoLive.CHUPI to 30)),
            Reloj(Accion.APLAUSO, "aplauso", "Reconocer a quien da más taps", "Dice cuántos taps van y le da las gracias.", 3, mapOf(TipoLive.BATALLA to 10, TipoLive.VENTA to 10, TipoLive.KARAOKE to 15, TipoLive.AVENTURA to 20)),
            Reloj(Accion.TEMA, "tema", "Tema de conversación", "Lanza una pregunta para que no se apague la charla.", 3, mapOf(TipoLive.PODIO to 10)),
            Reloj(Accion.ELIGE, "elige", "El público elige qué haces", "Votación con las opciones de la ruleta.", 5, mapOf(TipoLive.CALLE to 15)),
            Reloj(Accion.ANUNCIO, "anuncio", "Comercial", "Anuncia tus productos por turnos.", 3, mapOf(TipoLive.VENTA to 10)),
            Reloj(Accion.ROCKOLA, "rockola", "Invitar a pedir", "Dice cómo se pide y nombra ocho canciones, por turnos.", 3, mapOf(TipoLive.ROCKOLA to 10)),
            Reloj(Accion.PREGUNTA, "pregunta", "Preguntar sola", "Una pregunta del tema que elijas.", 2, mapOf(TipoLive.TRIVIA to 3)),
            Reloj(Accion.BARRA, "barra", "Llamar a la barra", "Cuenta quiénes son más en el chat.", 5, mapOf(TipoLive.HINCHAS to 15)),
            Reloj(Accion.DONDE, "donde", "Decir dónde vamos", "Para quienes recién llegan.", 5, mapOf(TipoLive.AVENTURA to 15)))
    }
}

/**
 * Anima el live según su tipo: cronómetros, brindis, pedidos, turnos, retos, ruleta, sorteos y ventas.
 * No depende de Android. Se usa desde el hilo principal.
 */
class Animador(
    private val tipo: () -> TipoLive,
    private val minutos: (Reloj) -> Int,
    private val texto: (String) -> String,
    private val numero: (String) -> Int,
    private val temas: () -> List<String>,
    private val decir: (nombre: String, usuario: String) -> String,
    /** Deja listo para decir lo que escribió alguien, o null si no se debe repetir. */
    private val limpia: (String) -> String?,
    private val di: (Dicho) -> Unit,
    private val vota: (opciones: List<String>) -> Boolean,
    private val azar: (Int) -> Int = { kotlin.random.Random.nextInt(it) },
    /** Lo del modo Venta: el comercial de turno, la oferta elegida, qué hacer con lo apartado y qué mostrar. */
    private val comercial: () -> Dicho? = { texto("anuncio").trim().let { if (it.isEmpty()) null else Dicho(it) } },
    private val oferta: (Long) -> Dicho? = { null },
    private val alApartar: (usuario: String, nombre: String, producto: Int) -> Unit = { _, _, _ -> },
    private val vendiendoAhora: (Long) -> String = { "" },
    private val rockola: () -> Dicho? = { null },
    /** Lo que resuelve cada dinámica con lo suyo. Devuelve por qué no se pudo, o null. */
    private val otra: (Accion) -> String? = { "No está en este tipo de live" }
) {
    class Pedido(val quien: String, val que: String)
    class Apartado(val producto: Int, val quien: String, val usuario: String, val espera: Boolean)

    private val proximos = HashMap<String, Long>()
    private val bases = HashMap<String, HashMap<String, Long>>()
    private var dichoMs = 0L
    private var brindis = 0

    private var elige: Pair<String, Long>? = null
    val pedidos = ArrayList<Pedido>()

    private var turnoFin = 0L
    private var turnoAviso = false
    private var usados = HashSet<String>()

    private var palabra = ""
    private var sorteoFin = 0L
    private var sorteoApuro = false
    private val anotados = LinkedHashMap<String, String>()
    var ganador = ""; private set
    /** Cuándo se puede ver en la pantalla quién ganó: no antes de que se diga. */
    private var girandoHasta = 0L
    private var girando = 0

    /** Quién está en el live: la última vez que se supo de cada persona. TikTok avisa cuando alguien entra, pero no cuando se va. */
    private class Presente(val nombre: String, val ms: Long)
    private val presentes = LinkedHashMap<String, Presente>()
    private val yaGanaron = HashSet<String>()

    /** Se supo de alguien: entró, escribió, dio taps o mandó un regalo. */
    fun vio(usuario: String, nombre: String, ahora: Long) {
        val u = usuario.lowercase()
        val antes = presentes.remove(u)
        if (presentes.size >= 20_000) presentes.remove(presentes.keys.first())
        presentes[u] = Presente(nombre.ifBlank { antes?.nombre.orEmpty() }, ahora)
    }
    fun seFue(usuario: String) { presentes.remove(usuario.lowercase()) }

    /** Los que entrarían ahora a un sorteo entre todos. Quien ya ganó en este live no vuelve a entrar. */
    private fun participan(ahora: Long): List<Pair<String, String>> {
        val m = numero("sorteo_min")
        return presentes.entries.filter { it.key !in yaGanaron && (m == 0 || ahora - it.value.ms <= m * 60_000L) }.map { it.key to it.value.nombre }
    }
    fun cuantosParticipan(ahora: Long) = participan(ahora).size

    private var producto = 0
    private var ventaHasta = 0L
    val apartados = ArrayList<Apartado>()

    val sorteando: Boolean get() = sorteoFin > 0 || girandoHasta > 0
    val vendiendo: Boolean get() = ventaHasta > 0
    val enTurno: Boolean get() = turnoFin > 0
    val ocupado: Boolean get() = sorteando || vendiendo || enTurno

    /** Empieza otro live: nada de lo anterior vale. */
    fun olvida() {
        proximos.clear(); bases.clear(); pedidos.clear(); apartados.clear(); usados.clear()
        brindis = 0; producto = 0; elige = null; ganador = ""; dichoMs = 0; presentes.clear(); yaGanaron.clear()
        corta()
    }

    /** Al cambiar de tipo de live o de minutos, los plazos empiezan de nuevo. */
    fun reprograma(clave: String? = null) { if (clave == null) proximos.clear() else proximos.remove(clave) }

    /** Otro tipo de live: se corta lo que hubiera y se limpian los avisos. Los apartados quedan para el resumen. */
    fun cambia() { reprograma(); corta(); ganador = ""; elige = null }

    fun corta() { turnoFin = 0; sorteoFin = 0; girandoHasta = 0; anotados.clear(); ventaHasta = 0 }

    /** Una vez por segundo. [libre]: no hay batalla, juego ni pausa que lo impida. */
    fun tic(ahora: Long, d: Estadisticas?, libre: Boolean) {
        if (turnoFin > 0) {
            if (ahora >= turnoFin) { turnoFin = 0; di(Dicho("¡Se acabó el turno! Que pase el siguiente.", TURNO)) }
            else if (!turnoAviso && turnoFin - ahora <= 60_000) { turnoAviso = true; di(Dicho("Queda un minuto de este turno.")) }
        }
        if (girandoHasta in 1..ahora) girandoHasta = 0
        if (sorteoFin > 0) {
            if (ahora >= sorteoFin) sortea(ahora)
            else if (!sorteoApuro && sorteoFin - ahora <= 15_000) { sorteoApuro = true; di(Dicho("Quedan quince segundos para entrar al sorteo. Escriban $palabra.")) }
        }
        if (ventaHasta in 1..ahora) { ventaHasta = 0; if (apartados.none { it.producto == producto }) di(Dicho("El producto ${Numeros.solo(producto.toLong())} sigue disponible.")) }
        elige?.let { if (ahora > it.second) elige = null }
        for (r in Reloj.TODOS) {
            val m = minutos(r)
            if (m <= 0) { proximos.remove(r.clave); continue }
            // El de los taps empieza a la mitad, para que no salga pegado al comercial.
            val toca = proximos.getOrPut(r.clave) { ahora + m * 60_000L / if (r.accion == Accion.APLAUSO || r.accion == Accion.PREGUNTA) 2 else 1 }
            if (!libre || ocupado || ahora < toca || ahora - dichoMs < 30_000) continue
            proximos[r.clave] = ahora + m * 60_000L
            // Si no hay nada que decir, por ejemplo porque nadie dio taps, se deja para la próxima.
            if (lanza(r.accion, ahora, d) == null) { dichoMs = ahora; return }
        }
    }

    /** Hace algo ahora mismo. Devuelve por qué no se pudo, o null si salió bien. */
    fun lanza(a: Accion, ahora: Long, d: Estadisticas?): String? {
        when (a) {
            Accion.SALUD -> salud()
            Accion.PEDIDO -> return pide(d?.porTaps, "pedido", "dio más taps", "Todavía nadie ha dado taps", ahora)
            Accion.COMPARTE -> return pide(d?.porCompartir, "comparte", "compartió más el live", "Todavía nadie ha compartido el live", ahora)
            Accion.APLAUSO -> {
                val x = mejor(d?.porTaps, "aplauso") ?: return "Todavía nadie ha dado taps"
                val n = decir(x.first.nombre, x.first.usuario)
                val van = (d?.taps ?: 0).let { if (it >= 100) "Ya van ${Numeros.solo(if (it > 1000) it / 100 * 100 else it)} taps en el live. " else "" }
                val con = "es quien más taps dio en este rato, con ${Numeros.antes(x.second, false)}. ¡Muchas gracias!"
                di(Dicho("$van¡Un aplauso para $n! ${con.replaceFirstChar { it.uppercase() }}", APLAUSO, resto = "$van$n $con"))
            }
            Accion.TEMA -> {
                val todos = temas()
                if (todos.isEmpty()) return "No hay temas"
                val libres = todos.filter { it !in usados }.ifEmpty { usados.clear(); todos }
                val t = libres[azar(libres.size)]
                usados.add(t)
                di(Dicho("Tema para conversar. $t"))
            }
            Accion.TURNO -> {
                val m = numero("turno_min").coerceIn(1, 30)
                turnoFin = ahora + 3_000 + m * 60_000L; turnoAviso = m == 1
                di(Dicho("Empieza el turno. Tienes ${Numeros.cosa(m.toLong(), "minuto", "minutos", false)}."))
            }
            Accion.PRODUCTO -> {
                producto++; ventaHasta = ahora + 5 * 60_000L
                di(Dicho("¡Producto número ${Numeros.solo(producto.toLong())}! El primero que escriba mío, se lo lleva."))
            }
            Accion.ANUNCIO -> {
                di(comercial() ?: return "Primero agrega productos a tu catálogo")
            }
            Accion.OFERTA -> di(oferta(ahora) ?: return "Elige el producto y el precio de la oferta")
            Accion.ROCKOLA -> di(rockola() ?: return "Primero elige tus canciones")
            Accion.MARCADOR -> return "Todavía no hay batalla"
            Accion.ELIGE -> if (!vota(opciones().shuffled().take(3))) return "Escribe al menos dos opciones para la ruleta"
            Accion.RULETA -> { val g = gira() ?: return "Escribe al menos dos opciones para la ruleta"; di(Dicho("Gira la ruleta, y toca: ¡$g!", RULETA, resto = "Toca: ¡$g!")) }
            Accion.SORTEO -> if (girandoHasta > ahora) return "Ya se está sorteando" else if (numero("sorteo_modo") == 0) {
                val l = participan(ahora)
                if (l.isEmpty()) return if (yaGanaron.isEmpty()) "Todavía no se sabe quién está en el live" else "Ya ganaron todos los que están"
                sorteaEntre(l, ahora)
            } else {
                palabra = texto("sorteo_palabra").trim().ifEmpty { "yo" }
                val s = numero("sorteo_seg").coerceIn(20, 300)
                val premio = texto("sorteo_premio").trim().trimEnd('.')
                val t = "¡Hay sorteo!" + (if (premio.isEmpty()) "" else " Se sortea: $premio.") + " Para participar, escriban la palabra $palabra. Tienen ${if (s % 60 == 0) Numeros.cosa(s / 60L, "minuto", "minutos", false) else Numeros.cosa(s.toLong(), "segundo", "segundos", false)}."
                anotados.clear(); ganador = ""; sorteoApuro = s < 30
                sorteoFin = ahora + 3_000 + t.length * 70 + s * 1000L
                di(Dicho(t))
            }
            else -> return otra(a)
        }
        return null
    }

    private fun salud() {
        brindis++
        val tope = numero("brindis_tope").coerceIn(1, 12)
        val que = texto("brindis").trim().trimEnd('.').ifEmpty { "un sorbo" }
        val conTrago = brindis - brindis / 3
        di(Dicho(when {
            brindis % 3 == 0 -> "¡Salud, pero con agua! Hay que llegar enteros al final."
            conTrago > tope -> "¡Salud con agua! Por hoy ya hubo bastantes brindis."
            else -> listOf("¡Salud con toda la gente del chat! Toca $que.", "¡Arriba, abajo, al centro y adentro! Toca $que.", "¡Un brindis por ustedes que nos acompañan! Toca $que.")[(brindis / 2) % 3]
        }, SALUD, resto = if (brindis % 3 == 0 || conTrago > tope) "Esta vez, con agua." else "Toca $que."))
    }

    /** Quien más sumó desde la última vez, con cuánto. */
    private fun mejor(m: Map<String, Estadisticas.Persona>?, clave: String): Pair<Estadisticas.Persona, Long>? {
        if (m.isNullOrEmpty()) return null
        val base = bases.getOrPut(clave) { HashMap() }
        var quien: Estadisticas.Persona? = null
        var cuanto = 0L
        for (p in m.values) { val n = p.cuanto - (base[p.usuario] ?: 0); if (n > cuanto) { cuanto = n; quien = p } }
        val x = quien ?: return null
        base.clear()
        for (p in m.values) base[p.usuario] = p.cuanto
        return x to cuanto
    }

    private fun pide(m: Map<String, Estadisticas.Persona>?, clave: String, porque: String, falta: String, ahora: Long): String? {
        val (p, _) = mejor(m, clave) ?: return falta
        elige = p.usuario.lowercase() to ahora + 3 * 60_000L
        val n = decir(p.nombre, p.usuario)
        di(Dicho("¡Es momento del pedido musical! $n es quien $porque, así que elige la canción. $n, escríbela en el chat.", PEDIDO, resto = "$n es quien $porque. $n, escribe tu canción en el chat."))
        return null
    }

    private fun opciones(): List<String> = texto("ruleta").split('\n').map { it.trim().trimEnd('.') }.filter { it.isNotEmpty() }
    private fun gira(): String? = opciones().let { if (it.size < 2) null else it[azar(it.size)] }
    /** Verdadero si el mensaje era para un juego: esos no se leen en voz alta. */
    fun chat(usuario: String, nombre: String, mensaje: String, ahora: Long): Boolean {
        val u = usuario.lowercase()
        val t = " ${enLlano(mensaje)} "
        elige?.let { (quien, _) ->
            if (quien == u && t.length > 4) {
                val que = limpia(mensaje) ?: return false
                elige = null
                val n = decir(nombre, usuario)
                pedidos.add(0, Pedido(n, que)); while (pedidos.size > 10) pedidos.removeAt(pedidos.size - 1)
                di(Dicho("$n pide: $que"))
                return true
            }
        }
        if (sorteoFin > 0 && " ${enLlano(palabra)} " in t) { if (anotados.size < 20_000) anotados[u] = nombre; return true }
        if (ventaHasta > 0 && MIO.any { it in t }) {
            val de = apartados.filter { it.producto == producto }
            if (de.any { it.usuario == u }) return true
            val n = decir(nombre, usuario)
            apartados.add(Apartado(producto, n, u, de.isNotEmpty())); if (apartados.size > 200) apartados.removeAt(0)
            if (de.isEmpty()) { alApartar(u, n, producto); ventaHasta = minOf(ventaHasta, ahora + 60_000); di(Dicho("¡Apartado! El producto ${Numeros.solo(producto.toLong())} es para $n.", APARTADO, resto = "El producto ${Numeros.solo(producto.toLong())} es para $n.")) }
            else if (de.size == 1) di(Dicho("$n queda en lista de espera."))
            return true
        }
        return false
    }

    /** Cierra el sorteo de la palabra. */
    private fun sortea(ahora: Long) {
        sorteoFin = 0
        if (anotados.isEmpty()) { ganador = "Nadie participó"; di(Dicho("Se cerró el sorteo y nadie participó.")); return }
        val t = "Se cerró el sorteo con ${Numeros.cosa(anotados.size.toLong(), "participante", "participantes", false)}."
        di(Dicho(t))
        gira(anotados.map { it.key to it.value }, ahora + t.length * 70)
        anotados.clear()
    }

    /** El sorteo entre todos los que están: los nombra, gira la ruleta y dice quién ganó. */
    private fun sorteaEntre(l: List<Pair<String, String>>, ahora: Long) {
        val premio = texto("sorteo_premio").trim().trimEnd('.')
        var letras = 0
        fun habla(t: String) { letras += t.length; di(Dicho(t)) }
        habla("¡Hay sorteo entre todos los que están en el live!" + if (premio.isEmpty()) "" else " Se sortea: $premio.")
        // Con mucha gente se nombra a una parte, elegida al azar, pero participan todos.
        val mezcla = l.toMutableList().also { for (i in it.indices.reversed()) { val k = azar(i + 1); val x = it[i]; it[i] = it[k]; it[k] = x } }
        val nombres = mezcla.asSequence().map { decir(it.second, it.first) }.filter { it != Filtro.SIN_NOMBRE && it != "Alguien" }.distinct().take(NOMBRA).toList()
        val otros = l.size - nombres.size
        habla(if (l.size == 1) "Participa una sola persona." else "Participan ${Numeros.cosa(l.size.toLong(), "persona", "personas", true)}.")
        val tandas = nombres.chunked(6)
        for ((i, x) in tandas.withIndex()) {
            val fin = i == tandas.size - 1
            habla(if (!fin || otros > 0) x.joinToString(", ") + if (fin) ", y ${Numeros.cosa(otros.toLong(), "persona", "personas", true)} más." else "," else if (x.size == 1) (if (i > 0) "y " else "") + "${x[0]}." else x.dropLast(1).joinToString(", ") + " y ${x.last()}.")
        }
        habla("¿Quién será? ¡Que gire la ruleta!")
        gira(l, ahora + letras * 75L + (tandas.size + 3) * 400L)
    }

    /** Suena la ruleta y sale quien gana. [desde]: cuándo termina, más o menos, lo que se está diciendo. */
    private fun gira(l: List<Pair<String, String>>, desde: Long) {
        val (u, nombre) = l[azar(l.size)]
        yaGanaron.add(u)
        val n = decir(nombre, u)
        ganador = "Ganó ${Filtro.nombreEscrito(n, u)}, entre ${Numeros.cifra(l.size.toLong())}"
        girando = l.size
        girandoHasta = desde + 7_000
        val dice = if (n == Filtro.SIN_NOMBRE || n == "Alguien") "¡Ganó alguien con un nombre que no puedo leer! Su usuario está en la pantalla." else "¡$n! ¡Felicidades, $n!"
        di(Dicho("Y la suerte elige a", GIRA))
        di(Dicho(dice, SORTEO, resto = dice, aSuTurno = true))
    }

    /** Lo que está pasando y lo que viene, para la pantalla. */
    fun estado(ahora: Long): String {
        val r = ArrayList<String>()
        vendiendoAhora(ahora).let { if (it.isNotEmpty()) r.add(it) }
        if (turnoFin > ahora) r.add("Turno: quedan ${reloj(turnoFin - ahora)}")
        if (sorteoFin > ahora) r.add("Sorteo con «$palabra»: ${anotados.size} ${if (anotados.size == 1) "anotado" else "anotados"}, cierra en ${reloj(sorteoFin - ahora)}") else if (girandoHasta > ahora) r.add("Sorteando entre $girando ${if (girando == 1) "persona" else "personas"}") else if (ganador.isNotEmpty()) r.add("Sorteo: $ganador")
        if (ventaHasta > 0) r.add("Producto $producto abierto: esperando «mío»")
        if (tipo() == TipoLive.VENTA) apartados.lastOrNull { !it.espera }?.let { a -> r.add("Producto ${a.producto}: ${Filtro.nombreEscrito(a.quien, a.usuario)}" + apartados.count { it.producto == a.producto && it.espera }.let { if (it > 0) " y $it en espera" else "" }) }
        elige?.let { if (it.second > ahora) r.add("Esperando la canción de @${it.first}") }
        pedidos.firstOrNull()?.let { r.add("Pedido de ${it.quien}: ${it.que}") }
        val vienen = Reloj.TODOS.filter { minutos(it) > 0 }.mapNotNull { x -> proximos[x.clave]?.let { x.nombre to it } }.sortedBy { it.second }.take(2)
        if (vienen.isNotEmpty()) r.add(vienen.joinToString(" · ") { "${it.first} en ${reloj(maxOf(0, it.second - ahora))}" })
        return r.joinToString("\n")
    }

    companion object {
        const val SALUD = -210L
        const val PEDIDO = -211L
        const val APLAUSO = -212L
        const val TURNO = -213L
        const val RULETA = -214L
        const val SORTEO = -215L
        const val GIRA = -247L
        /** Hasta cuántos nombres se dicen en un sorteo entre todos. */
        const val NOMBRA = 30
        const val APARTADO = -216L

        private val MIO = listOf(" mio ", " mia ", " lo quiero ", " la quiero ", " me lo llevo ", " me la llevo ", " apartame ", " apartamelo ", " apartamela ", " separame ", " separamelo ", " separamela ", " lo compro ", " la compro ")

        fun reloj(ms: Long): String { val s = (ms + 999) / 1000; return "${s / 60}:${(s % 60).toString().padStart(2, '0')}" }
    }
}
