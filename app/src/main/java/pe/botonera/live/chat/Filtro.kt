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
    val entradas: Boolean = false,
    /** Cómo se le dice a quien transmite cuando lo nombran, o null si nombran a otra persona. */
    val dueno: (String) -> String? = { null }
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
                    val otros = e.respondeA.take(3).map { r.dueno(it) ?: nombreHablado(it, it, r.groserias).let { n -> if (n == SIN_NOMBRE) n.lowercase() else n } }
                    val a = "$nombre le responde a " + if (otros.size == 1) otros[0] else otros.dropLast(1).joinToString(", ") + " y " + otros.last()
                    return if (t.isNotEmpty()) "$a: $t" else if (habiaAlgo) "$a con emojis" else a
                }
                if (r.decirNombre) "$nombre dice: $t" else t
            }
            Tipo.REGALO -> if (r.regalos) "$nombre regaló ${Decir.regalo(e.texto, e.cantidad)}. ¡Muchas gracias!" else null
            Tipo.SIGUE -> if (r.seguidores && !repetido("s|" + e.usuario, ahora)) "$nombre empezó a seguir la cuenta" else null
            Tipo.COMPARTE -> if (r.seguidores && !repetido("c|" + e.usuario, ahora)) "$nombre compartió el live" else null
            Tipo.ENTRA -> if (r.entradas && !repetido("e|" + e.usuario, ahora)) "Hola, $nombre" else null
            Tipo.TAP, Tipo.PUBLICO, Tipo.FIN, Tipo.BATALLA -> null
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

        /** Así se llama a las cuentas que no se pusieron nombre: «user8273645510». */
        const val SIN_NOMBRE = "Un user"
        private const val CIFRAS = 4
        /** Al recortar un nombre largo no debe quedar «Una persona con un». */
        private val SUELTO_AL_FINAL = Regex("( (de|del|con|un|una|el|la|los|las|y|en|a|por|para))+$", RegexOption.IGNORE_CASE)
        private val LARGAS = Regex("\\d{2,}")
        private val AUTOMATICO = Regex("(user|usuario) ?(?=[a-z0-9 ]*\\d)[a-z0-9 ]*", RegexOption.IGNORE_CASE)
        private val SEPARA = Regex("(\\p{L})(\\d{2,})$")

        /** «Pisanucas 3000» se lee entero, pero de «maria98273645» solo queda «maria». Vacío: no quedó nada que leer. */
        private fun sinCifras(t: String): String {
            val n = t.count { it.isDigit() }
            if (AUTOMATICO.matches(t) && n > 2) return SIN_NOMBRE
            if (n <= CIFRAS) return SEPARA.replace(t, "$1 $2")
            val r = ESPACIOS.replace(t.map { if (it.isDigit()) ' ' else it }.joinToString(""), " ").trim { !it.isLetter() }
            // Letras sueltas entre los números, sin nada que pronunciar: «x7k29d83h».
            val palabras = r.split(' ').filter { p -> p.count { it.isLetter() } > 1 && (p.any { it.lowercaseChar() in "aeiouyáéíóúü" } || p.any { it > 'ÿ' }) }
            return if (palabras.isEmpty()) "" else r
        }

        fun nombreHablado(nombre: String, usuario: String, groserias: Set<String>): String {
            fun arma(t: String) = limpia(sinCifras(limpia(t.replace('_', ' ').replace('.', ' ').replace('@', ' '), 200)), 24)
            fun corta(t: String) = arma(t).let { if (it.length >= 14 && t.length > 24) it.replace(SUELTO_AL_FINAL, "") else it }
            val base = corta(nombre).ifEmpty { corta(usuario) }
                .let { if (it.length > 3 && it.none { c -> c.isLowerCase() }) it.lowercase().replaceFirstChar { c -> c.uppercase() } else it }
            if (base.isEmpty() && (nombre + usuario).any { it.isLetterOrDigit() }) return SIN_NOMBRE
            // También se revisa el nombre original: al quitarle los números podría dejar de reconocerse un insulto disfrazado.
            return if (base.none { it.isLetterOrDigit() } || tieneGroseria(base, groserias) || tieneGroseria(limpia(nombre, 200).replace(LARGAS, " "), groserias)) "Alguien" else base
        }

        /** Para la pantalla: varias personas pueden llamarse «Un user», así que ahí se muestra su cuenta. */
        fun nombreEscrito(hablado: String, usuario: String) = if (hablado == SIN_NOMBRE || hablado == "Alguien") "@$usuario" else hablado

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
                // La erre y la ele dobles se conservan: «perra» no es «pera».
                if (k.isLetter()) { if (k != antes || (k == 'r' || k == 'l') && (s.length < 2 || s[s.length - 2] != k)) s.append(k) } else if (antes != ' ') s.append(' ')
                antes = if (k.isLetter()) k else ' '
            }
            return s.toString().trim()
        }

        /** Compara palabras completas, sin tildes ni letras repetidas ni números disfrazados. */
        fun tieneGroseria(t: String, lista: Set<String>): Boolean {
            if (lista.isEmpty()) return false
            val limpio = llano(t)
            // Las letras separadas se juntan: «p u t a», «p.u.t.a».
            val junto = SUELTAS.replace(limpio) { it.value.replace(" ", "") }
            val textos = listOf(" $limpio ", " $junto ")
            val claves = if (lista == antes) clavesAntes else lista.map { llano(it) }.filter { it.isNotEmpty() }.also { antes = lista; clavesAntes = it }
            if (claves.any { p -> textos.any { " $p " in it || " ${p}s " in it } }) return true
            // Una letra tapada con un signo: «p*ta», «m#erda».
            return TAPADAS.findAll(t.lowercase()).any { m ->
                val r = Regex(m.value.map { c -> if (c.isLetterOrDigit()) Regex.escape(c.toString()) else "\\p{L}" }.joinToString(""))
                if (llano(m.value.filter { it.isLetterOrDigit() }) in claves) return@any true
                m.value.count { it.isLetter() } >= 2 && claves.any { ' ' !in it && r.matches(it) }
            }
        }

        // La lista casi nunca cambia: se prepara una sola vez.
        private var antes: Set<String> = emptySet()
        private var clavesAntes: List<String> = emptyList()

        private val SUELTAS = Regex("(?<= |^)\\p{L}(?: \\p{L}){2,}(?= |$)")
        private val TAPADAS = Regex("\\p{L}+[*#_%x.\\-]{1,3}\\p{L}+")

        /** Insultos y ataques que no se leen, además de los que agregue cada persona. TikTok hace responsable a quien transmite. */
        val INSULTOS: Set<String> = ("mierda, puta, puto, putita, putaza, hijo de puta, hija de puta, hijueputa, hijoeputa, jueputa, reputa, putamadre, puta madre, concha tu madre, conchatumadre, " +
            "conchatumare, conchasumadre, conchasumare, concha de tu madre, ctm, ctmre, ctmr, csm, csmre, hdp, hpta, chucha, chuchatumadre, pinga, verga, vergon, picha, cojudo, cojuda, cojudazo, huevon, huevona, " +
            "webon, weon, wevon, ahuevado, ahuevada, awevado, pendejo, pendeja, maricon, marica, mariconazo, rosquete, cabro, cabron, cabrona, perra, zorra, zorro de mierda, ramera, prostituta, " +
            "malparido, malparida, gonorrea, carechimba, careverga, comemierda, imbecil, estupido, estupida, idiota, tarado, tarada, mongolico, retrasado, retrasada, baboso, babosa, " +
            "chupapinga, chupaverga, mamahuevo, mamaguevo, mamaverga, culo, culiao, culiado, culero, cachar, cachero, cachera, tirar contigo, follar, coger contigo, tetas, vagina, pene, " +
            "cholo de mierda, serrano de mierda, serrano apestoso, indio de mierda, negro de mierda, veneco, veneca, muerete, matate, ojala te mueras, te voy a matar, fuck, fucking, bitch, motherfucker, nigger, nigga, faggot, asshole")
            .split(',').map { it.trim() }.toSet()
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
