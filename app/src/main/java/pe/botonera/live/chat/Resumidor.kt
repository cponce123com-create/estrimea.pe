package pe.botonera.live.chat

/**
 * Decide qué contar del live y cuándo. En cada informe da primero el público y después elige lo más interesante:
 * lo que más cambió y lo que hace más tiempo que no menciona, sin repetir datos que siguen igual.
 */
class Resumidor(private val apagar: () -> Set<String>, private val conMonedas: () -> Boolean = { true }, private val decir: (Estadisticas.Persona) -> String) {

    /** El público oye los informes: las monedas y quién regala quedan fuera salvo que se pida. */
    private fun apagados(): Set<String> = if (conMonedas()) apagar() else apagar() + "regalos"

    private class Dato(val clave: String, val grupo: String, val valor: Long, val peso: Double, val texto: String)

    private val dicho = HashMap<String, Long>()
    private val cuando = HashMap<String, Int>()
    private var numero = 0
    private var picoDicho = 0L
    private val escalon = HashMap<String, Int>()
    private var ultimoLogro = 0L

    fun informe(s: Estadisticas, ahora: Long, nombre: String, cuantos: Int = 3): String {
        numero++
        val partes = ArrayList<String>()
        partes.add(when (numero % 4) {
            1 -> "$nombre, te cuento cómo va el live."
            2 -> "$nombre, aquí va tu informe."
            3 -> "Atención, $nombre."
            else -> "$nombre, un resumen rápido."
        })
        if ("publico" !in apagados()) publico(s)?.let { partes.add(it) }
        val elegidos = datos(s, ahora)
            .filter { it.grupo !in apagados() && it.valor > 0 && dicho[it.clave] != it.valor }
            .sortedByDescending { puntos(it) }.take(cuantos)
        for (d in elegidos) { dicho[d.clave] = d.valor; cuando[d.clave] = numero }
        // Se dicen en un orden natural, no por puntaje.
        val orden = datos(s, ahora).map { it.clave }
        val tarde = s.llegoTarde && elegidos.any { it.grupo != "publico" }
        elegidos.sortedBy { orden.indexOf(it.clave) }.forEach { partes.add(it.texto) }
        if (tarde && numero == 1) partes.add("Estos conteos son desde que me conecté, hace ${Numeros.tiempo(ahora - s.conectadoMs)}.")
        if (partes.size == 1) partes.add("Llevas ${Numeros.tiempo(s.dura(ahora))} en vivo y todo sigue igual.")
        return partes.joinToString(" ")
    }

    private fun puntos(d: Dato): Double {
        val antes = dicho[d.clave]
        val crece = if (antes == null) 2.0 else minOf(3.0, (d.valor - antes).toDouble() / maxOf(1L, antes) * 3)
        val espera = minOf(4, numero - (cuando[d.clave] ?: (numero - 4)))
        return d.peso + crece + espera
    }

    private fun publico(s: Estadisticas): String? {
        if (!s.hayPublico) return null
        val v = s.viendo
        val antes = dicho["viendo"]
        dicho["viendo"] = v
        val t = StringBuilder(if (v == 1L) "En este momento tienes una persona viéndote." else "En este momento tienes ${Numeros.personas(v)} viéndote.")
        val cambio = if (antes == null) 0 else v - antes
        val notable = antes != null && kotlin.math.abs(cambio) >= maxOf(3L, antes / 10)
        if (antes != null && v >= s.pico && v > picoDicho && cambio > 0) t.append(" Es tu punto más alto de hoy.")
        else if (notable && cambio > 0) t.append(" Son ${Numeros.antes(cambio, true)} más que en el informe anterior.")
        // El público también oye el informe: una bajada no se anuncia, solo se sugiere animar el chat.
        else if (notable && -cambio * 4 >= antes!!) t.append(" Es buen momento para saludar o lanzar una pregunta.")
        picoDicho = maxOf(picoDicho, s.pico)
        return t.toString()
    }

    private fun datos(s: Estadisticas, ahora: Long): List<Dato> {
        val r = ArrayList<Dato>()
        val dura = s.dura(ahora)
        // El tiempo cambia siempre: se cuenta en tramos de diez minutos.
        r.add(Dato("tiempo", "publico", dura / 600_000 + 1, 2.0, "Llevas ${Numeros.tiempo(dura)} transmitiendo."))
        if (s.pasaron > 0) r.add(Dato("pasaron", "publico", s.pasaron, 1.5, "En total se han unido ${Numeros.personas(s.pasaron)} al live."))
        else r.add(Dato("entraron", "publico", s.entraron.size.toLong(), 1.5, "Se han unido ${Numeros.personas(s.entraron.size.toLong())} al live."))

        val sig = s.siguieron.size.toLong()
        r.add(Dato("siguen", "comunidad", sig, 3.0,
            if (sig == 1L) "Te empezó a seguir ${decir(s.siguieron.values.first())}." else "Te han empezado a seguir ${Numeros.personas(sig)}."))
        r.add(Dato("compartidas", "comunidad", s.compartidas, 2.0,
            "Han compartido tu live ${Numeros.cosa(s.compartidas, "vez", "veces", true)}."))
        s.primeros(s.porCompartir, 1).firstOrNull()?.takeIf { it.cuanto > 1 }?.let {
            r.add(Dato("topCompartir", "comunidad", it.cuanto, 1.5, "Quien más lo ha compartido es ${decir(it)}, con ${Numeros.cosa(it.cuanto, "vez", "veces", true)}.")) }

        if (s.taps > 1) r.add(Dato("taps", "taps", s.taps, 1.0, "Van ${Numeros.cosa(s.taps, "tap", "taps", false)}."))
        s.primeros(s.porTaps, 1).firstOrNull()?.let {
            r.add(Dato("topTaps", "taps", it.cuanto, 2.0, "Quien más taps ha dado es ${decir(it)}, con ${Numeros.antes(it.cuanto, false)}.")) }

        if (s.comentarios > 4) r.add(Dato("comentarios", "comentarios", s.comentarios, 0.5, "Ya hay ${Numeros.cosa(s.comentarios, "comentario", "comentarios", false)}."))
        s.primeros(s.porComentar, 1).firstOrNull()?.takeIf { it.cuanto > 2 }?.let {
            r.add(Dato("topComentar", "comentarios", it.cuanto, 1.5, "Quien más ha comentado es ${decir(it)}, con ${Numeros.cosa(it.cuanto, "comentario", "comentarios", false)}.")) }

        r.add(Dato("regalos", "regalos", s.regalos, 2.0, "Has recibido ${Numeros.cosa(s.regalos, "regalo", "regalos", false)}" +
            if (s.monedas > 0) ", que suman ${Numeros.cosa(s.monedas, "moneda", "monedas", true)}." else "."))
        s.primeros(s.porRegalar, 1).firstOrNull()?.let {
            r.add(Dato("topRegalar", "regalos", it.cuanto, 2.0, "Quien más ha regalado es ${decir(it)}, con ${Numeros.cosa(it.cuanto, "moneda", "monedas", true)}. ¡Muchas gracias!")) }
        return r
    }

    /** Avisa al momento cuando se alcanza una marca, como cien personas viendo. Lo que ya estaba al conectarse no se anuncia. */
    fun logro(s: Estadisticas, ahora: Long, nombre: String): String? {
        val pasos = listOf(
            Triple("publico", s.viendo, PUBLICO) to { n: Long -> "¡$nombre, llegaste a ${Numeros.personas(n)} viéndote!" },
            Triple("comunidad", s.siguieron.size.toLong(), SEGUIDORES) to { n: Long -> "¡$nombre, ya van ${Numeros.cosa(n, "seguidor nuevo", "seguidores nuevos", false)} en este live!" },
            Triple("taps", s.taps, TAPS) to { n: Long -> "¡$nombre, el live pasó los ${Numeros.cosa(n, "tap", "taps", false)}!" },
            Triple("horas", s.dura(ahora) / 3_600_000, HORAS) to { n: Long -> "$nombre, cumpliste ${Numeros.cosa(n, "hora", "horas", true)} en vivo." })
        // Los primeros segundos solo sirven para saber en qué punto está el live.
        val calienta = ahora - s.conectadoMs < 45_000
        for ((d, frase) in pasos) {
            val (clave, valor, marcas) = d
            val va = marcas.count { valor >= it }
            val iba = escalon[clave]
            if (iba == null || calienta) { escalon[clave] = maxOf(iba ?: 0, va); continue }
            if (va <= iba || (if (clave == "horas") "publico" else clave) in apagados()) continue
            if (ahora - ultimoLogro < 60_000) continue
            escalon[clave] = va
            ultimoLogro = ahora
            return frase(marcas[va - 1])
        }
        return null
    }

    /** Despedida con lo mejor del live. */
    fun cierre(s: Estadisticas, ahora: Long, nombre: String): String {
        val t = ArrayList<String>()
        t.add("$nombre, terminó el live. Duró ${Numeros.tiempo(s.dura(ahora))}.")
        if (s.pasaron > 0) t.add("Se unieron ${Numeros.personas(s.pasaron)}" + if (s.pico > 0) " y llegaste a tener ${Numeros.antes(s.pico, true)} al mismo tiempo." else ".")
        if (s.siguieron.isNotEmpty()) t.add("Ganaste ${Numeros.cosa(s.siguieron.size.toLong(), "seguidor", "seguidores", false)}.")
        if (s.monedas > 0 && conMonedas()) t.add("Recibiste ${Numeros.cosa(s.monedas, "moneda", "monedas", true)} en regalos.")
        if (conMonedas()) s.primeros(s.porRegalar, 1).firstOrNull()?.let { t.add("Quien más regaló fue ${decir(it)}.") }
        s.primeros(s.porTaps, 1).firstOrNull()?.let { t.add("Quien más taps dio fue ${decir(it)}.") }
        t.add("¡Buen trabajo!")
        return t.joinToString(" ")
    }

    private companion object {
        val PUBLICO = longArrayOf(10, 25, 50, 100, 200, 300, 500, 750, 1000, 1500, 2000, 3000, 5000, 10_000, 20_000, 50_000, 100_000)
        val SEGUIDORES = longArrayOf(5, 10, 25, 50, 100, 200, 300, 500, 1000, 2000, 5000)
        val TAPS = longArrayOf(1000, 5000, 10_000, 25_000, 50_000, 100_000, 250_000, 500_000, 1_000_000)
        val HORAS = longArrayOf(1, 2, 3, 4, 5, 6, 8, 10, 12, 24)
    }
}
