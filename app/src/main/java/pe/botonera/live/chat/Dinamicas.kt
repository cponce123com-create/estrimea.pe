package pe.botonera.live.chat

/** Lo propio de los lives de karaoke y de consultas: una cola que se atiende por turnos, con los regalos primero. No depende de Android. */
class Cola(
    private val tipo: () -> TipoLive,
    private val numero: (String) -> Int,
    private val decir: (nombre: String, usuario: String) -> String,
    /** Deja listo para decir lo que escribió alguien, o null si no se debe repetir. */
    private val limpia: (String) -> String?,
    private val di: (Dicho) -> Unit
) {
    class Puesto(val usuario: String, val nombre: String, val que: String, val pago: Boolean)

    val puestos = ArrayList<Puesto>()
    var ahoraVa: Puesto? = null; private set
    private val esperan = LinkedHashMap<String, Long>()
    private val notas = HashMap<String, Int>()
    private var notaFin = 0L
    private var avisoMs = 0L
    var nota = ""; private set
    private val canta get() = tipo() == TipoLive.KARAOKE
    val calificando: Boolean get() = notaFin > 0

    fun olvida() { puestos.clear(); ahoraVa = null; corta(); nota = "" }
    fun corta() { esperan.clear(); notas.clear(); notaFin = 0 }
    fun quita(p: Puesto) { puestos.remove(p) }
    private var de: TipoLive? = null
    /** Cambió el tipo de live: las canciones pedidas no son consultas, ni al revés. */
    fun cambia(t: TipoLive) { corta(); if ((t == TipoLive.KARAOKE || t == TipoLive.CONSULTAS) && t != de) { if (de != null) olvida(); de = t } }

    /** Un regalo que alcanza da derecho a pedir, o pone adelante lo que ya había pedido. Devuelve qué decirle, o vacío. */
    fun regalo(usuario: String, nombre: String, monedas: Int, ahora: Long): String {
        if (monedas < numero(if (canta) "kara_min" else "consulta_min")) return ""
        val u = usuario.lowercase()
        val i = puestos.indexOfFirst { it.usuario == u && !it.pago }
        val n = decir(nombre, usuario)
        if (i >= 0) { val p = puestos.removeAt(i); mete(Puesto(u, n, p.que, true)); return " $n pasa adelante." }
        esperan[u] = ahora + 3 * 60_000L
        return if (canta) " $n, escribe la canción que quieres que cante." else " $n, escribe tu pregunta."
    }

    private fun mete(p: Puesto) {
        if (p.pago) puestos.add(puestos.indexOfLast { it.pago } + 1, p) else if (puestos.size < 100) puestos.add(p)
    }

    /** Verdadero si el mensaje era un pedido o una nota: esos no se leen uno por uno. */
    fun chat(usuario: String, nombre: String, mensaje: String, ahora: Long): Boolean {
        val u = usuario.lowercase()
        val t = enLlano(mensaje)
        if (notaFin > ahora) {
            val n = t.split(' ').singleOrNull()?.toIntOrNull()
            if (n != null && n in 1..10) { notas[u] = n; return true }
        }
        val debe = esperan[u]?.let { it > ahora } == true
        var que = mensaje.trim()
        if (!debe) {
            if (canta) {
                if (numero("kara_gratis") == 0) return false
                val v = VERBOS.firstOrNull { t.startsWith("$it ") } ?: return false
                que = mensaje.trim().split(Regex("\\s+")).drop(v.count { it == ' ' } + 1).joinToString(" ")
            } else if (!('?' in mensaje || PREGUNTA.any { t.startsWith("$it ") }) || t.count { it == ' ' } < 2) return false
            else PREGUNTA.sortedByDescending { it.length }.firstOrNull { t.startsWith("$it ") }?.let { v -> que = mensaje.trim().split(Regex("\\s+")).drop(v.count { it == ' ' } + 1).joinToString(" ").trimStart(',', ':', '.', ' ') }
        }
        if (enLlano(que).length < 3) return false
        val listo = limpia(que) ?: return debe
        esperan.remove(u)
        val n = decir(nombre, usuario)
        // Cada persona tiene un solo puesto: si escribe otra cosa, cambia lo que pidió sin perder su lugar.
        val i = puestos.indexOfFirst { it.usuario == u }
        if (i >= 0 && !(debe && !puestos[i].pago)) { puestos[i] = Puesto(u, n, listo, puestos[i].pago); return true }
        if (i >= 0) puestos.removeAt(i)
        mete(Puesto(u, n, listo, debe))
        if (debe || ahora - avisoMs > 20_000) { avisoMs = ahora; di(Dicho(if (canta) "$n pide $listo." else "$n, ya anoté tu pregunta.")) }
        return true
    }

    /** Atiende al que sigue. Devuelve por qué no se pudo, o null. */
    fun siguiente(): String? {
        if (puestos.isEmpty()) { ahoraVa = null; return if (canta) "Todavía nadie pide canción" else "Todavía no hay preguntas" }
        val p = puestos.removeAt(0)
        ahoraVa = p; nota = ""; notaFin = 0
        di(if (canta) Dicho("¡Ahora toca cantar! ${p.que}. La pide ${p.nombre}.", ESCENARIO, resto = "${p.que}. La pide ${p.nombre}.") else Dicho("Es el turno de ${p.nombre}. Pregunta: ${p.que}", TOCA, resto = "Es el turno de ${p.nombre}. Pregunta: ${p.que}"))
        return null
    }

    fun atiende(p: Puesto): String? { if (!puestos.remove(p)) return "Ya no está en la cola"; puestos.add(0, p); return siguiente() }

    fun califica(ahora: Long): String? {
        val t = "¡El público es el jurado! Escriban su nota del uno al diez."
        notas.clear(); nota = ""
        notaFin = ahora + 3_000 + t.length * 70 + 30_000
        di(Dicho(t, REDOBLE, resto = "Escriban su nota del uno al diez."))
        return null
    }

    fun tic(ahora: Long) {
        if (notaFin !in 1..ahora) return
        notaFin = 0
        if (notas.isEmpty()) { nota = "Sin notas"; di(Dicho("El jurado se quedó mudo. Nadie puso nota.")); return }
        val d = (notas.values.sum() * 10 + notas.size / 2) / notas.size
        nota = "Nota: ${d / 10}${if (d % 10 > 0) ".${d % 10}" else ""} con ${notas.size} ${if (notas.size == 1) "voto" else "votos"}"
        val v = Numeros.solo((d / 10).toLong()) + if (d % 10 > 0) " punto ${Numeros.solo((d % 10).toLong())}" else ""
        val r = "La nota del público es: $v, con ${Numeros.cosa(notas.size.toLong(), "voto", "votos", false)}."
        di(if (d >= 70) Dicho("$r ¡Un aplauso!", NOTA_ALTA, resto = r) else Dicho("$r ¡A ensayar un poco más!", NOTA_BAJA, resto = r))
    }

    fun estado(ahora: Long): String {
        val r = ArrayList<String>()
        ahoraVa?.let { r.add((if (canta) "Cantando: " else "Atendiendo a ${it.nombre}: ") + it.que + if (canta) " (${it.nombre})" else "") }
        if (notaFin > ahora) r.add("Jurado: ${notas.size} ${if (notas.size == 1) "nota" else "notas"}, cierra en ${Animador.reloj(notaFin - ahora)}") else if (nota.isNotEmpty()) r.add(nota)
        puestos.firstOrNull()?.let { r.add("Sigue: ${it.nombre} · ${it.que}" + if (puestos.size > 1) ", y ${puestos.size - 1} más" else "") } ?: r.add(if (canta) "Nadie espera canción" else "Nadie espera turno")
        return r.joinToString("\n")
    }

    companion object {
        const val ESCENARIO = -240L
        const val REDOBLE = -241L
        const val NOTA_ALTA = -242L
        const val NOTA_BAJA = -243L
        const val TOCA = -244L
        private val VERBOS = listOf("puedes cantar", "canta la de", "cantate la de", "cantate", "cantanos", "canta")
        private val PREGUNTA = listOf("pregunta", "consulta", "tengo una pregunta", "tengo una duda", "una pregunta", "una consulta")
    }
}

/** El live de aventura: las paradas del camino, por dónde seguir y dónde van. No depende de Android. */
class Ruta(private val texto: (String) -> String, private val numero: (String) -> Int, private val decir: (String, String) -> String, private val di: (Dicho) -> Unit, private val vota: (List<String>) -> Boolean) {
    /** Cuántas paradas ya pasaron. */
    var van = 0; private set
    private val eligen = HashMap<String, Long>()

    fun olvida() { van = 0; eligen.clear() }
    fun corta() { eligen.clear() }
    fun paradas() = lineas("ruta_paradas")
    private fun rumbos() = lineas("ruta_rumbos")
    private fun lineas(k: String) = texto(k).split('\n').map { it.trim().trimEnd('.') }.filter { it.isNotEmpty() }

    fun rumbo(): String? = if (vota(rumbos())) null else "Escribe al menos dos caminos en Ajustar"

    fun llega(): String? {
        val l = paradas()
        if (l.isEmpty()) return "Escribe tus paradas en Ajustar"
        if (van >= l.size) return "Ya pasaron todas las paradas"
        val x = l[van++]
        val r = "Es la parada ${Numeros.solo(van.toLong())} de ${Numeros.solo(l.size.toLong())}. " + if (van < l.size) "Después sigue ${l[van]}." else "¡Terminamos la ruta! Gracias por acompañarnos."
        di(Dicho("¡Llegamos! Estamos en $x. $r", PARADA, resto = "Estamos en $x. $r"))
        return null
    }

    /** Para quien recién entra: dónde están, cuánto llevan y qué viene. */
    fun donde(inicio: Long, ahora: Long): String? {
        val l = paradas()
        val lugar = if (van > 0 && van <= l.size) l[van - 1] else texto("ruta_lugar").trim().trimEnd('.')
        val m = (ahora - inicio) / 60_000
        val lleva = if (inicio <= 0 || m < 1) "" else if (m < 60) "Llevamos ${Numeros.cosa(m, "minuto", "minutos", false)} de aventura." else "Llevamos ${Numeros.cosa(m / 60, "hora", "horas", true)}${if (m % 60 > 0) " y ${Numeros.cosa(m % 60, "minuto", "minutos", false)}" else ""} de aventura."
        val sigue = if (van < l.size) "La próxima parada es ${l[van]}." else ""
        if (lugar.isEmpty() && sigue.isEmpty()) return "Escribe dónde estás en Ajustar"
        di(Dicho(("Para quienes recién llegan. " + listOf(if (lugar.isEmpty()) "" else "Estamos en $lugar.", lleva, sigue).filter { it.isNotEmpty() }.joinToString(" ")).trim()))
        return null
    }

    fun regalo(usuario: String, nombre: String, monedas: Int, ahora: Long): String {
        val r = rumbos()
        if (monedas < numero("ruta_min") || r.size < 2) return ""
        eligen[usuario.lowercase()] = ahora + 2 * 60_000L
        return " ${decir(nombre, usuario)}, tú decides por dónde vamos: ${r.dropLast(1).joinToString(", ")} o ${r.last()}. Escríbelo."
    }

    fun chat(usuario: String, nombre: String, mensaje: String, ahora: Long): Boolean {
        val u = usuario.lowercase()
        if ((eligen[u] ?: 0) < ahora) return false
        val t = " ${enLlano(mensaje)} "
        val x = rumbos().firstOrNull { " ${enLlano(it)} " in t } ?: return false
        eligen.remove(u)
        di(Dicho("${decir(nombre, usuario)} manda. ¡Vamos: $x!", RUMBO, resto = "¡Vamos: $x!"))
        return true
    }

    fun estado(): String { val l = paradas(); return if (l.isEmpty()) "" else if (van >= l.size) "Ruta completa: ${l.size} ${if (l.size == 1) "parada" else "paradas"}" else "Próxima parada: ${l[van]} ($van de ${l.size})" }

    companion object { const val PARADA = -245L; const val RUMBO = -246L }
}

/** Lo que quien transmite escribe en su propio chat para mandar a la app, sin soltar el live. */
object Ordenes {
    enum class Orden { SIGUIENTE, PAUSA, SIGUE, HAZ }
    class Pide(val orden: Orden, val accion: Accion? = null)

    private val VERBOS = setOf("lanza", "lanzar", "pon", "poner", "haz", "hacer", "empieza", "empezar", "tira", "manda", "gira", "di", "dale", "inicia", "abre", "la", "el", "los", "un", "una", "al", "a", "estrimea", "strimea", "app", "por", "favor", "ya", "ahora", "otra", "otro")
    private val COSAS = mapOf("publicidad" to Accion.ANUNCIO, "comercial" to Accion.ANUNCIO, "anuncio" to Accion.ANUNCIO, "propaganda" to Accion.ANUNCIO, "oferta" to Accion.OFERTA, "sorteo" to Accion.SORTEO, "ruleta" to Accion.RULETA,
        "brindis" to Accion.SALUD, "salud" to Accion.SALUD, "tema" to Accion.TEMA, "turno" to Accion.TURNO, "trivia" to Accion.PREGUNTA, "pregunta" to Accion.PREGUNTA, "ronda" to Accion.RONDA, "partido" to Accion.PARTIDO, "barra" to Accion.BARRA,
        "marcador" to Accion.MARCADOR, "como vamos" to Accion.MARCADOR, "nota" to Accion.CALIFICA, "jurado" to Accion.CALIFICA, "rumbo" to Accion.RUMBO, "parada" to Accion.PARADA, "llegamos" to Accion.PARADA, "aplauso" to Accion.APLAUSO, "taps" to Accion.APLAUSO)
    private val SIGUIENTE = setOf("siguiente", "siguiente cancion", "cancion siguiente", "pasa cancion", "salta cancion", "cambia cancion", "salta", "pasa", "siguiente pregunta", "siguiente turno", "que pase siguiente", "termina cancion", "finaliza cancion", "quita cancion")
    private val PAUSA = setOf("pausa", "pausa cancion", "pausa musica", "para cancion", "para musica", "deten cancion", "deten musica", "calla musica")
    private val SIGUE = setOf("sigue", "continua", "sigue cancion", "sigue musica", "continua cancion", "continua musica", "reanuda")

    /** Solo vale si el mensaje es la orden y nada más: conversar no dispara nada. */
    fun lee(mensaje: String): Pide? {
        val palabras = enLlano(mensaje).split(' ').filter { it.isNotEmpty() }
        if (palabras.isEmpty() || palabras.size > 7) return null
        val t = palabras.filter { it !in VERBOS }.joinToString(" ")
        return when (t) { in SIGUIENTE -> Pide(Orden.SIGUIENTE); in PAUSA -> Pide(Orden.PAUSA); in SIGUE -> Pide(Orden.SIGUE); else -> COSAS[t]?.let { Pide(Orden.HAZ, it) } }
    }
}
