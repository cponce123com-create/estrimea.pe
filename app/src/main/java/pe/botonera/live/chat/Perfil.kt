package pe.botonera.live.chat

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Guarda en un archivo los ajustes y los audios de los regalos, y los recupera. Se llama fuera del hilo principal. */
class Perfil(private val ajustes: Ajustes, private val sonidos: Sonidos, private val regalo: (Long) -> Regalo? = { null }) {

    class Resultado(val audios: Int)

    fun exporta(s: OutputStream) {
        ZipOutputStream(s.buffered()).use { z ->
            val t = StringBuilder("estrimea-perfil 1\n")
            for ((k, v) in ajustes.todo()) linea(t, "a", k, v)
            for ((k, v) in sonidos.todo()) linea(t, "r", k, v)
            z.putNextEntry(ZipEntry("perfil.txt"))
            z.write(t.toString().toByteArray(Charsets.UTF_8))
            z.closeEntry()
            z.setLevel(1)
            for (id in sonidos.propios()) {
                pon(z, "audios/$id.wav", sonidos.corte(id))
                // El archivo original sirve para volver a recortar. Los videos muy pesados se quedan fuera.
                if (sonidos.original(id).length() <= PESADO) pon(z, "audios/$id.original", sonidos.original(id))
            }
        }
    }

    /** Solo los audios de los regalos, ya recortados y comprimidos, y cómo se dice cada uno. Nada de los demás ajustes. */
    fun exportaAudios(s: OutputStream, avance: (Int, Int) -> Unit = { _, _ -> }): Int {
        val ids = sonidos.propios().filter { sonidos.corte(it).exists() }
        ZipOutputStream(s.buffered()).use { z ->
            val t = StringBuilder("estrimea-perfil 1\n")
            val todo = sonidos.todo()
            for ((k, v) in todo) linea(t, "r", k, v)
            // En el live de hinchas, para qué equipo es cada regalo.
            linea(t, "a", "hincha_regalos", ajustes.textoLive("hincha_regalos"))
            // El nombre y el precio sirven para reconocer el regalo aunque TikTok le cambie el número.
            for (id in todo.keys.mapNotNull { it.drop(2).toLongOrNull() }.toSet()) regalo(Sonidos.base(id))?.let { linea(t, "c", "$id", "${it.monedas}\t${it.nombre}") }
            z.putNextEntry(ZipEntry("perfil.txt"))
            z.write(t.toString().toByteArray(Charsets.UTF_8))
            z.closeEntry()
            for ((i, id) in ids.withIndex()) {
                avance(i + 1, ids.size)
                val f = sonidos.comprimido(id)
                // Si no se puede comprimir, incluso por falta de memoria, va tal como está.
                val bien = try { Audios.escribeM4a(f, Audios.leeWav(sonidos.corte(id))); true } catch (_: Throwable) { false }
                if (bien) pon(z, "audios/$id.m4a", f) else pon(z, "audios/$id.wav", sonidos.corte(id))
                f.delete()
            }
        }
        return ids.size
    }

    /**
     * Prepara el archivo completo aparte y recién entonces lo copia a [abre], y comprueba que llegó entero con [relee].
     * Así, mientras se comprimen los audios, no queda a la vista un archivo a medias.
     */
    fun entregaAudios(abre: () -> OutputStream?, relee: () -> InputStream?, avance: (Int, Int) -> Unit): Int {
        val t = sonidos.paraExportar()
        try {
            val n = t.outputStream().use { exportaAudios(it, avance) }
            (abre() ?: throw Aviso("No se pudo escribir ahí. Elige otra carpeta.")).use { s -> t.inputStream().use { it.copyTo(s) } }
            var llego = 0L
            relee()?.use { e -> val b = ByteArray(1 shl 16); while (true) { val k = e.read(b); if (k < 0) break; llego += k } }
            if (llego != t.length()) throw Aviso("El archivo quedó incompleto. Expórtalo otra vez.")
            return n
        } finally { t.delete() }
    }

    private fun pon(z: ZipOutputStream, nombre: String, f: File) {
        if (!f.exists()) return
        z.putNextEntry(ZipEntry(nombre))
        f.inputStream().use { it.copyTo(z) }
        z.closeEntry()
    }

    private fun linea(t: StringBuilder, de: String, k: String, v: Any?) {
        val (tipo, valor) = when (v) {
            is Boolean -> "b" to v.toString()
            is Int -> "i" to v.toString()
            is String -> "s" to v
            is Set<*> -> "g" to v.joinToString("\n")
            else -> return
        }
        t.append(de).append('\t').append(tipo).append('\t').append(k).append('\t').append(URLEncoder.encode(valor, "UTF-8")).append('\n')
    }

    /** Suma los audios del perfil a los que ya hay y cambia los ajustes. Si el archivo no sirve, no toca nada. */
    fun importa(e: InputStream): Resultado {
        val llegan = ArrayList<Pair<File, File>>()
        val nuevos = HashSet<Long>()
        val conOriginal = HashSet<Long>()
        var texto: String? = null
        try {
            ZipInputStream(e.buffered()).use { z ->
                var total = 0L
                while (true) {
                    val x = z.nextEntry ?: break
                    if (x.name == "perfil.txt") { texto = String(lee(z, 2_000_000), Charsets.UTF_8); continue }
                    // Solo se aceptan nombres conocidos: nada del archivo decide dónde se escribe.
                    val m = AUDIO.matchEntire(x.name) ?: continue
                    val id = m.groupValues[1].toLongOrNull() ?: continue
                    val f = when (m.groupValues[2]) { "wav" -> sonidos.corte(id); "m4a" -> sonidos.comprimido(id); else -> sonidos.original(id) }
                    if (m.groupValues[2] == "original") conOriginal.add(id) else nuevos.add(id)
                    val t = File(f.path + ".llega")
                    llegan.add(t to f)
                    t.outputStream().use { s ->
                        val b = ByteArray(1 shl 16)
                        while (true) {
                            val n = z.read(b); if (n < 0) break
                            total += n
                            if (total > 1_500_000_000L) throw Aviso("El perfil es demasiado grande.")
                            s.write(b, 0, n)
                        }
                    }
                }
            }
            val lineas = texto?.split('\n').orEmpty()
            if (lineas.firstOrNull()?.startsWith("estrimea-perfil ") != true) throw Aviso("Ese archivo no es un perfil de esta app.")
            val a = HashMap<String, Any>()
            val r = HashMap<String, String>()
            for (l in lineas.drop(1)) {
                val p = l.split('\t')
                if (p.size != 4) continue
                val v = URLDecoder.decode(p[3], "UTF-8")
                if (p[0] == "r" && p[1] == "s") r[p[2]] = v
                else if (p[0] == "a") a[p[2]] = when (p[1]) {
                    "b" -> v == "true"
                    "i" -> v.toIntOrNull() ?: continue
                    "g" -> v.split('\n').filter { it.isNotEmpty() }.toSet()
                    "s" -> v
                    else -> continue
                }
            }
            for ((t, f) in llegan) { f.delete(); if (!t.renameTo(f)) throw Aviso("No se pudo guardar. Revisa si queda espacio.") }
            for (id in nuevos) {
                // Un original de antes ya no corresponde al corte que acaba de llegar.
                if (id !in conOriginal) sonidos.original(id).delete()
                val f = sonidos.comprimido(id)
                if (f.exists()) try { Audios.escribeWav(sonidos.corte(id), Audios.abre(f.path)) } finally { f.delete() }
            }
            ajustes.recibe(a)
            return Resultado(sonidos.recibe(r))
        } catch (x: IllegalArgumentException) {
            throw Aviso("El perfil está dañado.")
        } catch (x: java.io.EOFException) {
            throw Aviso("El perfil está incompleto. Vuelve a copiarlo.")
        } catch (x: java.util.zip.ZipException) {
            throw Aviso("El perfil está dañado.")
        } finally { for ((t, _) in llegan) t.delete() }
    }

    private fun lee(z: InputStream, tope: Int): ByteArray {
        val s = java.io.ByteArrayOutputStream()
        val b = ByteArray(8192)
        while (true) { val n = z.read(b); if (n < 0) return s.toByteArray(); s.write(b, 0, n); if (s.size() > tope) throw Aviso("El perfil está dañado.") }
    }

    private companion object {
        const val PESADO = 30_000_000L
        val AUDIO = Regex("audios/(-?\\d{1,18})\\.(wav|m4a|original)")
    }
}
