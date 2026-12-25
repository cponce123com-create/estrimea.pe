package pe.botonera.live.chat

import android.content.Context
import android.media.AudioAttributes
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.util.Locale

/** Las voces que ya trae el celular. Se usan si las naturales están apagadas o no funcionan. */
class VozSistema(private val contexto: Context, private val ajustes: Ajustes, private val alCambiar: () -> Unit) {

    enum class Estado { APAGADO, CARGANDO, LISTO, SIN_ESPANOL, SIN_MOTOR }

    private val hilo = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var numero = 0
    private var actual: String? = null
    private val seTrabo = Runnable { tts?.stop(); termino(actual) }

    var estado = Estado.APAGADO; private set
    var voces: List<Voice> = emptyList(); private set
    val ocupado: Boolean get() = actual != null

    fun arranca() {
        if (estado == Estado.CARGANDO || estado == Estado.LISTO) return
        abre()
    }

    private fun abre() {
        tts?.shutdown()
        estado = Estado.CARGANDO
        actual = null
        var nuevo: TextToSpeech? = null
        // La respuesta puede llegar antes de que termine el constructor: por eso se envía al final de la fila.
        nuevo = TextToSpeech(contexto.applicationContext) { r -> hilo.post { if (tts === nuevo) prepara(r) } }
        tts = nuevo
    }

    private fun prepara(resultado: Int) {
        val t = tts ?: return
        if (resultado != TextToSpeech.SUCCESS) { estado = Estado.SIN_MOTOR; alCambiar(); return }
        t.setAudioAttributes(AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) = avisa(id)
            @Deprecated("Android antiguo") override fun onError(id: String?) = avisa(id)
            override fun onError(id: String?, codigo: Int) = avisa(id)
            override fun onStop(id: String?, interrumpido: Boolean) = avisa(id)
        })
        voces = busca(t)
        val hay = voces.isNotEmpty() || t.setLanguage(Locale("es", "US")) >= TextToSpeech.LANG_AVAILABLE ||
            t.setLanguage(Locale("es", "ES")) >= TextToSpeech.LANG_AVAILABLE
        estado = if (hay) Estado.LISTO else Estado.SIN_ESPANOL
        alCambiar()
    }

    private fun busca(t: TextToSpeech): List<Voice> {
        val todas = try { t.voices?.filterNotNull() } catch (_: Exception) { null } ?: return emptyList()
        val espanol = todas.filter {
            it.locale.language in setOf("es", "spa") &&
                TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in (it.features ?: emptySet<String>())
        }
        val sinRed = espanol.filter { !it.isNetworkConnectionRequired }.ifEmpty { espanol }
        val propias = sinRed.filter { !it.name.endsWith("-language") }.ifEmpty { sinRed }
        // Sin compareBy a propósito: con algunas herramientas de compilación hace que Android cierre la app.
        return propias.sortedWith(object : Comparator<Voice> {
            override fun compare(a: Voice, b: Voice): Int {
                val d = lugar(a) - lugar(b)
                return if (d != 0) d else a.name.compareTo(b.name)
            }
            private fun lugar(v: Voice): Int { val i = PAISES.indexOf(pais(v)); return if (i < 0) 99 else i }
        })
    }

    private fun pais(v: Voice): String = when (val p = v.locale.country.uppercase()) {
        "USA" -> "US"; "MEX" -> "MX"; "ESP" -> "ES"; "PER" -> "PE"; else -> p
    }

    fun nombre(v: Voice): String {
        val misma = voces.filter { pais(it) == pais(v) }
        val lugar = when (pais(v)) {
            "PE" -> "Perú"; "US" -> "Latino"; "MX" -> "México"; "419" -> "Latinoamérica"; "ES" -> "España"
            "" -> "Español"; else -> Locale("es", pais(v)).getDisplayCountry(Locale("es")).ifEmpty { "Español" }
        }
        return "$lugar ${misma.indexOf(v) + 1}"
    }

    fun enUso(): List<Voice> { val a = ajustes.vocesApagadas; return voces.filter { it.name !in a }.ifEmpty { voces } }

    /** Dice el texto. Al terminar llama a alCambiar, y ahí sigue la cola. */
    fun di(texto: String, usuario: String, fija: Voice?, e: Emocion = Emocion.NEUTRA, grado: Double = 0.0) {
        val t = tts ?: return
        val usa = enUso()
        val voz = fija ?: when {
            usa.isEmpty() -> null
            ajustes.vozPorPersona -> usa[Reparto.numero(usuario, usa.size)]
            else -> usa[0]
        }
        if (voz != null) t.voice = voz
        t.setPitch((if (ajustes.vozPorPersona && fija == null) TONOS[Reparto.numero("tono$usuario", TONOS.size)] else 1f) * Math.pow(2.0, e.tono * grado / 12).toFloat())
        t.setSpeechRate(ajustes.velocidad / 100f * (1 + (e.ritmo - 1) * grado).toFloat())
        val id = "t${++numero}"
        actual = id
        val b = Bundle()
        b.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, ajustes.volumen / 100f)
        // Si el motor de voz se cerró, se vuelve a abrir y se sigue con lo que quede en la cola.
        if (t.speak(texto, TextToSpeech.QUEUE_FLUSH, b, id) != TextToSpeech.SUCCESS) { abre(); return }
        hilo.removeCallbacks(seTrabo)
        hilo.postDelayed(seTrabo, 45_000)
    }

    fun salta() { if (actual != null) { tts?.stop(); termino(actual) } }

    fun calla() { actual = null; hilo.removeCallbacks(seTrabo); tts?.stop() }

    private fun avisa(id: String?) { hilo.post { termino(id) } }

    private fun termino(id: String?) {
        if (id == null || id != actual) return
        actual = null
        hilo.removeCallbacks(seTrabo)
        alCambiar()
    }

    private companion object {
        val PAISES = listOf("PE", "US", "MX", "419", "CO", "AR", "CL", "ES", "")
        val TONOS = floatArrayOf(1f, 0.86f, 1.16f, 0.94f, 1.08f)
    }
}
