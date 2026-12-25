package pe.botonera.live.chat

import java.io.File
import java.io.OutputStream

/**
 * Guarda tal cual los últimos mensajes de batalla que mandó TikTok. Sirve para corregir la app si algo se narra mal.
 * Se queda en el celular hasta que la persona lo exporte. Recibe desde el hilo de la conexión.
 */
class Registro(private val carpeta: File) {
    private val f = File(carpeta, "batallas.txt")
    private val viejo = File(carpeta, "batallas-antes.txt")

    val hay: Boolean get() = f.length() > 0 || viejo.length() > 0

    @Synchronized fun suma(metodo: String, datos: ByteArray) {
        if (datos.size > 200_000) return
        try {
            if (f.length() > TOPE) { viejo.delete(); f.renameTo(viejo) }
            val t = StringBuilder(datos.size * 2 + 80).append(System.currentTimeMillis()).append('\t').append(metodo).append('\t')
            for (b in datos) { val n = b.toInt() and 255; t.append(HEX[n shr 4]).append(HEX[n and 15]) }
            f.appendText(t.append('\n').toString())
        } catch (_: java.io.IOException) { /* sin espacio: se sigue sin registro */ }
    }

    @Synchronized fun exporta(s: OutputStream) = s.use { o ->
        o.write("estrimea-batallas 1 ${Informe.VERSION}\n".toByteArray())
        for (x in listOf(viejo, f)) if (x.exists()) x.inputStream().use { it.copyTo(o) }
    }

    private companion object { const val TOPE = 3_000_000L; const val HEX = "0123456789abcdef" }
}
