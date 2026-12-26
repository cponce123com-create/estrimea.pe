package pe.botonera.live.chat

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.Voice

/** Cola de lectura. Decide qué se dice, con qué voz y en qué orden. Siempre se llama desde el hilo principal. */
class Lector(contexto: Context, private val ajustes: Ajustes, private val alCambiar: () -> Unit) {

    private class Turno(texto: String, val usuario: String, val importante: Boolean, val natural: Int? = null, val sistema: Voice? = null,
                        val antes: Parlante.Parte? = null, val informe: Boolean = false, val evento: Evento? = null, val clave: String = "",
                        val emocion: Emocion = Emocion.NEUTRA, val nube: VozNube.Voz? = null) {
        val texto = Habla.enIngles(texto)
    }
    private class Listo(val partes: List<Parlante.Parte>, val evento: Evento?)

    private val hilo = Handler(Looper.getMainLooper())
    private val cola = ArrayDeque<Turno>()
    private val parlante = Parlante()
    private val reparto = Reparto()

    val natural: VozNatural = VozNatural(contexto, ajustes) { cambioNatural() }
    val nube: VozNube = VozNube(contexto, ajustes) { hilo.post { alCambiar(); sigue() } }
    private val repartoNube = Reparto()
    val sistema: VozSistema = VozSistema(contexto, ajustes) { acaboSistema() }

    /** Cambia cada vez que se vacía la cola, para descartar lo que se estaba generando. */
    private var ronda = 0
    private var fabricando = false
    private var listo: Listo? = null
    private var sonando = false
    private var probando = false

    /** El mensaje que está sonando ahora. */
    var leyendo: Evento? = null; private set

    var pausado = false
        set(v) { field = v; if (v) corta() else sigue(); alCambiar() }

    /** Hay una llamada: se calla sola y sigue al colgar, sin tocar la pausa que haya puesto la persona. */
    var enLlamada = false
        set(v) { if (field == v) return; field = v; if (v) corta() else sigue(); alCambiar() }

    val callado: Boolean get() = pausado || enLlamada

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
        encola(Turno(texto, "informe", true, natural = ajustes.vozInforme.coerceIn(VozNatural.NOMBRES.indices), informe = true, emocion = Emocion.SERIA, nube = nube.deLaApp()))
    }

    /**
     * Algo que solo sirve si se dice ya, como el marcador de una batalla. Pasa delante de todo y reemplaza
     * a otro aviso con la misma [clave] que todavía no sonó, porque ese ya quedó viejo.
     */
    fun urgente(texto: String, clave: String, audio: Parlante.Parte? = null, emocion: Emocion = Emocion.NEUTRA) {
        if (callado) return
        if (audio == null) cola.removeAll { it.clave == clave && it.antes == null }
        val t = Turno(texto, "informe", true, natural = ajustes.vozInforme.coerceIn(VozNatural.NOMBRES.indices), antes = audio, clave = clave,
            emocion = emocion, nube = nube.deLaApp())
        cola.add(cola.indexOfLast { it.clave.isNotEmpty() } + 1, t)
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
        encola(Turno(texto, usuario, true, antes = audio, evento = evento, emocion = evento?.let { Emocion.de(it) } ?: Emocion.ALEGRE))
    }

    /** La app contesta una pregunta del chat, con su propia voz y en el orden de los comentarios. */
    fun contesta(texto: String) {
        if (callado) return
        encola(Turno(texto, "informe", false, natural = ajustes.vozInforme.coerceIn(VozNatural.NOMBRES.indices), emocion = Emocion.ALEGRE, nube = nube.deLaApp()))
    }

    private fun encola(t: Turno) {
        // Los regalos pasan delante de los comentarios, en el orden en que llegaron.
        if (t.importante) cola.add(cola.indexOfLast { it.importante } + 1, t) else cola.addLast(t)
        // Si el chat va más rápido que la voz, se saltan los comentarios más viejos y se conservan los regalos.
        while (cola.size > ajustes.cola) {
            val i = cola.indexOfFirst { !it.importante }
            cola.removeAt(if (i >= 0) i else cola.indexOfFirst { it.clave.isEmpty() }.coerceAtLeast(0))
        }
        sigue()
    }

    /** Para oír cómo cambia una voz con cada ánimo. Usa la de la app, o la primera encendida. */
    fun pruebaEmocion(e: Emocion, texto: String) = prueba(Turno(texto, "", true, natural = naturalesEnUso().let { if (ajustes.vozInforme in it) ajustes.vozInforme else it[0] }, emocion = e, nube = if (nube.usable) nube.deLaApp() else null))
    fun pruebaNube(v: VozNube.Voz) = prueba(Turno("Hola, soy ${v.nombre}, y así voy a leer tu chat", "", true, emocion = Emocion.ALEGRE, nube = v))
    fun pruebaNatural(voz: Int) = prueba(Turno("Hola, soy ${VozNatural.NOMBRES[voz]}, y así voy a leer tu chat", "", true, natural = voz))
    fun pruebaSistema(voz: Voice?) = prueba(Turno("Hola, así voy a leer los comentarios", "", true, sistema = voz))

    fun pruebaRegalo(texto: String, audio: Parlante.Parte?) = prueba(Turno(texto, "", true, antes = audio))

    private fun prueba(t: Turno) { corta(); probando = true; cola.addLast(t); sigue() }

    fun salta() { if (sonando) parlante.corta(); sistema.salta() }

    fun limpia() { corta(); reparto.olvida(); repartoNube.olvida() }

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
        // Una voz del celular elegida a mano para probarla no pasa por internet.
        val porNube = nube.usable && cola.firstOrNull().let { it == null || it.nube != null || (it.natural == null && it.sistema == null) }
        if (!esperaNatural() && !porNube) {
            if (sonando || sistema.ocupado || sistema.estado != VozSistema.Estado.LISTO) return
            val t = cola.removeFirstOrNull() ?: run { probando = false; return }
            val mia = ronda
            leyendo = t.evento
            alCambiar()
            if (t.antes == null) { sistema.di(t.texto, t.usuario, t.sistema, t.emocion, ajustes.gradoEmocion); return }
            sonando = true
            parlante.suena(listOf(t.antes)) {
                sonando = false
                if (mia == ronda && t.texto.isNotEmpty()) sistema.di(t.texto, t.usuario, t.sistema, t.emocion, ajustes.gradoEmocion) else { if (mia == ronda) leyendo = null; sigue(); alCambiar() }
            }
            return
        }
        if (!usaNatural() && !porNube) { if (listo != null) suena(); return }
        suena()
        // Mientras suena uno, se va generando el siguiente.
        if (fabricando || listo != null) return
        val t = cola.removeFirstOrNull() ?: run { if (!sonando) probando = false; return }
        if (t.texto.isEmpty()) { listo = Listo(listOfNotNull(t.antes), t.evento); sigue(); return }
        if (porNube) {
            val usa = nube.enUso()
            val v = t.nube ?: usa[if (ajustes.vozPorPersona) repartoNube.voz(t.usuario, usa.indices.toList()) else 0]
            val mia = ronda
            fabricando = true
            nube.prepara(t.texto, v, t.emocion, ajustes.gradoEmocion, ajustes.velocidad / 100f) { a ->
                if (mia == ronda) {
                    fabricando = false
                    // Si internet falló, el mismo mensaje se lee con las voces del celular.
                    if (a == null) cola.addFirst(t) else listo = Listo(listOfNotNull(t.antes, Parlante.Parte(ajustes.volumen / 100f) { a }), t.evento)
                    sigue()
                }
            }
            return
        }
        val usa = naturalesEnUso()
        val voz = t.natural ?: if (ajustes.vozPorPersona) reparto.voz(t.usuario, usa) else usa[0]
        val mia = ronda
        fabricando = true
        natural.prepara(t.texto, voz, ajustes.velocidad / 100f, t.emocion, ajustes.gradoEmocion) { a ->
            if (mia == ronda) {
                fabricando = false
                val dicho = a?.let { x -> Parlante.Parte(ajustes.volumen / 100f) { x } }
                listOfNotNull(t.antes, dicho).let { if (it.isNotEmpty()) listo = Listo(it, t.evento) }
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
        alCambiar()
        parlante.suena(l.partes) { sonando = false; if (leyendo === l.evento) leyendo = null; sigue(); alCambiar() }
    }
}
