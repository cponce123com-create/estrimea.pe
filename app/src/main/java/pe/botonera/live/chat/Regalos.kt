package pe.botonera.live.chat

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.io.File
import java.util.concurrent.Executors

class Regalo(val id: Long, val nombre: String, val monedas: Int, val imagen: String)

/** Lista de regalos de TikTok, en español. Se descarga de TikTok y queda guardada en el celular. */
class Catalogo(contexto: Context, private val ajustes: Ajustes, private val alCambiar: () -> Unit) {

    private val hilo = Handler(Looper.getMainLooper())
    private val trabajo = Executors.newSingleThreadExecutor { r -> Thread(r, "regalos") }
    private val archivo = File(contexto.filesDir, "regalos.tsv")
    private val porId = HashMap<Long, Regalo>()

    /** De menor a mayor precio. */
    var lista: List<Regalo> = emptyList(); private set
    var bajando = false; private set
    var error = ""; private set
    private var cargado = false

    init {
        trabajo.execute {
            val r = try { if (archivo.exists()) lee(archivo.readText()) else emptyList() } catch (_: Exception) { emptyList() }
            hilo.post { cargado = true; junta(r, false) }
        }
    }

    fun busca(id: Long): Regalo? = porId[id]

    /** Descarga la lista si falta o si ya tiene más de un día. */
    fun actualiza(forzar: Boolean = false) {
        if (bajando || (!forzar && cargado && lista.size > 50 && System.currentTimeMillis() - ajustes.regalosAl < 86_400_000L)) return
        bajando = true
        error = ""
        alCambiar()
        val sala = ajustes.ultimaSala
        trabajo.execute {
            var r = emptyList<Regalo>()
            try { r = TikTokLive.bajaRegalos(sala.ifEmpty { SALA }) } catch (_: Exception) { }
            if (r.isEmpty() && sala.isNotEmpty()) try { r = TikTokLive.bajaRegalos(SALA) } catch (_: Exception) { }
            hilo.post {
                bajando = false
                if (r.isEmpty()) error = "TikTok no entregó la lista. Revisa tu internet y vuelve a intentar."
                else ajustes.regalosAl = System.currentTimeMillis()
                junta(r, true)
            }
        }
    }

    /** Añade un regalo que llegó en un live y no estaba en la lista. */
    fun aprende(r: Regalo) { if (r.id != 0L && r.id !in porId) junta(listOf(r), true) }

    private fun junta(nuevos: List<Regalo>, guarda: Boolean) {
        for (r in nuevos) porId[r.id] = r
        lista = porId.values.sortedWith(object : Comparator<Regalo> {
            override fun compare(a: Regalo, b: Regalo): Int {
                val d = a.monedas.compareTo(b.monedas)
                return if (d != 0) d else a.nombre.compareTo(b.nombre, true)
            }
        })
        if (guarda && nuevos.isNotEmpty()) {
            val t = escribe(lista)
            trabajo.execute { try { archivo.writeText(t) } catch (_: Exception) { } }
        }
        alCambiar()
    }

    companion object {
        /** Sala de un live ya terminado: sirve para pedir la lista general antes de conectarse por primera vez. */
        private const val SALA = "7722466768404564743"

        fun escribe(l: List<Regalo>): String = l.joinToString("\n") {
            "${it.id}\t${it.monedas}\t${it.nombre.replace('\t', ' ').replace('\n', ' ')}\t${it.imagen}" }

        fun lee(t: String): List<Regalo> = t.split('\n').mapNotNull { f ->
            val p = f.split('\t')
            val id = p[0].toLongOrNull()
            if (p.size < 4 || id == null) null else Regalo(id, p[2], p[1].toIntOrNull() ?: 0, p[3])
        }

        /** Saca los regalos de la respuesta de TikTok, estén donde estén dentro del JSON. */
        fun deJson(t: String): List<Regalo> {
            val r = LinkedHashMap<Long, Regalo>()
            Json(t).recorre { o ->
                val id = (o["id"] as? String)?.toLongOrNull()
                val nombre = (o["name"] as? String)?.trim().orEmpty()
                val monedas = (o["diamond_count"] as? String)?.toDoubleOrNull()?.toInt()
                if (id != null && nombre.isNotEmpty() && monedas != null && id !in r) {
                    val img = (o["icon"] as? Map<*, *>) ?: (o["image"] as? Map<*, *>)
                    r[id] = Regalo(id, nombre, monedas, ((img?.get("url_list") as? List<*>)?.firstOrNull() as? String).orEmpty())
                }
            }
            return r.values.toList()
        }
    }
}

/** Lector de JSON pequeño. Avisa de cada objeto al terminar de leerlo. Los números se entregan como texto. */
class Json(private val t: String) {
    private var i = 0

    fun recorre(objeto: (Map<String, Any?>) -> Unit): Any? { i = 0; return valor(objeto, 0) }

    private fun blanco() { while (i < t.length && t[i] <= ' ') i++ }
    private fun mal(): Nothing = throw IllegalArgumentException("JSON inválido en $i")

    private fun valor(f: (Map<String, Any?>) -> Unit, nivel: Int): Any? {
        blanco()
        if (i >= t.length || nivel > 100) mal()
        when (t[i]) {
            '{' -> {
                i++
                val m = HashMap<String, Any?>()
                blanco()
                if (i < t.length && t[i] == '}') { i++; return m }
                while (true) {
                    blanco()
                    val k = texto()
                    blanco(); if (i >= t.length || t[i] != ':') mal(); i++
                    m[k] = valor(f, nivel + 1)
                    blanco()
                    if (i >= t.length) mal()
                    if (t[i] == ',') { i++; continue }
                    if (t[i] == '}') { i++; break }
                    mal()
                }
                f(m)
                return m
            }
            '[' -> {
                i++
                val l = ArrayList<Any?>()
                blanco()
                if (i < t.length && t[i] == ']') { i++; return l }
                while (true) {
                    l.add(valor(f, nivel + 1))
                    blanco()
                    if (i >= t.length) mal()
                    if (t[i] == ',') { i++; continue }
                    if (t[i] == ']') { i++; return l }
                    mal()
                }
            }
            '"' -> return texto()
            else -> {
                val d = i
                while (i < t.length && t[i] !in ",]} \n\r\t") i++
                if (i == d) mal()
                val s = t.substring(d, i)
                return if (s == "null") null else s
            }
        }
    }

    private fun texto(): String {
        if (i >= t.length || t[i] != '"') mal()
        i++
        val d = i
        while (i < t.length && t[i] != '"' && t[i] != '\\') i++
        if (i < t.length && t[i] == '"') return t.substring(d, i++)
        val s = StringBuilder(t.substring(d, i))
        while (i < t.length && t[i] != '"') {
            if (t[i] != '\\') { s.append(t[i++]); continue }
            i++
            if (i >= t.length) mal()
            when (val c = t[i++]) {
                'n' -> s.append('\n'); 't' -> s.append('\t'); 'r' -> s.append('\r'); 'b' -> s.append('\b'); 'f' -> s.append('\u000c')
                'u' -> { if (i + 4 > t.length) mal(); s.append(t.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                else -> s.append(c)
            }
        }
        if (i >= t.length) mal()
        i++
        return s.toString()
    }
}

/** Dice los regalos con naturalidad: «una Rosa», «7 Rosas», «un Corazón de nieve». */
object Decir {
    private val ELLA = ("rosa flor corona gorra nave maravilla galaxia estrella luna mano pluma dona rosquilla taza caja moto motocicleta ballena " +
        "paloma mariposa guitarra varita lluvia bola pelota tarjeta pizza hamburguesa concha isla casa torre carta medalla copa piruleta paleta " +
        "diadema máscara fruta fresa sandía manzana cereza calabaza zanahoria abeja vaca oveja rana tortuga jirafa cebra sirena princesa reina " +
        "bandera cámara batería lámpara vela bufanda chaqueta camisa bolsa cartera joya perla llave espada campana cuchara galleta tarta torta " +
        "empanada papa hoja planta montaña playa ola nube chispa llama hoguera bomba nota canción fiesta noche rueda carroza limusina leona gata perrita").split(' ').toSet()
    private val EL = ("corazón ramo león leopardo castillo hámster copo perfume dinosaurio oso osito gato gatito perro perrito cisne tren avión cohete " +
        "yate coche carro auto sombrero gorro helado café pastel globo anillo collar unicornio dragón fénix delfín pez árbol regalo micrófono trofeo " +
        "pergamino juramento debut sol beso abrazo guante disco diamante lingote dólar billete rayo trueno planeta universo robot zorro tigre lobo " +
        "conejo panda pingüino pato pollito gallo toro caballo elefante hipopótamo mono capibara ajolote pulpo tiburón cangrejo caracol búho águila " +
        "cóndor pavo reno muñeco duende rey príncipe caballero boxeador héroe tambor piano violín saxofón casco escudo martillo cofre tesoro barco " +
        "submarino helicóptero autobús bus camión parque carrusel puente faro templo jardín girasol tulipán clavel cactus limón mango plátano " +
        "chocolate caramelo dulce pan taco burrito ceviche pisco vino brindis té jugo reloj libro lápiz espejo peluche lazo moño gong dedo pulgar puño").split(' ').toSet()

    private fun primera(n: String) = n.trim().substringBefore(' ').lowercase().trim { !it.isLetterOrDigit() }

    fun regalo(nombre: String, cantidad: Int): String {
        val n = nombre.trim().ifEmpty { "un regalo" }
        val p = primera(n)
        val sabe = p in ELLA || p in EL
        if (cantidad <= 1) return when { p == "águila" -> "un $n"; p in ELLA -> "una $n"; p in EL -> "un $n"; else -> n }
        // Solo se pone en plural si se conoce la palabra y no arrastra un adjetivo que quedaría mal.
        val resto = n.substringAfter(' ', "")
        if (!sabe || (resto.isNotEmpty() && !resto.lowercase().startsWith("de ") && !resto.lowercase().startsWith("del "))) return "$cantidad $n"
        return "$cantidad " + plural(n.substringBefore(' ')) + if (resto.isEmpty()) "" else " $resto"
    }

    fun plural(w: String): String = when {
        w.endsWith("ón", true) -> w.dropLast(2) + "ones"
        w.endsWith("án", true) -> w.dropLast(2) + "anes"
        w.endsWith("ín", true) -> w.dropLast(2) + "ines"
        w.endsWith("z", true) -> w.dropLast(1) + "ces"
        w.endsWith("s", true) || w.endsWith("x", true) -> w
        w.last().lowercaseChar() in "aeiouáéó" -> w + "s"
        else -> w + "es"
    }
}
