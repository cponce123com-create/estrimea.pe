package pe.botonera.live.chat

/**
 * Los potenciadores de las batallas y cómo se nombran. El nombre que escribe cada persona manda sobre el que puso
 * quien administra la app, y ese sobre el de fábrica. No depende de Android.
 */
class Potenciadores(private val mios: () -> String, private val guarda: (String) -> Unit, private val delPanel: () -> String = { "" },
                    private val vistos: () -> String = { "" }, private val guardaVistos: (String) -> Unit = {}) {

    /** [numero] es el que usa TikTok. [hace] sirve para reconocerlo en la pantalla. Los que no son [conocido] no se anuncian hasta que alguien les ponga nombre. */
    class Tipo(val numero: Int, val nombre: String, val hace: String, val conocido: Boolean, val sonido: Long = 0)

    fun nombre(t: Tipo): String = propio(t).ifEmpty { lee(delPanel())[t.numero]?.first.orEmpty() }.ifEmpty { t.nombre }
    fun propio(t: Tipo): String = lee(mios())[t.numero]?.first.orEmpty()
    /** Los desconocidos se anuncian en cuanto tienen nombre; los demás, salvo que los apagues. */
    fun seDice(t: Tipo): Boolean = if (t.conocido) lee(mios())[t.numero]?.second ?: true else propio(t).isNotEmpty() || !lee(delPanel())[t.numero]?.first.isNullOrEmpty()

    fun cambia(t: Tipo, nombre: String = propio(t), seDice: Boolean = seDice(t)) {
        val m = LinkedHashMap(lee(mios()))
        val n = limpio(nombre)
        if (n.isEmpty() && (seDice || !t.conocido)) m.remove(t.numero) else m[t.numero] = n to (seDice || !t.conocido)
        guarda(m.entries.joinToString("\n") { "${it.key}\t${it.value.first}\t${if (it.value.second) 1 else 0}" })
    }

    /** Cuándo salió por última vez en una batalla, o 0. Ayuda a saber cuál es cada uno. */
    fun visto(t: Tipo): Long = fechas()[t.numero] ?: 0
    fun anota(numero: Int, ahora: Long) {
        if (TIPOS.none { it.numero == numero }) return
        val m = LinkedHashMap(fechas()); m[numero] = ahora
        guardaVistos(m.entries.joinToString(";") { "${it.key}:${it.value}" })
    }
    private fun fechas(): Map<Int, Long> = vistos().split(';').mapNotNull { x -> val (a, b) = x.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
        (a.toIntOrNull() ?: return@mapNotNull null) to (b.toLongOrNull() ?: return@mapNotNull null) }.toMap()

    companion object {
        const val GUANTES = -207L
        const val NEBLINA = -208L
        const val TIEMPO = -209L

        val TIPOS = listOf(
            Tipo(2, "los guantes", "Multiplica los puntos de los regalos", true, GUANTES),
            Tipo(3, "la neblina", "Esconde el marcador", true, NEBLINA),
            Tipo(5, "el cronómetro", "Agrega tiempo a la batalla", true, TIEMPO),
            Tipo(12, "los guantes", "Guantes guardados en la bóveda", true, GUANTES),
            Tipo(6, "un efecto especial", "Efecto especial", false),
            Tipo(7, "una poción", "Poción", false),
            Tipo(8, "una ola", "Ola", false),
            Tipo(10, "el potenciador del top dos", "Potenciador del top 2", false),
            Tipo(11, "el potenciador del top tres", "Potenciador del top 3", false))

        fun tipo(numero: Int): Tipo? = TIPOS.firstOrNull { it.numero == numero }

        fun limpio(t: String): String = t.map { if (it < ' ') ' ' else it }.joinToString("").trim().take(40).trim()

        /** Acepta lo que guarda la app (número, nombre, si se dice) y lo que manda el panel (número y nombre). */
        private fun lee(t: String): Map<Int, Pair<String, Boolean>> = t.split('\n').mapNotNull { l ->
            val c = l.split('\t')
            val n = c[0].trim().toIntOrNull() ?: return@mapNotNull null
            n to (limpio(c.getOrElse(1) { "" }) to (c.getOrElse(2) { "1" } != "0"))
        }.toMap()
    }
}
