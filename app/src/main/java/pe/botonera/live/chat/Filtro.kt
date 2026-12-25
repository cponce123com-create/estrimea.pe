package pe.botonera.live.chat

/** Lo que se decide leer y cómo. */
class Reglas(
    val decirNombre: Boolean = true,
    val soloConSigno: Boolean = false,
    val maximo: Int = 120,
    val groserias: Set<String> = emptySet(),
    val silenciados: Set<String> = emptySet(),
    val regalos: Boolean = true,
    val seguidores: Boolean = true,
    val entradas: Boolean = false
)

/** Limpia los comentarios para que suenen bien. No depende de Android. */
class Filtro {

    private class Reciente(val texto: String, val hora: Long)
    private val recientes = ArrayDeque<Reciente>()

    /** Devuelve el texto que se debe decir, o null si no se lee. */
    fun frase(e: Evento, r: Reglas, ahora: Long): String? {
        if (e.usuario.lowercase() in r.silenciados) return null
        val nombre = nombreHablado(e.nombre, e.usuario, r.groserias)
        return when (e.tipo) {
            Tipo.CHAT -> {
                var t = e.texto.trim()
                if (r.soloConSigno) { if (!t.startsWith("!")) return null; t = t.drop(1) }
                val habiaAlgo = t.isNotEmpty()
                if (tieneGroseria(t, r.groserias)) return null
                t = habla(limpia(t, r.maximo))
                if (t.none { it.isLetterOrDigit() }) t = ""
                if (t.isEmpty() && e.respondeA.isEmpty()) return null
                if (repetido(e.usuario + "|" + e.respondeA.joinToString() + "|" + t.lowercase(), ahora)) return null
                if (e.respondeA.isNotEmpty()) {
                    val otros = e.respondeA.take(3).map { nombreHablado(it, it, r.groserias) }
                    val a = "$nombre le responde a " + if (otros.size == 1) otros[0] else otros.dropLast(1).joinToString(", ") + " y " + otros.last()
                    return if (t.isNotEmpty()) "$a: $t" else if (habiaAlgo) "$a con emojis" else a
                }
                if (r.decirNombre) "$nombre dice: $t" else t
            }
            Tipo.REGALO -> if (r.regalos) "$nombre regaló ${Decir.regalo(e.texto, e.cantidad)}. ¡Muchas gracias!" else null
            Tipo.SIGUE -> if (r.seguidores && !repetido("s|" + e.usuario, ahora)) "$nombre empezó a seguir la cuenta" else null
            Tipo.COMPARTE -> if (r.seguidores && !repetido("c|" + e.usuario, ahora)) "$nombre compartió el live" else null
            Tipo.ENTRA -> if (r.entradas && !repetido("e|" + e.usuario, ahora)) "Hola, $nombre" else null
            Tipo.TAP, Tipo.PUBLICO, Tipo.FIN -> null
        }
    }

    private fun repetido(t: String, ahora: Long): Boolean {
        while (recientes.isNotEmpty() && (ahora - recientes.first().hora > 30_000 || recientes.size > 200)) recientes.removeFirst()
        if (recientes.any { it.texto == t }) return true
        recientes.addLast(Reciente(t, ahora))
        return false
    }

    companion object {
        private val ENLACE = Regex("(https?://|www\\.)\\S+", RegexOption.IGNORE_CASE)
        private val STICKER = Regex("\\[[\\p{L}\\d_ ]{2,20}]")
        private val LETRAS = Regex("(\\p{L})\\1{2,}")
        private val SILABAS = Regex("(\\p{L}{2,3}?)\\1{3,}", RegexOption.IGNORE_CASE)
        private val SIGNOS = Regex("([^\\p{L}\\d\\s])\\1+")
        private val ESPACIOS = Regex("\\s+")

        fun limpia(texto: String, maximo: Int): String {
            var t = ENLACE.replace(texto, " enlace ")
            t = STICKER.replace(t, " ")
            t = sinEmojis(t)
            t = SILABAS.replace(t) { it.groupValues[1].repeat(3) }
            t = LETRAS.replace(t, "$1$1")
            t = SIGNOS.replace(t, "$1")
            t = ESPACIOS.replace(t, " ").trim()
            if (t.length > maximo) {
                val corte = t.lastIndexOf(' ', maximo)
                t = t.substring(0, if (corte > maximo / 2) corte else maximo).trim()
            }
            return t
        }

        fun nombreHablado(nombre: String, usuario: String, groserias: Set<String>): String {
            val base = limpia(nombre.replace('_', ' ').replace('.', ' '), 24).ifEmpty { limpia(usuario.replace('_', ' ').replace('.', ' '), 24) }
                .let { if (it.length > 3 && it.none { c -> c.isLowerCase() }) it.lowercase().replaceFirstChar { c -> c.uppercase() } else it }
            return if (base.none { it.isLetterOrDigit() } || tieneGroseria(base, groserias)) "Alguien" else base
        }

        private val CORTAS = mapOf(
            "q" to "que", "k" to "que", "xq" to "porque", "pq" to "porque", "porq" to "porque", "tb" to "también", "tmb" to "también",
            "tbn" to "también", "tmbn" to "también", "xfa" to "por favor", "xfavor" to "por favor", "pf" to "por favor", "plis" to "por favor",
            "bn" to "bien", "dnd" to "donde", "cdo" to "cuando", "tqm" to "te quiero mucho", "tkm" to "te quiero mucho",
            "ntp" to "no te preocupes", "msj" to "mensaje", "slds" to "saludos", "sls" to "saludos", "grax" to "gracias", "grcs" to "gracias",
            "aki" to "aquí", "d" to "de", "m" to "me", "xd" to "", "xdd" to "")
        private val SOLES = Regex("\\b[sS]/\\.? ?(\\d+(?:[.,]\\d+)?)")

        /** Cambia abreviaturas de chat por palabras y quita las mayúsculas sostenidas, que las voces deletrean. */
        fun habla(texto: String): String {
            var t = SOLES.replace(texto) { it.groupValues[1] + " soles" }
            val letras = t.count { it.isLetter() }
            if (letras > 4 && t.count { it.isUpperCase() } > letras * 0.7) t = t.lowercase().replaceFirstChar { it.uppercase() }
            val p = t.split(' ')
            val r = ArrayList<String>()
            for ((i, w) in p.withIndex()) {
                val centro = w.trim { !it.isLetterOrDigit() }
                val bajo = centro.lowercase()
                val nuevo = CORTAS[bajo] ?: if (bajo == "x" && i > 0 && i < p.size - 1 && p[i - 1].none { it.isDigit() }) "por" else null
                when {
                    nuevo == null || centro.isEmpty() -> r.add(w)
                    nuevo.isNotEmpty() -> r.add(w.replace(centro, nuevo))
                }
            }
            return r.joinToString(" ").trim()
        }

        /** Quita emojis y letras decoradas que las voces leen mal, y conserva cualquier idioma. */
        fun sinEmojis(t: String): String {
            val s = StringBuilder()
            var i = 0
            val normal = java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFKC)
            while (i < normal.length) {
                val c = normal.codePointAt(i)
                i += Character.charCount(c)
                val clase = Character.getType(c)
                when {
                    Character.isLetterOrDigit(c) || Character.isWhitespace(c) -> s.appendCodePoint(c)
                    clase == Character.NON_SPACING_MARK.toInt() && c !in 0xFE00..0xFE0F && c != 0x20E3 -> s.appendCodePoint(c)
                    c < 128 || c == '¿'.code || c == '¡'.code || c == '€'.code || c == '°'.code -> s.appendCodePoint(c)
                    else -> s.append(' ')
                }
            }
            return s.toString()
        }

        private fun llano(t: String): String {
            val s = StringBuilder()
            var antes = ' '
            val todo = java.text.Normalizer.normalize(t.lowercase(), java.text.Normalizer.Form.NFKD)
                .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
            for ((i, c) in todo.withIndex()) {
                val k = when (c) { '0' -> 'o'; '1' -> 'i'
                    // "m!erda" sí es un disfraz, pero el signo al final de una palabra es solo un signo.
                    '!' -> if (i > 0 && todo[i - 1].isLetter() && todo.getOrNull(i + 1)?.isLetter() == true) 'i' else c
                     '3' -> 'e'; '4', '@' -> 'a'; '5', '$' -> 's'; else -> c }
                if (k.isLetter()) { if (k != antes) s.append(k) } else if (antes != ' ') s.append(' ')
                antes = if (k.isLetter()) k else ' '
            }
            return s.toString().trim()
        }

        /** Compara palabras completas, sin tildes ni letras repetidas ni números disfrazados. */
        fun tieneGroseria(t: String, lista: Set<String>): Boolean {
            if (lista.isEmpty()) return false
            val texto = " ${llano(t)} "
            return lista.any { g -> val p = llano(g); p.isNotEmpty() && (" $p " in texto || " ${p}s " in texto) }
        }
    }
}

/** Reparte las voces: cada cuenta conserva la suya y no se repite ninguna mientras queden libres. */
class Reparto {
    private val dueno = LinkedHashMap<String, Int>()

    fun voz(usuario: String, disponibles: List<Int>): Int {
        val u = usuario.lowercase()
        dueno[u]?.let { if (it in disponibles) return it }
        val usos = IntArray(disponibles.size) { i -> dueno.values.count { it == disponibles[i] } }
        val menos = usos.minOrNull() ?: 0
        // Se parte de un lugar propio de cada cuenta, para que suela tocarle la misma voz de un live a otro.
        val desde = numero(u, disponibles.size)
        for (k in disponibles.indices) {
            val i = (desde + k) % disponibles.size
            if (usos[i] == menos) { recuerda(u, disponibles[i]); return disponibles[i] }
        }
        return disponibles[desde]
    }

    private fun recuerda(u: String, voz: Int) {
        dueno.remove(u)
        dueno[u] = voz
        if (dueno.size > 400) dueno.remove(dueno.keys.first())
    }

    fun olvida() = dueno.clear()

    companion object {
        /** Un número fijo para cada cuenta, entre 0 y [tope] - 1. */
        fun numero(usuario: String, tope: Int): Int {
            if (tope <= 1) return 0
            var h = 2166136261L
            for (c in usuario.lowercase()) { h = h xor c.code.toLong(); h = (h * 16777619L) and 0xffffffffL }
            h = h xor (h ushr 15)
            return (h % tope).toInt()
        }
    }
}
