package pe.botonera.live.chat

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.io.IOException
import java.nio.Buffer
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** El audio que suena con un regalo. */
class Sonido(val id: Long, val titulo: String, val desdeMs: Int, val hastaMs: Int, val volumen: Int, val gracias: Boolean) {
    val duraMs get() = hastaMs - desdeMs
}

/** Guarda los audios de los regalos y cómo se dice cada uno. Se llama desde el hilo principal, salvo los archivos. */
class Sonidos(contexto: Context) {
    private val p = contexto.applicationContext.getSharedPreferences("sonidos_regalos", Context.MODE_PRIVATE)
    private val carpeta = File(contexto.filesDir, "regalos").also { it.mkdirs() }

    fun corte(id: Long) = File(carpeta, "$id.wav")
    fun original(id: Long) = File(carpeta, "$id.original")
    fun temporal(id: Long) = File(carpeta, "$id.nuevo")

    fun de(id: Long): Sonido? {
        val t = (p.getString("s_$id", null) ?: return null).split('\t')
        if (t.size < 5) return null
        return Sonido(id, t[4], t[0].toIntOrNull() ?: 0, t[1].toIntOrNull() ?: 0, t[2].toIntOrNull() ?: 100, t[3] == "1")
    }

    fun con(): Set<Long> = p.all.keys.filter { it.startsWith("s_") }.mapNotNull { it.drop(2).toLongOrNull() }.toSet()

    /**
     * El audio de un regalo: el suyo o, si no tiene, el de su precio.
     * TikTok a veces repite un regalo con otro número: vale el que tenga igual nombre y precio.
     */
    fun para(r: Regalo, valor: Int, catalogo: Catalogo): Sonido? = de(r.id) ?: con().firstOrNull { id ->
        catalogo.busca(id)?.let { it.monedas == r.monedas && it.nombre.equals(r.nombre, true) } == true
    }?.let { de(it) } ?: RANGOS.firstOrNull { valor in it.desde..it.hasta }?.let { de(it.id) }

    fun todo(): Map<String, Any?> = p.all.filterKeys { CLAVE.matches(it) }

    /** Suma los audios de un perfil. Solo entran los que trajeron su archivo. Devuelve cuántos. */
    fun recibe(m: Map<String, String>): Int {
        val e = p.edit()
        var n = 0
        for ((k, v) in m) {
            val id = CLAVE.matchEntire(k)?.groupValues?.get(2)?.toLongOrNull() ?: continue
            if (k.startsWith("n_")) e.putString(k, v.take(80))
            else if (corte(id).exists()) { e.putString(k, v); n++ }
        }
        e.apply()
        return n
    }

    /** Un audio para todos los regalos de cierto precio. Se guardan como si fueran regalos, con número negativo. */
    class Rango(val desde: Int, val hasta: Int, val id: Long, val nombre: String)

    companion object {
        private val CLAVE = Regex("([sn])_(-?\\d{1,18})")
        val RANGOS = listOf(
            Rango(100, Int.MAX_VALUE, -100, "De 100 monedas para arriba"),
            Rango(50, 99, -50, "De 50 a 99 monedas"))
    }

    fun guarda(s: Sonido) {
        p.edit().putString("s_${s.id}", "${s.desdeMs}\t${s.hastaMs}\t${s.volumen}\t${if (s.gracias) 1 else 0}\t${s.titulo.replace('\t', ' ')}").apply()
    }

    fun quita(id: Long) {
        p.edit().remove("s_$id").apply()
        corte(id).delete(); original(id).delete(); temporal(id).delete()
    }

    /** Cómo quieres que se diga el regalo, si lo cambiaste. */
    fun nombre(id: Long): String = p.getString("n_$id", "") ?: ""
    fun ponNombre(id: Long, n: String) { p.edit().apply { if (n.isBlank()) remove("n_$id") else putString("n_$id", n.trim()) }.apply() }
}

/** Lectura, recorte y escritura de audio. Todo aquí tarda: se llama fuera del hilo principal. */
object Audios {
    const val MAXIMO_S = 600

    /** Convierte cualquier audio o video del celular en muestras de un solo canal. */
    fun abre(ruta: String): VozNatural.Audio {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            ex.setDataSource(ruta)
            var pista = -1
            var formato: MediaFormat? = null
            for (i in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { pista = i; formato = f; break }
            }
            if (formato == null) throw IOException("Ese archivo no tiene audio.")
            ex.selectTrack(pista)
            val c = MediaCodec.createDecoderByType(formato.getString(MediaFormat.KEY_MIME) ?: "")
            codec = c
            c.configure(formato, null, null, 0)
            c.start()
            var hz = formato.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var canales = formato.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var decimal = false
            val sale = Muestras()
            val info = MediaCodec.BufferInfo()
            var entro = false
            var quieto = 0
            while (true) {
                if (!entro) {
                    val i = c.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val n = ex.readSampleData(c.getInputBuffer(i) ?: throw IOException("No se pudo leer el audio."), 0)
                        if (n < 0) { c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); entro = true }
                        else { c.queueInputBuffer(i, 0, n, ex.sampleTime, 0); ex.advance() }
                    }
                }
                val o = c.dequeueOutputBuffer(info, 10_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val f = c.outputFormat
                    hz = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    canales = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    decimal = f.containsKey("pcm-encoding") && f.getInteger("pcm-encoding") == AudioFormat.ENCODING_PCM_FLOAT
                } else if (o >= 0) {
                    quieto = 0
                    val b = c.getOutputBuffer(o)
                    if (b != null && info.size > 0) {
                        // Como Buffer, porque en Android antiguo ByteBuffer no tiene estas funciones propias.
                        val limites: Buffer = b
                        limites.limit(info.offset + info.size); limites.position(info.offset)
                        sale.pon(b.order(ByteOrder.nativeOrder()), canales, decimal)
                    }
                    c.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0 || sale.cuantas >= hz.toLong() * MAXIMO_S) break
                } else if (entro && ++quieto > 300) break
            }
            if (sale.cuantas == 0) throw IOException("Ese archivo no tiene sonido.")
            return VozNatural.Audio(sale.todas(), hz)
        } finally {
            try { codec?.stop() } catch (_: Exception) { }
            codec?.release()
            ex.release()
        }
    }

    /** Junta las muestras a medida que llegan, mezclando los canales en uno. */
    class Muestras {
        private var datos = ShortArray(1 shl 18)
        var cuantas = 0; private set

        fun pon(b: ByteBuffer, canales: Int, decimal: Boolean) {
            val n = b.remaining() / (if (decimal) 4 else 2) / canales
            if (cuantas + n > datos.size) datos = datos.copyOf(maxOf(datos.size * 2, cuantas + n))
            for (i in 0 until n) {
                var s = 0f
                for (k in 0 until canales) s += if (decimal) b.getFloat() * 32767f else b.getShort().toFloat()
                datos[cuantas++] = (s / canales).coerceIn(-32768f, 32767f).toInt().toShort()
            }
        }

        fun todas(): ShortArray = datos.copyOf(cuantas)
    }

    /** Recorta y suaviza los bordes, para que no se oiga un golpe al empezar o terminar. */
    fun corta(a: VozNatural.Audio, desdeMs: Int, hastaMs: Int, volumen: Int = 100): VozNatural.Audio {
        val d = (desdeMs.toLong() * a.hz / 1000).toInt().coerceIn(0, a.muestras.size)
        val h = (hastaMs.toLong() * a.hz / 1000).toInt().coerceIn(d, a.muestras.size)
        val r = a.muestras.copyOfRange(d, h)
        val entra = minOf(a.hz / 100, r.size / 2)
        val sale = minOf(a.hz * 12 / 100, r.size / 2)
        val sube = volumen / 100f
        for (i in r.indices) {
            var g = sube
            if (i < entra) g *= i.toFloat() / entra
            val faltan = r.size - 1 - i
            if (faltan < sale) g *= faltan.toFloat() / sale
            if (g != 1f) r[i] = (r[i] * g).coerceIn(-32768f, 32767f).toInt().toShort()
        }
        return VozNatural.Audio(r, a.hz)
    }

    fun escribeWav(f: File, a: VozNatural.Audio) {
        val b = ByteBuffer.allocate(44 + a.muestras.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + a.muestras.size * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
            .putInt(a.hz).putInt(a.hz * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(a.muestras.size * 2)
        b.asShortBuffer().put(a.muestras)
        val t = File(f.path + ".tmp")
        t.writeBytes(b.array())
        if (!t.renameTo(f)) { f.delete(); if (!t.renameTo(f)) throw IOException("No se pudo guardar el audio.") }
    }

    fun leeWav(f: File): VozNatural.Audio {
        val b = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        if (b.capacity() < 44) throw IOException("Audio dañado")
        val r = ShortArray((b.capacity() - 44) / 2)
        val hz = b.getInt(24)
        val inicio: Buffer = b
        inicio.position(44)
        b.asShortBuffer().get(r)
        return VozNatural.Audio(r, hz)
    }
}
