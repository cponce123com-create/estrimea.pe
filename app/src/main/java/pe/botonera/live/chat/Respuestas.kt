package pe.botonera.live.chat

/** Alguien nombrado con arroba en un comentario. */
class Mencion(val usuario: String, val nombre: String)

/** Reconoce a quién se le responde en un comentario con arroba. No depende de Android. */
object Respuestas {
    class Partes(val nombres: List<String>, val texto: String)

    /** Palabras con las que suele empezar el mensaje, y que no son parte de un nombre. */
    private val INICIOS = setOf("hola", "si", "sí", "no", "y", "que", "qué", "gracias", "jaja", "jajaja", "ya", "yo", "tu", "tú", "te", "me",
        "mi", "es", "eres", "el", "la", "los", "las", "un", "una", "pero", "por", "para", "de", "a", "en", "con", "como", "cómo", "cuando",
        "bien", "buenas", "buenos", "feliz", "saludos", "ok", "oye", "mira", "claro", "donde", "dónde", "quien", "quién", "amiga", "amigo", "amor")

    /**
     * Separa los nombres con arroba del resto del mensaje.
     * [mencionados] son los que informa TikTok y [conocidos], los nombres ya vistos en el chat: así se sabe dónde
     * termina un nombre de varias palabras, como «@Jesica Yauri Peralta y no mitas».
     */
    fun separa(texto: String, mencionados: List<Mencion>, conocidos: Collection<String>): Partes {
        val nombres = ArrayList<String>()
        val resto = StringBuilder()
        var i = 0
        while (i < texto.length) {
            val esArroba = (texto[i] == '@' || texto[i] == '＠') && (i == 0 || !texto[i - 1].isLetterOrDigit())
            if (!esArroba) { resto.append(texto[i]); i++; continue }
            var desde = i + 1
            while (desde < texto.length && texto[desde] == ' ') desde++
            val (largo, nombre) = busca(texto, desde, mencionados, conocidos)
            if (largo == 0) { resto.append(texto[i]); i++; continue }
            if (nombres.none { it.equals(nombre, true) }) nombres.add(nombre)
            val fin = desde + largo
            // Al principio o al final, el nombre solo indica a quién va. En medio de una frase forma parte de ella.
            val alInicio = resto.none { it.isLetterOrDigit() }
            val alFinal = texto.substring(fin).none { it.isLetterOrDigit() }
            if (!alInicio && !alFinal) resto.append(nombre)
            i = fin
        }
        return Partes(nombres, resto.toString().replace(Regex("\\s+"), " ").trim().trimStart(',', ':', '.', '-', ' '))
    }

    private fun busca(t: String, desde: Int, mencionados: List<Mencion>, conocidos: Collection<String>): Pair<Int, String> {
        var largo = 0
        var nombre = ""
        fun prueba(escrito: String, seDice: String) {
            val n = escrito.trim()
            if (n.length > largo && t.regionMatches(desde, n, 0, n.length, true) &&
                (desde + n.length == t.length || !t[desde + n.length].isLetterOrDigit())) { largo = n.length; nombre = seDice }
        }
        for (m in mencionados) { prueba(m.nombre, m.nombre); prueba(m.usuario, m.nombre) }
        if (largo > 0) return largo to nombre
        for (c in conocidos) prueba(c, c)
        if (largo > 0) return largo to nombre
        // «Nos vemos @ las 8»: con un espacio en medio y sin ser nadie conocido, no es un nombre.
        if (desde > 0 && t[desde - 1] == ' ') return 0 to ""
        // Nadie conocido: la primera palabra, y las siguientes si también parecen parte de un nombre propio.
        var fin = desde
        var palabras = 0
        while (fin < t.length && palabras < 4) {
            var p = fin
            while (p < t.length && t[p] == ' ') p++
            var q = p
            while (q < t.length && !t[q].isWhitespace() && t[q] != '@') q++
            if (q == p) break
            val palabra = t.substring(p, q).trimEnd(',', '.', ':', ';', '!', '?', ')')
            if (palabra.isEmpty()) break
            if (palabras > 0 && (!palabra[0].isUpperCase() || !t[desde].isUpperCase() || palabra.lowercase() in INICIOS)) break
            fin = p + palabra.length
            palabras++
            if (p + palabra.length < q) break
        }
        val n = t.substring(desde, fin).trim()
        return if (n.none { it.isLetterOrDigit() }) 0 to "" else fin - desde to n
    }
}
