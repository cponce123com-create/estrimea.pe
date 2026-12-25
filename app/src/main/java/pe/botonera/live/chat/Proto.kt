package pe.botonera.live.chat

import java.io.ByteArrayOutputStream

/** Lector mínimo de mensajes protobuf: solo lo que necesita el chat de TikTok. */
class Proto(private val datos: ByteArray, private var pos: Int = 0, private val fin: Int = datos.size) {

    var campo = 0; private set
    private var tipo = 0

    /** Avanza al siguiente campo. Devuelve false cuando ya no hay más. */
    fun sigue(): Boolean {
        if (pos >= fin) return false
        val clave = varint().toInt()
        campo = clave ushr 3
        tipo = clave and 7
        return true
    }

    fun numero(): Long {
        if (tipo != 0) { salta(); return 0 }
        return varint()
    }

    fun texto(): String { val (d, h) = tramo() ?: return ""; return String(datos, d, h - d, Charsets.UTF_8) }

    fun bytes(): ByteArray { val (d, h) = tramo() ?: return ByteArray(0); return datos.copyOfRange(d, h) }

    fun mensaje(): Proto { val (d, h) = tramo() ?: return Proto(ByteArray(0)); return Proto(datos, d, h) }

    fun salta() {
        when (tipo) {
            0 -> varint()
            1 -> avanza(8)
            2 -> avanza(varint().toInt())
            5 -> avanza(4)
            else -> throw IllegalStateException("Dato desconocido del chat")
        }
    }

    private fun tramo(): Pair<Int, Int>? {
        if (tipo != 2) { salta(); return null }
        val largo = varint().toInt()
        val desde = pos
        avanza(largo)
        return desde to pos
    }

    private fun avanza(n: Int) {
        if (n < 0 || n > fin - pos) throw IllegalStateException("Mensaje incompleto")
        pos += n
    }

    private fun varint(): Long {
        var r = 0L
        var giro = 0
        while (giro < 64) {
            if (pos >= fin) throw IllegalStateException("Mensaje incompleto")
            val b = datos[pos++].toInt()
            r = r or ((b and 0x7f).toLong() shl giro)
            if (b and 0x80 == 0) return r
            giro += 7
        }
        throw IllegalStateException("Número inválido")
    }
}

/** Escritor mínimo de protobuf. */
class ProtoEscribe {
    private val sale = ByteArrayOutputStream()

    fun numero(campo: Int, v: Long): ProtoEscribe { varint((campo shl 3).toLong()); varint(v); return this }
    fun texto(campo: Int, v: String): ProtoEscribe = bytes(campo, v.toByteArray(Charsets.UTF_8))
    fun bytes(campo: Int, v: ByteArray): ProtoEscribe {
        varint(((campo shl 3) or 2).toLong()); varint(v.size.toLong()); sale.write(v, 0, v.size); return this
    }
    fun listo(): ByteArray = sale.toByteArray()

    private fun varint(valor: Long) {
        var v = valor
        while (v and 0x7fL.inv() != 0L) { sale.write(((v and 0x7f) or 0x80).toInt()); v = v ushr 7 }
        sale.write(v.toInt())
    }
}
