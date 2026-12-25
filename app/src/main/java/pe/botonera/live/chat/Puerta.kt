package pe.botonera.live.chat

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Un error con un mensaje que la persona sí puede leer. */
class Aviso(mensaje: String) : IOException(mensaje)

/**
 * El candado: la primera vez pide usuario y PIN, y el servidor los comprueba. Después la app queda abierta en ese celular,
 * también al actualizarla. La dirección del servidor está en res/values/servidor.xml; si está vacía, no hay candado.
 */
class Puerta(c: Context, private val servidor: String = c.getString(R.string.servidor).trim().trimEnd('/')) {

    private val p = c.applicationContext.getSharedPreferences("puerta", Context.MODE_PRIVATE)

    val activa: Boolean get() = servidor.isNotEmpty()
    val cerrada: Boolean get() = activa && ((p.getString("llave", "") ?: "").isEmpty() || bloqueo.isNotEmpty())
    val bloqueo: String get() = p.getString("bloqueo", "") ?: ""
    var usuario: String get() = p.getString("usuario", "") ?: ""; set(v) = p.edit().putString("usuario", v).apply()
    /** Ya tocó «Seguir». TikTok no permite comprobar si de verdad siguió la cuenta. */
    var siguio: Boolean get() = p.getBoolean("siguio", false); set(v) = p.edit().putBoolean("siguio", v).apply()

    /** Cuenta que hay que seguir, enlace del equipo y versión más nueva. Lo decide el administrador. */
    val seguir: String get() = p.getString("seguir", "") ?: ""
    val equipo: String get() = p.getString("equipo", "") ?: ""
    /** Nombres de los potenciadores que puso el administrador. */
    val potenciadores: String get() = p.getString("potenciadores", "") ?: ""
    val descarga: String get() = if (p.getInt("version", 0) > Informe.NUMERO) p.getString("descarga", "") ?: "" else ""

    // Estas tres funciones tocan la red: se llaman fuera del hilo principal.

    fun config() { recuerda(pide("/api/config", null)) }

    fun entra(pin: String) {
        val r = pide("/api/activar", mapOf("usuario" to usuario, "pin" to pin, "siguio" to siguio.toString(),
            "modelo" to "${Build.MANUFACTURER} ${Build.MODEL}", "version" to Informe.VERSION))
        val llave = r["llave"] as? String
        if (llave.isNullOrEmpty()) throw Aviso("El servidor respondió incompleto.")
        p.edit().putString("llave", llave).remove("bloqueo").commit()
        recuerda(r)
    }

    /** Avisa que la app se abrió. Devuelve true si el administrador acaba de bloquear este celular. Sin internet, deja pasar. */
    fun saluda(): Boolean {
        if (!activa || cerrada) return false
        val r = pide("/api/abrir", mapOf("llave" to (p.getString("llave", "") ?: ""), "version" to Informe.VERSION))
        val b = (r["bloqueo"] as? String).orEmpty()
        if (b.isNotEmpty()) { p.edit().putString("bloqueo", b).commit(); return true }
        recuerda(r)
        return false
    }

    /** Vuelve a preguntar si el bloqueo sigue. */
    fun reintenta() {
        val antes = bloqueo
        p.edit().remove("bloqueo").commit()
        try { if (!saluda()) return } catch (e: IOException) { p.edit().putString("bloqueo", antes).commit(); throw e }
    }

    private fun recuerda(r: Map<*, *>) {
        val e = p.edit()
        for (k in listOf("seguir", "equipo", "descarga", "potenciadores")) (r[k] as? String)?.let { e.putString(k, it) }
        (r["version"] as? String)?.toIntOrNull()?.let { e.putInt("version", it) }
        e.apply()
    }

    private fun pide(ruta: String, datos: Map<String, String>?): Map<*, *> {
        val c = URL(servidor + ruta).openConnection() as HttpURLConnection
        try {
            // El servidor gratuito se duerme cuando nadie lo usa y tarda cerca de un minuto en despertar.
            c.connectTimeout = 30_000; c.readTimeout = 90_000
            c.setRequestProperty("Accept", "application/json")
            if (datos != null) {
                c.requestMethod = "POST"
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.outputStream.use { it.write(json(datos).toByteArray(Charsets.UTF_8)) }
            }
            val codigo = c.responseCode
            val t = (if (codigo >= 400) c.errorStream else c.inputStream)?.use { it.readBytes() }?.let { String(it, Charsets.UTF_8) }.orEmpty()
            val r = try { Json(t).recorre { } as? Map<*, *> } catch (_: IllegalArgumentException) { null }
            if (codigo != 200) throw Aviso((r?.get("error") as? String) ?: "El servidor no respondió bien ($codigo). Intenta en un momento.")
            return r ?: throw Aviso("El servidor no respondió bien. Intenta en un momento.")
        } finally { c.disconnect() }
    }

    companion object {
        fun json(m: Map<String, String>): String = m.entries.joinToString(",", "{", "}") { "${cita(it.key)}:${cita(it.value)}" }

        private fun cita(t: String): String {
            val s = StringBuilder("\"")
            for (c in t) when {
                c == '"' || c == '\\' -> s.append('\\').append(c)
                c < ' ' -> s.append("\\u%04x".format(c.code))
                else -> s.append(c)
            }
            return s.append('"').toString()
        }

        /** Hace algo con la red en segundo plano y avisa en el hilo principal, con el mensaje de error si falló. */
        fun aparte(hace: () -> Unit, falla: String = "No hay conexión con el servidor. Revisa tu internet y vuelve a intentar.", listo: (String?) -> Unit) {
            val h = Handler(Looper.getMainLooper())
            Thread {
                val e = try { hace(); null } catch (x: Aviso) { x.message } catch (_: IOException) { falla } catch (_: Exception) { "No se pudo conectar." }
                h.post { listo(e) }
            }.start()
        }
    }
}
