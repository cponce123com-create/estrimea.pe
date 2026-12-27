package pe.botonera.live.chat

/** Una canción del repertorio. Su número es el lugar que ocupa en la lista. */
class Cancion(val id: Int, val nombre: String, val ms: Int)

/** Alguien ganó una canción con su regalo. [cancion] es 0 mientras elige; si no elige antes de [hasta], se le pone una al azar. */
class Turno(val usuario: String, val nombre: String, val cancion: Int, val hasta: Long)

/**
 * La rockola: el público pide canciones con un regalo y suenan una tras otra. Decide qué suena; quien toca el archivo es [Tocador].
 * No depende de Android. Se usa desde el hilo principal.
 */
class Rockola(
    private val lee: (String) -> String,
    private val guarda: (String, String) -> Unit,
    private val monedas: () -> IntRange,
    /** Si nadie pide, sigue con otra al azar. */
    private val sola: () -> Boolean,
    /** Regalos que valen eso, por su nombre: la app nunca dice las monedas en voz alta. */
    private val regalos: () -> List<String>,
    private val existe: (Int) -> Boolean,
    private val di: (String) -> Unit,
    private val toca: (Cancion) -> Unit,
    private val calla: () -> Unit,
    private val azar: (Int) -> Int = { kotlin.random.Random.nextInt(it) }
) {
    // ---------- Repertorio ----------

    var canciones: List<Cancion>
        get() = lee("rockola").split('\n').mapNotNull { l -> val c = l.split('\t'); if (c.size == 3) Cancion(c[0].toIntOrNull() ?: return@mapNotNull null, c[1], c[2].toIntOrNull() ?: 0) else null }.filter { existe(it.id) }
        private set(v) = guarda("rockola", v.joinToString("\n") { "${it.id}\t${limpio(it.nombre)}\t${it.ms}" })

    fun cancion(id: Int): Cancion? = canciones.firstOrNull { it.id == id }
    fun numero(id: Int): Int = canciones.indexOfFirst { it.id == id } + 1
    fun agrega(id: Int, nombre: String, ms: Int) { canciones = canciones + Cancion(id, nombre, ms) }
    fun renombra(id: Int, nombre: String) { if (limpio(nombre).isNotEmpty()) canciones = canciones.map { if (it.id == id) Cancion(id, nombre, it.ms) else it } }
    fun quita(id: Int) { if (suena?.id == id) salta(); /* Quien ya la había ganado recibe otra al azar. */ cola = cola.mapNotNull { if (it.cancion != id) it else if (it.usuario.isEmpty()) null else Turno(it.usuario, it.nombre, 0, 0) }; canciones = canciones.filter { it.id != id } }
    fun mueve(id: Int, numero: Int) { val l = canciones.toMutableList(); val x = l.firstOrNull { it.id == id } ?: return; l.remove(x); l.add((numero - 1).coerceIn(0, l.size), x); canciones = l }

    /** La lista escrita, para compartirla. */
    fun escrita(): String = "*Rockola*\n" + canciones.withIndex().joinToString("\n") { (i, c) -> "${i + 1}. ${c.nombre}" }

    // ---------- Cola ----------

    /** Se guarda: si el celular cierra la app, nadie pierde la canción que pidió. */
    var cola: List<Turno>
        get() = lee("rockola_cola").split('\n').mapNotNull { l -> val c = l.split('\t'); if (c.size == 4) Turno(c[0], c[1], c[2].toIntOrNull() ?: 0, c[3].toLongOrNull() ?: 0) else null }
        private set(v) = guarda("rockola_cola", v.takeLast(200).joinToString("\n") { "${limpio(it.usuario)}\t${limpio(it.nombre)}\t${it.cancion}\t${it.hasta}" })

    var suena: Cancion? = null; private set
    /** Quién pidió lo que suena. Vacío: la puso quien transmite o la app. */
    var pidio: Turno? = null; private set
    private var relleno = false
    private val recientes = ArrayList<Int>()
    private val dicho = HashMap<String, Long>()
    /** Quien escribió un número antes de mandar el regalo. */
    private val antes = HashMap<String, Pair<Int, Long>>()
    private var vuelta = 0

    private val listas: List<Turno> get() = cola.filter { it.cancion != 0 && cancion(it.cancion) != null }

    /** Cuántas canciones gana un regalo: una por cada regalo que valga lo pedido, o por cada tanto que sumen los pequeños de una misma racha. */
    fun gana(valor: Int, cantidad: Int): Int {
        val r = monedas()
        return (if (valor <= 0) 0 else if (valor in r) cantidad else if (valor < r.first) valor * cantidad / maxOf(1, r.first) else 0).coerceIn(0, 3)
    }

    fun regalo(usuario: String, nombre: String, valor: Int, cantidad: Int, ahora: Long) {
        val l = canciones
        val n = gana(valor, cantidad)
        if (n == 0 || l.isEmpty()) return
        val u = usuario.lowercase()
        cola = cola + List(n) { Turno(u, nombre, 0, ahora + ESPERA) }
        antes.remove(u)?.let { (id, cuando) -> if (ahora - cuando < ESPERA && cancion(id) != null) { elige(u, nombre, listOf(id), ahora); if (n == 1) return } }
        val faltan = cola.count { it.usuario == u && it.cancion == 0 }
        val hasta = "del uno al ${Numeros.solo(l.size.toLong())}"
        di(if (faltan > 1) "$nombre, tienes ${Numeros.antes(faltan.toLong(), true)} canciones. Escribe los números, $hasta." else "$nombre, escribe el número de tu canción, $hasta.")
    }

    private fun elige(u: String, nombre: String, ids: List<Int>, ahora: Long) {
        val libre = suena == null || relleno
        val delante = listas.size
        val quedan = ids.toMutableList()
        cola = cola.map { t -> if (t.usuario == u && t.cancion == 0) (if (quedan.isNotEmpty()) Turno(u, nombre, quedan.removeAt(0), 0) else Turno(u, nombre, 0, ahora + ESPERA)) else t }
        // Quien ya eligió pasa delante de quien todavía lo está pensando.
        cola = cola.sortedBy { if (it.cancion == 0) 1 else 0 }
        val puestas = ids.size - quedan.size
        if (puestas == 1 && !(libre && delante == 0)) di("$nombre pidió ${dice(ids[0])}. " + if (delante == 0) "Es la siguiente." else "Va en el puesto ${Numeros.solo(delante + 1L)}.")
        else if (puestas > 1) di("$nombre pidió ${junta(ids.take(puestas).map { dice(it) })}.")
    }

    /** Verdadero si el mensaje era para la rockola: esos no se leen aparte. */
    fun chat(usuario: String, nombre: String, mensaje: String, ahora: Long): Boolean {
        val l = canciones
        if (l.isEmpty()) return false
        val u = usuario.lowercase()
        val t = enLlano(mensaje)
        if (t.isEmpty()) return false
        val palabras = t.split(' ')
        val faltan = cola.count { it.usuario == u && it.cancion == 0 }
        val numeros = palabras.mapNotNull { it.toIntOrNull() ?: NUMEROS[it] }
        val soloNumero = numeros.isNotEmpty() && palabras.all { it.toIntOrNull() != null || it in NUMEROS || it in RELLENO }
        if (faltan > 0) {
            if (palabras.size <= 6 && CUALQUIERA.any { " $it " in " $t " }) { elige(u, nombre, List(faltan) { alAzar() ?: l[0].id }, ahora); return true }
            // Primero el nombre: «20 rosas» puede ser una canción y no la número veinte.
            val x = if (soloNumero) emptyList() else busca(t, l)
            if (x.size == 1) { elige(u, nombre, listOf(x[0].id), ahora); return true }
            if (numeros.isNotEmpty() && (soloNumero || x.isEmpty() && palabras.size <= 8 && PIDE.any { " $it " in " $t " })) {
                val ids = numeros.mapNotNull { l.getOrNull(it - 1)?.id }.distinct().take(faltan)
                if (ids.isEmpty()) di("$nombre, hay canciones del uno al ${Numeros.solo(l.size.toLong())}.") else elige(u, nombre, ids, ahora)
                return true
            }
            if (x.size in 2..4) { di("$nombre, hay varias: ${junta(x.map { "la ${num(it.id)}, ${voz(it.nombre)}" })}. Escribe el número."); return true }
            return false
        }
        if (soloNumero && numeros.size == 1) {
            val c = l.getOrNull(numeros[0] - 1) ?: return false
            antes[u] = c.id to ahora
            if (cada("numero", ahora, 45_000)) di("$nombre, para pedir ${dice(c.id)}, ${envia()}.")
            return true
        }
        if (LISTA.any { " $it " in " $t " }) { if (cada("lista", ahora, 45_000)) di(algunas()); return true }
        if (COMO.any { " $it " in " $t " }) { if (cada("como", ahora, 45_000)) di("Para pedir una canción, ${envia()} y escribe su número."); return true }
        if (MIA.any { " $it " in " $t " }) {
            if (pidio?.usuario == u && suena != null) { if (cada("mia:$u", ahora, 30_000)) di("$nombre, esta es la tuya."); return true }
            val i = listas.indexOfFirst { it.usuario == u }
            if (i >= 0) { if (cada("mia:$u", ahora, 30_000)) di("$nombre, ${if (i == 0) "la tuya es la siguiente" else "la tuya va en el puesto ${Numeros.solo(i + 1L)}"}."); return true }
        }
        // «¿Tienes Motor y motivo?», «pon La chica del bikini azul»
        if (PIDE.any { t.startsWith("$it ") } || '?' in mensaje) busca(t, l).let { x ->
            if (x.size == 1 && cada("tiene:${x[0].id}", ahora, 45_000)) { di("$nombre, sí está. Es la ${num(x[0].id)}. Para pedirla, ${envia()}."); return true }
            if (x.size == 1) return true
        }
        return false
    }

    /** Las canciones que mejor calzan con lo escrito. Todas las palabras que importan deben estar en el nombre. */
    fun busca(t: String, l: List<Cancion> = canciones): List<Cancion> {
        val que = t.split(' ').filter { it.isNotEmpty() && it !in RELLENO && it !in COMUNES }
        if (que.isEmpty() || que.none { it.length >= 4 }) return emptyList()
        return l.filter { c -> val n = enLlano(c.nombre).split(' '); que.all { q -> n.any { it == q || (q.length > 4 && Tienda.parecido(it, q)) } } }
    }

    // ---------- Sonar ----------

    /** Una vez por segundo, mientras se lee un live en modo Rockola. */
    fun tic(ahora: Long) {
        for (t in cola.filter { it.cancion == 0 && ahora >= it.hasta }) {
            val id = alAzar() ?: break
            var ya = false
            cola = cola.map { if (!ya && it.cancion == 0 && it.usuario == t.usuario && it.hasta == t.hasta) { ya = true; Turno(it.usuario, it.nombre, id, 0) } else it }.sortedBy { if (it.cancion == 0) 1 else 0 }
        }
        if (relleno && suena != null && listas.isNotEmpty()) { calla(); suena = null }
        if (suena == null) sigue()
    }

    private fun sigue() {
        val t = listas.firstOrNull()
        if (t != null) {
            val l = cola.toMutableList(); l.removeAt(l.indexOfFirst { it.usuario == t.usuario && it.cancion == t.cancion }); cola = l
            val c = cancion(t.cancion) ?: return
            empieza(c, t, false)
            di(if (t.nombre.isEmpty()) "Ahora suena ${voz(c.nombre)}." else "Ahora suena ${dice(c.id)}. La pidió ${t.nombre}.")
        } else if (sola() && cola.isEmpty()) alAzar()?.let { cancion(it) }?.let { empieza(it, null, true) }
    }

    private fun empieza(c: Cancion, t: Turno?, r: Boolean) {
        suena = c; pidio = t; relleno = r
        recientes.remove(c.id); recientes.add(c.id); while (recientes.size > 15) recientes.removeAt(0)
        toca(c)
    }

    /** La canción llegó a su final. */
    fun termino() {
        val era = pidio?.usuario?.isNotEmpty() == true
        suena = null; pidio = null
        if (era && cola.isEmpty() && !sola()) di("Se acabó la cola. ¿Quién pide la siguiente? ${mayus(envia())}.")
    }

    fun salta() { if (suena == null) return; calla(); suena = null; pidio = null }

    /** Quien transmite pone una. Si está sonando una que alguien pidió, va enseguida, sin cortarla. Devuelve si suena ya. */
    fun pon(id: Int): Boolean {
        cola = listOf(Turno("", "", id, 0)) + cola
        if (suena != null && !relleno && pidio?.usuario?.isNotEmpty() == true) return false
        salta(); sigue(); return true
    }

    fun quitaDeLaCola(t: Turno) { val l = cola.toMutableList(); val i = l.indexOfFirst { it.usuario == t.usuario && it.cancion == t.cancion && it.hasta == t.hasta }; if (i >= 0) { l.removeAt(i); cola = l } }

    /** Se apagó la lectura o se cambió de tipo de live. Lo que alguien pidió y no terminó de sonar vuelve al principio. */
    fun corta() {
        val c = suena; val t = pidio
        if (c != null) calla()
        if (c != null && t != null && t.usuario.isNotEmpty()) cola = listOf(t) + cola
        suena = null; pidio = null
    }

    /** Empieza otro live. */
    fun olvida() { salta(); cola = emptyList(); dicho.clear(); antes.clear(); recientes.clear() }

    private fun alAzar(): Int? {
        val l = canciones; if (l.isEmpty()) return null
        val enCola = cola.map { it.cancion }.toSet()
        val libres = l.filter { it.id !in recientes && it.id !in enCola }.ifEmpty { l.filter { it.id != suena?.id && it.id != recientes.lastOrNull() } }.ifEmpty { l }
        return libres[azar(libres.size)].id
    }

    // ---------- Decir ----------

    private fun cada(clave: String, ahora: Long, ms: Long): Boolean { val x = dicho[clave]; if (x != null && ahora - x in 0 until ms) return false; dicho[clave] = ahora; return true }
    private fun num(id: Int) = Numeros.solo(numero(id).toLong())
    private fun dice(id: Int): String = "la ${num(id)}, ${voz(cancion(id)?.nombre.orEmpty())}"
    private fun envia(): String = regalos().take(2).let { if (it.isEmpty()) "envía el regalo de la rockola" else "envía " + it.joinToString(" o ") }
    private fun junta(l: List<String>) = if (l.size < 2) l.joinToString("") else l.dropLast(1).joinToString("; ") + "; y " + l.last()

    private fun algunas(): String {
        val l = canciones
        if (l.size <= POR_VEZ) return "Tenemos ${junta(l.map { dice(it.id) })}."
        val trozos = l.chunked(POR_VEZ)
        return "Tenemos ${Numeros.antes(l.size.toLong(), true)} canciones. Algunas son: ${junta(trozos[vuelta++ % trozos.size].map { dice(it.id) })}."
    }

    /** La invitación: cada vez nombra las siguientes ocho, hasta pasar por todas. */
    fun anuncio(): String? = if (canciones.isEmpty()) null else "¡La rockola está abierta! Para pedir una canción, ${envia()} y escribe su número. ${algunas()}"

    companion object {
        const val ESPERA = 60_000L
        const val POR_VEZ = 8
        const val TOPE = 100

        private val NUMEROS = ("un uno,dos,tres,cuatro,cinco,seis,siete,ocho,nueve,diez,once,doce,trece,catorce,quince,dieciseis,diecisiete,dieciocho,diecinueve,veinte," +
            "veintiuno,veintidos,veintitres,veinticuatro,veinticinco,veintiseis,veintisiete,veintiocho,veintinueve,treinta").split(',').withIndex().flatMap { (i, x) -> x.split(' ').map { it to i + 1 } }.toMap()
        /** Lo que acompaña a un número: «la 12 por favor». */
        private val RELLENO = setOf("la", "el", "los", "las", "y", "numero", "nro", "n", "cancion", "canciones", "por", "favor", "porfa", "porfavor", "pon", "ponme", "quiero", "quisiera", "pido", "mi", "es", "esa", "tema", "gracias", "amigo", "amiga", "dj", "a", "de", "opcion", "que", "suene", "va")
        private val COMUNES = setOf("tienes", "tiene", "tienen", "hay", "pones", "pongan", "ponga", "poner", "puedes", "una", "un", "musica", "esta", "del", "al", "en", "con", "me", "te", "se", "lo", "toca", "tocas", "reproduce", "otra", "vez", "si", "no", "para", "please", "por", "deseo", "dame", "hola", "buenas", "noches", "tardes")
        private val PIDE = listOf("tienes", "tiene", "tienen", "hay", "pon", "ponme", "ponte", "pones", "puedes poner", "quiero", "quisiera", "toca", "la", "pido", "cancion")
        private val LISTA = listOf("que canciones", "que musica tienes", "que musica hay", "lista de canciones", "la lista", "repertorio", "que temas tienes", "que temas hay", "cuales canciones", "dime las canciones")
        private val COMO = listOf("como pido", "como se pide", "como hago para pedir", "como pedir", "como funciona", "como es la rockola", "que regalo")
        private val MIA = listOf("mi cancion", "mi tema", "la mia", "cuanto falta para la mia", "cuando toca la mia", "cuando sale la mia", "en que puesto", "que puesto")
        private val CUALQUIERA = listOf("cualquiera", "la que sea", "la que quieras", "la que tu quieras", "sorpresa", "sorprendeme", "elige tu", "tu elige", "al azar", "la que gustes")

        private fun mayus(t: String) = t.replaceFirstChar { it.uppercase() }
        fun limpio(t: String): String = t.map { if (it < ' ') ' ' else it }.joinToString("").trim().take(80)

        /** «Grupo 5 - Motor y motivo» se dice con una pausa, no con «guion». */
        fun voz(nombre: String): String = nombre.replace(Regex("\\s+[-–—|/]+\\s+"), ", ").replace(Regex("\\b(?:ft|feat)\\b\\.?", RegexOption.IGNORE_CASE), "con").replace("&", "y").trim().trimEnd('.')

        private val PISTA = Regex("^\\d{1,3}\\s*[.\\-_)]+\\s*")
        private val ADORNO = Regex("\\s*[(\\[](?=[^)\\]]*(?:oficial|official|video|audio|lyric|letra|karaoke|hd|hq|4k|mp3|kbps|cover art|visualizer|\\.com|\\.net))[^)\\]]*[)\\]]", RegexOption.IGNORE_CASE)
        private val COLA = Regex("(?:[\\s\\-|]+(?:video ?(?:clip)? ?oficial|official ?(?:music)? ?video|audio oficial|official audio|con letra|letra|lyrics?|hd|hq|4k|\\d{2,3} ?kbps|mp3))+$", RegexOption.IGNORE_CASE)
        private val SIN_NOMBRE = Regex("^(aud|ptt|vid|rec|audio|track|pista|grabacion|voice)?[\\s\\-_]*\\d[\\d\\s\\-_a-f]*(wa\\d+)?$", RegexOption.IGNORE_CASE)

        /** Del nombre del archivo al de la canción. Vacío: no dice nada útil, como «AUD-20251212-WA0003». */
        fun titulo(archivo: String): String {
            var t = archivo.substringBeforeLast('.', archivo).replace('_', ' ').replace(Regex("^(?:y2mate|ytmp3|snaptube|savefrom)[^\\s]*\\s*[-–]?\\s*", RegexOption.IGNORE_CASE), "")
            t = PISTA.replace(t.trim(), "").ifBlank { t }
            t = COLA.replace(ADORNO.replace(t, ""), "").replace(Regex("\\s+"), " ").trim(' ', '-', '.')
            return if (t.none { it.isLetter() } || SIN_NOMBRE.matches(t)) "" else limpio(t)
        }

        fun reloj(ms: Int): String = "${ms / 60_000}:${(ms / 1000 % 60).toString().padStart(2, '0')}"
    }
}
