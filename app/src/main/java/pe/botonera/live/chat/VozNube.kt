package pe.botonera.live.chat

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Voces latinas por internet, con el servicio Azure Speech de Microsoft y la llave de cada persona.
 * Si algo falla, descansa un momento y mientras tanto leen las voces del celular.
 */
class VozNube(private val contexto: Context, private val ajustes: Ajustes, private val alCambiar: () -> Unit) {

    /** [id] es el nombre que usa Microsoft; [estilos], las emociones que esa voz sabe expresar. */
    class Voz(val id: String, val nombre: String, val pais: String, val mujer: Boolean, val estilos: Set<String>) {
        /** Las de alta definición eligen la emoción por su cuenta según el texto. */
        val alta: Boolean get() = ':' in id
    }

    private val hilo = Handler(Looper.getMainLooper())
    private val fabrica = Executors.newSingleThreadExecutor { r -> Thread(r, "voces-nube") }
    private var descansaHasta = 0L
    private var seguidos = 0
    private var limites = 0

    var motivo = ""; private set
    var comprobando = false; private set
    /** La lista queda guardada, así que las voces sirven desde que se abre la app. */
    var voces: List<Voz> = recuerda(ajustes.nubeVoces); private set

    val lista: Boolean get() = ajustes.nubeLlave.isNotEmpty() && voces.isNotEmpty()
    val usable: Boolean get() = ajustes.vozNube && lista && SystemClock.elapsedRealtime() >= descansaHasta

    fun enUso(): List<Voz> {
        val elegidas = ajustes.nubeElegidas
        return voces.filter { if (elegidas.isEmpty()) !it.alta else it.id in elegidas }.ifEmpty { voces }
    }
    fun encendida(v: Voz): Boolean = enUso().any { it.id == v.id }
    fun enciende(v: Voz, si: Boolean) {
        val ahora = enUso().map { it.id }.toSet()
        // Siempre queda al menos una.
        val nuevas = if (si) ahora + v.id else ahora - v.id
        if (nuevas.isNotEmpty()) ajustes.nubeElegidas = nuevas
    }

    /** La voz de la propia app: mejor una que sepa expresar emociones. */
    fun deLaApp(): Voz? = enUso().let { u -> u.firstOrNull { it.id == ajustes.nubeInforme } ?: u.maxByOrNull { it.estilos.size } }

    /** Prueba la llave pidiendo la lista de voces. No gasta letras del cupo. Solo guarda la llave si funciona. */
    fun comprueba(llave: String, region: String, listo: (String?) -> Unit) {
        val k = llave.trim()
        val r = region(region)
        if (!LLAVE.matches(k)) { listo("La llave se ve incompleta. Cópiala entera desde Azure."); return }
        if (!REGION.matches(r)) { listo("Escribe la región tal como sale en Azure, por ejemplo eastus."); return }
        comprobando = true
        alCambiar()
        fabrica.execute {
            var nuevas: List<Voz> = emptyList()
            val e = try {
                nuevas = latinas(String(pide(k, r, "voices/list", null), Charsets.UTF_8))
                if (nuevas.isEmpty()) "Esa región no tiene voces en español." else null
            } catch (x: Aviso) { x.message } catch (_: IOException) { "No se pudo conectar. Revisa tu internet y que la región sea la correcta." } catch (_: Exception) { "Azure respondió algo que no se entiende." }
            hilo.post {
                comprobando = false
                if (e == null) {
                    voces = nuevas
                    ajustes.nubeVoces = guarda(nuevas); ajustes.nubeLlave = k; ajustes.nubeRegion = r; ajustes.vozNube = true
                    motivo = ""; descansaHasta = 0; seguidos = 0; limites = 0
                }
                alCambiar()
                listo(e)
            }
        }
    }

    fun olvida() { ajustes.nubeLlave = ""; ajustes.nubeVoces = ""; ajustes.nubeElegidas = emptySet(); ajustes.vozNube = false; voces = emptyList(); motivo = ""; alCambiar() }

    /** Entrega el audio en el hilo principal, o null si no se pudo. */
    fun prepara(texto: String, voz: Voz, e: Emocion, grado: Double, velocidad: Float, listo: (VozNatural.Audio?) -> Unit) {
        val llave = ajustes.nubeLlave; val region = ajustes.nubeRegion
        val letras = texto.length
        fabrica.execute {
            var falla: IOException? = null
            val a = try {
                val mp3 = pide(llave, region, "v1", ssml(texto, voz, e, grado, velocidad))
                val f = File.createTempFile("voz", ".mp3", contexto.cacheDir)
                try { f.writeBytes(mp3); Audios.abre(f.path) } finally { f.delete() }
            } catch (x: IOException) { falla = x; null } catch (x: Exception) { falla = IOException(x); null }
            hilo.post {
                if (a != null && a.muestras.isNotEmpty()) { seguidos = 0; limites = 0; if (motivo.isNotEmpty()) { motivo = ""; alCambiar() }; ajustes.sumaNube(letras) }
                else descansa(falla)
                listo(a?.takeIf { it.muestras.isNotEmpty() }?.let { VozNatural.Audio(VozNatural.iguala(FloatArray(it.muestras.size) { i -> it.muestras[i] / 32768f }), it.hz) })
            }
        }
    }

    private class Codigo(val numero: Int, mensaje: String) : IOException(mensaje)

    private fun descansa(x: IOException?) {
        seguidos++
        val c = (x as? Codigo)?.numero ?: 0
        val s = when {
            c == 401 || c == 403 -> { motivo = "Azure rechazó tu llave. Revísala y vuelve a guardarla."; 600 }
            // El plan gratis permite 20 frases por minuto y un cupo de letras al mes: con los dos responde lo mismo.
            c == 429 -> { limites++; if (limites >= 6) { motivo = "Se acabó el cupo de Azure por ahora. Se prueba otra vez en 10 minutos."; 600 } else { motivo = "El chat va más rápido que el límite de Azure."; 12 } }
            else -> { motivo = "No hay buena conexión con Azure."; if (seguidos >= 3) 60 else 8 }
        }
        descansaHasta = SystemClock.elapsedRealtime() + s * 1000L
        alCambiar()
    }

    private fun pide(llave: String, region: String, ruta: String, cuerpo: String?): ByteArray {
        val c = URL((direccion ?: "https://$region.tts.speech.microsoft.com") + "/cognitiveservices/" + ruta).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 4_000; c.readTimeout = if (cuerpo == null) 15_000 else 7_000
            c.instanceFollowRedirects = false
            c.setRequestProperty("Ocp-Apim-Subscription-Key", llave)
            c.setRequestProperty("User-Agent", "Estrimea")
            if (cuerpo != null) {
                c.requestMethod = "POST"
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/ssml+xml")
                c.setRequestProperty("X-Microsoft-OutputFormat", "audio-48khz-96kbitrate-mono-mp3")
                c.outputStream.use { it.write(cuerpo.toByteArray(Charsets.UTF_8)) }
            }
            val n = c.responseCode
            if (n != 200) {
                if (cuerpo != null) throw Codigo(n, "Azure $n")
                throw Aviso(if (n == 401 || n == 403) "Azure no reconoce esa llave en esa región. Revisa las dos." else "Azure respondió $n. Intenta en un momento.")
            }
            return c.inputStream.use { it.readBytes() }
        } finally { c.disconnect() }
    }

    companion object {
        /** Solo para las pruebas: un servidor de mentira en lugar de Azure. */
        @Volatile var direccion: String? = null

        private val LLAVE = Regex("[A-Za-z0-9]{30,120}")
        private val REGION = Regex("[a-z0-9]{4,30}")
        val PAISES = linkedMapOf("PE" to "Perú", "MX" to "México", "CO" to "Colombia", "US" to "Latinos en EE. UU.", "AR" to "Argentina", "CL" to "Chile", "EC" to "Ecuador", "BO" to "Bolivia",
            "VE" to "Venezuela", "UY" to "Uruguay", "PY" to "Paraguay", "CR" to "Costa Rica", "PA" to "Panamá", "GT" to "Guatemala", "SV" to "El Salvador", "HN" to "Honduras", "NI" to "Nicaragua",
            "DO" to "República Dominicana", "PR" to "Puerto Rico", "CU" to "Cuba")

        /** «East US» y «eastus» son la misma. */
        fun region(t: String): String = t.lowercase().filter { it.isLetterOrDigit() }

        /** Saca las voces de Latinoamérica de la lista de Microsoft, con las de Perú primero. */
        fun latinas(json: String): List<Voz> {
            val r = Json(json).recorre { } as? List<*> ?: return emptyList()
            val v = r.mapNotNull { x ->
                val m = x as? Map<*, *> ?: return@mapNotNull null
                val lugar = m["Locale"] as? String ?: return@mapNotNull null
                val id = m["ShortName"] as? String ?: return@mapNotNull null
                val pais = lugar.substringAfter('-', "")
                if (!lugar.startsWith("es-") || pais !in PAISES || (m["Status"] as? String) == "Deprecated") return@mapNotNull null
                if (id.any { !(it.isLetterOrDigit() || it == '-' || it == ':' || it == '_' || it == '.') }) return@mapNotNull null
                Voz(id, (m["LocalName"] as? String ?: m["DisplayName"] as? String ?: id).replace('\t', ' ').take(40), pais, m["Gender"] == "Female",
                    (m["StyleList"] as? List<*>)?.mapNotNull { it as? String }?.toSet() ?: emptySet())
            }
            val orden = PAISES.keys.toList()
            return orden.flatMap { p -> v.filter { it.pais == p && !it.alta } + v.filter { it.pais == p && it.alta } }
        }

        fun guarda(v: List<Voz>): String = v.joinToString("\n") { "${it.id}\t${it.nombre}\t${it.pais}\t${if (it.mujer) 1 else 0}\t${it.estilos.joinToString(",")}" }
        fun recuerda(t: String): List<Voz> = t.split('\n').mapNotNull { l ->
            val c = l.split('\t')
            if (c.size == 5) Voz(c[0], c[1], c[2], c[3] == "1", c[4].split(',').filter { it.isNotEmpty() }.toSet()) else null
        }

        private val ESTILOS = mapOf(
            Emocion.ALEGRE to listOf("cheerful", "friendly", "excited"), Emocion.EUFORICA to listOf("excited", "cheerful"), Emocion.RISA to listOf("cheerful", "excited"),
            Emocion.TIERNA to listOf("affectionate", "gentle", "friendly", "cheerful"), Emocion.TRISTE to listOf("sad", "empathetic"),
            Emocion.MOLESTA to listOf("angry", "unfriendly"), Emocion.SERIA to listOf("serious", "newscast"))

        fun estilo(v: Voz, e: Emocion): String? = ESTILOS[e]?.firstOrNull { it in v.estilos }

        /** El pedido a Microsoft. Si la voz no tiene esa emoción, se acerca con el ritmo y el tono. [grado]: 0 sin emoción, 1 normal. */
        fun ssml(texto: String, v: Voz, e: Emocion, grado: Double, velocidad: Float): String {
            val s = StringBuilder("<speak version=\"1.0\" xmlns=\"http://www.w3.org/2001/10/synthesis\" xmlns:mstts=\"https://www.w3.org/2001/mstts\" xml:lang=\"es-${v.pais}\"><voice name=\"${v.id}\">")
            if (v.alta) return s.append(limpio(texto)).append("</voice></speak>").toString()
            val estilo = if (grado > 0) estilo(v, e) else null
            // Con un estilo propio, el ritmo y el tono solo acompañan.
            val peso = if (estilo != null) grado * 0.35 else grado
            val ritmo = Math.round((velocidad * (1 + (e.ritmo - 1) * peso) - 1) * 100).toInt().coerceIn(-50, 80)
            val tono = Math.round((Math.pow(2.0, e.tono * 1.6 * peso / 12) - 1) * 100).toInt().coerceIn(-25, 25)
            if (estilo != null) s.append("<mstts:express-as style=\"$estilo\" styledegree=\"${(1.1 * grado).coerceIn(0.5, 2.0).let { Math.round(it * 10) / 10.0 }}\">")
            s.append("<prosody rate=\"${signo(ritmo)}%\" pitch=\"${signo(tono)}%\">").append(limpio(texto)).append("</prosody>")
            if (estilo != null) s.append("</mstts:express-as>")
            return s.append("</voice></speak>").toString()
        }
        private fun signo(n: Int) = if (n < 0) "$n" else "+$n"

        /** El texto viene de desconocidos: no puede meter etiquetas ni caracteres que rompan el pedido. */
        private fun limpio(t: String): String {
            val s = StringBuilder()
            var i = 0
            while (i < t.length) {
                val c = t.codePointAt(i); i += Character.charCount(c)
                when {
                    c == '&'.code -> s.append("&amp;"); c == '<'.code -> s.append("&lt;"); c == '>'.code -> s.append("&gt;")
                    c == '"'.code -> s.append("&quot;"); c == '\''.code -> s.append("&apos;")
                    c < 32 || c in 0xD800..0xDFFF || c == 0xFFFE || c == 0xFFFF -> s.append(' ')
                    else -> s.appendCodePoint(c)
                }
            }
            return s.toString()
        }
    }
}
