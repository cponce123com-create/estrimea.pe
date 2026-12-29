package pe.botonera.live.chat

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.Voice

/** Cola de lectura. Decide qué se dice, con qué voz y en qué orden. Siempre se llama desde el hilo principal. */
class Lector(contexto: Context, private val ajustes: Ajustes, private val alCambiar: () -> Unit) {

    private class Turno(texto: String, val usuario: String, val importante: Boolean, val natural: Int? = null, val sistema: Voice? = null,
                        val antes: List<Parlante.Parte> = emptyList(), val informe: Boolean = false, val evento: Evento? = null, val clave: String = "",
                        val emocion: Emocion = Emocion.NEUTRA, val grupo: Int = 0, val alSonar: (() -> Unit)? = null) {
        val texto = Habla.enIngles(texto)
    }
    private class Listo(val partes: List<Parlante.Parte>, val evento: Evento?, val grupo: Int, val alSonar: (() -> Unit)? = null)

    private val hilo = Handler(Looper.getMainLooper())
    private val cola = ArrayDeque<Turno>()
    private val parlante = Parlante()
    private val reparto = Reparto()

    val natural: VozNatural = VozNatural(contexto, ajustes) { cambioNatural() }
    val sistema: VozSistema = VozSistema(contexto, ajustes) { acaboSistema() }

    /** De qué es lo que suena, y qué se pidió saltar: un comercial va en varias partes y se salta entero. */
    private var grupoQueSuena = 0
    private var saltado = 0
    private var grupos = 0

    /** Cambia cada vez que se vacía la cola, para descartar lo que se estaba generando. */
    private var ronda = 0
    private var fabricando = false
    private var listo: Listo? = null
    @Volatile private var sonando = false
    private var probando = false

    /** El mensaje que está sonando ahora. */
    var leyendo: Evento? = null; private set

    var pausado = false
        set(v) { field = v; if (v) corta() else sigue(); alCambiar() }

    /** Hay una llamada: se calla sola y sigue al colgar, sin tocar la pausa que haya puesto la persona. */
    var enLlamada = false
        set(v) { if (field == v) return; field = v; if (v) corta() else sigue(); alCambiar() }

    /** La persona está grabando su voz: nada debe sonar mientras tanto. */
    var grabando = false
        set(v) { if (field == v) return; field = v; if (v) corta() else sigue() }

    val callado: Boolean get() = pausado || enLlamada || grabando

    /** Hay algo sonando ahora, para bajar la música. Se mira desde otro hilo. */
    val suenaAlgo: Boolean get() = sonando || sistema.ocupado

    init { enciende() }

    /** Prepara el motor elegido en Ajustes. */
    fun enciende() {
        corta()
        if (ajustes.vozNatural) natural.arranca()
        if (!esperaNatural()) sistema.arranca()
        alCambiar()
    }

    fun usaNatural(): Boolean = ajustes.vozNatural && natural.estado == VozNatural.Estado.LISTA
    private fun esperaNatural(): Boolean = ajustes.vozNatural &&
        (natural.estado == VozNatural.Estado.LISTA || natural.estado == VozNatural.Estado.PREPARANDO)

    private fun acaboSistema() { if (!sonando && !sistema.ocupado) leyendo = null; alCambiar(); sigue() }

    private fun cambioNatural() {
        // Si las voces naturales fallan, se lee con las del celular para no quedarse en silencio.
        if (ajustes.vozNatural && natural.estado == VozNatural.Estado.FALLO) hilo.post { sistema.arranca() }
        hilo.post { alCambiar(); sigue() }
    }

    /** La propia app hablándole a quien transmite, siempre con la misma voz. */
    fun informa(texto: String) {
        if (callado || cola.any { it.informe }) return
        encola(Turno(texto, "informe", true, natural = ajustes.vozInforme.coerceIn(VozNatural.NOMBRES.indices), informe = true, emocion = Emocion.SERIA))
    }

    /**
     * Algo que solo sirve si se dice ya, como el marcador de una batalla. Pasa delante de todo y reemplaza
     * a otro aviso con la misma [clave] que todavía no sonó, porque ese ya quedó viejo. [alSonar] se llama cuando le toca.
     */
    fun urgente(texto: String, clave: String, audio: List<Parlante.Parte> = emptyList(), emocion: Emocion = Emocion.NEUTRA, alSonar: (() -> Unit)? = null) {
        if (callado || (texto.isEmpty() && audio.isEmpty())) return
        if (audio.isEmpty()) cola.removeAll { it.clave == clave && it.antes.isEmpty() }
        var i = cola.indexOfLast { it.clave.isNotEmpty() } + 1
        val g = ++grupos
        for ((k, x) in Habla.partes(texto).withIndex()) {
            val t = Turno(x, "informe", true, natural = ajustes.vozInforme.coerceIn(VozNatural.NOMBRES.indices), antes = if (k == 0) audio else emptyList(), clave = clave, emocion = emocion, grupo = g, alSonar = if (k == 0) alSonar else null)
            Puntos.oye?.invoke(t.texto)
            cola.add(i++, t)
        }
        sigue()
    }

    fun naturalesEnUso(): List<Int> {
        val fuera = ajustes.naturalesApagadas
        return VozNatural.NOMBRES.indices.filter { it.toString() !in fuera }.ifEmpty { VozNatural.NOMBRES.indices.toList() }
    }

    fun di(texto: String, usuario: String, importante: Boolean, evento: Evento? = null) {
        if (callado) return
        encola(Turno(texto, usuario, importante, evento = evento, emocion = evento?.let { Emocion.de(it) } ?: Emocion.NEUTRA))
    }

    /** Un regalo: primero su audio, si tiene, y después el agradecimiento, si no está vacío. */
    fun regalo(texto: String, usuario: String, audio: Parlante.Parte?, evento: Evento? = null) {
        if (callado || (texto.isEmpty() && audio == null)) return
        encola(Turno(texto, usuario, true, antes = listOfNotNull(audio), evento = evento, emocion = evento?.let { Emocion.de(it) } ?: Emocion.ALEGRE))
    }

    /** No hay nada sonando ni por sonar. */
    val tranquilo: Boolean get() = !suenaAlgo && cola.isEmpty() && !fabricando && listo == null

    /** La app contesta una pregunta del chat, con su propia voz y en el orden de los comentarios. */
    fun contesta(texto: String) {
        if (callado) return
        encola(Turno(texto, "informe", false, natural = ajustes.vozInforme.coerceIn(VozNatural.NOMBRES.indices), emocion = Emocion.ALEGRE))
    }

    private fun encola(t: Turno) {
        Puntos.oye?.invoke(t.texto)
        // Los regalos pasan delante de los comentarios, en el orden en que llegaron.
        if (t.importante) cola.add(cola.indexOfLast { it.importante } + 1, t) else cola.addLast(t)
        // Si el chat va más rápido que la voz, se saltan los comentarios más viejos y se conservan los regalos.
        // Lo urgente no cuenta: un comercial largo no debe quitarle el sitio a los comentarios.
        while (cola.count { it.clave.isEmpty() } > ajustes.cola) {
            // Una respuesta de la app no se salta mientras quede algún comentario por saltar.
            val i = cola.indexOfFirst { !it.importante && it.usuario != "informe" }.let { if (it >= 0) it else cola.indexOfFirst { x -> !x.importante } }
            cola.removeAt(if (i >= 0) i else cola.indexOfFirst { it.clave.isEmpty() }.coerceAtLeast(0))
        }
        sigue()
    }

    /** Para oír cómo cambia una voz con cada ánimo. Usa la de la app, o la primera encendida. */
    fun pruebaEmocion(e: Emocion, texto: String) = prueba(Turno(texto, "", true, natural = naturalesEnUso().let { if (ajustes.vozInforme in it) ajustes.vozInforme else it[0] }, emocion = e))
    fun pruebaNatural(voz: Int) = prueba(Turno("Hola, soy ${VozNatural.NOMBRES[voz]}, y así voy a leer tu chat", "", true, natural = voz))
    fun pruebaSistema(voz: Voice?) = prueba(Turno("Hola, así voy a leer los comentarios", "", true, sistema = voz))

    fun pruebaRegalo(texto: String, audio: Parlante.Parte?) = pruebaMomento(texto, listOfNotNull(audio), Emocion.NEUTRA)
    fun pruebaMomento(texto: String, audio: List<Parlante.Parte>, e: Emocion) { if (texto.isNotEmpty() || audio.isNotEmpty()) Habla.partes(texto).mapIndexed { k, x -> Turno(x, "", true, natural = if (e == Emocion.NEUTRA) null else ajustes.vozInforme.coerceIn(VozNatural.NOMBRES.indices), antes = if (k == 0) audio else emptyList(), emocion = e) }.let { prueba(*it.toTypedArray()) } else calla() }
    /** Corta la prueba que esté sonando. */
    fun calla() { corta(); if (!callado) sigue() }

    private fun prueba(vararg t: Turno) { corta(); probando = true; cola.addAll(t); sigue() }

    fun salta() {
        if (grupoQueSuena > 0) { val g = grupoQueSuena; saltado = g; cola.removeAll { it.grupo == g }; if (listo?.grupo == g) listo = null }
        if (sonando) parlante.corta(); sistema.salta()
    }

    fun limpia() { corta(); reparto.olvida() }

    private fun corta() {
        ronda++
        cola.clear()
        listo = null
        leyendo = null
        fabricando = false
        probando = false
        parlante.corta()
        sistema.calla()
    }

    private fun sigue() {
        if (callado && !probando) return
        if (!esperaNatural()) {
            if (sonando || sistema.ocupado || sistema.estado != VozSistema.Estado.LISTO) return
            val t = cola.removeFirstOrNull() ?: run { probando = false; return }
            val mia = ronda
            leyendo = t.evento
            grupoQueSuena = t.grupo
            alCambiar()
            t.alSonar?.invoke()
            if (t.antes.isEmpty()) { sistema.di(t.texto, t.usuario, t.sistema, t.emocion, ajustes.gradoEmocion); return }
            sonando = true
            parlante.suena(t.antes) {
                sonando = false
                if (mia == ronda && t.texto.isNotEmpty()) sistema.di(t.texto, t.usuario, t.sistema, t.emocion, ajustes.gradoEmocion) else { if (mia == ronda) leyendo = null; sigue(); alCambiar() }
            }
            return
        }
        if (!usaNatural()) return
        suena()
        // Mientras suena uno, se va generando el siguiente.
        if (fabricando || listo != null) return
        val t = cola.removeFirstOrNull() ?: run { if (!sonando) probando = false; return }
        if (t.texto.isEmpty()) { listo = Listo(t.antes, t.evento, t.grupo, t.alSonar); sigue(); return }
        val usa = naturalesEnUso()
        val voz = t.natural ?: if (ajustes.vozPorPersona) reparto.voz(t.usuario, usa) else usa[0]
        val mia = ronda
        fabricando = true
        natural.prepara(t.texto, voz, ajustes.velocidad / 100f, t.emocion, ajustes.gradoEmocion) { a ->
            if (mia == ronda) {
                fabricando = false
                val dicho = a?.let { x -> Parlante.Parte(ajustes.volumen / 100f) { x } }
                (t.antes + listOfNotNull(dicho)).let { if (it.isNotEmpty() && (t.grupo == 0 || t.grupo != saltado)) listo = Listo(it, t.evento, t.grupo, t.alSonar) }
                sigue()
            }
        }
    }

    private fun suena() {
        val l = listo ?: return
        if (sonando || sistema.ocupado) return
        listo = null
        sonando = true
        leyendo = l.evento
        grupoQueSuena = l.grupo
        alCambiar()
        l.alSonar?.invoke()
        parlante.suena(l.partes) { sonando = false; if (leyendo === l.evento) leyendo = null; sigue(); alCambiar() }
    }
}
