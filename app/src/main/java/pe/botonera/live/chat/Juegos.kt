package pe.botonera.live.chat

/** Deja un texto en minúsculas, sin tildes ni signos, para comparar respuestas. */
fun enLlano(t: String): String = java.text.Normalizer.normalize(t.lowercase(), java.text.Normalizer.Form.NFKD)
    .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
    .map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").split(' ').filter { it.isNotEmpty() }.joinToString(" ")

class Pregunta(val texto: String, val respuestas: List<String>) {
    private val claves = respuestas.map { enLlano(it) }.filter { it.isNotEmpty() }

    /** Vale la respuesta sola o en una frase corta, y perdona una letra equivocada en palabras largas. */
    fun acierta(t: String): Boolean {
        val dicho = enLlano(t)
        val palabras = dicho.split(' ')
        return claves.any { c ->
            val n = c.count { it == ' ' } + 1
            when {
                // Quien escribe una lista de opciones no está respondiendo.
                palabras.size > n + 4 -> false
                c.all { it.isDigit() } -> palabras.filter { p -> p.all { it.isDigit() } } == listOf(c)
                " $c " in " $dicho " -> true
                c.length < 6 || palabras.size < n -> false
                else -> (0..palabras.size - n).any { i -> casi(palabras.subList(i, i + n).joinToString(" "), c) }
            }
        }
    }

    /** Se diferencian en una sola letra: cambiada, de más o de menos. */
    private fun casi(a: String, b: String): Boolean {
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        var i = 0
        while (i < a.length && i < b.length && a[i] == b[i]) i++
        var j = 0
        while (j < a.length - i && j < b.length - i && a[a.length - 1 - j] == b[b.length - 1 - j]) j++
        return maxOf(a.length, b.length) - i - j <= 1
    }

    fun pista(): String {
        val r = respuestas.first().trim()
        if (r.any { it.isDigit() }) return "Pista: es un número."
        val n = r.count { it.isLetter() }
        return "Pista: empieza con la letra ${LETRAS[enLlano(r).first()] ?: r.first()} y tiene ${Numeros.cosa(n.toLong(), "letra", "letras", true)}."
    }

    companion object {
        /** Los nombres de las letras: las voces leen mal una letra suelta. */
        private val LETRAS = mapOf('a' to "a", 'b' to "be", 'c' to "ce", 'd' to "de", 'e' to "e", 'f' to "efe", 'g' to "ge", 'h' to "hache", 'i' to "i", 'j' to "jota",
            'k' to "ka", 'l' to "ele", 'm' to "eme", 'n' to "ene", 'o' to "o", 'p' to "pe", 'q' to "cu", 'r' to "erre", 's' to "ese", 't' to "te", 'u' to "u",
            'v' to "uve", 'w' to "doble uve", 'x' to "equis", 'y' to "ye", 'z' to "zeta")

        /** Las preguntas de cada tema. En el archivo, cada tema empieza con «##» y su nombre. */
        fun temas(t: String): Map<String, List<Pregunta>> = t.split("\n##").drop(1).associate { it.substringBefore('\n').trim() to lista(it.substringAfter('\n', "")) }

        /** Cálculo mental: siempre hay una distinta. */
        fun calculo(azar: (Int) -> Int = { kotlin.random.Random.nextInt(it) }): Pregunta = when (azar(4)) {
            0 -> { val a = 12 + azar(78); val b = 11 + azar(78); Pregunta("¿Cuánto es $a más $b?", listOf("${a + b}")) }
            1 -> { val a = 30 + azar(69); val b = 5 + azar(24); Pregunta("¿Cuánto es $a menos $b?", listOf("${a - b}")) }
            2 -> { val a = 3 + azar(10); val b = 3 + azar(10); Pregunta("¿Cuánto es $a por $b?", listOf("${a * b}")) }
            else -> { val a = 2 + azar(9); val b = 3 + azar(10); Pregunta("¿Cuánto es ${a * b} entre $a?", listOf("$b")) }
        }

        /** Una por línea: pregunta = respuesta, otra respuesta válida. */
        fun lista(t: String): List<Pregunta> = t.split('\n').mapNotNull { l ->
            if (l.startsWith("#") || '=' !in l) return@mapNotNull null
            val r = l.substringAfterLast('=').split(',').map { it.trim() }.filter { it.isNotEmpty() }
            val p = l.substringBeforeLast('=').trim()
            if (p.isEmpty() || r.isEmpty()) null else Pregunta(p, r)
        }
    }
}

class Votacion(val pregunta: String, val opciones: List<String>, val finMs: Long, val clase: Clase) {
    enum class Clase { LIBRE, PREDICCION, CASTIGO }
    private val votos = LinkedHashMap<String, Pair<Int, String>>()
    private val claves = opciones.map { enLlano(it) }
    var apuro = false

    /** Cuenta el voto si el mensaje es un número u opción. Cada persona tiene uno y puede cambiarlo. */
    fun llega(usuario: String, nombre: String, t: String): Boolean {
        val d = enLlano(t)
        val solos = d.split(' ')
        val i = if (solos.isNotEmpty() && solos.all { it == solos[0] } && solos[0].toIntOrNull() in 1..opciones.size) solos[0].toInt() - 1 else {
            // «1111» también es un voto por el uno.
            if (d.length in 2..12 && d.all { it == d[0] } && d[0].isDigit() && d[0] - '1' in opciones.indices) d[0] - '1' else claves.indexOf(d)
        }
        if (i < 0) return false
        votos[usuario.lowercase()] = i to nombre
        return true
    }

    fun cuenta(): IntArray { val r = IntArray(opciones.size); for (v in votos.values) r[v.first]++; return r }
    val total get() = votos.size
    fun quienes(i: Int): List<Pair<String, String>> = votos.filter { it.value.first == i }.map { it.key to it.value.second }
}

/** Trivia y votaciones con el chat. No depende de Android. Se usa desde el hilo principal. */
class Juegos(
    private val decir: (nombre: String, usuario: String) -> String,
    private val di: (Dicho) -> Unit,
    /** La siguiente pregunta, o null si no hay ninguna. */
    private val saca: () -> Pregunta?
) {
    class Puntaje(var nombre: String, var puntos: Int)

    var pregunta: Pregunta? = null; private set
    var votacion: Votacion? = null; private set
    val puntos = LinkedHashMap<String, Puntaje>()
    private var finMs = 0L
    private var pistaMs = 0L
    private var quedan = 0
    private var hechas = 0
    private var siguienteMs = 0L
    private var prediccion: Votacion? = null
    /** Lo último que pasó, para la pantalla. */
    var ultimo = ""; private set

    val activo: Boolean get() = pregunta != null || votacion != null || quedan > 0

    fun trivia(ahora: Long, cuantas: Int): Boolean {
        if (votacion != null) return false
        quedan = cuantas; hechas = 0
        return otra(ahora, cuantas)
    }

    private fun otra(ahora: Long, de: Int): Boolean {
        val p = saca() ?: run { quedan = 0; return false }
        quedan--; hechas++; siguienteMs = 0
        pregunta = p
        // Se suma lo que tarda la voz en leer la pregunta.
        val voz = 4_000L + p.texto.length * 70
        pistaMs = ahora + voz + 20_000
        finMs = ahora + voz + 40_000
        ultimo = ""
        di(Dicho((if (hechas == 1) (if (de > 1) "¡Empieza la trivia! Son ${Numeros.cosa(de.toLong(), "pregunta", "preguntas", true)}. Gana quien responda primero en el chat." else "Pregunta para todos. Gana quien responda primero.")
            else "Siguiente pregunta.") + " " + p.texto))
        return true
    }

    fun vota(pregunta: String, opciones: List<String>, segundos: Int, ahora: Long, clase: Votacion.Clase = Votacion.Clase.LIBRE): Boolean {
        val o = opciones.map { it.trim() }.filter { it.isNotEmpty() }.take(4)
        if (o.size < 2) return false
        this.pregunta = null; quedan = 0
        val t = "$pregunta Escriban " + o.withIndex().joinToString(", ") { (i, x) -> (if (i == o.size - 1) "o " else "") + "${listOf("uno", "dos", "tres", "cuatro")[i]} para $x" } + "."
        votacion = Votacion(pregunta, o, ahora + 3_000 + t.length * 70 + segundos * 1000L, clase)
        ultimo = ""
        di(Dicho((if (clase == Votacion.Clase.LIBRE) "¡A votar! " else "") + t))
        return true
    }

    /** Corta lo que haya. Los puntos se conservan. */
    fun termina() { pregunta = null; votacion = null; quedan = 0; siguienteMs = 0 }

    /** Alguien ganó una pista: sale enseguida. Falso si no hay pregunta o ya se dio. */
    fun adelantaPista(ahora: Long): Boolean { if (pregunta == null || pistaMs <= 0 || pistaMs <= ahora) return false; pistaMs = ahora; return true }

    fun borraPuntos() { puntos.clear(); ultimo = "" }

    /** Devuelve verdadero si el mensaje era una jugada: esos no se leen en voz alta. */
    fun llega(usuario: String, nombre: String, texto: String, ahora: Long): Boolean {
        votacion?.let { return it.llega(usuario, nombre, texto) }
        val p = pregunta ?: return false
        if (!p.acierta(texto)) return enLlano(texto).count { it == ' ' } < 4
        pregunta = null
        val s = suma(usuario, nombre)
        val quien = decir(nombre, usuario)
        ultimo = "$quien acertó: ${p.respuestas.first()}"
        di(Dicho("¡$quien acertó! La respuesta es ${p.respuestas.first()}." + (if (s.puntos > 1) " Ya lleva ${Numeros.cosa(s.puntos.toLong(), "punto", "puntos", false)}." else ""), ACIERTO, resto = "Fue $quien. La respuesta es ${p.respuestas.first()}."))
        sigueRonda(ahora)
        return true
    }

    private fun suma(usuario: String, nombre: String): Puntaje {
        val s = puntos.getOrPut(usuario.lowercase()) { Puntaje(nombre, 0) }
        s.nombre = nombre; s.puntos++
        return s
    }

    private fun sigueRonda(ahora: Long) {
        if (quedan > 0) siguienteMs = ahora + 9_000
        else if (hechas > 1) { siguienteMs = 0; tabla()?.let { di(Dicho("Terminó la trivia. $it")) } }
    }

    fun tabla(): String? {
        val m = puntos.entries.sortedByDescending { it.value.puntos }.take(3)
        if (m.isEmpty()) return null
        return "Así van los puntos: " + m.joinToString(", ") { "${decir(it.value.nombre, it.key)}, ${Numeros.solo(it.value.puntos.toLong())}" } + "."
    }

    /** Se llama cada segundo. */
    fun tic(ahora: Long) {
        val p = pregunta
        if (p != null) {
            if (ahora >= finMs) {
                pregunta = null
                ultimo = "Nadie acertó: ${p.respuestas.first()}"
                di(Dicho("Se acabó el tiempo. La respuesta era ${p.respuestas.first()}."))
                sigueRonda(ahora)
            } else if (pistaMs in 1..ahora) { pistaMs = 0; di(Dicho(p.pista())) }
        } else if (siguienteMs in 1..ahora) otra(ahora, 0)
        val v = votacion ?: return
        if (ahora >= v.finMs) cierra(v)
        else if (!v.apuro && v.clase == Votacion.Clase.LIBRE && v.finMs - ahora < 15_000) { v.apuro = true; di(Dicho("Quedan pocos segundos para votar. Van ${Numeros.cosa(v.total.toLong(), "voto", "votos", false)}.")) }
    }

    fun cierraVotacion() { votacion?.let { cierra(it) } }

    private fun cierra(v: Votacion) {
        votacion = null
        val c = v.cuenta()
        val max = c.maxOrNull() ?: 0
        val van = c.indices.filter { c[it] == max }
        val votos = { n: Int -> Numeros.cosa(n.toLong(), "voto", "votos", false) }
        if (v.clase == Votacion.Clase.PREDICCION) {
            prediccion = v
            if (v.total > 0) di(Dicho("Se cerraron las predicciones: ${Numeros.solo(c[0].toLong())} ${if (c[0] == 1) "dice" else "dicen"} que ganamos y ${Numeros.solo(c[1].toLong())}, que no."))
            return
        }
        if (v.total == 0) { ultimo = "Sin votos"; di(Dicho("Se cerró la votación y nadie votó.")); return }
        ultimo = v.opciones.indices.joinToString(" · ") { "${v.opciones[it]}: ${c[it]}" }
        val gana = van.joinToString(" y ") { v.opciones[it] }
        di(Dicho(if (v.clase == Votacion.Clase.CASTIGO) (if (van.size > 1) "Hay empate entre $gana. ¡Que elija quien transmite!" else "El público decidió: $gana. ¡A cumplir!")
            else if (van.size > 1) "Terminó la votación con empate entre $gana, con ${votos(max)} cada opción."
            else "Terminó la votación. Ganó $gana, con ${votos(max)} de ${Numeros.solo(v.total.toLong())}."))
    }

    /** Al terminar la batalla, dice quiénes adivinaron y les da un punto. [gano]: 1, 0 o -1. */
    fun revela(gano: Int): String {
        val v = prediccion ?: votacion?.takeIf { it.clase == Votacion.Clase.PREDICCION } ?: return ""
        prediccion = null
        if (votacion === v) votacion = null
        if (v.total == 0 || gano == 0) return ""
        val bien = v.quienes(if (gano > 0) 0 else 1)
        if (bien.isEmpty()) return "Nadie acertó la predicción."
        for ((u, n) in bien) suma(u, n)
        val nombres = bien.take(3).map { decir(it.second, it.first) }.let { if (it.size == 1) it[0] else it.dropLast(1).joinToString(", ") + " y " + it.last() }
        return if (bien.size <= 3) "Acertó la predicción: $nombres." .let { if (bien.size > 1) "Acertaron la predicción: $nombres." else it }
            else "Acertaron la predicción ${Numeros.personas(bien.size.toLong())}, entre ellas $nombres."
    }

    companion object { const val ACIERTO = -206L }
}

/** Metas del live: avisa cuando se va por la mitad, cuando falta poco y cuando se llega. */
class Metas {
    private class Una(var pedida: Long, var va: Long, var tramo: Int, var recuerdoMs: Long)
    private val metas = HashMap<String, Una>()
    private var dichoMs = 0L

    fun olvida() { metas.clear(); dichoMs = 0 }
    fun actual(clave: String): Long = metas[clave]?.va ?: 0

    /** [recien]: la app acaba de conectarse, así que lo ya alcanzado no se celebra. */
    fun mira(clave: String, valor: Long, pedida: Long, sube: Boolean, premio: String, ahora: Long, recien: Boolean): Dicho? {
        if (pedida <= 0) { metas.remove(clave); return null }
        val m = metas[clave]?.takeIf { it.pedida == pedida } ?: Una(pedida, pedida, 0, ahora).also { metas[clave] = it }
        if (recien) {
            if (valor >= m.va) if (sube) m.va = (valor / pedida + 1) * pedida else m.tramo = 3
            if (m.tramo < 3) m.tramo = tramo(valor, m.va)
            return null
        }
        if (m.tramo >= 3) return null
        val t = tramo(valor, m.va)
        val (una, varias, ella) = NOMBRES.getValue(clave)
        fun cosas(n: Long) = Numeros.cosa(n, una, varias, ella)
        val falta = m.va - valor
        val si = premio.trim().trimEnd('.').let { if (it.isEmpty()) "" else " Si llegamos, $it." }
        if (t >= 3) {
            val lograda = m.va
            if (sube) { m.va = (valor / pedida + 1) * pedida; m.tramo = tramo(valor, m.va) } else m.tramo = 3
            m.recuerdoMs = ahora; dichoMs = ahora
            return Dicho("¡Meta cumplida! Llegamos a ${cosas(lograda)}. ¡Gracias a todos!" + (premio.trim().trimEnd('.').let { if (it.isEmpty()) "" else " Toca cumplir: $it." }) + if (sube) " La nueva meta son ${cosas(m.va)}." else "", CUMPLIDA, resto = "Llegamos a ${cosas(lograda)}." + if (sube) " La nueva meta son ${cosas(m.va)}." else "")
        }
        if (ahora - dichoMs < 45_000) return null
        val r = if (t > m.tramo) { m.tramo = t
            if (t == 1) "Vamos por la mitad de la meta: ${Numeros.antes(valor, ella)} de ${cosas(m.va)}.$si" else "¡Ya casi! ${falta(falta, una, varias, ella)} para la meta de ${Numeros.antes(m.va, ella)}.$si" }
            else if (ahora - m.recuerdoMs > 10 * 60_000) "La meta de hoy son ${cosas(m.va)}. ${falta(falta, una, varias, ella)}.$si" else return null
        m.recuerdoMs = ahora; dichoMs = ahora
        return Dicho(r)
    }

    private fun falta(n: Long, una: String, varias: String, ella: Boolean) = (if (n == 1L) "Falta " else "Faltan ") + Numeros.cosa(n, una, varias, ella)
    private fun tramo(v: Long, m: Long) = if (v >= m) 3 else if (v * 10 >= m * 8) 2 else if (v * 2 >= m) 1 else 0

    companion object {
        const val CUMPLIDA = -205L
        val NOMBRES = linkedMapOf("seguidores" to Triple("seguidor nuevo", "seguidores nuevos", false), "taps" to Triple("tap", "taps", false),
            "compartidos" to Triple("compartido", "compartidos", false), "publico" to Triple("persona viendo", "personas viendo", true))
    }
}
