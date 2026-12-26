package pe.botonera.live.chat

/** Con qué ánimo se dice algo. [tono] va en semitonos; [ritmo] y [fuerza] multiplican. No depende de Android. */
enum class Emocion(val nombre: String, val ritmo: Double, val tono: Double, val fuerza: Double) {
    NEUTRA("Normal", 1.0, 0.0, 1.0),
    ALEGRE("Alegre", 1.05, 0.9, 1.05),
    EUFORICA("Emocionada", 1.10, 1.4, 1.2),
    TIERNA("Cariñosa", 0.95, 0.5, 0.92),
    RISA("Con risa", 1.05, 1.0, 1.05),
    TRISTE("Triste", 0.87, -1.4, 0.8),
    SERIA("Seria", 0.96, -0.7, 1.0),
    MOLESTA("Molesta", 1.08, -0.4, 1.2);

    companion object {
        private val CARAS = mapOf(
            RISA to "😂🤣😆😹💀☠😝😜🤪", EUFORICA to "🔥🎉🥳🤩💥🚀🏆👏💪⚡🙌🎊🥇👑😱🤯",
            ALEGRE to "😀😃😄😁😊🙂😎😉🎶🎵💃🕺✨🌟👍😋🤭👋🌞", TIERNA to "❤💕💖💗💓💞💘💝💟🥰😍😘🫶🤗💋🌹💙💚💛🧡💜🤍🤎🖤😻☺😚🥹",
            TRISTE to "😢😭😔😞😟🥺💔😿☹🙁😩😥🥲😓🕊", MOLESTA to "😡😠🤬👿💢😤👎🙄😒🤮")
        private val DE_CARA: Map<Int, Emocion> = HashMap<Int, Emocion>().also { m ->
            for ((e, t) in CARAS) { var i = 0; while (i < t.length) { val c = t.codePointAt(i); m[c] = e; i += Character.charCount(c) } }
        }

        /** Palabras y frases, sin tildes. Las de luto pesan más que cualquier otra cosa. */
        private val LUTO = lista("fallecio, murio, descanse en paz, descansa en paz, que en paz descanse, qepd, condolencias, sentido pesame, pesame, luto, velorio, entierro")
        private val FRASES = mapOf(
            TRISTE to lista("triste, tristeza, llorar, lloro, llore, llorando, que pena, me duele, te extrano, los extrano, la extrano, lo extrano, me siento mal, me siento sola, me siento solo, lo siento, " +
                "mal dia, estoy mal, enferma, enfermo, hospital, me dejo, perdi, soledad, deprimida, deprimido, desanimada, desanimado, me rompio, ya no puedo"),
            EUFORICA to lista("vamos, vamo, increible, wow, guau, ganamos, campeon, campeona, campeones, si se puede, arriba, viva, dale, eso es, a ganar, brutal, la rompes, la rompiste, golazo, gol, locura, imparable, grande"),
            ALEGRE to lista("feliz, felicidades, felicitaciones, gracias, muchas gracias, que bueno, que bonito, que bonita, que lindo, que linda, genial, chevere, bacan, buenazo, excelente, hermoso, hermosa, me gusta, " +
                "me encanta, me alegra, contenta, contento, alegria, bendiciones, exitos, saludos, buena esa, de lujo, espectacular, maravilloso, maravillosa, feliz navidad, feliz ano, cumpleanos"),
            TIERNA to lista("te amo, los amo, te quiero, los quiero, las quiero, te queremos, te adoro, mi amor, mi vida, mi corazon, mi reina, mi rey, abrazo, abrazos, besos, besitos, carino, preciosa, precioso"),
            MOLESTA to lista("que mal, odio, molesta, molesto, callate, basta, harta, harto, asco, estafa, estafador, mentira, mentiroso, mentirosa, que fea, que feo, aburrido, aburrida, pesimo, pesima, mala onda, ya fue, falso, falsa"),
            RISA to lista("lol, xd, xdd, que risa, me muero de risa, me hiciste reir, me reia, me rei"))
        private val CARCAJADA = Regex("(^| )(a?(j[aeiou]){2,}j?|(js){2,}j?|k{4,}|(ha){2,}h?)( |$)")

        private fun lista(t: String) = t.split(',').map { it.trim() }.filter { it.isNotEmpty() }

        /** El ánimo de un comentario tal como llegó, con sus emojis y sus mayúsculas. */
        fun de(texto: String): Emocion {
            val puntos = IntArray(values().size)
            var i = 0
            while (i < texto.length) { val c = texto.codePointAt(i); DE_CARA[c]?.let { if (puntos[it.ordinal] < 4) puntos[it.ordinal] += 2 }; i += Character.charCount(c) }
            val t = " " + enLlano(texto) + " "
            for (p in LUTO) if (" $p " in t) return TRISTE
            for ((e, frases) in FRASES) for (f in frases) {
                val j = t.indexOf(" $f ")
                // «No estés triste» o «sin mentiras» no cuentan.
                if (j >= 0 && !niega(t.substring(0, j))) { puntos[e.ordinal] += 3; break }
            }
            if (CARCAJADA.containsMatchIn(t)) puntos[RISA.ordinal] += 4
            // Una carita que llora junto a una risa es risa.
            if (puntos[RISA.ordinal] > 0 && puntos[TRISTE.ordinal] in 1..4) { puntos[RISA.ordinal] += puntos[TRISTE.ordinal]; puntos[TRISTE.ordinal] = 0 }
            val gritos = texto.count { it == '!' }
            val letras = texto.count { it.isLetter() }
            val grita = letras >= 5 && texto.count { it.isUpperCase() } > letras * 0.7
            if (gritos >= 2 || grita) {
                val e = if (puntos[MOLESTA.ordinal] > 0) MOLESTA else if (puntos[TRISTE.ordinal] > 0) TRISTE else EUFORICA
                puntos[e.ordinal] += 2
            } else if (gritos == 1) puntos[ALEGRE.ordinal] += 1
            var mejor = NEUTRA
            for (e in ORDEN) if (puntos[e.ordinal] > puntos[mejor.ordinal]) mejor = e
            return mejor
        }
        /** Si hay empate, gana la primera. */
        private val ORDEN = listOf(TRISTE, RISA, MOLESTA, TIERNA, EUFORICA, ALEGRE)

        private fun niega(antes: String): Boolean {
            val p = antes.trim().split(' ').takeLast(2)
            return "no" in p || "sin" in p || "nunca" in p || "tampoco" in p
        }

        /** Todo lo que no es un comentario: regalos, seguidores y saludos. */
        fun de(e: Evento): Emocion = when (e.tipo) {
            Tipo.CHAT -> de(e.texto)
            Tipo.REGALO -> if (e.monedas.toLong() * maxOf(1, e.cantidad) >= 100) EUFORICA else ALEGRE
            Tipo.SIGUE, Tipo.COMPARTE, Tipo.ENTRA -> ALEGRE
            else -> NEUTRA
        }

        /** Lo que dice el narrador de batallas o un juego. */
        fun de(d: Dicho): Emocion = when {
            d.sonido == Narrador.DERROTA -> TRISTE
            d.sonido == Narrador.DOS -> NEUTRA
            d.sonido == Juegos.ACIERTO || d.sonido == Animador.PEDIDO -> ALEGRE
            d.sonido != 0L -> EUFORICA
            d.texto.startsWith("¿") -> NEUTRA
            '¡' in d.texto -> EUFORICA
            else -> NEUTRA
        }
    }
}

/** Prepara el texto para las voces del celular, que pronuncian según lo que ven escrito. No depende de Android. */
object Habla {
    /** Un texto largo se dice por partes, cortando en los puntos: la voz se corta sola a los cuarenta segundos y tarda en empezar si es mucho de una vez. */
    fun partes(t: String, tope: Int = 220): List<String> {
        if (t.length <= tope + 60) return listOf(t)
        val r = ArrayList<String>()
        for (f in t.split(Regex("(?<=[.!?])\\s+")).filter { it.isNotBlank() }) {
            if (r.isNotEmpty() && r.last().length + f.length < tope) r[r.size - 1] = r.last() + " " + f else r.add(f)
        }
        return r
    }

    /**
     * Las voces naturales aprendieron el español de España: varias dicen «corazón» y «gracias» con la zeta.
     * En Latinoamérica suena a ese, así que se escribe con ese. También los números, porque «cinco» y «diez» las llevan.
     */
    /** «Live» se dice como en inglés, con cualquier voz. */
    fun enIngles(texto: String): String = USER.replace(LIVE.replace(texto) { if (it.value.last() in "sS") "laivs" else "laiv" }, "iúser")
    private val USER = Regex("(?<![\\p{L}\\d.@_])user(?![\\p{L}\\d_])", RegexOption.IGNORE_CASE)
    private val LIVE = Regex("(?<![\\p{L}\\d.@_])lives?(?![\\p{L}\\d_])", RegexOption.IGNORE_CASE)

    fun latina(texto: String): String = PALABRA.replace(numeros(texto)) { ese(it.value) }

    private val PALABRA = Regex("[\\p{L}]+")
    private const val VOCALES = "aeiouáéíóúü"
    private const val SUAVES = "eiéí"

    private fun ese(palabra: String): String {
        if (palabra.none { it in "zZcC" }) return palabra
        var p = palabra
        val b = p.lowercase()
        if (b.endsWith("z") && b.none { it in "áéíóú" }) {
            // Sin la zeta final, la palabra perdería su acento: feliz -> felís; López -> Lópes.
            val nucleos = nucleos(b)
            if (nucleos.size > 1) p = tilde(p, if (b in APELLIDOS) nucleos[nucleos.size - 2] else nucleos.last())
        }
        val s = StringBuilder()
        var i = 0
        while (i < p.length) {
            val c = p[i]
            val sigue = p.getOrNull(i + 1)?.lowercaseChar()
            val grande = c.isUpperCase()
            when {
                c in "zZ" && sigue == 'z' -> { s.append("ts"); i++ }
                c in "zZ" -> s.append(if (grande) 'S' else 's')
                c in "cC" && sigue != null && sigue in SUAVES -> {
                    // «Escena» y «excelente» ya llevan el sonido en la letra de antes.
                    if (s.isEmpty() || s.last().lowercaseChar() !in "sx") s.append(if (grande) 'S' else 's')
                }
                else -> s.append(c)
            }
            i++
        }
        return s.toString()
    }

    /** Dónde está la vocal fuerte de cada sílaba. */
    private fun nucleos(b: String): List<Int> {
        val r = ArrayList<Int>()
        var i = 0
        while (i < b.length) {
            if (b[i] !in VOCALES || (b[i] == 'u' && i > 0 && b[i - 1] in "qg" && b.getOrNull(i + 1).let { it != null && it in "ei" })) { i++; continue }
            var fin = i
            while (fin + 1 < b.length && b[fin + 1] in VOCALES) fin++
            // En «diez» o «cruz» la fuerte es la abierta, o la última si son dos cerradas.
            var k = fin
            for (j in i..fin) if (b[j] in "aeoáéó") k = j
            r.add(k)
            i = fin + 1
        }
        return r
    }

    private fun tilde(p: String, i: Int): String {
        val c = p[i]
        val n = when (c.lowercaseChar()) { 'a' -> 'á'; 'e' -> 'é'; 'i' -> 'í'; 'o' -> 'ó'; 'u' -> 'ú'; else -> return p }
        return p.substring(0, i) + (if (c.isUpperCase()) n.uppercaseChar() else n) + p.substring(i + 1)
    }

    private val APELLIDOS = ("perez lopez gomez sanchez rodriguez fernandez gonzalez gonzales hernandez martinez ramirez gutierrez alvarez jimenez vasquez vazquez suarez dominguez " +
        "chavez nunez nuñez ordoñez ordonez marquez juarez benitez velasquez velazquez bermudez melendez valdez yañez yanez ibañez ibanez narvaez galvez galindez lapiz").split(' ').toSet()

    private val HORA = Regex("(?<![\\d:])([01]?\\d|2[0-3]):([0-5]\\d)(?![\\d:])")
    private val MILES = Regex("(?<![\\d.,])(\\d{1,3})((?:[.,]\\d{3})+)(?![\\d.,]*\\d)")
    private val MILES_Y_MAS = Regex("(?<![\\d.,])(\\d{1,3}(?:\\.\\d{3})+),(\\d{1,2})(?![.,]?\\d)|(?<![\\d.,])(\\d{1,3}(?:,\\d{3})+)\\.(\\d{1,2})(?![.,]?\\d)")
    private val CON_COMA = Regex("(?<![\\d.,])(\\d{1,9})[.,](\\d{1,2})(?![.,]?\\d)")
    private val CIFRAS = Regex("\\d+")

    /** Escribe los números con palabras. */
    fun numeros(texto: String): String {
        if (texto.none { it.isDigit() }) return texto
        var t = MILES_Y_MAS.replace(texto) { m -> (m.groupValues[1] + m.groupValues[3]).filter { c -> c.isDigit() } + " con " + m.groupValues[2] + m.groupValues[4] }
        t = MILES.replace(t) { it.value.filter { c -> c.isDigit() } }
        t = HORA.replace(t) { m ->
            val h = m.groupValues[1].toLong(); val min = m.groupValues[2].toLong()
            Numeros.antes(h, true) + if (min == 0L) " en punto" else " y " + Numeros.solo(min)
        }
        t = CON_COMA.replace(t) { m -> "${m.groupValues[1]} con ${m.groupValues[2].let { if (it.length == 2 && it[0] == '0') "cero ${it[1]}" else it }}" }
        t = CIFRAS.replace(t) { m ->
            val n = m.value
            val antes = t.getOrNull(m.range.first - 1); val despues = t.getOrNull(m.range.last + 1)
            // Un número largo o que empieza en cero se dice cifra por cifra, como un teléfono.
            val dicho = if (n.length > 8 || (n.length > 1 && n[0] == '0')) n.map { Numeros.solo((it - '0').toLong()) }.joinToString(" ")
                else {
                    val palabra = t.substring(m.range.last + 1).trimStart().takeWhile { it.isLetter() }
                    if (palabra.isNotEmpty() && palabra != "con" && palabra != "y" && palabra != "a" && despues == ' ') Numeros.antes(n.toLong(), false) else Numeros.solo(n.toLong())
                }
            (if (antes != null && antes.isLetter()) " " else "") + dicho + (if (despues != null && despues.isLetter()) " " else "")
        }
        return t.replace("%", " por ciento")
    }

    /** Los signos cambian la entonación de estas voces más que cualquier otra cosa. Solo se tocan los del comentario, no los del nombre. */
    fun conAnimo(texto: String, e: Emocion): String {
        val corte = texto.indexOf(": ").let { if (it in 1..70) it + 2 else 0 }
        val nombre = texto.substring(0, corte)
        val resto = texto.substring(corte).trim()
        if (resto.isEmpty() || '¿' in resto || resto.endsWith("?")) return texto
        val limpio = resto.trimEnd('.', '!', ',', ' ', '…').trimStart('¡', ' ')
        if (limpio.isEmpty()) return texto
        return nombre + when (e) {
            Emocion.EUFORICA -> if ('¡' in limpio || '!' in limpio) resto else "¡¡$limpio!!"
            Emocion.ALEGRE, Emocion.RISA, Emocion.TIERNA, Emocion.MOLESTA -> if ('¡' in limpio || '!' in limpio) resto else "¡$limpio!"
            Emocion.TRISTE -> "$limpio..."
            Emocion.SERIA, Emocion.NEUTRA -> resto
        }
    }

    /** Los signos de apertura y las repeticiones hacen que la voz agregue sílabas que no están. */
    fun limpia(texto: String): String = texto.filter { it != '¡' && it != '¿' }.replace("…", ".").replace(REPETIDO, "$1").trim()
        .let { if (it.isNotEmpty() && it.last().isLetterOrDigit()) "$it." else it }
    private val REPETIDO = Regex("([.!?,])[.!?,]+")

    /** Habla más rápido o más lento sin cambiar el tono: junta trozos cortos donde mejor calzan (WSOLA). */
    fun ritmo(x: FloatArray, hz: Int, factor: Double): FloatArray {
        val paso = hz * 15 / 1000
        val largo = paso * 2
        val busca = hz * 8 / 1000
        if (factor in 0.98..1.02 || x.size < largo * 3) return x
        val ventana = FloatArray(largo) { (0.5 - 0.5 * Math.cos(2 * Math.PI * it / largo)).toFloat() }
        val n = (x.size / factor).toInt()
        val r = FloatArray(n + largo)
        for (i in 0 until paso) r[i] = x[i] * ventana[paso + i]
        var ideal = 0  // dónde seguiría el audio si no se cortara
        var k = 0
        while (k * paso < n) {
            val centro = (k * paso * factor).toInt()
            var mejor = centro
            if (k > 0) {
                var puntaje = -Float.MAX_VALUE
                var d = -busca
                while (d <= busca) {
                    val p = centro + d
                    if (p >= 0 && p + largo <= x.size && ideal + largo <= x.size) {
                        var cruz = 0f; var energia = 1e-6f
                        var i = 0
                        while (i < largo) { val v = x[p + i]; cruz += v * x[ideal + i]; energia += v * v; i += 3 }
                        val q = cruz / Math.sqrt(energia.toDouble()).toFloat()
                        if (q > puntaje) { puntaje = q; mejor = p }
                    }
                    d += 2
                }
            }
            for (i in 0 until largo) { val v = x.getOrElse(mejor + i) { 0f }; if (k * paso + i < r.size) r[k * paso + i] += v * ventana[i] }
            ideal = mejor + paso
            k++
        }
        return r.copyOf(n)
    }

    /** Sube o baja el tono sin cambiar el volumen. Quien genera la voz compensa la duración con el ritmo. */
    fun tono(x: FloatArray, factor: Double): FloatArray {
        if (factor in 0.999..1.001 || x.size < 8) return x
        val n = (x.size / factor).toInt()
        val r = FloatArray(n)
        for (i in 0 until n) {
            val p = i * factor
            val k = p.toInt()
            val f = (p - k).toFloat()
            val a = x[(k - 1).coerceIn(0, x.size - 1)]; val b = x[k.coerceIn(0, x.size - 1)]
            val c = x[(k + 1).coerceIn(0, x.size - 1)]; val d = x[(k + 2).coerceIn(0, x.size - 1)]
            r[i] = b + 0.5f * f * (c - a + f * (2f * a - 5f * b + 4f * c - d + f * (3f * (b - c) + d - a)))
        }
        return r
    }
}
