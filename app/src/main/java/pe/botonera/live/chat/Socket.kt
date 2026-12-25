package pe.botonera.live.chat

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/** Conexión WebSocket sencilla, sin librerías. Todo es bloqueante: se usa desde un hilo propio. */
class SocketWeb(private val url: String, private val cabeceras: Map<String, String>) {

    @Volatile private var socket: Socket? = null
    private lateinit var entra: InputStream
    private lateinit var sale: OutputStream
    private val azar = SecureRandom()
    @Volatile private var cerrado = false

    fun conecta(esperaMs: Int = 20000) {
        // Se separa a mano: los parámetros de TikTok pueden traer símbolos que URI rechaza.
        val corte = url.indexOf('/', url.indexOf("://") + 3).let { if (it < 0) url.length else it }
        val base = URI(url.substring(0, corte))
        val ruta = url.substring(corte).ifEmpty { "/" }
        val seguro = base.scheme == "wss"
        val puerto = if (base.port > 0) base.port else if (seguro) 443 else 80
        val plano = Socket()
        socket = plano
        if (cerrado) { plano.close(); throw IOException("Cancelado") }
        plano.connect(InetSocketAddress(base.host, puerto), esperaMs)
        plano.soTimeout = esperaMs
        plano.tcpNoDelay = true
        val s: Socket = if (seguro) {
            val t = (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(plano, base.host, puerto, true) as SSLSocket
            t.startHandshake()
            if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(base.host, t.session)) {
                t.close(); throw IOException("El servidor no es de confianza")
            }
            t
        } else plano
        socket = s
        if (cerrado) { s.close(); throw IOException("Cancelado") }
        entra = BufferedInputStream(s.getInputStream(), 16384)
        sale = s.getOutputStream()

        val llave = base64(ByteArray(16).also { azar.nextBytes(it) })
        val pide = StringBuilder("GET ").append(ruta).append(" HTTP/1.1\r\n")
            .append("Host: ").append(base.host).append(if (base.port > 0) ":$puerto" else "").append("\r\n")
            .append("Upgrade: websocket\r\nConnection: Upgrade\r\n")
            .append("Sec-WebSocket-Version: 13\r\nSec-WebSocket-Key: ").append(llave).append("\r\n")
        for ((k, v) in cabeceras) pide.append(k).append(": ").append(v.replace("\r", "").replace("\n", "")).append("\r\n")
        sale.write(pide.append("\r\n").toString().toByteArray(Charsets.ISO_8859_1))
        sale.flush()

        val estado = linea()
        var acepta = ""
        var aviso = ""
        while (true) {
            val l = linea()
            if (l.isEmpty()) break
            val dos = l.indexOf(':')
            if (dos < 0) continue
            val valor = l.substring(dos + 1).trim()
            when (l.substring(0, dos).trim().lowercase()) {
                "sec-websocket-accept" -> acepta = valor
                "handshake-msg" -> aviso = valor
            }
        }
        if (estado.split(' ').getOrNull(1) != "101") throw IOException("TikTok rechazó la conexión ${aviso.ifEmpty { estado }}")
        val esperado = base64(MessageDigest.getInstance("SHA-1")
            .digest((llave + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray(Charsets.US_ASCII)))
        if (acepta != esperado) throw IOException("Respuesta de conexión inválida")
    }

    /** Tiempo máximo sin recibir nada antes de dar la conexión por caída. */
    fun espera(ms: Int) { socket?.soTimeout = ms }

    /** Devuelve el próximo mensaje, o null si el servidor cerró. */
    fun lee(): ByteArray? {
        val junta = ByteArrayOutputStream()
        while (true) {
            val a = entra.read()
            if (a < 0) return null
            val b = byte()
            val final = a and 0x80 != 0
            val codigo = a and 0x0f
            var largo = (b and 0x7f).toLong()
            if (largo == 126L) largo = ((byte() shl 8) or byte()).toLong()
            else if (largo == 127L) { largo = 0; repeat(8) { largo = (largo shl 8) or byte().toLong() } }
            if (largo < 0 || largo + junta.size() > 16_000_000) throw IOException("Mensaje demasiado grande")
            val mascara = if (b and 0x80 != 0) bytes(4) else null
            val cuerpo = bytes(largo.toInt())
            if (mascara != null) for (i in cuerpo.indices) cuerpo[i] = (cuerpo[i].toInt() xor mascara[i and 3].toInt()).toByte()
            when (codigo) {
                0, 1, 2 -> { junta.write(cuerpo, 0, cuerpo.size); if (final) return junta.toByteArray() }
                8 -> { try { envia(cuerpo, 8) } catch (_: IOException) {}; return null }
                9 -> envia(cuerpo, 10)
            }
        }
    }

    @Synchronized
    fun envia(datos: ByteArray, codigo: Int = 2) {
        val m = ByteArrayOutputStream(datos.size + 14)
        m.write(0x80 or codigo)
        when {
            datos.size < 126 -> m.write(0x80 or datos.size)
            datos.size < 65536 -> { m.write(0x80 or 126); m.write(datos.size ushr 8); m.write(datos.size and 0xff) }
            else -> { m.write(0x80 or 127); for (i in 7 downTo 0) m.write(((datos.size.toLong() ushr (8 * i)) and 0xff).toInt()) }
        }
        val mascara = ByteArray(4).also { azar.nextBytes(it) }
        m.write(mascara, 0, 4)
        for (i in datos.indices) m.write(datos[i].toInt() xor mascara[i and 3].toInt())
        sale.write(m.toByteArray())
        sale.flush()
    }

    fun cierra() {
        cerrado = true
        try { socket?.close() } catch (_: IOException) {}
    }

    private fun byte(): Int { val b = entra.read(); if (b < 0) throw IOException("Conexión cortada"); return b }

    private fun bytes(n: Int): ByteArray {
        val r = ByteArray(n)
        var i = 0
        while (i < n) { val k = entra.read(r, i, n - i); if (k < 0) throw IOException("Conexión cortada"); i += k }
        return r
    }

    private fun linea(): String {
        val s = StringBuilder()
        while (true) {
            val c = byte()
            if (c == 10) return s.toString().trimEnd('\r')
            if (s.length > 16384) throw IOException("Respuesta inválida")
            s.append(c.toChar())
        }
    }

    private fun base64(b: ByteArray): String = java.util.Base64.getEncoder().encodeToString(b)
}
