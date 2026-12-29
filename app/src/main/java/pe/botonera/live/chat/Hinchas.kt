package pe.botonera.live.chat

/** Un equipo: cómo se escribe, cómo se dice, sus dos colores y las palabras con que lo nombran en el chat. */
class Equipo(val pais: String, val nombre: String, val voz: String, val color: Int, val color2: Int, apodos: List<String>) {
    val claves: List<String> = (apodos + nombre).map { enLlano(it) }.filter { it.length > 1 }.distinct()

    companion object {
        /** Una línea por equipo, separada con tabuladores: país, nombre, cómo se dice, dos colores y apodos. */
        fun lista(t: String): List<Equipo> = t.split('\n').mapNotNull { l ->
            val p = l.trim().split('\t')
            if (l.startsWith("#") || p.size < 6) null else Equipo(p[0], p[1], p[2], color(p[3]), color(p[4]), p[5].split(','))
        }
        private fun color(t: String): Int = (0xFF000000L or (t.toLongOrNull(16) ?: 0x888888L)).toInt()
        /** Uno que la app no conoce: vale con el nombre. */
        fun propio(nombre: String, mio: Boolean) = Equipo("", nombre, nombre, if (mio) 0xFF3DE0B0.toInt() else 0xFFFF4D7E.toInt(), 0xFFFFFFFF.toInt(), emptyList())
    }
}

/**
 * El live de hinchas: cada regalo es para un equipo, al juntar bastantes hay gol, y la barra suena cuando alguien alienta.
 * No depende de Android. Se usa desde el hilo principal.
 */
class Hinchas(
    private val texto: (String) -> String,
    private val numero: (String) -> Int,
    private val equipos: List<Equipo>,
    private val decir: (nombre: String, usuario: String) -> String,
    private val di: (Dicho) -> Unit,
    /** Hace sonar un momento sin decir nada. */
    private val suena: (Long) -> Unit,
    /** Perdió el equipo de quien transmite. */
    private val castiga: () -> Unit
) {
    val goles = intArrayOf(0, 0)
    private val junta = intArrayOf(0, 0)
    private val hinchas = HashMap<String, Int>()
    private var finMs = 0L
    private var apuro = false
    private var barraMs = 0L
    private val barra = HashMap<String, Int>()
    private var alientoMs = 0L
    private var saludoMs = 0L
    private var ultimo = ""
    val jugando: Boolean get() = finMs > 0

    fun olvida() { goles.fill(0); junta.fill(0); hinchas.clear(); corta(); ultimo = "" }
    fun corta() { finMs = 0; barraMs = 0; barra.clear() }

    /** Los equipos elegidos: 0 el de quien transmite y 1 el rival. */
    fun equipo(lado: Int): Equipo? {
        val n = texto(if (lado == 0) "hincha_mio" else "hincha_rival").trim()
        if (n.isEmpty()) return null
        val pais = texto("hincha_pais")
        return equipos.firstOrNull { it.nombre == n && it.pais == pais } ?: Equipo.propio(n, lado == 0)
    }
    val listo: Boolean get() = equipo(0) != null && equipo(1) != null
    fun paises(): List<String> = equipos.map { it.pais }.distinct()
    fun de(pais: String): List<Equipo> = equipos.filter { it.pais == pais }
    private fun voz(lado: Int) = equipo(lado)?.voz ?: if (lado == 0) "mi equipo" else "el rival"

    // ---------- Para quién es cada regalo ----------

    /** 0 o 1 si ese regalo es siempre para un equipo; -1 si depende de quién lo manda. */
    fun ladoDe(r: Regalo): Int = lados()[clave(r)] ?: -1
    fun lados(): Map<String, Int> = texto("hincha_regalos").split('\n').mapNotNull { l -> val i = l.lastIndexOf('='); val x = l.substring(i + 1).toIntOrNull(); if (i < 1 || x !in 0..1) null else l.substring(0, i) to x!! }.toMap()
    /** Los lados con un regalo cambiado, listos para guardar. */
    fun conLado(r: Regalo, lado: Int): String = (lados() - clave(r) + if (lado in 0..1) mapOf(clave(r) to lado) else emptyMap()).entries.joinToString("\n") { "${it.key}=${it.value}" }

    /** Llega un regalo. Devuelve para qué equipo fue, y si con él hubo gol lo canta. */
    fun regalo(usuario: String, nombre: String, r: Regalo, monedas: Int): Int {
        val lado = ladoDe(r).let { if (it >= 0) it else hinchas[usuario.lowercase()] ?: 0 }
        if (monedas <= 0 || !listo) return lado
        val pide = numero("hincha_gol").coerceAtLeast(1)
        val total = junta[lado].toLong() + monedas
        val n = (total / pide).coerceAtMost(9).toInt()
        junta[lado] = (total % pide).toInt()
        if (n > 0) {
            goles[lado] += n
            val quien = decir(nombre, usuario)
            ultimo = "Gol de $quien"
            val van = "${if (n == 1) "Lo hizo" else "Los hizo"} $quien. ${marcador()}"
            di(Dicho((if (n == 1) "¡Gol! ¡Gol de ${voz(lado)}! " else "¡${Numeros.cosa(n.toLong(), "gol", "goles", false).replaceFirstChar { it.uppercase() }} de ${voz(lado)}! ") + van, if (lado == 0) GOL_MIO else GOL_RIVAL, resto = van))
        }
        return lado
    }

    fun marcador(): String = "${voz(0).replaceFirstChar { it.uppercase() }}, ${Numeros.solo(goles[0].toLong())}. ${voz(1).replaceFirstChar { it.uppercase() }}, ${Numeros.solo(goles[1].toLong())}."

    // ---------- El chat ----------

    /** Lee de qué equipo es quien escribe y hace sonar la barra. Verdadero si solo era un grito para la barra. */
    fun chat(usuario: String, mensaje: String, ahora: Long): Boolean {
        if (!listo) return false
        val t = " ${enLlano(mensaje)} "
        val nombra = (0..1).filter { l -> equipo(l)!!.claves.any { " $it " in t } }
        val lado = nombra.singleOrNull()?.takeIf { CONTRA.none { x -> " $x " in t } }
        if (lado != null) {
            hinchas[usuario.lowercase()] = lado
            if (barraMs > ahora) { barra[usuario.lowercase()] = lado; return t.length < 30 }
            if (ahora - alientoMs > 15_000) { alientoMs = ahora; suena(if (lado == 0) ALIENTO_MIO else ALIENTO_RIVAL) }
            return false
        }
        if (nombra.isEmpty() && SALUDO_DE.any { t.startsWith(" $it ") } && ahora - saludoMs > 40_000) { saludoMs = ahora; suena(SALUDO) }
        return false
    }

    fun cuantos(lado: Int) = hinchas.values.count { it == lado }

    // ---------- Partido y barra ----------

    fun partido(ahora: Long): String? {
        if (!listo) return "Primero elige los dos equipos"
        val m = numero("hincha_min").coerceIn(1, 90)
        goles.fill(0); junta.fill(0); ultimo = ""; apuro = m == 1; barraMs = 0
        val regalos = (0..1).mapNotNull { l -> lados().entries.firstOrNull { it.value == l }?.key?.substringAfter(' ')?.let { "$it es para ${voz(l)}" } }
        val t = "¡Empieza el partido! ${voz(0).replaceFirstChar { it.uppercase() }} contra ${voz(1)}. ${Numeros.cosa(m.toLong(), "minuto", "minutos", false).replaceFirstChar { it.uppercase() }}. Los goles los hacen ustedes con sus regalos." +
            if (regalos.isEmpty()) "" else " El regalo " + regalos.joinToString(", y ") + "."
        finMs = ahora + 3_000 + t.length * 70 + m * 60_000L
        di(Dicho(t, PITAZO, resto = "${voz(0).replaceFirstChar { it.uppercase() }} contra ${voz(1)}."))
        return null
    }

    fun alienten(ahora: Long): String? {
        if (!listo) return "Primero elige los dos equipos"
        barra.clear()
        val t = "¡Que se escuche la barra! Escriban el nombre de su equipo en el chat. ¿Quién es más, ${voz(0)} o ${voz(1)}?"
        barraMs = ahora + 3_000 + t.length * 70 + 30_000
        di(Dicho(t, ALIENTO_MIO, resto = "¿Quién es más, ${voz(0)} o ${voz(1)}?"))
        return null
    }

    fun comoVamos(): String? = if (!listo) "Primero elige los dos equipos" else { di(Dicho("Así va el marcador. ${marcador()}")); null }

    /** Una vez por segundo. */
    fun tic(ahora: Long) {
        if (barraMs in 1..ahora) {
            barraMs = 0
            val a = barra.values.count { it == 0 }; val b = barra.values.count { it == 1 }
            di(if (a + b == 0) Dicho("Nadie gritó. ¡Esa barra está dormida!")
                else Dicho("${Numeros.cosa(a.toLong(), "hincha", "hinchas", false).replaceFirstChar { it.uppercase() }} de ${voz(0)} y ${Numeros.solo(b.toLong())} de ${voz(1)}. " + if (a == b) "¡Empate en las tribunas!" else "¡Gana la barra de ${voz(if (a > b) 0 else 1)}!", if (a == b) 0 else if (a > b) ALIENTO_MIO else ALIENTO_RIVAL, resto = "¡Gana la barra de ${voz(if (a >= b) 0 else 1)}!"))
        }
        if (finMs == 0L) return
        if (ahora >= finMs) {
            finMs = 0
            val d = goles[0] - goles[1]
            di(Dicho((if (d > 0) "¡Final del partido! ¡Ganó ${voz(0)}! " else if (d < 0) "Final del partido. Ganó ${voz(1)}. " else "Final del partido, y es empate. ") + marcador(), if (d > 0) GANA else if (d < 0) PIERDE else 0, resto = marcador()))
            if (d < 0) castiga()
        } else if (!apuro && finMs - ahora <= 60_000) { apuro = true; di(Dicho("¡Último minuto! ${marcador()}")) }
    }

    /** Para la pantalla de quien transmite. */
    fun estado(ahora: Long): String {
        if (!listo) return "Elige los dos equipos para empezar"
        val pide = numero("hincha_gol").coerceAtLeast(1)
        val r = arrayListOf("${equipo(0)!!.nombre} ${goles[0]} - ${goles[1]} ${equipo(1)!!.nombre}" + if (finMs > ahora) " · ${Animador.reloj(finMs - ahora)}" else "")
        r.add("Para el gol: ${junta[0]} de $pide y ${junta[1]} de $pide")
        if (barraMs > ahora) r.add("Barras: ${barra.values.count { it == 0 }} y ${barra.values.count { it == 1 }}, cierra en ${Animador.reloj(barraMs - ahora)}")
        else if (hinchas.isNotEmpty()) r.add("Hinchas en el chat: ${cuantos(0)} y ${cuantos(1)}")
        if (ultimo.isNotEmpty()) r.add(ultimo)
        return r.joinToString("\n")
    }

    companion object {
        const val CANTO_MIO = -230L
        const val CANTO_RIVAL = -231L
        const val GOL_MIO = -232L
        const val GOL_RIVAL = -233L
        const val ALIENTO_MIO = -234L
        const val ALIENTO_RIVAL = -235L
        const val SALUDO = -236L
        const val PITAZO = -237L
        const val GANA = -238L
        const val PIERDE = -239L

        fun clave(r: Regalo) = "${r.monedas} ${r.nombre.trim().lowercase().replace('\n', ' ')}"
        private val CONTRA = listOf("malo", "mala", "malos", "malas", "basura", "muerto", "muertos", "no", "abajo", "fuera", "contra", "pecho", "gallina", "gallinas", "hijo", "hijos")
        private val SALUDO_DE = listOf("hola", "buenas", "buenos", "saludos", "holaa", "holaaa", "que tal")
    }
}
