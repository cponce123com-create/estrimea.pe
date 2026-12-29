package pe.botonera.live.chat

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.io.IOException
import java.nio.Buffer
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** El audio que suena con un regalo. */
class Sonido(val id: Long, val titulo: String, val desdeMs: Int, val hastaMs: Int, val volumen: Int, val gracias: Boolean,
             /** Viene con la app, no lo puso la persona. */
             val deFabrica: Boolean = false) {
    val duraMs get() = hastaMs - desdeMs
}

/** Guarda los audios de los regalos y cómo se dice cada uno. Se llama desde el hilo principal, salvo los archivos. */
class Sonidos(contexto: Context, private val montos: () -> List<Int> = { Nivel.MONTOS },
              private val usaEfectos: () -> Boolean = { true }, private val usaFabrica: () -> Boolean = { true }) {
    private val p = contexto.applicationContext.getSharedPreferences("sonidos_regalos", Context.MODE_PRIVATE)
    private val carpeta = File(contexto.filesDir, "regalos").also { it.mkdirs() }

    // ---------- Audios que trae la app ----------

    private class Fabrica(val regalo: Regalo, val dice: String, val sonido: Sonido?)

    private val cosas = contexto.applicationContext.assets
    private val fabrica: Map<Long, Fabrica> = try {
        cosas.open("regalos/lista.txt").use { String(it.readBytes(), Charsets.UTF_8) }.split('\n').mapNotNull { fabrica(it) }.associateBy { it.regalo.id }
    } catch (_: IOException) { emptyMap() }

    /** Número, nombre, monedas, cómo se dice, milisegundos (0 si no tiene audio), si agradece y título. */
    private fun fabrica(linea: String): Fabrica? {
        val t = linea.split('\t')
        val id = t[0].toLongOrNull() ?: return null
        if (t.size != 7) return null
        val dura = t[4].toIntOrNull() ?: 0
        return Fabrica(Regalo(id, t[1], t[2].toIntOrNull() ?: 0, ""), t[3], if (dura > 0) Sonido(id, t[6], 0, dura, 100, t[5] == "1", true) else null)
    }

    /** Un efecto de los que trae la app. Están hechos con herramientas/efectos.py. */
    class Efecto(val archivo: String, val titulo: String, val ms: Int)

    val efectos: List<Efecto> = try {
        cosas.open("efectos/lista.txt").use { String(it.readBytes(), Charsets.UTF_8) }.split('\n').mapNotNull { l ->
            val t = l.split('\t'); if (t.size == 3) Efecto(t[0], t[1], t[2].trim().toIntOrNull() ?: return@mapNotNull null) else null }
    } catch (_: IOException) { emptyList() }

    /** El efecto que la app propone para un momento. */
    fun deSerie(id: Long): Efecto? = DE_SERIE[id]?.let { a -> efectos.firstOrNull { it.archivo == a } }

    /** Tarda: se llama fuera del hilo principal. */
    fun lee(e: Efecto): VozNatural.Audio = abreAsset("efectos/${e.archivo}.m4a")

    val hayFabrica: Boolean get() = fabrica.values.any { it.sonido != null }
    fun tieneFabrica(id: Long): Boolean = if (id in DE_SERIE) usaEfectos() && deSerie(id) != null else usaFabrica() && fabrica[id]?.sonido != null
    private fun quitado(id: Long) = p.contains("q_$id")
    private fun deFabrica(id: Long): Sonido? = when {
        quitado(id) -> null
        id in DE_SERIE -> if (usaEfectos()) deSerie(id)?.let { Sonido(id, it.titulo, 0, it.ms, 100, true, true) } else null
        else -> if (usaFabrica()) fabrica[id]?.sonido else null
    }

    init { carpeta.listFiles()?.forEach { if (it.name.endsWith(".deprisa")) it.delete() } }

    /** Las muestras de un audio, suyo o de fábrica. Tarda: se llama fuera del hilo principal. */
    fun lee(s: Sonido): VozNatural.Audio {
        if (!s.deFabrica) return Audios.leeWav(corte(s.id))
        return abreAsset(deSerie(s.id)?.let { "efectos/${it.archivo}.m4a" } ?: "regalos/${s.id}.m4a")
    }

    private fun abreAsset(ruta: String): VozNatural.Audio {
        val f = File.createTempFile("fabrica", ".deprisa", carpeta)
        try {
            cosas.open(ruta).use { e -> f.outputStream().use { e.copyTo(it) } }
            return Audios.abre(f.path)
        } finally { f.delete() }
    }

    // ---------- Audios de la persona ----------

    fun corte(id: Long) = File(carpeta, "$id.wav")
    fun original(id: Long) = File(carpeta, "$id.original")
    fun temporal(id: Long) = File(carpeta, "$id.nuevo")
    fun paraExportar(): File = File.createTempFile("audios", ".deprisa", carpeta)
    fun comprimido(id: Long) = File(carpeta, "$id.m4a")

    /** El que puso la persona o, si no, el que trae la app. */
    fun de(id: Long): Sonido? = propio(id) ?: deFabrica(id)

    fun propio(id: Long): Sonido? {
        val t = (p.getString("s_$id", null) ?: return null).split('\t')
        if (t.size < 5) return null
        return Sonido(id, t[4], t[0].toIntOrNull() ?: 0, t[1].toIntOrNull() ?: 0, t[2].toIntOrNull() ?: 100, t[3] == "1")
    }

    /** El audio puesto solo para un tipo de live. */
    fun solo(id: Long, t: TipoLive): Sonido? = if (t == TipoLive.CLASICO) null else de(clave(id, t))

    /** Los regalos con audio propio en un tipo de live, con su número de siempre. */
    fun con(t: TipoLive): Set<Long> = if (t == TipoLive.CLASICO) con().filter { base(it) == it }.toSet() else con().filter { clave(base(it), t) == it }.map { base(it) }.toSet()

    fun con(): Set<Long> = propios() + fabrica.keys.filter { deFabrica(it) != null }

    /** Los que la persona puso aunque la app ya traía otro. */
    fun repetidos(): List<Long> = propios().filter { it !in DE_SERIE && tieneFabrica(it) }

    fun propios(): Set<Long> = p.all.keys.filter { it.startsWith("s_") }.mapNotNull { it.drop(2).toLongOrNull() }.toSet()

    /**
     * El audio de un regalo. Manda lo que se le puso a ese regalo: primero en este tipo de live y después en todos.
     * Si no se le puso nada, suena por sus monedas o con el que trae la app. Nulo si no suena.
     */
    fun para(r: Regalo, valor: Int, catalogo: Catalogo, t: TipoLive = TipoLive.CLASICO): Sonido? {
        elegido(r, catalogo, t)?.let { return it.sonido }
        if (t != TipoLive.CLASICO) porMonedas(valor) { solo(it, t) }?.let { return it }
        // En Chupi Stream, lo que no tiene audio de ese live suena a botella, con los dos que trae la app.
        if (t == TipoLive.CHUPI && valor in 0..99) de(if (valor < 10) DESTAPE else BOTELLA)?.let { return it }
        return deFabrica(r.id) ?: fabrica.values.firstOrNull { igual(it.regalo, r) && deFabrica(it.regalo.id) != null }?.let { deFabrica(it.regalo.id) } ?: porMonedas(valor) { de(it) }
    }

    /** Los regalos con algo elegido que vale en un tipo de live, incluido lo que se puso para todos. */
    fun elegidos(t: TipoLive): Set<Long> = (tocados(t) + if (t == TipoLive.CLASICO) con(t) else tocados(TipoLive.CLASICO)).filter { it > 0 }.toSet()

    /** Los audios de otros regalos, sin repetir, para usarlos también en [menos]. No entran las grabaciones de los momentos ni los efectos de la app. */
    fun prestables(menos: Long): List<Sonido> = (propios().filter { (base(it) > 0 || Nivel.esNivel(base(it))) && it != menos }.mapNotNull { propio(it) } + fabrica.values.filter { usaFabrica() }.mapNotNull { it.sonido })
        .filter { x -> x.titulo != VOZ && efectos.none { it.titulo == x.titulo } && (x.deFabrica || corte(x.id).exists()) }.distinctBy { it.titulo to it.duraMs / 100 }.sortedBy { it.titulo.lowercase() }

    /** El mismo regalo primero, y después los que TikTok repite con otro número: igual nombre y precio. */
    private fun iguales(r: Regalo, catalogo: Catalogo, t: TipoLive): List<Long> = listOf(r.id) +
        tocados(t).filter { id -> id > 0 && id != r.id && (catalogo.busca(id) ?: fabrica[id]?.regalo)?.let { igual(it, r) } == true }
    private fun igual(a: Regalo, b: Regalo) = a.monedas == b.monedas && a.nombre.isNotEmpty() && a.nombre.equals(b.nombre, true)

    /** Lo que la persona decidió para cada regalo en un tipo de live: un audio o silencio. */
    private fun tocados(t: TipoLive): Set<Long> = (propios() + callados()).filter { clave(base(it), t) == it }.map { base(it) }.toSet()
    private fun callados(): Set<Long> = p.all.filter { it.key.startsWith("q_") && it.value == CALLADO }.keys.mapNotNull { it.drop(2).toLongOrNull() }.toSet()

    /** La persona pidió que este regalo no suene. [num] ya lleva el tipo de live, como en [clave]. */
    fun callado(num: Long): Boolean = p.getString("q_$num", null) == CALLADO && propio(num) == null
    fun calla(num: Long) { quita(num); p.edit().putString("q_$num", CALLADO).apply() }

    /** Tiene algo puesto en un tipo de live distinto. */
    fun enOtros(id: Long, menos: TipoLive): Boolean = TipoLive.values().any { it != menos && it != TipoLive.CLASICO && clave(id, it).let { n -> propio(n) != null || callado(n) } }
    /** Deja de tener algo aparte en cada tipo de live: vale lo de todos. */
    fun olvidaTipos(id: Long) { for (x in TipoLive.values()) if (x != TipoLive.CLASICO) quita(clave(id, x)) }
    /** Lo que se puso solo en un tipo de live pasa a sonar en todos. */
    fun aTodos(id: Long, t: TipoLive) {
        if (t == TipoLive.CLASICO) return
        val n = clave(id, t)
        val s = propio(n)
        if (s != null) {
            corte(id).delete(); original(id).delete()
            if (corte(n).renameTo(corte(id))) { original(n).renameTo(original(id)); guarda(Sonido(id, s.titulo, s.desdeMs, s.hastaMs, s.volumen, s.gracias)) }
        } else if (callado(n)) calla(id)
        olvidaTipos(id)
    }

    /** Lo que la persona decidió para un regalo. [sonido] nulo es silencio. */
    class Elegido(val sonido: Sonido?)
    fun elegido(r: Regalo, catalogo: Catalogo, t: TipoLive): Elegido? {
        if (t != TipoLive.CLASICO) for (id in iguales(r, catalogo, t)) { propio(clave(id, t))?.let { return Elegido(it) }; if (callado(clave(id, t))) return Elegido(null) }
        for (id in iguales(r, catalogo, TipoLive.CLASICO)) { propio(id)?.let { return Elegido(it) }; if (callado(id)) return Elegido(null) }
        return null
    }

    /** El sonido del nivel que alcanza. Si ese nivel está vacío, vale el de más abajo. */
    private fun porMonedas(valor: Int, de: (Long) -> Sonido?): Sonido? { for (n in niveles().asReversed()) if (valor >= n.desde) de(n.id)?.let { return it }; return null }

    fun niveles(): List<Nivel> = Nivel.de(montos())

    fun todo(): Map<String, Any?> = p.all.filterKeys { CLAVE.matches(it) }

    /** Suma los audios de un perfil. Solo entran los que trajeron su archivo. Devuelve cuántos. */
    fun recibe(m: Map<String, String>): Int {
        val e = p.edit()
        var n = 0
        for ((k, v) in m) {
            val id = CLAVE.matchEntire(k)?.groupValues?.get(2)?.toLongOrNull() ?: continue
            if (k.startsWith("n_")) e.putString(k, v.take(80))
            else if (k.startsWith("q_")) e.putString(k, if (v == CALLADO) CALLADO else "1")
            else if (k.startsWith("f_")) e.putString(k, v.take(8))
            else if (corte(id).exists()) { e.putString(k, v); n++ }
        }
        e.apply()
        return n
    }


    companion object {
        private const val CALLADO = "2"
        const val VOZ = "Mi voz"
        const val DESTAPE = 5655L
        const val BOTELLA = 8239L
        private const val PASO = 1_000_000_000_000L

        /** Cada tipo de live guarda sus audios con el número del regalo más un salto, así van también en el perfil. */
        fun clave(id: Long, t: TipoLive): Long = if (id < 0) id - t.numero * PASO else id + t.numero * PASO
        fun base(id: Long): Long = id % PASO

        /** Con qué suena un momento si nadie le puso audio. */
        val PRESTADOS = mapOf(Animador.SALUD to BOTELLA)

        const val ANTES = 0
        const val FONDO = 1
        const val SOLO = 2
        const val TOMAS = 3
        fun voz(id: Long, toma: Int): Long = id - toma * 10_000L

        /** El efecto que trae cada momento. El nombre es el del archivo. */
        val DE_SERIE = mapOf(Narrador.INICIO to "fanfarria", Narrador.MINUTO to "reloj", Narrador.RECTA to "suspenso", Narrador.VICTORIA to "victoria", Narrador.DERROTA to "trombon",
            Narrador.ADELANTE to "subida", Narrador.ATRAS to "alerta", Narrador.GOLPE to "bocina", Potenciadores.GUANTES to "golpe", Potenciadores.NEBLINA to "viento", Potenciadores.TIEMPO to "reloj",
            Animador.PEDIDO to "jingle", Animador.APLAUSO to "aplausos", Animador.TURNO to "pelea", Animador.RULETA to "ruleta", Animador.SORTEO to "victoria", Animador.GIRA to "ruleta", Animador.APARTADO to "registradora", Tienda.COMERCIAL to "jingle", Tienda.OFERTA to "bocina", Tienda.PEDIDO to "registradora",
            Metas.CUMPLIDA to "brillo", Juegos.ACIERTO to "acierto",
            Hinchas.CANTO_MIO to "barra", Hinchas.CANTO_RIVAL to "silbatina", Hinchas.GOL_MIO to "gol", Hinchas.GOL_RIVAL to "silbatina", Hinchas.ALIENTO_MIO to "palmas", Hinchas.ALIENTO_RIVAL to "palmas",
            Hinchas.SALUDO to "palmas", Hinchas.PITAZO to "pitazo", Hinchas.GANA to "victoria", Hinchas.PIERDE to "trombon",
            Cola.ESCENARIO to "aplausos", Cola.REDOBLE to "redoble", Cola.NOTA_ALTA to "aplausos", Cola.NOTA_BAJA to "trombon", Cola.TOCA to "acierto", Ruta.PARADA to "brillo", Ruta.RUMBO to "subida")

        private val CLAVE = Regex("([snqf])_(-?\\d{1,18})")
        /** Un momento del live que se anuncia: [fijo] es la frase que se puede grabar y [resto], un ejemplo de lo que cambia cada vez. */
        class Momento(val id: Long, val grupo: String, val nombre: String, val fijo: String, val resto: String = "") {
            val ejemplo get() = "$fijo $resto".trim()
        }

        val DE_JUEGOS = listOf(
            Momento(Narrador.INICIO, "Batalla", "Empieza", "¡Empieza la batalla! ¡Todos a dar taps!", "Nos toca contra María."),
            Momento(Narrador.DOS, "Batalla", "Dos minutos", "Quedan dos minutos.", "Vamos ganando 800 contra 500."),
            Momento(Narrador.MINUTO, "Batalla", "Último minuto", "¡Último minuto!", "Vamos ganando 800 contra 500."),
            Momento(Narrador.RECTA, "Batalla", "Últimos 30 segundos", "¡Treinta segundos! ¡Todo por el todo!", "Faltan 500 puntos."),
            Momento(Narrador.ULTIMOS, "Batalla", "Últimos 10 segundos", "¡Últimos segundos! ¡Vamos, vamos!"),
            Momento(Narrador.ADELANTE, "Batalla", "Pasamos adelante", "¡Pasamos adelante!", "Vamos 800 contra 500."),
            Momento(Narrador.ATRAS, "Batalla", "Nos pasaron", "¡Nos pasaron! ¡Taps, taps!", "Faltan 300 puntos para alcanzarlos."),
            Momento(Narrador.GOLPE, "Batalla", "Gran aporte", "¡Qué golpe!", "Fue María, con 500 puntos."),
            Momento(Narrador.VICTORIA, "Batalla", "Ganamos", "¡Ganamos la batalla!", "Quedó 800 contra 500. La figura fue María."),
            Momento(Narrador.DERROTA, "Batalla", "Perdimos", "Esta vez nos ganaron. ¡Vamos por la revancha!", "Ganó María, 800 contra 500."),
            Momento(Narrador.EMPATE, "Batalla", "Empate", "¡Empate!", "Quedó 500 contra 500."),
            Momento(Potenciadores.GUANTES, "Potenciadores", "Guantes", "¡Usaron los guantes! ¡Es el momento de los regalos!", "Fue María."),
            Momento(Potenciadores.NEBLINA, "Potenciadores", "Neblina", "¡Neblina! El marcador quedó escondido.", "Fue María."),
            Momento(Potenciadores.TIEMPO, "Potenciadores", "Más tiempo", "¡Tenemos más tiempo!", "Fue María."),
            Momento(Animador.SALUD, "Juegos", "Brindis", "¡Salud con toda la gente del chat!", "Toca un sorbo."),
            Momento(Animador.PEDIDO, "Juegos", "Pedido musical", "¡Es momento del pedido musical!", "María, escribe tu canción en el chat."),
            Momento(Animador.APLAUSO, "Juegos", "Más taps", "¡Un aplauso, por favor!", "María es quien más taps dio en este rato. ¡Muchas gracias!"),
            Momento(Animador.TURNO, "Juegos", "Fin del turno", "¡Se acabó el turno! Que pase el siguiente."),
            Momento(Animador.RULETA, "Juegos", "Ruleta", "¡Gira la ruleta!", "Toca: ¡bailar!"),
            Momento(Animador.GIRA, "Juegos", "Gira el sorteo", "Y la suerte elige a"),
            Momento(Animador.SORTEO, "Juegos", "Sorteo", "¡Ya tenemos ganador!", "Ganó María. ¡Felicidades!"),
            Momento(Metas.CUMPLIDA, "Juegos", "Meta cumplida", "¡Meta cumplida! ¡Gracias a todos!", "Llegamos a mil taps."),
            Momento(Juegos.ACIERTO, "Juegos", "Respuesta correcta", "¡Respuesta correcta!", "Fue María."),
            Momento(Hinchas.CANTO_MIO, "Hinchas", "Canción de mi equipo", ""),
            Momento(Hinchas.CANTO_RIVAL, "Hinchas", "Canción del rival", ""),
            Momento(Hinchas.GOL_MIO, "Hinchas", "Gol de mi equipo", "¡Gol! ¡Gol de mi equipo!", "Lo hizo María."),
            Momento(Hinchas.GOL_RIVAL, "Hinchas", "Gol del rival", "¡Gol! ¡Gol del rival!", "Lo hizo María."),
            Momento(Hinchas.ALIENTO_MIO, "Hinchas", "Alientan a mi equipo", ""),
            Momento(Hinchas.ALIENTO_RIVAL, "Hinchas", "Alientan al rival", ""),
            Momento(Hinchas.SALUDO, "Hinchas", "Alguien saluda", ""),
            Momento(Hinchas.PITAZO, "Hinchas", "Empieza el partido", "¡Empieza el partido!", "Los goles los hacen ustedes con sus regalos."),
            Momento(Hinchas.GANA, "Hinchas", "Ganamos el partido", "¡Final del partido! ¡Ganamos!", "Quedó dos a uno."),
            Momento(Hinchas.PIERDE, "Hinchas", "Perdimos el partido", "Final del partido. Esta vez ganó el rival.", "Quedó uno a dos."),
            Momento(Cola.ESCENARIO, "Karaoke", "Toca cantar", "¡Ahora toca cantar!", "La flor de la canela. La pide María."),
            Momento(Cola.REDOBLE, "Karaoke", "Vota el jurado", "¡El público es el jurado!", "Escriban su nota del uno al diez."),
            Momento(Cola.NOTA_ALTA, "Karaoke", "Buena nota", "¡Un aplauso!", "La nota del público es nueve."),
            Momento(Cola.NOTA_BAJA, "Karaoke", "Mala nota", "¡A ensayar un poco más!", "La nota del público es cuatro."),
            Momento(Cola.TOCA, "Consultas", "Siguiente consulta", "¡El que sigue!", "Es el turno de María. Pregunta: ¿me irá bien en el trabajo?"),
            Momento(Ruta.PARADA, "Aventura", "Llegamos a una parada", "¡Llegamos!", "Estamos en el mirador."),
            Momento(Ruta.RUMBO, "Aventura", "El público decide el rumbo", "¡Ya decidieron!", "¡Vamos por la izquierda!"),
            Momento(Tienda.COMERCIAL, "Venta", "Comercial", "¡Caseros, aprovechen! Hoy tenemos marcianos de maracuyá y mango, a un sol."),
            Momento(Tienda.OFERTA, "Venta", "Oferta", "¡Oferta relámpago!", "Marcianos a cincuenta céntimos, solo por cinco minutos."),
            Momento(Tienda.PEDIDO, "Venta", "Pedido nuevo", "¡Tenemos un pedido!", "Anotado, María: dos marcianos de mango. Son dos soles."),
            Momento(Animador.APARTADO, "Venta", "Producto apartado", "¡Apartado!", "El producto uno es para María."))
    }

    // ---------- Momentos: el efecto y la voz de la persona ----------

    /** Cómo suena el efecto: antes de la voz, por debajo de ella o sin voz. */
    fun modo(id: Long): Int = p.getString("f_$id", null)?.substringBefore(',')?.toIntOrNull() ?: if (de(id)?.gracias == false) SOLO else if (id == Animador.RULETA || id == Animador.GIRA) ANTES else FONDO
    /** Después de su voz grabada, la app dice los nombres y los puntos. */
    fun completa(id: Long): Boolean = p.getString("f_$id", null)?.substringAfter(',', "1") != "0"
    fun ponModo(id: Long, modo: Int = modo(id), completa: Boolean = completa(id)) { p.edit().putString("f_$id", "$modo,${if (completa) 1 else 0}").apply() }

    /** Las grabaciones de su voz para un momento. Se guardan como otro audio más, así viajan en el perfil. */
    fun tomas(id: Long): List<Long> = (1..TOMAS).map { voz(id, it) }.filter { propio(it) != null }
    fun tomaLibre(id: Long): Long? = (1..TOMAS).map { voz(id, it) }.firstOrNull { propio(it) == null }

    fun guarda(s: Sonido) {
        p.edit().putString("s_${s.id}", "${s.desdeMs}\t${s.hastaMs}\t${s.volumen}\t${if (s.gracias) 1 else 0}\t${s.titulo.replace('\t', ' ')}").apply()
    }

    fun quita(id: Long) {
        p.edit().apply { remove("s_$id"); remove("q_$id"); if (fabrica[id]?.sonido != null || id in DE_SERIE) putString("q_$id", "1") }.apply()
        corte(id).delete(); original(id).delete(); temporal(id).delete()
    }

    /** Deja otra vez el audio que trae la app. */
    fun restaura(id: Long) {
        p.edit().remove("s_$id").remove("q_$id").apply()
        corte(id).delete(); original(id).delete(); temporal(id).delete()
    }

    /** Cómo quieres que se diga el regalo, si lo cambiaste. */
    fun nombre(id: Long): String = (p.getString("n_$id", "") ?: "").ifEmpty { deCasa(id) }
    private fun deCasa(id: Long): String = if (usaFabrica()) fabrica[id]?.dice.orEmpty() else ""
    fun ponNombre(id: Long, n: String) { p.edit().apply { if (n.isBlank() || n.trim() == deCasa(id)) remove("n_$id") else putString("n_$id", n.trim()) }.apply() }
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

        fun pon(b: ShortArray, n: Int) {
            if (cuantas + n > datos.size) datos = datos.copyOf(maxOf(datos.size * 2, cuantas + n))
            System.arraycopy(b, 0, datos, cuantas, n); cuantas += n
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

    /** Guarda en formato comprimido, unas diez veces más liviano que WAV. */
    fun escribeM4a(f: File, a: VozNatural.Audio) {
        val formato = MediaFormat.createAudioFormat("audio/mp4a-latm", a.hz, 1)
        formato.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
        formato.setInteger(MediaFormat.KEY_BIT_RATE, minOf(128_000, a.hz * 4))
        var codec: MediaCodec? = null
        var caja: MediaMuxer? = null
        try {
            val c = MediaCodec.createEncoderByType("audio/mp4a-latm")
            codec = c
            c.configure(formato, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            c.start()
            val m = MediaMuxer(f.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            caja = m
            val info = MediaCodec.BufferInfo()
            var pista = -1
            var van = 0
            var entro = false
            var quieto = 0
            val limite = System.nanoTime() + 60_000_000_000L
            while (true) {
                if (System.nanoTime() > limite) throw IOException("El codificador no responde.")
                if (!entro) {
                    val i = c.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val b = (c.getInputBuffer(i) ?: throw IOException("No se pudo guardar el audio.")).order(ByteOrder.nativeOrder())
                        val limpio: Buffer = b
                        limpio.clear()
                        val n = minOf(b.remaining() / 2, a.muestras.size - van)
                        for (k in 0 until n) b.putShort(a.muestras[van + k])
                        val cuando = van * 1_000_000L / a.hz
                        van += n
                        entro = van >= a.muestras.size
                        c.queueInputBuffer(i, 0, n * 2, cuando, if (entro) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                    }
                }
                val o = c.dequeueOutputBuffer(info, 10_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { pista = m.addTrack(c.outputFormat); m.start() }
                else if (o >= 0) {
                    quieto = 0
                    val b = c.getOutputBuffer(o)
                    if (b != null && info.size > 0 && pista >= 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) m.writeSampleData(pista, b, info)
                    c.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                } else if (entro && ++quieto > 300) throw IOException("No se pudo guardar el audio.")
            }
            m.stop()
        } finally {
            try { codec?.stop() } catch (_: Exception) { }
            codec?.release()
            try { caja?.release() } catch (_: Exception) { }
        }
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

/** Un botón de la botonera: suena con todos los regalos desde cierta cantidad de monedas. El [id] no cambia aunque cambie el monto. */
class Nivel(val id: Long, val desde: Int, val hasta: Int) {
    val corto: String get() = if (hasta == Int.MAX_VALUE) "$desde+" else "$desde"
    val nombre: String get() = when {
        hasta == Int.MAX_VALUE -> "Regalos de $desde monedas o más"
        hasta == desde -> if (desde == 1) "Regalos de 1 moneda" else "Regalos de $desde monedas"
        else -> "Regalos de $desde a $hasta monedas"
    }

    companion object {
        /** Los números con que se guarda cada nivel. -50 y -100 ya existían: así nadie pierde sus audios. */
        private val IDS = longArrayOf(-1, -5, -10, -20, -30, -50, -100)
        val MONTOS = listOf(1, 5, 10, 20, 30, 50, 100)

        fun esNivel(id: Long): Boolean = id in IDS

        /** Acepta siete montos en orden; si no lo están, usa los de siempre. */
        fun de(montos: List<Int>): List<Nivel> {
            val m = if (sirven(montos)) montos else MONTOS
            return m.indices.map { Nivel(IDS[it], m[it], if (it == m.size - 1) Int.MAX_VALUE else m[it + 1] - 1) }
        }
        fun sirven(m: List<Int>): Boolean = m.size == IDS.size && m[0] >= 1 && m.zipWithNext().all { (a, b) -> a < b }
    }
}
