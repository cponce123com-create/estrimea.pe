package pe.botonera.live.chat

import android.content.Context
import android.os.Build
import java.io.File

/** Si la app se cierra por un error, guarda el motivo en el celular para poder compartirlo. No se envía solo. */
object Informe {
    private var archivo: File? = null

    fun vigila(c: Context) {
        if (archivo != null) return
        archivo = File(c.applicationContext.filesDir, "ultimo_error.txt")
        val deAndroid = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { hilo, error ->
            try {
                archivo?.writeText("Strimea.pe ${VERSION}\n${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\n" +
                    "Hilo: ${hilo.name}\n\n" + android.util.Log.getStackTraceString(error).take(12_000))
            } catch (_: Throwable) { }
            deAndroid?.uncaughtException(hilo, error)
        }
    }

    /**
     * Un cierre dentro del motor de voces no pasa por aquí: lo registra Android (desde la versión 11).
     * Se busca por reflexión para que la app también funcione en versiones anteriores.
     */
    fun anotaCierreDeVoces(c: Context) {
        val t = StringBuilder("Strimea.pe $VERSION\n${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}, ")
            .append(Build.SUPPORTED_ABIS?.joinToString().orEmpty()).append("\nSe cerró al cargar las voces naturales\n")
        try {
            val a = c.getSystemService(Context.ACTIVITY_SERVICE)
            val lista = a.javaClass.getMethod("getHistoricalProcessExitReasons", String::class.java, Int::class.java, Int::class.java)
                .invoke(a, c.packageName, 0, 1) as List<*>
            val e = lista.firstOrNull()
            if (e != null) {
                for (m in listOf("getReason", "getStatus", "getDescription", "getPss", "getRss")) t.append(m.drop(3)).append(": ").append(e.javaClass.getMethod(m).invoke(e)).append('\n')
                val rastro = e.javaClass.getMethod("getTraceInputStream").invoke(e) as java.io.InputStream?
                val b = rastro?.use { it.readBytes() }
                if (b != null) t.append(Regex("[\\x20-\\x7e]{6,}").findAll(String(b, Charsets.ISO_8859_1)).take(150).joinToString("\n") { it.value })
            }
        } catch (_: Throwable) { t.append("Android no dio más datos") }
        try { archivo?.writeText(t.toString().take(12_000)) } catch (_: Exception) { }
    }

    fun texto(): String? = try { archivo?.takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() } } catch (_: Exception) { null }

    fun borra() { archivo?.delete() }

    const val VERSION = "0.31-play"
    /** Sube de uno en uno con cada versión. Igual que versionCode en app/build.gradle.kts. */
    const val NUMERO = 31
}
