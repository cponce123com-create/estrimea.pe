package pe.botonera.live.chat

import android.content.Context
import android.content.SharedPreferences

/** Todo lo que la app recuerda. Se guarda solo en el celular. */
class Ajustes(c: Context) {
    private val p: SharedPreferences = c.applicationContext.getSharedPreferences("lector_chat", Context.MODE_PRIVATE)

    init {
        // Lo que quedó de las voces por internet, que ya no existen. Incluye la llave.
        val viejas = p.all.keys.filter { it.startsWith("nube") || it == "retos" || it == "ruleta_desde" || it == "naturales_apagadas" || it == "voz_informe" }
        if (viejas.isNotEmpty()) p.edit().apply { for (k in viejas) remove(k) }.apply()
    }

    var usuario: String get() = txt("usuario", ""); set(v) = pon("usuario", v)
    var llave: String get() = txt("llave", ""); set(v) = pon("llave", v)

    /** Sala del último live, para pedir los regalos de tu región. */
    var ultimaSala: String get() = txt("sala", ""); set(v) = pon("sala", v)
    var regalosAl: Long get() = p.getLong("regalos_al", 0); set(v) = p.edit().putLong("regalos_al", v).apply()

    /** Los regalos que ya llegaron en tus lives. */
    var regalosVistos: Set<String> get() = grupo("regalos_vistos"); set(v) = pon("regalos_vistos", v)
    /** Los tipos de live que usas, el último primero. */
    val tiposUsados: List<TipoLive> get() = txt("tipos_usados", "").split(',').mapNotNull { n -> n.toIntOrNull()?.let { x -> TipoLive.values().firstOrNull { it.numero == x } } }
    fun usaTipo(t: TipoLive) = pon("tipos_usados", (listOf(t) + tiposUsados.filter { it != t }).joinToString(",") { "${it.numero}" })

    var vozNatural: Boolean get() = p.getBoolean("natural", true); set(v) = pon("natural", v)
    /** Números de las voces naturales apagadas. */
    var naturalesApagadas: Set<String> get() = grupo("voz_fuera"); set(v) = pon("voz_fuera", v)
    /** Queda encendido si la app se cierra mientras carga las voces naturales. Se guarda al instante. */
    var cargandoVoces: Boolean
        get() = p.getBoolean("cargando_voces", false)
        set(v) { p.edit().putBoolean("cargando_voces", v).commit() }
    var vozPorPersona: Boolean get() = p.getBoolean("voz_persona", true); set(v) = pon("voz_persona", v)
    var velocidad: Int get() = p.getInt("velocidad", 105); set(v) = pon("velocidad", v)
    var volumen: Int get() = p.getInt("volumen", 100); set(v) = pon("volumen", v)
    /** Voces que el usuario apagó. Las nuevas entran encendidas. */
    var vocesApagadas: Set<String> get() = grupo("voces_apagadas"); set(v) = pon("voces_apagadas", v)

    /** El celular no dejó abrir la app desde la ventana flotante. */
    var noAbre: Boolean get() = p.getBoolean("no_abre", false); set(v) = pon("no_abre", v)
    var callaLlamadas: Boolean get() = p.getBoolean("calla_llamadas", true); set(v) = pon("calla_llamadas", v)

    /** Cuenta que se está leyendo, o vacío. Se guarda al instante: sirve para saber si el celular cerró la app. */
    var leyendoA: String get() = txt("leyendo_a", ""); set(v) { p.edit().putString("leyendo_a", v).commit() }
    var leyendoDesde: Long get() = p.getLong("leyendo_desde", 0); set(v) = p.edit().putLong("leyendo_desde", v).apply()
    var retomoAl: Long get() = p.getLong("retomo_al", 0); set(v) { p.edit().putLong("retomo_al", v).commit() }
    /** El celular cortó una lectura y falta avisarlo. */
    var corte: Boolean get() = p.getBoolean("corte", false); set(v) = pon("corte", v)
    /** Ya no quiere ver el consejo de batería. */
    var sinConsejo: Boolean get() = p.getBoolean("sin_consejo", false); set(v) = pon("sin_consejo", v)

    /** Dónde se dejó la burbuja. La altura va en milésimas de la pantalla; -1 si nunca se movió. */
    var burbujaIzquierda: Boolean get() = p.getBoolean("burbuja_izq", false); set(v) = pon("burbuja_izq", v)
    var burbujaAltura: Int get() = p.getInt("burbuja_alt", -1); set(v) = pon("burbuja_alt", v)
    /** Aclarar la burbuja mientras no se usa. */
    var atenuar: Boolean get() = p.getBoolean("atenuar", true); set(v) = pon("atenuar", v)
    /** Cuántas veces se mostró la pista de la ventana flotante. */
    var pistas: Int get() = p.getInt("pistas", 0); set(v) = pon("pistas", v)

    var decirNombre: Boolean get() = p.getBoolean("nombre", true); set(v) = pon("nombre", v)
    var soloConSigno: Boolean get() = p.getBoolean("signo", false); set(v) = pon("signo", v)
    var regalos: Boolean get() = p.getBoolean("regalos", true); set(v) = pon("regalos", v)
    var seguidores: Boolean get() = p.getBoolean("seguidores", true); set(v) = pon("seguidores", v)
    // La clave cambió de nombre en la 0.9 para que todos empiecen con el saludo apagado.
    var entradas: Boolean get() = p.getBoolean("saluda_entrada", false); set(v) = pon("saluda_entrada", v)
    /** Usar los audios de regalos que ya trae la app. */
    var deFabrica: Boolean get() = p.getBoolean("de_fabrica", true); set(v) = pon("de_fabrica", v)
    /** Los efectos que la app propone para las batallas y los juegos. */
    var efectos: Boolean get() = p.getBoolean("efectos", true); set(v) = pon("efectos", v)
    var maximo: Int get() = p.getInt("maximo", 120); set(v) = pon("maximo", v)
    var cola: Int get() = p.getInt("cola", 5); set(v) = pon("cola", v)
    var groserias: String get() = txt("groserias", GROSERIAS); set(v) = pon("groserias", v)
    var silenciados: Set<String> get() = grupo("silenciados"); set(v) = pon("silenciados", v)

    /** Los informes hablados salen solos únicamente si se pide: el público también los oye. */
    var informes: Boolean get() = p.getBoolean("informes_solos", false); set(v) = pon("informes_solos", v)
    /** Decir en voz alta cuántas monedas y regalos van, y quién regala más. */
    var vozMonedas: Boolean get() = p.getBoolean("voz_monedas", false); set(v) = pon("voz_monedas", v)

    // ---------- Tipo de live ----------
    var tipoLive: TipoLive get() = TipoLive.de(p.getInt("tipo_live", 0)); set(v) = pon("tipo_live", v.numero)
    /** Los minutos de cada cronómetro se guardan aparte para cada tipo de live. */
    fun minutos(r: Reloj, t: TipoLive = tipoLive): Int = p.getInt("t${t.numero}_${r.clave}", r.defecto(t)).let { if (it in 1 until r.minimo) r.minimo else it }
    fun ponMinutos(r: Reloj, t: TipoLive, v: Int) = pon("t${t.numero}_${r.clave}", v)
    /** Textos y números de los tipos de live, con lo que traen al principio. */
    fun textoLive(k: String): String = txt(k, TEXTOS[k].orEmpty())
    fun ponTextoLive(k: String, v: String) = pon(k, v)
    fun numeroLive(k: String): Int = p.getInt(k, NUMEROS[k]?.first ?: 0)
    fun ponNumeroLive(k: String, v: Int) = pon(k, v.coerceIn(NUMEROS.getValue(k).second))
    /** Desde cuántas monedas suena cada botón de la botonera. */
    var montos: List<Int> get() = txt("montos", "").split(',').mapNotNull { it.toIntOrNull() }; set(v) = pon("montos", v.joinToString(","))
    /** Lo del modo Venta. */
    fun texto(k: String): String = txt(k, "")
    fun ponTexto(k: String, v: String) = pon(k, v)
    var rubro: Int get() = p.getInt("rubro", -1); set(v) = pon("rubro", v)
    var ofertaId: Int get() = p.getInt("oferta_id", 0); set(v) = pon("oferta_id", v)
    var ofertaPrecio: Int get() = p.getInt("oferta_precio", 0); set(v) = pon("oferta_precio", v)
    var ofertaMin: Int get() = p.getInt("oferta_min", 5); set(v) = pon("oferta_min", v)
    var responde: Boolean get() = p.getBoolean("responde", true); set(v) = pon("responde", v)
    var cadaMin: Int get() = p.getInt("cada_min", 10); set(v) = pon("cada_min", v)
    var logros: Boolean get() = p.getBoolean("logros", true); set(v) = pon("logros", v)
    /** Cómo te llama la app en los informes. Vacío: tu usuario. */
    var apodo: String get() = txt("apodo", ""); set(v) = pon("apodo", v)
    /** El nombre que la última cuenta muestra en TikTok, para llamarla así si no escribió otro. */
    fun nombreDe(quien: String): String = txt("nombre_cuenta", "").split('\t').let { if (it.size == 2 && it[0].equals(quien, true)) it[1] else "" }
    fun anotaNombre(quien: String, nombre: String) { if (nombre.isNotEmpty()) pon("nombre_cuenta", quien.replace('\t', ' ') + "\t" + nombre.replace('\t', ' ').take(60)) }
    /** Si nombran a quien transmite, cómo se le dice; si es otra persona, null. */
    var alMencionar: (String) -> String? = { null }
    var vozInforme: Int get() = p.getInt("voz_app", 0); set(v) = pon("voz_app", v)
    /** Partes del informe que se apagaron. */
    var informeSin: Set<String> get() = grupo("informe_sin"); set(v) = pon("informe_sin", v)
    /** Cien Rosas seguidas cuentan como un regalo de cien monedas para los audios por precio. */
    var sumaRachas: Boolean get() = p.getBoolean("suma_rachas", false); set(v) = pon("suma_rachas", v)

    /** Cuánto se nota el ánimo en la voz: 0 nada, 1 normal, 2 mucho. */
    var expresion: Int get() = p.getInt("expresion", 1); set(v) = pon("expresion", v)
    val gradoEmocion: Double get() = when (expresion) { 0 -> 0.0; 1 -> 1.0; else -> 1.6 }

    /** Nombres de los potenciadores: los de esta persona, los del panel y cuándo salió cada uno. */
    var potenciadores: String get() = txt("potenciadores", ""); set(v) = pon("potenciadores", v)
    var potVistos: String get() = txt("pot_vistos", ""); set(v) = pon("pot_vistos", v)

    var filtroFuerte: Boolean get() = p.getBoolean("filtro_fuerte", true); set(v) = pon("filtro_fuerte", v)

    // ---------- Batallas ----------
    var narra: Boolean get() = p.getBoolean("narra", true); set(v) = pon("narra", v)
    var rectaFinal: Boolean get() = p.getBoolean("recta_final", true); set(v) = pon("recta_final", v)
    var predice: Boolean get() = p.getBoolean("predice", true); set(v) = pon("predice", v)
    var castiga: Boolean get() = p.getBoolean("castiga", false); set(v) = pon("castiga", v)
    /** De dos a cuatro castigos, uno por línea. */
    var castigos: String get() = txt("castigos", "bailar\ncantar una canción\nhacer diez sentadillas"); set(v) = pon("castigos", v)
    /** Las batallas anteriores, solo en este celular. */
    var batallas: String get() = txt("batallas", ""); set(v) = pon("batallas", v)

    // ---------- Trivia, votación y metas ----------
    /** Cada cuántos minutos sale una pregunta sola; 0 es nunca. */
    var triviaCada: Int get() = p.getInt("trivia_cada", 0); set(v) = pon("trivia_cada", v)
    var preguntas: String get() = txt("preguntas", ""); set(v) = pon("preguntas", v)
    var soloMias: Boolean get() = p.getBoolean("solo_mias", false); set(v) = pon("solo_mias", v)
    /** Preguntas que ya salieron, para no repetirlas. */
    var triviaUsadas: Set<String> get() = grupo("trivia_usadas"); set(v) = pon("trivia_usadas", v)
    var votaPregunta: String get() = txt("vota_pregunta", "¿Qué hacemos ahora?"); set(v) = pon("vota_pregunta", v)
    var votaOpciones: String get() = txt("vota_opciones", "bailar\ncantar"); set(v) = pon("vota_opciones", v)
    var votaSeg: Int get() = p.getInt("vota_seg", 60); set(v) = pon("vota_seg", v)
    fun meta(clave: String): Int = p.getInt("meta_$clave", 0)
    fun ponMeta(clave: String, v: Int) = pon("meta_$clave", v)
    var metaPremio: String get() = txt("meta_premio", ""); set(v) = pon("meta_premio", v)
    var metaSube: Boolean get() = p.getBoolean("meta_sube", true); set(v) = pon("meta_sube", v)

    /** Lo que va en el perfil. La llave y los datos propios de este celular se quedan fuera. */
    fun todo(): Map<String, Any?> = p.all.filterKeys { tipo(it) != null }

    /** Acepta solo ajustes conocidos y del tipo correcto. Tu usuario no cambia si ya tenías uno. */
    fun recibe(m: Map<String, Any>) {
        for ((k, v) in m) {
            if (k == "usuario" && usuario.isNotEmpty()) continue
            when (tipo(k)) {
                'b' -> if (v is Boolean) pon(k, v)
                'i' -> if (v is Int) pon(k, v.coerceIn(LIMITES[k] ?: NUMEROS[k]?.second ?: 0..1000))
                's' -> if (v is String) pon(k, v.take(20_000))
                'g' -> if (v is Set<*>) pon(k, v)
            }
        }
    }

    fun reglas(todo: Boolean = false) = Reglas(decirNombre, soloConSigno && !todo, maximo,
        groserias.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }.toSet() + if (filtroFuerte) Filtro.INSULTOS else emptySet(),
        silenciados, regalos || todo, seguidores || todo, entradas || todo, alMencionar)

    private fun txt(k: String, d: String): String = p.getString(k, d) ?: d
    private fun grupo(k: String): Set<String> = HashSet(p.getStringSet(k, emptySet()) ?: emptySet())
    private fun pon(k: String, v: Any) {
        val e = p.edit()
        when (v) {
            is String -> e.putString(k, v)
            is Boolean -> e.putBoolean(k, v)
            is Int -> e.putInt(k, v)
            is Set<*> -> e.putStringSet(k, v.map { it.toString() }.toHashSet())
        }
        e.apply()
    }

    companion object {
        private val TIPOS = mapOf("usuario" to 's', "natural" to 'b', "voz_fuera" to 'g', "voz_persona" to 'b', "velocidad" to 'i',
            "volumen" to 'i', "voces_apagadas" to 'g', "nombre" to 'b', "signo" to 'b', "regalos" to 'b', "seguidores" to 'b', "saluda_entrada" to 'b', "de_fabrica" to 'b', "efectos" to 'b', "catalogo" to 's', "rubro" to 'i', "oferta_id" to 'i', "oferta_precio" to 'i', "oferta_min" to 'i',
            "maximo" to 'i', "cola" to 'i', "groserias" to 's', "silenciados" to 'g', "informes_solos" to 'b', "voz_monedas" to 'b', "tipo_live" to 'i', "responde" to 'b', "respuestas_mias" to 's', "montos" to 's', "temas_mios" to 's', "cada_min" to 'i', "logros" to 'b',
            "apodo" to 's', "voz_app" to 'i', "informe_sin" to 'g', "suma_rachas" to 'b', "atenuar" to 'b', "calla_llamadas" to 'b',
            "filtro_fuerte" to 'b', "narra" to 'b', "recta_final" to 'b', "predice" to 'b', "castiga" to 'b', "castigos" to 's', "trivia_cada" to 'i', "preguntas" to 's',
            "solo_mias" to 'b', "vota_pregunta" to 's', "vota_opciones" to 's', "vota_seg" to 'i', "meta_seguidores" to 'i', "meta_taps" to 'i', "meta_compartidos" to 'i',
            "meta_publico" to 'i', "meta_premio" to 's', "meta_sube" to 'b', "expresion" to 'i', "potenciadores" to 's')
        /** Lo que traen al principio los textos de los tipos de live. */
        val TEXTOS = mapOf("negocio_nombre" to "", "negocio_vende" to "", "brindis" to "un saludo", "anuncio" to "", "trato" to "", "sorteo_palabra" to "yo", "sorteo_premio" to "",
            "hincha_pais" to "Perú", "hincha_mio" to "", "hincha_rival" to "", "hincha_regalos" to "1 rosa=0\n1 quiéreme=1", "ruta_paradas" to "", "ruta_lugar" to "", "ruta_rumbos" to "izquierda\nderecha\nde frente",
            "ruleta" to "bailar\ncantar una canción\ncontar un chiste\nimitar a un famoso\nsaludar a un desconocido\nhacer diez sentadillas"
)
        val NUMEROS = mapOf("brindis_tope" to (6 to 1..12), "turno_min" to (3 to 1..30), "sorteo_seg" to (60 to 20..300), "sorteo_modo" to (0 to 0..1), "sorteo_min" to (30 to 0..240),
            "rock_min" to (20 to 1..100_000), "rock_max" to (30 to 1..100_000), "rock_volumen" to (80 to 10..100), "rock_lee" to (1 to 0..1), "rock_sola" to (0 to 0..1), "cartel_color" to (0 to 0..4), "cartel_firma" to (1 to 0..1),
            "hincha_gol" to (20 to 1..1000), "hincha_min" to (10 to 1..90), "kara_min" to (10 to 1..100_000), "kara_gratis" to (1 to 0..1), "consulta_min" to (10 to 1..100_000), "ruta_min" to (20 to 1..100_000), "trivia_tema" to (0 to 0..4), "regalos_todos" to (0 to 0..1))
        private val POR_TIPO = Regex("t[0-9]{1,2}_[a-z]{3,12}")

        private fun tipo(k: String): Char? = TIPOS[k] ?: if (k in TEXTOS || (k.startsWith("resp_") && Contesta.TEMAS.any { "resp_${it.clave}" == k })) 's' else if (k in NUMEROS || POR_TIPO.matches(k)) 'i' else null

        private val LIMITES = mapOf("velocidad" to 70..160, "volumen" to 10..100, "maximo" to 40..300, "cola" to 1..20, "cada_min" to 1..60, "voz_app" to 0..7, "rubro" to -1..9, "oferta_id" to 0..100_000, "oferta_precio" to 0..100_000_000, "oferta_min" to 1..60, "trivia_cada" to 0..60, "vota_seg" to 15..300, "expresion" to 0..2,
            "meta_seguidores" to 0..1_000_000, "meta_taps" to 0..100_000_000, "meta_compartidos" to 0..1_000_000, "meta_publico" to 0..1_000_000)

        const val GROSERIAS = "mierda, puta, puto, hijo de puta, concha tu madre, conchatumadre, ctm, csm, chucha, pinga, " +
            "verga, cojudo, cojuda, huevon, huevona, pendejo, pendeja, maricon, cabro, cabron, perra, zorra"
    }
}
