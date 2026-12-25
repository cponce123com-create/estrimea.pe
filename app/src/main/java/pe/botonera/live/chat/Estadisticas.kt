package pe.botonera.live.chat

/** Lo que va pasando en el live. No depende de Android. */
class Estadisticas(val cuenta: String, val sala: String, val inicioMs: Long, val conectadoMs: Long) {

    class Persona(val usuario: String, var nombre: String, var cuanto: Long)

    /** Personas viendo ahora mismo y las que han pasado en todo el live, según TikTok. */
    var viendo = 0L; private set
    var pasaron = 0L; private set
    var pico = 0L; private set
    var hayPublico = false; private set

    val entraron = HashSet<String>()
    val siguieron = LinkedHashMap<String, Persona>()
    var compartidas = 0L; private set
    /** Taps de todo el live, según TikTok, y los contados desde que se conectó la app. */
    var taps = 0L; private set
    private var tapsVistos = 0L
    var comentarios = 0L; private set
    var regalos = 0L; private set
    var monedas = 0L; private set

    val porTaps = HashMap<String, Persona>()
    val porCompartir = HashMap<String, Persona>()
    val porComentar = HashMap<String, Persona>()
    val porRegalar = HashMap<String, Persona>()

    fun anota(e: Evento) {
        when (e.tipo) {
            Tipo.PUBLICO -> {
                hayPublico = true
                viendo = e.cantidad.toLong()
                pasaron = maxOf(pasaron, e.total)
                pico = maxOf(pico, viendo)
            }
            Tipo.TAP -> { tapsVistos += e.cantidad; taps = maxOf(taps, e.total, tapsVistos); suma(porTaps, e, e.cantidad.toLong()) }
            Tipo.CHAT -> { comentarios++; suma(porComentar, e, 1) }
            Tipo.ENTRA -> if (entraron.size < TOPE) entraron.add(e.usuario)
            Tipo.SIGUE -> if (siguieron.size < TOPE) siguieron[e.usuario] = Persona(e.usuario, e.nombre, 1)
            Tipo.COMPARTE -> { compartidas++; suma(porCompartir, e, 1) }
            Tipo.REGALO -> {
                val valor = e.monedas.toLong() * e.cantidad
                regalos += e.cantidad; monedas += valor
                suma(porRegalar, e, valor)
            }
            Tipo.FIN, Tipo.BATALLA -> {}
        }
    }

    private fun suma(m: HashMap<String, Persona>, e: Evento, n: Long) {
        // Quien transmite no compite en su propio live.
        if (e.usuario.equals(cuenta, true)) return
        val p = m[e.usuario]
        if (p != null) { p.cuanto += n; p.nombre = e.nombre } else if (m.size < TOPE) m[e.usuario] = Persona(e.usuario, e.nombre, n)
    }

    fun primeros(m: Map<String, Persona>, n: Int): List<Persona> =
        m.values.filter { it.cuanto > 0 }.sortedByDescending { it.cuanto }.take(n)

    fun dura(ahora: Long): Long = ahora - (if (inicioMs in 1..ahora) inicioMs else conectadoMs)

    /** La app se conectó con el live ya empezado: los conteos propios no son de todo el live. */
    val llegoTarde: Boolean get() = inicioMs > 0 && conectadoMs - inicioMs > 5 * 60_000

    private companion object { const val TOPE = 50_000 }
}

/** Escribe números y tiempos con palabras, para que las voces los digan bien. */
object Numeros {
    private val HASTA_29 = listOf("cero", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve", "diez", "once", "doce", "trece",
        "catorce", "quince", "dieciséis", "diecisiete", "dieciocho", "diecinueve", "veinte", "veintiuno", "veintidós", "veintitrés", "veinticuatro",
        "veinticinco", "veintiséis", "veintisiete", "veintiocho", "veintinueve")
    private val DECENAS = listOf("", "", "", "treinta", "cuarenta", "cincuenta", "sesenta", "setenta", "ochenta", "noventa")
    private val CIENTOS = listOf("", "ciento", "doscient", "trescient", "cuatrocient", "quinient", "seiscient", "setecient", "ochocient", "novecient")

    /** Para poner delante de una palabra: «veintiún regalos», «veintiuna personas». */
    fun antes(n: Long, ella: Boolean): String {
        if (n < 0) return "menos " + antes(-n, ella)
        if (n == 0L) return "cero"
        val p = ArrayList<String>()
        val millones = n / 1_000_000
        val miles = n % 1_000_000 / 1000
        val resto = (n % 1000).toInt()
        if (millones == 1L) p.add("un millón") else if (millones > 1) p.add(antes(millones, false) + " millones")
        if (miles == 1L) p.add("mil") else if (miles > 1) p.add(menosDeMil(miles.toInt(), ella) + " mil")
        if (resto > 0) p.add(menosDeMil(resto, ella))
        return p.joinToString(" ")
    }

    /** Sin una palabra detrás: «uno», «veintiuno». */
    fun solo(n: Long): String { val t = antes(n, false); return if (t.endsWith("veintiún")) t.dropLast(2) + "uno" else if (t == "un" || t.endsWith(" un")) t + "o" else t }

    private fun menosDeMil(n: Int, ella: Boolean): String {
        if (n == 100) return "cien"
        val p = ArrayList<String>()
        val c = n / 100
        if (c == 1) p.add("ciento") else if (c > 1) p.add(CIENTOS[c] + if (ella) "as" else "os")
        val r = n % 100
        when {
            r == 0 -> {}
            r == 1 -> p.add(if (ella) "una" else "un")
            r == 21 -> p.add(if (ella) "veintiuna" else "veintiún")
            r < 30 -> p.add(HASTA_29[r])
            r % 10 == 0 -> p.add(DECENAS[r / 10])
            else -> p.add(DECENAS[r / 10] + " y " + if (r % 10 == 1) (if (ella) "una" else "un") else HASTA_29[r % 10])
        }
        return p.joinToString(" ")
    }

    fun cosa(n: Long, una: String, varias: String, ella: Boolean): String {
        val de = if (n >= 1_000_000 && n % 1_000_000 == 0L) " de" else ""
        return antes(n, ella) + de + " " + if (n == 1L) una else varias
    }

    fun personas(n: Long) = cosa(n, "persona", "personas", true)

    fun tiempo(ms: Long): String {
        val m = ms / 60_000
        val h = m / 60
        val r = m % 60
        return when {
            m < 1 -> "menos de un minuto"
            h == 0L -> cosa(r, "minuto", "minutos", false)
            r == 0L -> cosa(h, "hora", "horas", true)
            else -> cosa(h, "hora", "horas", true) + " y " + cosa(r, "minuto", "minutos", false)
        }
    }

    /** Para mostrar en pantalla: 12 345. */
    fun cifra(n: Long): String = n.toString().reversed().chunked(3).joinToString("\u00a0").reversed()
}
