package pe.botonera.live.chat

import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.TimeZone
import java.util.zip.GZIPInputStream

/** TAP, PUBLICO y FIN no se leen en voz alta: sirven para los informes. BATALLA la cuenta el narrador. */
enum class Tipo { CHAT, REGALO, SIGUE, COMPARTE, ENTRA, TAP, PUBLICO, FIN, BATALLA }

/** Algo que pasó en el live. */
class Evento(
    val tipo: Tipo,
    val usuario: String,
    val nombre: String,
    val texto: String = "",
    val cantidad: Int = 1,
    val id: Long = 0,
    /** A quiénes nombró con arroba, según TikTok. */
    val menciones: List<Mencion> = emptyList(),
    /** A quiénes le responde. */
    val respondeA: List<String> = emptyList(),
    val regalo: Long = 0,
    val monedas: Int = 0,
    /** En TAP, los taps de todo el live. En PUBLICO, las personas que han pasado. */
    val total: Long = 0,
    /** Dirección de su foto de perfil, si TikTok la envió. */
    val foto: String = "",
    val batalla: DatoBatalla? = null
) {
    fun con(texto: String = this.texto, respondeA: List<String> = this.respondeA) =
        Evento(tipo, usuario, nombre, texto, cantidad, id, menciones, respondeA, regalo, monedas, total, foto, batalla)
}

enum class Fase { APAGADO, CONECTANDO, ESPERANDO, EN_VIVO, REINTENTANDO, ERROR }

/** Direcciones de los servicios. Se pueden cambiar para hacer pruebas. */
object Puntos {
    var tiktok = "https://www.tiktok.com"
    var firma = "https://api.eulerstream.com"
    var chat = "https://webcast.tiktok.com"
    /** Solo en la versión de pruebas: se entera de cada frase que la app va a decir. */
    var oye: ((String) -> Unit)? = null
    /** Solo en la versión de pruebas: lo que «oye» el micrófono, a 44100 muestras por segundo. */
    var microfono: ShortArray? = null
}

/** Error con un mensaje para mostrar. Si [definitivo], no se vuelve a intentar. */
class FalloLive(mensaje: String, val definitivo: Boolean = false, val esperaMs: Long = 0) : IOException(mensaje)

/**
 * Escucha el chat de un live con solo el nombre de usuario. No pide contraseña ni inicia sesión.
 *
 * Pasos: 1) busca el número de sala, 2) pide la firma a Euler Stream, 3) se conecta al chat de TikTok.
 * No es un servicio oficial: TikTok puede cambiarlo.
 */
class TikTokLive(
    private val usuario: String,
    private val llave: String,
    private val alCambiar: (Fase, String) -> Unit,
    /** Avisa el número de sala, a qué hora empezó el live (0 si no se sabe) y la foto de la cuenta. */
    private val alHallarSala: (String, Long, String) -> Unit,
    private val alLlegar: (Evento) -> Unit,
    /** Recibe tal cual los mensajes de batalla, para poder corregir la app si TikTok los cambia. */
    private val registra: (String, ByteArray) -> Unit = { _, _ -> }
) {

    @Volatile private var activo = false
    @Volatile private var web: SocketWeb? = null
    private var hilo: Thread? = null
    private val vistos = LinkedHashSet<Long>()
    private var inicioMs = 0L
    private var foto = ""
    /** Número de la cuenta que transmite, o 0 si no se sabe. */
    @Volatile var numero = 0L; private set
    /** El nombre que esa cuenta muestra en TikTok. */
    @Volatile var nombre = ""; private set

    fun empieza() {
        activo = true
        hilo = Thread({ corre() }, "chat-tiktok").also { it.isDaemon = true; it.start() }
    }

    fun termina() {
        activo = false
        web?.cierra()
        hilo?.interrupt()
    }

    private fun avisa(f: Fase, t: String) { if (activo) alCambiar(f, t) }

    private fun corre() {
        var fallos = 0
        avisa(Fase.CONECTANDO, "Buscando el live de @$usuario")
        while (activo) {
            var pausa: Long
            try {
                val sala = buscaSala()
                if (sala == null) {
                    fallos = 0
                    avisa(Fase.ESPERANDO, "@$usuario no está en vivo. Me conecto solo cuando empiece.")
                    pausa = 20_000
                } else {
                    avisa(Fase.CONECTANDO, "Conectando al chat")
                    alHallarSala(sala, inicioMs, foto)
                    var desde = 0L
                    val fin = escucha(sala) { desde = System.nanoTime(); avisa(Fase.EN_VIVO, "Conectado a @$usuario") }
                    if (fin) { fallos = 0; if (activo) alLlegar(Evento(Tipo.FIN, "", "")); avisa(Fase.ESPERANDO, "El live terminó."); pausa = 30_000 }
                    else {
                        // Si se corta apenas abre, cada vez se espera más para no agotar las conexiones gratuitas.
                        fallos = if (System.nanoTime() - desde > 60_000_000_000L) 1 else fallos + 1
                        pausa = retraso(fallos)
                        avisa(Fase.REINTENTANDO, "Se cortó la conexión. Reintento en ${pausa / 1000} s.")
                    }
                }
            } catch (e: FalloLive) {
                if (e.definitivo) { avisa(Fase.ERROR, e.message ?: "No se pudo conectar"); return }
                fallos++
                pausa = maxOf(e.esperaMs, retraso(fallos))
                avisa(Fase.REINTENTANDO, "${e.message} Reintento en ${pausa / 1000} s.")
            } catch (_: InterruptedException) {
                return
            } catch (e: Exception) {
                if (!activo) return
                fallos++
                pausa = retraso(fallos)
                avisa(Fase.REINTENTANDO, "Sin conexión al chat. Reintento en ${pausa / 1000} s.")
            }
            try { if (activo) Thread.sleep(pausa) } catch (_: InterruptedException) { return }
        }
    }

    private fun retraso(fallos: Int): Long = minOf(5_000L shl minOf(fallos - 1, 4), 60_000L)

    // ---------- Paso 1: la sala ----------

    /** Número de sala, o null si no está en vivo. */
    private fun buscaSala(): String? {
        val api = try {
            baja("${Puntos.tiktok}/api-live/user/room/?" + consulta(PARAMETROS_WEB + mapOf("uniqueId" to usuario, "sourceType" to "54")), TIKTOK)
        } catch (_: IOException) { null }
        if (api != null && api.codigo == 200) {
            val t = api.texto()
            if (t.contains("user_not_found")) throw FalloLive("No encuentro la cuenta @$usuario. Revisa cómo está escrita.", true)
            val estado = estadoLive(t)
            inicioMs = (numeroLive(t, "startTime") ?: 0) * 1000
            foto = fotoCuenta(t)
            nombre = nombreCuenta(t)
            numero = numeroCuenta(t)
            val sala = numeroSala(t)
            // 4 significa que el live terminó; 2, que está al aire.
            if (estado == 4) return null
            if (sala != null && estado != null) return sala
            if (sala == null && t.contains("\"user\"") && Regex("\"statusCode\"\\s*:\\s*0\\b").containsMatchIn(t)) return null
        }
        val html = try { baja("${Puntos.tiktok}/@${codifica(usuario)}/live", TIKTOK) } catch (_: IOException) { null }
        if (html != null && html.codigo == 200) {
            val bloque = Regex("<script id=\"SIGI_STATE\" type=\"application/json\">(.*?)</script>", RegexOption.DOT_MATCHES_ALL)
                .find(html.texto())?.groupValues?.get(1)
            val parte = bloque?.substringAfter("\"liveRoomUserInfo\"", "")
            if (!parte.isNullOrEmpty()) {
                val estado = estadoLive(parte)
                inicioMs = (numeroLive(parte, "startTime") ?: 0) * 1000
                foto = fotoCuenta(parte)
                nombre = nombreCuenta(parte)
                numero = numeroCuenta(parte)
                val sala = numeroSala(parte)
                if (estado == 4 || sala == null) return null
                return sala
            }
        }
        throw FalloLive("TikTok no respondió a la búsqueda del live.")
    }

    // ---------- Paso 2: la firma ----------

    private class Entrada(val servidor: String, val cursor: String, val extra: String, val ruta: Map<String, String>,
                          val galleta: String, val sala: String)

    private fun pideFirma(sala: String): Entrada {
        val r = baja("${Puntos.firma}/webcast/rooms/$sala/connect?" + consulta(mapOf(
            "client" to "botonera-live", "user_agent" to NAVEGADOR, "client_enter" to "true", "platform" to "web")),
            conLlave() + ("Accept" to "application/protobuf,application/json"))
        when (r.codigo) {
            200 -> {}
            429 -> throw FalloLive("Muchas conexiones seguidas.", false,
                ((r.cabecera("retry-after")?.toLongOrNull() ?: 60) * 1000).coerceIn(15_000, 600_000))
            401, 403 -> throw FalloLive("El servicio de conexión no aceptó la llave. Revísala o bórrala en Ajustes.", true)
            402 -> throw FalloLive("El servicio de conexión pide un plan de pago para este live.", true)
            else -> throw FalloLive("El servicio de conexión falló (${r.codigo}).")
        }
        var servidor = ""; var cursor = ""; var extra = ""
        val ruta = LinkedHashMap<String, String>()
        val p = Proto(r.cuerpo)
        while (p.sigue()) when (p.campo) {
            2 -> cursor = p.texto()
            5 -> extra = p.texto()
            7 -> { val m = p.mensaje(); var k = ""; var v = ""
                while (m.sigue()) when (m.campo) { 1 -> k = m.texto(); 2 -> v = m.texto(); else -> m.salta() }
                if (k.isNotEmpty() && v.isNotEmpty()) ruta[k] = v }
            10 -> servidor = p.texto()
            else -> p.salta()
        }
        val galleta = r.cabecera("x-set-tt-cookie")?.substringBefore(';')?.trim().orEmpty()
        if (servidor.isEmpty() || cursor.isEmpty() || galleta.isEmpty()) throw FalloLive("El servicio de conexión respondió incompleto.")
        return Entrada(servidor, cursor, extra, ruta, galletaLimpia(galleta), r.cabecera("x-room-id") ?: sala)
    }

    private fun conLlave(): Map<String, String> =
        mapOf("User-Agent" to "BotoneraLive/1.0 Android", "Accept" to "application/json") +
            (if (llave.isBlank()) emptyMap() else mapOf("x-api-key" to llave.trim()))

    // ---------- Paso 3: el chat ----------

    /** Escucha hasta que se corte. Devuelve true si el live terminó. */
    private fun escucha(salaInicial: String, alAbrir: () -> Unit): Boolean {
        val e = pideFirma(salaInicial)
        if (!activo) return false
        val datos = LinkedHashMap(PARAMETROS_CHAT)
        datos["compress"] = "gzip"
        datos["room_id"] = e.sala
        datos["internal_ext"] = e.extra
        datos["cursor"] = e.cursor
        datos.putAll(e.ruta)
        val url = e.servidor + (if ('?' in e.servidor) "&" else "?") + consulta(datos) + "&version_code=270000"
        val s = SocketWeb(url, mapOf("User-Agent" to NAVEGADOR, "Cookie" to e.galleta))
        web = s
        if (!activo) return false
        var latido: Thread? = null
        try {
            s.conecta()
            s.espera(35_000)
            s.envia(marco("im_enter_room", ProtoEscribe()
                .numero(1, e.sala.toLong()).numero(4, 12).texto(5, "audience")
                .numero(8, (Math.random() * Long.MAX_VALUE).toLong() or 1L).texto(9, "0").listo()))
            latido = Thread({
                var n = 1L
                try {
                    while (activo) {
                        s.envia(marco("hb", ProtoEscribe().numero(1, e.sala.toLong()).numero(2, n++).listo()))
                        Thread.sleep(10_000)
                    }
                } catch (_: Exception) { }
            }, "latido").also { it.isDaemon = true; it.start() }
            alAbrir()
            while (activo) {
                val m = s.lee() ?: return false
                if (abreMarco(s, m)) return true
            }
            return false
        } finally {
            latido?.interrupt()
            s.cierra()
            web = null
        }
    }

    private fun marco(tipo: String, cuerpo: ByteArray, registro: Long = 0): ByteArray {
        val p = ProtoEscribe()
        if (registro != 0L) p.numero(2, registro)
        return p.texto(6, "pb").texto(7, tipo).bytes(8, cuerpo).listo()
    }

    /** Abre un paquete del chat. Devuelve true si avisa que el live terminó. */
    private fun abreMarco(s: SocketWeb, datos: ByteArray): Boolean {
        var registro = 0L; var formato = ""; var cuerpo = ByteArray(0)
        val p = Proto(datos)
        while (p.sigue()) when (p.campo) {
            2 -> registro = p.numero()
            6 -> formato = p.texto()
            8 -> cuerpo = p.bytes()
            else -> p.salta()
        }
        if (formato != "pb" || cuerpo.isEmpty()) return false
        if (cuerpo.size > 2 && cuerpo[0] == 31.toByte() && cuerpo[1] == 139.toByte())
            cuerpo = GZIPInputStream(ByteArrayInputStream(cuerpo)).use { todo(it) }

        val mensajes = ArrayList<ByteArray>()
        var extra = ""; var confirma = false
        val r = Proto(cuerpo)
        while (r.sigue()) when (r.campo) {
            1 -> mensajes.add(r.bytes())
            5 -> extra = r.texto()
            9 -> confirma = r.numero() != 0L
            else -> r.salta()
        }
        if (confirma && registro != 0L && extra.isNotEmpty()) s.envia(marco("ack", extra.toByteArray(Charsets.UTF_8), registro))
        var fin = false
        for (m in mensajes) try { if (abreMensaje(m)) fin = true } catch (_: IllegalStateException) { /* un mensaje raro no corta el chat */ }
        return fin
    }

    private fun abreMensaje(datos: ByteArray): Boolean {
        var metodo = ""; var cuerpo = ByteArray(0); var id = 0L; var viejo = false
        val p = Proto(datos)
        while (p.sigue()) when (p.campo) {
            1 -> metodo = p.texto()
            2 -> cuerpo = p.bytes()
            3 -> id = p.numero()
            6 -> viejo = p.numero() != 0L
            else -> p.salta()
        }
        if (metodo == "WebcastControlMessage") {
            val c = Proto(cuerpo)
            while (c.sigue()) if (c.campo == 2) { val a = c.numero(); return a == 3L || a == 4L } else c.salta()
            return false
        }
        if ("inkMicBattle" in metodo || "inkmicBattle" in metodo || metodo == "WebcastLinkMicArmies") registra(metodo, cuerpo)
        val evento = lee(metodo, cuerpo, id) ?: return false
        if (id != 0L) {
            if (!vistos.add(id)) return false
            if (vistos.size > 600) vistos.iterator().let { it.next(); it.remove() }
        }
        // De una batalla sí interesa lo anterior: así se sabe contra quién es si ya había empezado.
        if ((!viejo || evento.tipo == Tipo.BATALLA) && activo) alLlegar(evento)
        return false
    }

    companion object {
        const val NAVEGADOR = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/129.0.0.0 Safari/537.36"

        private val TIKTOK = mapOf(
            "User-Agent" to NAVEGADOR, "Accept" to "text/html,application/json,application/protobuf",
            "Referer" to "https://www.tiktok.com/", "Origin" to "https://www.tiktok.com",
            "Accept-Language" to "es-419,es;q=0.9", "Cookie" to "tt-target-idc=useast1a")

        private val COMUNES: Map<String, String> = mapOf(
            "aid" to "1988", "app_language" to "es", "app_name" to "tiktok_web", "browser_language" to "es-419",
            "browser_name" to "Mozilla", "browser_online" to "true", "browser_platform" to "Win32",
            "browser_version" to NAVEGADOR.substringAfter('/'), "cookie_enabled" to "true",
            "screen_height" to "1080", "screen_width" to "1920", "tz_name" to TimeZone.getDefault().id,
            "webcast_language" to "es")

        private val PARAMETROS_WEB = COMUNES + mapOf(
            "device_platform" to "web_pc", "focus_state" to "true", "from_page" to "user", "history_len" to "10",
            "is_fullscreen" to "false", "is_page_visible" to "true", "channel" to "tiktok_web", "os" to "windows",
            "region" to "PE", "priority_region" to "PE", "user_is_login" to "true", "data_collection_enabled" to "true",
            "referer" to "https://www.tiktok.com/", "root_referer" to "https://www.tiktok.com/",
            "device_id" to (1..19).joinToString("") { (if (it == 1) 7 else (0..9).random()).toString() })

        private val PARAMETROS_CHAT = mapOf("version_code" to "180800") + COMUNES + mapOf(
            "device_platform" to "web", "identity" to "audience", "live_id" to "12", "ws_direct" to "0",
            "sup_ws_ds_opt" to "1", "update_version_code" to "2.0.0", "did_rule" to "3", "heartbeat_duration" to "0",
            "resp_content_type" to "protobuf", "history_comment_count" to "6", "client_enter" to "1",
            "last_rtt" to "143.7")

        /** Descarga la lista completa de regalos, con los nombres en español. */
        fun bajaRegalos(sala: String): List<Regalo> {
            val r = baja("${Puntos.chat}/webcast/gift/list/?" + consulta(PARAMETROS_WEB + mapOf("room_id" to sala)), TIKTOK)
            return if (r.codigo == 200) Catalogo.deJson(r.texto()) else emptyList()
        }

        /** Deja solo el nombre de usuario, aunque peguen el enlace completo. */
        fun limpiaUsuario(t: String): String = t.trim()
            .replace(Regex("^(https?://)?(www\\.|m\\.)?tiktok\\.com/", RegexOption.IGNORE_CASE), "")
            .substringBefore('?').substringBefore('/').removePrefix("@").filter { it.isLetterOrDigit() || it == '.' || it == '_' }

        fun numeroSala(json: String): String? =
            Regex("\"roomId\"\\s*:\\s*\"?(\\d+)").findAll(json).map { it.groupValues[1] }.firstOrNull { it.length > 5 }

        /** Foto de quien transmite. */
        fun fotoCuenta(json: String): String {
            for (campo in listOf("avatarMedium", "avatarThumb", "avatarLarger")) {
                val t = Regex("\"$campo\"\\s*:\\s*\"([^\"]+)\"").find(json)?.groupValues?.get(1) ?: continue
                val u = t.replace("\\u002F", "/", true).replace("\\u0026", "&").replace("\\/", "/")
                if (u.startsWith("https://")) return u
            }
            return ""
        }

        /** El nombre que se ve en el perfil de quien transmite, que no es su usuario. */
        fun nombreCuenta(json: String): String {
            val t = Regex("\"nickname\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(json)?.groupValues?.get(1) ?: return ""
            return Regex("\\\\(u([0-9a-fA-F]{4})|.)").replace(t) { m -> if (m.groupValues[2].isNotEmpty()) m.groupValues[2].toInt(16).toChar().toString() else m.groupValues[1].let { if (it in "ntr") " " else it } }.trim()
        }

        fun estadoLive(json: String): Int? = numeroLive(json, "status")?.toInt()
        fun numeroCuenta(json: String): Long = numeroEn(json, "user", "id") ?: 0

        /** Un número que está directamente dentro de "liveRoom", sin confundirlo con otros del mismo nombre. */
        fun numeroLive(json: String, campo: String): Long? = numeroEn(json, "liveRoom", campo)

        private fun numeroEn(json: String, objeto: String, campo: String): Long? {
            var i = json.indexOf("\"$objeto\"")
            if (i < 0) return null
            i = json.indexOf('{', i)
            if (i < 0) return null
            var nivel = 0
            while (i < json.length) {
                when (json[i]) {
                    '{', '[' -> nivel++
                    '}', ']' -> if (--nivel == 0) return null
                    '"' -> {
                        var j = i + 1
                        while (j < json.length && json[j] != '"') j += if (json[j] == '\\') 2 else 1
                        if (nivel == 1 && j - i == campo.length + 1 && json.startsWith(campo, i + 1)) {
                            val m = Regex("\\s*:\\s*\"?(\\d+)").find(json, j + 1)
                            if (m != null && m.range.first == j + 1) return m.groupValues[1].toLongOrNull()
                        }
                        i = j
                    }
                }
                i++
            }
            return null
        }

        /** Convierte un mensaje de TikTok en un evento, o null si no interesa. */
        fun lee(metodo: String, datos: ByteArray, id: Long): Evento? {
            DatoBatalla.lee(metodo, Proto(datos))?.let { return Evento(Tipo.BATALLA, "", "", id = id, batalla = it) }
            val p = Proto(datos)
            var quien = Persona("", "")
            when (metodo) {
                "WebcastChatMessage" -> {
                    var t = ""
                    val otros = ArrayList<Mencion>()
                    while (p.sigue()) when (p.campo) {
                        2 -> quien = persona(p.mensaje())
                        3 -> t = p.texto()
                        12, 28 -> { val o = persona(p.mensaje()); if (!o.vacia) otros.add(Mencion(o.usuario, o.nombre)) }
                        else -> p.salta()
                    }
                    return if (t.isBlank() || quien.vacia) null else Evento(Tipo.CHAT, quien.usuario, quien.nombre, t, 1, id, otros, foto = quien.foto)
                }
                "WebcastGiftMessage" -> {
                    var veces = 1; var termina = false; var regalo = ""; var racha = false; var numero = 0L; var monedas = 0
                    while (p.sigue()) when (p.campo) {
                        2 -> numero = p.numero()
                        5 -> veces = p.numero().toInt()
                        7 -> quien = persona(p.mensaje())
                        9 -> termina = p.numero() != 0L
                        15 -> { val g = p.mensaje()
                            while (g.sigue()) when (g.campo) { 5 -> { val n = g.numero(); if (numero == 0L) numero = n }; 11 -> racha = g.numero() == 1L
                                12 -> monedas = g.numero().toInt(); 16 -> regalo = g.texto(); else -> g.salta() } }
                        else -> p.salta()
                    }
                    // Los regalos en racha avisan muchas veces: solo cuenta el final.
                    if (quien.vacia || (racha && !termina)) return null
                    return Evento(Tipo.REGALO, quien.usuario, quien.nombre, regalo.trim(), maxOf(1, veces), id, regalo = numero, monedas = monedas, foto = quien.foto)
                }
                "WebcastSocialMessage" -> {
                    var clave = ""
                    while (p.sigue()) when (p.campo) {
                        1 -> { val c = p.mensaje()
                            while (c.sigue()) if (c.campo == 8) { val d = c.mensaje()
                                while (d.sigue()) if (d.campo == 1) clave = d.texto() else d.salta() } else c.salta() }
                        2 -> quien = persona(p.mensaje())
                        else -> p.salta()
                    }
                    if (quien.vacia) return null
                    return when {
                        "follow" in clave -> Evento(Tipo.SIGUE, quien.usuario, quien.nombre, id = id, foto = quien.foto)
                        "share" in clave -> Evento(Tipo.COMPARTE, quien.usuario, quien.nombre, id = id, foto = quien.foto)
                        else -> null
                    }
                }
                "WebcastLikeMessage" -> {
                    var n = 0; var total = 0L
                    while (p.sigue()) when (p.campo) { 2 -> n = p.numero().toInt(); 3 -> total = p.numero(); 5 -> quien = persona(p.mensaje()); else -> p.salta() }
                    return if (quien.vacia) null else Evento(Tipo.TAP, quien.usuario, quien.nombre, cantidad = n.coerceIn(1, 1000), id = id, total = total)
                }
                "WebcastRoomUserSeqMessage" -> {
                    var ahora = 0L; var pasaron = 0L
                    while (p.sigue()) when (p.campo) { 3 -> ahora = p.numero(); 7 -> pasaron = p.numero(); else -> p.salta() }
                    return Evento(Tipo.PUBLICO, "", "", cantidad = ahora.coerceIn(0, Int.MAX_VALUE.toLong()).toInt(), id = id, total = pasaron)
                }
                "WebcastMemberMessage" -> {
                    while (p.sigue()) when (p.campo) { 2 -> quien = persona(p.mensaje()); else -> p.salta() }
                    return if (quien.vacia) null else Evento(Tipo.ENTRA, quien.usuario, quien.nombre, id = id, foto = quien.foto)
                }
            }
            return null
        }

        private class Persona(val usuario: String, val nombre: String, val foto: String = "") { val vacia get() = usuario.isEmpty() }

        private fun persona(p: Proto): Persona {
            var numero = 0L; var nombre = ""; var usuario = ""; var foto = ""
            while (p.sigue()) when (p.campo) {
                1 -> numero = p.numero(); 3 -> nombre = p.texto(); 38 -> usuario = p.texto()
                9, 10 -> { val m = p.mensaje(); if (foto.isEmpty()) foto = imagen(m) }
                else -> p.salta()
            }
            val u = usuario.ifEmpty { if (numero != 0L) numero.toString() else nombre }
            return Persona(u, nombre.ifBlank { u }, foto)
        }

        /** La misma foto viene en varias direcciones. Se evita HEIC, que no todos los celulares abren. */
        private fun imagen(p: Proto): String {
            val todas = ArrayList<String>()
            try { while (p.sigue()) if (p.campo == 1) todas.add(p.texto()) else p.salta() } catch (_: IllegalStateException) { /* sin foto, pero el mensaje se lee */ }
            val buenas = todas.filter { it.startsWith("https://") }
            return buenas.firstOrNull { ".heic" !in it } ?: buenas.firstOrNull().orEmpty()
        }

        private class Respuesta(val codigo: Int, val cuerpo: ByteArray, private val cabeceras: Map<String?, List<String>>) {
            fun texto() = String(cuerpo, Charsets.UTF_8)
            fun cabecera(n: String): String? = cabeceras.entries.firstOrNull { it.key.equals(n, true) }?.value?.firstOrNull()
        }

        private fun baja(url: String, cabeceras: Map<String, String>): Respuesta {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 15_000; c.readTimeout = 20_000
                for ((k, v) in cabeceras) c.setRequestProperty(k, v)
                val codigo = c.responseCode
                val flujo = if (codigo >= 400) c.errorStream else c.inputStream
                return Respuesta(codigo, flujo?.use { todo(it) } ?: ByteArray(0), c.headerFields)
            } finally { c.disconnect() }
        }

        private fun todo(e: InputStream): ByteArray {
            val s = java.io.ByteArrayOutputStream()
            val b = ByteArray(16384)
            while (true) {
                val n = e.read(b); if (n < 0) break
                s.write(b, 0, n)
                if (s.size() > 16_000_000) throw IOException("Respuesta demasiado grande")
            }
            return s.toByteArray()
        }

        private fun codifica(t: String): String = URLEncoder.encode(t, "UTF-8").replace("+", "%20").replace("%7E", "~")
        private fun consulta(m: Map<String, String>): String = m.entries.joinToString("&") { codifica(it.key) + "=" + codifica(it.value) }

        private fun galletaLimpia(g: String): String {
            val nombre = g.substringBefore('=')
            val valor = g.substringAfter('=', "")
            val claro = try { URLDecoder.decode(valor.replace("+", "%2B"), "UTF-8") } catch (_: IllegalArgumentException) { valor }
            return "$nombre=${codifica(claro)}"
        }
    }
}
