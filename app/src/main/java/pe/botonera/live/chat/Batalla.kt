package pe.botonera.live.chat

/** Lo que TikTok cuenta de una batalla. */
class DatoBatalla(
    val clase: Clase,
    val id: Long,
    /** Hora de TikTok al enviar el dato, para corregir el reloj del celular. */
    val creadoMs: Long = 0,
    /** 0 sin empezar, 1 en curso, 2 terminada, 3 en castigo, 4 castigo terminado; -1 si no lo dice. */
    val estado: Int = -1,
    val accion: Int = 0,
    val inicioMs: Long = 0,
    val finMs: Long = 0,
    val lados: List<Lado> = emptyList(),
    val equipos: List<Equipo> = emptyList(),
    val anfitriones: List<Anfitrion> = emptyList(),
    /** Por cuenta: 0 ganó, 1 perdió, 2 empató. */
    val resultados: Map<Long, Int> = emptyMap(),
    val acabo: Boolean = false,
    val reto: Reto? = null,
    val tarjeta: Tarjeta? = null
) {
    enum class Clase { BATALLA, MARCADOR, RETO, TARJETA, CASTIGO }
    class Apoyo(val id: Long, val nombre: String, val puntos: Long)
    class Lado(val quien: Long, val puntos: Long, val apoyos: List<Apoyo>)
    class Equipo(val miembros: Set<Long>, val puntos: Long, val apoyos: List<Apoyo>, val resultado: Int = -1)
    class Anfitrion(val id: Long, val usuario: String, val nombre: String)
    /** [paso]: 0 empieza, 1 avanza, 2 se cumplió o no, 3 premio. */
    class Reto(val paso: Int, val veces: Int, val duraS: Long, val resultado: Int)
    /** [tipo]: los números de [Potenciadores.TIPOS]. */
    class Tarjeta(val tipo: Int, val veces: Int, val duraS: Long, val quien: Long, val nombre: String)

    companion object {
        const val ABRE = 4
        const val TERMINA = 5
        const val CORTA = 6

        /** Convierte un mensaje de batalla, o null si no es de los que interesan. */
        fun lee(metodo: String, p: Proto): DatoBatalla? = when (metodo) {
            "WebcastLinkMicBattle" -> batalla(p)
            "WebcastLinkMicArmies" -> marcador(p)
            "WebcastLinkmicBattleTaskMessage" -> reto(p)
            "WebcastLinkMicBattleItemCard" -> tarjeta(p)
            "WebcastLinkMicBattlePunishFinish" -> castigo(p)
            else -> null
        }

        private class Marco { var estado = -1; var inicio = 0L; var fin = 0L; var hay = false }

        private fun hora(p: Proto): Long { var h = 0L; while (p.sigue()) if (p.campo == 4) h = p.numero() else p.salta(); return ms(h) }

        /** Algunas horas llegan en segundos y otras en milisegundos. */
        private fun ms(h: Long): Long = if (h in 1..99_999_999_999L) h * 1000 else h

        private fun marco(p: Proto, m: Marco) {
            var dura = 0L; var extra = 0L; var fin = 0L
            m.hay = true
            // En protobuf, un número que vale 0 no viaja: si no viene el estado, no ha empezado.
            m.estado = 0
            while (p.sigue()) when (p.campo) {
                2 -> m.inicio = ms(p.numero()); 3 -> dura = p.numero(); 5 -> m.estado = p.numero().toInt()
                9 -> extra = p.numero(); 10 -> fin = ms(p.numero()); else -> p.salta()
            }
            m.fin = if (fin > 0) fin else if (m.inicio > 0 && dura > 0) m.inicio + (dura + extra) * 1000 else 0
        }

        private fun apoyo(p: Proto): Apoyo {
            var id = 0L; var n = 0L; var nombre = ""
            while (p.sigue()) when (p.campo) { 1 -> id = p.numero(); 2 -> n = p.numero(); 3 -> nombre = p.texto(); else -> p.salta() }
            return Apoyo(id, nombre, n)
        }

        private fun lado(quien: Long, p: Proto): Lado {
            var n = 0L; var suyo = quien; val a = ArrayList<Apoyo>()
            while (p.sigue()) when (p.campo) { 1 -> a.add(apoyo(p.mensaje())); 2 -> n = p.numero(); 3 -> p.texto().toLongOrNull()?.let { if (suyo == 0L) suyo = it }; else -> p.salta() }
            return Lado(suyo, n, a)
        }

        /** Un par clave y valor, que es como viajan los marcadores de cada cuenta. */
        private fun par(p: Proto): Lado {
            var k = 0L; var l: Lado? = null
            while (p.sigue()) when (p.campo) { 1 -> k = p.numero(); 2 -> l = lado(k, p.mensaje()); else -> p.salta() }
            return l?.let { if (it.quien == 0L) Lado(k, it.puntos, it.apoyos) else it } ?: Lado(k, 0, emptyList())
        }

        private fun equipo(p: Proto): Equipo {
            val quienes = HashSet<Long>(); var n = 0L; val a = ArrayList<Apoyo>()
            while (p.sigue()) when (p.campo) {
                2 -> { val u = p.mensaje(); while (u.sigue()) if (u.campo == 1) quienes.add(u.numero()) else u.salta() }
                3 -> n = p.numero()
                4 -> a.addAll(lado(0, p.mensaje()).apoyos)
                else -> p.salta()
            }
            return Equipo(quienes, n, a)
        }

        private fun equipoFinal(p: Proto): Equipo {
            val quienes = HashSet<Long>(); var r = 0; var n = 0L
            while (p.sigue()) when (p.campo) {
                2 -> { val u = p.mensaje(); while (u.sigue()) if (u.campo == 1) quienes.add(u.numero()) else u.salta() }
                3 -> r = p.numero().toInt(); 4 -> n = p.numero(); else -> p.salta()
            }
            return Equipo(quienes, n, emptyList(), r)
        }

        private fun persona(p: Proto): Anfitrion {
            var id = 0L; var nombre = ""; var usuario = ""
            while (p.sigue()) when (p.campo) { 1 -> id = p.numero(); 2 -> nombre = p.texto(); 4 -> usuario = p.texto(); else -> p.salta() }
            return Anfitrion(id, usuario, nombre)
        }

        private fun ficha(p: Proto): Anfitrion? { var a: Anfitrion? = null; while (p.sigue()) if (p.campo == 1) a = persona(p.mensaje()) else p.salta(); return a }

        private fun batalla(p: Proto): DatoBatalla {
            var id = 0L; var creado = 0L; val m = Marco(); var accion = 0
            val lados = ArrayList<Lado>(); val gente = ArrayList<Anfitrion>(); val res = HashMap<Long, Int>()
            var equipos: List<Equipo> = emptyList(); val finales = ArrayList<Equipo>()
            while (p.sigue()) when (p.campo) {
                1 -> creado = hora(p.mensaje())
                2 -> id = p.numero()
                3 -> marco(p.mensaje(), m)
                4 -> accion = p.numero().toInt()
                5 -> { val e = p.mensaje(); var k = 0L; var r = 0
                    while (e.sigue()) when (e.campo) { 1 -> k = e.numero()
                        2 -> { val b = e.mensaje(); while (b.sigue()) when (b.campo) { 1 -> { val u = b.numero(); if (k == 0L) k = u }; 2 -> r = b.numero().toInt(); else -> b.salta() } }
                        else -> e.salta() }
                    if (k != 0L) res[k] = r }
                9 -> lados.add(par(p.mensaje()))
                10 -> { val e = p.mensaje(); while (e.sigue()) if (e.campo == 2) ficha(e.mensaje())?.let { gente.add(it) } else e.salta() }
                17 -> finales.add(equipoFinal(p.mensaje()))
                18 -> equipos = equipos + equipo(p.mensaje())
                else -> p.salta()
            }
            for (f in finales) for (u in f.miembros) res[u] = f.resultado
            return DatoBatalla(Clase.BATALLA, id, creado, if (m.hay) m.estado else -1, accion, m.inicio, m.fin, lados, equipos, gente, res)
        }

        private fun marcador(p: Proto): DatoBatalla {
            var id = 0L; var creado = 0L; val m = Marco(); var razon = 0
            val lados = ArrayList<Lado>(); val equipos = ArrayList<Equipo>()
            while (p.sigue()) when (p.campo) {
                1 -> creado = hora(p.mensaje()); 2 -> id = p.numero(); 3 -> lados.add(par(p.mensaje()))
                7 -> razon = p.numero().toInt(); 14 -> equipos.add(equipo(p.mensaje())); 18 -> marco(p.mensaje(), m); else -> p.salta()
            }
            return DatoBatalla(Clase.MARCADOR, id, creado, if (m.hay) m.estado else -1, 0, m.inicio, m.fin, lados, equipos, acabo = razon == 2)
        }

        private fun reto(p: Proto): DatoBatalla {
            var id = 0L; var creado = 0L; var paso = 0; var veces = 0; var dura = 0L; var resultado = 0
            while (p.sigue()) when (p.campo) {
                1 -> creado = hora(p.mensaje()); 2 -> paso = p.numero().toInt(); 20 -> id = p.numero()
                3 -> { val s = p.mensaje(); while (s.sigue()) if (s.campo == 1) { val c = s.mensaje()
                    while (c.sigue()) if (c.campo == 4) { val r = c.mensaje()
                        while (r.sigue()) when (r.campo) { 2 -> dura = r.numero(); 3 -> veces = r.numero().toInt(); else -> r.salta() } } else c.salta() } else s.salta() }
                5 -> { val s = p.mensaje(); while (s.sigue()) if (s.campo == 1) resultado = s.numero().toInt() else s.salta() }
                6 -> { val s = p.mensaje(); while (s.sigue()) if (s.campo == 2) resultado = s.numero().toInt() else s.salta() }
                else -> p.salta()
            }
            return DatoBatalla(Clase.RETO, id, creado, reto = Reto(paso, veces, dura, resultado))
        }

        private fun tarjeta(p: Proto): DatoBatalla? {
            var id = 0L; var creado = 0L; var tipo = 0; var veces = 0; var dura = 0L; var quien = 0L; var nombre = ""
            while (p.sigue()) when (p.campo) {
                1 -> creado = hora(p.mensaje()); 2 -> id = p.numero(); 3 -> tipo = p.numero().toInt()
                5, 6, 8, 9, 10, 11, 13, 14, 15 -> { val c = p.campo; val u = p.mensaje()
                    while (u.sigue()) when (u.campo) {
                        1 -> { val i = u.mensaje(); while (i.sigue()) when (i.campo) {
                            1 -> if (c == 15) { val k = i.mensaje(); while (k.sigue()) if (k.campo == 4) ficha(k.mensaje())?.let { nombre = it.nombre } else k.salta() } else i.salta()
                            3 -> if (c == 15) veces = i.numero().toInt() else i.salta()
                            4 -> if (c == 15) i.salta() else ficha(i.mensaje())?.let { nombre = it.nombre }
                            5 -> if (c == 5) dura = i.numero() else i.salta()
                            8 -> if (c == 5) veces = i.numero().toInt() else i.salta()
                            9 -> if (c == 8) dura = i.numero() else i.salta()
                            else -> i.salta() } }
                        2 -> quien = u.numero()
                        else -> u.salta() } }
                else -> p.salta()
            }
            return if (Potenciadores.tipo(tipo) != null) DatoBatalla(Clase.TARJETA, id, creado, tarjeta = Tarjeta(tipo, veces, dura, quien, nombre)) else null
        }

        private fun castigo(p: Proto): DatoBatalla {
            var id = 0L; var creado = 0L
            while (p.sigue()) when (p.campo) { 1 -> creado = hora(p.mensaje()); 5 -> id = p.numero(); else -> p.salta() }
            return DatoBatalla(Clase.CASTIGO, id, creado)
        }
    }
}

/** Algo que la app va a decir, con el sonido que lo acompaña. */
/** [resto] es lo que cambia cada vez, como nombres y puntos: se dice después cuando la frase fija ya la grabó la persona. */
/** [aSuTurno]: el efecto espera a que toque decir la frase, para cuando van varias seguidas. */
class Dicho(val texto: String, val sonido: Long = 0, val que: Que = Que.NADA, val resto: String = "", val aSuTurno: Boolean = false) { enum class Que { NADA, EMPIEZA, TERMINA } }

/** Cómo acabó una batalla. [gano]: 1 ganamos, 0 empate, -1 perdimos. */
class FinBatalla(val rival: String, val rivalUsuario: String, val gano: Int, val nuestros: Long, val suyos: Long)

/** Sigue una batalla y decide qué contar y cuándo. No depende de Android. */
class Narrador(
    private val cuenta: () -> String,
    /** Número de la cuenta que transmite, o 0 si no se sabe. */
    private val numero: () -> Long,
    private val decir: (nombre: String, usuario: String) -> String,
    private val potenciadores: Potenciadores = Potenciadores({ "" }, {}),
    /** Cómo quiere que le digan quien transmite, si lo escribió. */
    private val apodo: () -> String = { "" },
    /** Batallas anteriores contra alguien: ganadas y perdidas. */
    private val antes: (usuario: String) -> Pair<Int, Int> = { 0 to 0 }
) {
    private var id = 0L
    private var ultima = 0L
    var activa = false; private set
    var nuestros = 0L; private set
    var suyos = 0L; private set
    var rival = ""; private set
    private var rivalUsuario = ""
    private var rivales = 1
    private var yo = 0L
    private var desfase = 0L
    private var finMs = 0L
    private var empezoMs = 0L
    private val gente = HashMap<Long, DatoBatalla.Anfitrion>()
    private var apoyos: List<DatoBatalla.Apoyo> = emptyList()
    /** Lo que ha puesto cada persona en todas las batallas de este live. */
    private val guerreros = HashMap<Long, Pair<String, Long>>()
    private var lider = 0
    private var liderAl = 0L
    private var dichoAl = 0L
    private var figura = 0L
    private var figuraAl = 0L
    private var golpeAl = 0L
    private val marcas = HashSet<Int>()
    private var van = 0
    private var racha = 0
    private var cuantas = 0
    var fin: FinBatalla? = null; private set

    /** Milisegundos que faltan, o -1 si no se sabe. */
    fun queda(ahora: Long): Long = if (!activa || finMs == 0L) -1 else maxOf(0, finMs - ahora - desfase)

    fun recta(ahora: Long): Boolean { val q = queda(ahora); return q in 0..30_000 }

    /** Para la pantalla: «Ganando 1 200 a 900 · 2:31». */
    fun marcador(ahora: Long): String {
        if (!activa) return ""
        val q = queda(ahora)
        val t = if (q >= 0) " · %d:%02d".format(q / 60_000, q / 1000 % 60) else ""
        return (if (nuestros > suyos) "Ganando" else if (nuestros < suyos) "Perdiendo" else "Empate") + " ${Numeros.cifra(nuestros)} a ${Numeros.cifra(suyos)}$t"
    }

    fun comoVa(ahora: Long): String {
        val q = queda(ahora)
        val t = if (q >= 60_000) " " + quedan(Numeros.tiempo(q)) else if (q >= 0) " Queda menos de un minuto." else ""
        return tanteo() + t + (apoyos.firstOrNull()?.let { " Quien más aporta es ${nombre(it)}." } ?: "")
    }

    private fun nombre(a: DatoBatalla.Apoyo) = decir(a.nombre, a.id.toString())
    private fun puntos(n: Long) = Numeros.cosa(n, "punto", "puntos", false)
    private fun quedan(t: String) = (if (t.startsWith("un ")) "Queda " else "Quedan ") + t + "."
    private fun rivalDicho() = rival.ifEmpty { if (rivales > 1) "los rivales" else "el rival" }

    private fun tanteo(): String = when {
        nuestros == 0L && suyos == 0L -> "Todavía no hay puntos."
        nuestros > suyos -> "Vamos ganando ${Numeros.solo(nuestros)} contra ${Numeros.solo(suyos)}."
        nuestros < suyos -> "Vamos perdiendo ${Numeros.solo(nuestros)} contra ${Numeros.solo(suyos)}. Faltan ${puntos(suyos - nuestros)} para alcanzarlos."
        else -> "Vamos empatados en ${Numeros.solo(nuestros)}."
    }

    fun llega(d: DatoBatalla, ahora: Long): List<Dicho> {
        if (d.creadoMs > 0) { val x = d.creadoMs - ahora; desfase = if (x in -4000..4000) 0 else x }
        for (a in d.anfitriones) if (a.id != 0L) gente[a.id] = a
        return when (d.clase) {
            DatoBatalla.Clase.BATALLA, DatoBatalla.Clase.MARCADOR -> marcha(d, ahora)
            DatoBatalla.Clase.RETO -> if (activa) reto(d.reto!!).also { if (it.isNotEmpty()) dichoAl = ahora } else emptyList()
            DatoBatalla.Clase.TARJETA -> if (activa) tarjeta(d.tarjeta!!).also { dichoAl = ahora } else emptyList()
            DatoBatalla.Clase.CASTIGO -> emptyList()
        }
    }

    private fun marcha(d: DatoBatalla, ahora: Long): List<Dicho> {
        if (d.id == 0L || d.id == ultima) return emptyList()
        val acabo = d.accion == DatoBatalla.TERMINA || d.accion == DatoBatalla.CORTA || d.estado >= 2 || d.acabo
        val quien = numero().takeIf { it != 0L } ?: gente.values.firstOrNull { it.usuario.equals(cuenta(), true) }?.id ?: yo
        if (d.id != id) {
            // Una invitación todavía no es una batalla.
            val abre = d.accion == DatoBatalla.ABRE || d.estado == 1 || (d.clase == DatoBatalla.Clase.MARCADOR && d.estado == -1)
            if (acabo || !abre || quien == 0L || (d.finMs > 0 && d.finMs < ahora + desfase)) return emptyList()
            if (d.lados.isNotEmpty() && d.equipos.isEmpty() && d.lados.none { it.quien == quien }) return emptyList()
            if (d.anfitriones.isNotEmpty() && d.anfitriones.none { it.id == quien }) return emptyList()
            yo = quien
            return listOf(empieza(d, ahora))
        }
        if (!activa) return emptyList()
        if (d.finMs > 0) finMs = d.finMs
        val nuevos = anota(d)
        if (acabo) return listOf(termina(d, ahora, d.accion == DatoBatalla.CORTA))
        return cuenta(nuevos, ahora)
    }

    /** Actualiza el marcador. Devuelve cuánto sumó cada apoyo nuestro desde la última vez. */
    private fun anota(d: DatoBatalla): Map<Long, Long> {
        val eq = d.equipos.firstOrNull { yo in it.miembros }
        val previos = apoyos.associate { it.id to it.puntos }
        if (eq != null) {
            nuestros = eq.puntos
            suyos = d.equipos.filter { it !== eq }.maxOfOrNull { it.puntos } ?: suyos
            rivales = 2
            if (eq.apoyos.isNotEmpty()) apoyos = eq.apoyos.sortedByDescending { it.puntos }
        } else if (d.lados.isNotEmpty()) {
            d.lados.firstOrNull { it.quien == yo }?.let { m -> nuestros = m.puntos; if (m.apoyos.isNotEmpty()) apoyos = m.apoyos.sortedByDescending { it.puntos } }
            val otros = d.lados.filter { it.quien != yo }
            if (otros.isNotEmpty()) {
                val mejor = otros.maxByOrNull { it.puntos }!!
                suyos = mejor.puntos; rivales = otros.size
                gente[mejor.quien]?.let { bautiza(it) }
            }
        }
        return apoyos.associate { it.id to it.puntos - (previos[it.id] ?: 0) }.filterValues { it > 0 }
    }

    private fun bautiza(a: DatoBatalla.Anfitrion) { rival = decir(a.nombre, a.usuario); rivalUsuario = a.usuario }

    private fun empieza(d: DatoBatalla, ahora: Long): Dicho {
        id = d.id; activa = true; cuantas++
        nuestros = 0; suyos = 0; rival = ""; rivalUsuario = ""; rivales = 1; apoyos = emptyList(); lider = 0; figura = 0; fin = null
        marcas.clear(); finMs = d.finMs; empezoMs = ahora; dichoAl = ahora; liderAl = ahora; figuraAl = ahora; golpeAl = 0
        val otros = gente.values.filter { it.id != yo && (d.anfitriones.isEmpty() || d.anfitriones.any { x -> x.id == it.id }) }
        if (d.anfitriones.isNotEmpty() && otros.isNotEmpty()) { rivales = otros.size; bautiza(otros.first()) }
        anota(d)
        lider = signo()
        val tarde = d.inicioMs > 0 && ahora + desfase - d.inicioMs > 25_000 || (d.inicioMs == 0L && nuestros + suyos > 0)
        val q = queda(ahora)
        val tiempo = if (q >= 55_000) Numeros.tiempo(q + 5_000) else ""
        val contra = if (d.equipos.isNotEmpty()) " por equipos" else if (rivales > 1) " contra ${Numeros.cosa(rivales.toLong(), "rival", "rivales", false)}" else if (rival.isNotEmpty()) " contra $rival" else ""
        if (tarde) return Dicho("Estamos en batalla$contra. ${tanteo()}" + (if (tiempo.isNotEmpty()) " " + quedan(tiempo) else ""), 0, Dicho.Que.NADA)
        val (g, p) = if (rivales == 1 && rivalUsuario.isNotEmpty()) antes(rivalUsuario) else 0 to 0
        val historia = when {
            g == 0 && p == 0 -> ""
            p == 0 -> " Ya le ganamos ${Numeros.cosa(g.toLong(), "vez", "veces", true)}."
            g == 0 -> " Nos debe la revancha: nos ganó ${Numeros.cosa(p.toLong(), "vez", "veces", true)}."
            else -> " Hasta hoy, le ganamos ${Numeros.cosa(g.toLong(), "vez", "veces", true)} y nos ganó ${Numeros.antes(p.toLong(), true)}."
        }
        return Dicho("¡Empieza la batalla$contra!" + (if (tiempo.isNotEmpty()) " Tenemos $tiempo." else "") + historia + " ¡Todos a dar taps!", INICIO, Dicho.Que.EMPIEZA,
            (if (contra.isNotEmpty()) "Nos toca$contra." else "") + (if (tiempo.isNotEmpty()) " Tenemos $tiempo." else "") + historia)
    }

    private fun signo() = nuestros.compareTo(suyos).coerceIn(-1, 1)

    private fun cuenta(nuevos: Map<Long, Long>, ahora: Long): List<Dicho> {
        val s = signo()
        val q = queda(ahora)
        // Cambio de líder, sin repetirlo si se pasan una y otra vez.
        if (s != 0 && s != lider && ahora - liderAl > 9_000) {
            val primera = lider == 0 && nuestros + suyos < 200
            lider = s; liderAl = ahora
            if (!primera) return listOf(if (s > 0) ya(ahora, listOf("¡Pasamos adelante!", "¡Les dimos la vuelta!", "¡Arriba nosotros!")[van++ % 3] + " Vamos ${Numeros.solo(nuestros)} contra ${Numeros.solo(suyos)}.", ADELANTE, "Vamos ${Numeros.solo(nuestros)} contra ${Numeros.solo(suyos)}."
                ) else ya(ahora, listOf("¡Nos pasaron!", "¡Atención, vamos abajo!", "¡Tomaron la delantera!")[van++ % 3] + " Faltan ${puntos(suyos - nuestros)} para alcanzarlos. ¡Taps, taps!", ATRAS, "Faltan ${puntos(suyos - nuestros)} para alcanzarlos."))
        }
        // Un aporte grande de una sola persona.
        val golpe = nuevos.maxByOrNull { it.value }
        if (golpe != null && golpe.value >= maxOf(300L, (nuestros + suyos) / 5) && ahora - golpeAl > 12_000) {
            golpeAl = ahora
            val a = apoyos.first { it.id == golpe.key }
            figura = apoyos.first().id; figuraAl = ahora
            return listOf(ya(ahora, "¡Qué golpe de ${nombre(a)}! Sumó ${puntos(golpe.value)}. " + tanteo(), GOLPE, "Fue ${nombre(a)}, con ${puntos(golpe.value)}. " + tanteo()))
        }
        val f = apoyos.firstOrNull()
        if (f != null && f.id != figura && f.puntos >= 20 && ahora - dichoAl > 7_000 && ahora - figuraAl > (if (figura == 0L) 0 else 40_000) && (q < 0 || q > 15_000)) {
            val primero = figura == 0L
            figura = f.id; figuraAl = ahora
            return listOf(ya(ahora, if (primero) "${nombre(f)} abre el marcador para nosotros. ¡Gracias!" else "${nombre(f)} pasa a ser quien más aporta, con ${puntos(f.puntos)}."))
        }
        return emptyList()
    }

    private fun ya(ahora: Long, t: String, sonido: Long = 0, resto: String = ""): Dicho { dichoAl = ahora; return Dicho(t, sonido, resto = resto) }

    /** Se llama cada segundo: los avisos de tiempo y el marcador de rato en rato. */
    fun tic(ahora: Long): List<Dicho> {
        if (!activa) return emptyList()
        if (finMs > 0) {
            val q = finMs - ahora - desfase
            // Si TikTok no avisa el final, se da por terminada con el último marcador.
            if (q < -15_000) return listOf(termina(null, ahora, false))
            // La voz tarda un poco en salir, así que se adelanta tres segundos.
            val m = MARCAS.lastOrNull { q - 3_000 <= it * 1000L }
            if (m != null && q > 0 && m !in marcas) {
                marcas.addAll(MARCAS.filter { it >= m })
                if (finMs - desfase - empezoMs > (m + 25) * 1000L && q > (m - 12) * 1000L) return listOf(when (m) {
                    120 -> ya(ahora, "Quedan dos minutos. ${tanteo()}", DOS, tanteo())
                    60 -> ya(ahora, "¡Último minuto! ${tanteo()}", MINUTO, tanteo())
                    30 -> (if (nuestros > suyos) "Vamos ganando por ${Numeros.solo(nuestros - suyos)}. ¡A defender!" else if (nuestros < suyos) "Faltan ${puntos(suyos - nuestros)}. ¡Todo por el todo!" else "¡Estamos empatados!").let { ya(ahora, "¡Treinta segundos! $it", RECTA, it) }
                    else -> ya(ahora, "¡Últimos segundos! ¡Vamos, vamos!", ULTIMOS)
                })
            }
            if (q < 35_000) return emptyList()
        }
        if (ahora - dichoAl > 60_000 && nuestros + suyos > 0) return listOf(ya(ahora, tanteo() + if (nuestros < suyos) " ¡Vamos con esos taps!" else ""))
        return emptyList()
    }

    private fun reto(r: DatoBatalla.Reto): List<Dicho> {
        val veces = if (r.veces > 1) "los puntos valen por ${Numeros.solo(r.veces.toLong())}" else "los puntos valen más"
        if (r.veces > 1) multiplo = veces
        if (r.duraS > 0) multiploS = r.duraS
        return when (r.paso) {
            0 -> listOf(Dicho("¡Hay un reto en la batalla! Si lo cumplimos, $veces durante un rato."))
            2 -> listOf(Dicho(if (r.resultado == 0 || r.resultado == 2) "¡Reto cumplido! Ahora ${multiplo.ifEmpty { veces }}" + (if (multiploS in 5..300) " durante ${Numeros.cosa(multiploS, "segundo", "segundos", false)}" else "") + ". ¡Aprovechen!" else "El reto no se cumplió. ¡Seguimos!"))
            else -> emptyList()
        }
    }
    private var multiplo = ""
    private var multiploS = 0L

    private fun tarjeta(t: DatoBatalla.Tarjeta): List<Dicho> {
        val p = Potenciadores.tipo(t.tipo) ?: return emptyList()
        if (!potenciadores.seDice(p)) return emptyList()
        val nuestra = t.quien == 0L || t.quien == yo
        return listOf(Dicho(fraseDe(p, potenciadores.nombre(p), nuestra, if (t.nombre.isNotEmpty() && nuestra) decir(t.nombre, "") else "", t.veces, t.duraS), p.sonido,
            resto = if (!nuestra) "Fue el otro lado." else if (t.nombre.isNotEmpty()) "Fue ${decir(t.nombre, "")}." else ""))
    }

    private fun termina(d: DatoBatalla?, ahora: Long, cortada: Boolean): Dicho {
        activa = false; ultima = id
        val oficial = when (d?.resultados?.get(yo)) { 0 -> 1; 1 -> -1; 2 -> 0; else -> null }
        val gano = oficial ?: signo()
        for (a in apoyos) guerreros[a.id] = a.nombre to (guerreros[a.id]?.second ?: 0L) + a.puntos
        val quien = rivalDicho()
        if (cortada) { fin = null; return Dicho("La batalla terminó antes de tiempo. Quedó ${Numeros.solo(nuestros)} contra ${Numeros.solo(suyos)}.", 0, Dicho.Que.TERMINA) }
        fin = FinBatalla(rival, rivalUsuario, gano, nuestros, suyos)
        racha = if (gano > 0) maxOf(racha, 0) + 1 else if (gano < 0) minOf(racha, 0) - 1 else 0
        val t = ArrayList<String>()
        val yo = apodo().let { if (it.isEmpty()) "" else ", $it" }
        val cuanto = "${Numeros.solo(nuestros)} contra ${Numeros.solo(suyos)}"
        t.add(when { gano > 0 -> "¡Ganamos la batalla$yo! Quedó $cuanto."; gano < 0 -> "Esta vez ${if (rivales > 1 && rival.isEmpty()) "ganaron" else "ganó"} $quien, $cuanto."; else -> "¡Empate! Quedó $cuanto." })
        if (gano > 0 && racha > 1) t.add("Van ${Numeros.cosa(racha.toLong(), "victoria seguida", "victorias seguidas", true)}.")
        apoyos.firstOrNull()?.let { a -> if (a.puntos > 0) t.add("La figura fue ${nombre(a)}, con ${puntos(a.puntos)}.") }
        if (apoyos.size > 1) t.add("Gracias también a ${apoyos.drop(1).take(2).joinToString(" y ") { nombre(it) }}.")
        if (cuantas > 1) guerreros.maxByOrNull { it.value.second }?.let { g -> if (g.key != apoyos.firstOrNull()?.id) t.add("Sumando todas las batallas de hoy, quien más ha aportado es ${decir(g.value.first, "")}.") }
        val resto = (listOf(if (gano < 0) t[0].removePrefix("Esta vez ").replaceFirstChar { it.uppercase() } else "Quedó $cuanto.") + t.drop(1)).joinToString(" ")
        if (gano < 0) t.add("¡Vamos por la revancha!")
        return Dicho(t.joinToString(" "), if (gano > 0) VICTORIA else if (gano < 0) DERROTA else EMPATE, Dicho.Que.TERMINA, resto)
    }

    companion object {
        private val MARCAS = listOf(120, 60, 30, 10)
        const val INICIO = -201L
        const val RECTA = -202L
        const val VICTORIA = -203L
        const val DERROTA = -204L
        const val DOS = -217L
        const val MINUTO = -218L
        const val ULTIMOS = -219L
        const val ADELANTE = -220L
        const val ATRAS = -221L
        const val GOLPE = -222L
        const val EMPATE = -223L

        /** Lo que se dice cuando alguien usa un potenciador. [quien] va vacío si no se sabe o si es del otro lado. */
        fun fraseDe(p: Potenciadores.Tipo, nombre: String, nuestra: Boolean, quien: String, veces: Int, duraS: Long): String {
            val usa = if (nuestra) "¡${quien.ifEmpty { "Alguien de los nuestros" }} usó $nombre!" else "¡Cuidado! El otro lado usó $nombre."
            return usa + when (p.numero) {
                2, 12 -> if (nuestra) (if (veces > 1) " Los puntos pueden valer por ${Numeros.solo(veces.toLong())}." else "") + " ¡Es el momento de los regalos!" else ""
                3 -> " El marcador quedó escondido."
                5 -> if (duraS in 1..600) " Hay ${Numeros.cosa(duraS, "segundo", "segundos", false)} más." else " Hay más tiempo."
                else -> ""
            }
        }
    }
}

/** Las batallas anteriores, guardadas en el celular: una por línea. */
class Historial(private val lee: () -> String, private val guarda: (String) -> Unit) {
    class Una(val cuando: Long, val rival: String, val usuario: String, val gano: Int, val nuestros: Long, val suyos: Long)

    fun todas(): List<Una> = lee().split('\n').mapNotNull { l ->
        val t = l.split('\t')
        if (t.size != 6) null else Una(t[0].toLongOrNull() ?: return@mapNotNull null, t[1], t[2], t[3].toIntOrNull() ?: 0, t[4].toLongOrNull() ?: 0, t[5].toLongOrNull() ?: 0)
    }

    fun suma(f: FinBatalla, ahora: Long) {
        val l = listOf(ahora, f.rival.replace(Regex("[\t\n]"), " "), f.rivalUsuario, f.gano, f.nuestros, f.suyos).joinToString("\t")
        guarda((listOf(l) + lee().split('\n').filter { it.isNotEmpty() }).take(200).joinToString("\n"))
    }

    fun contra(usuario: String): Pair<Int, Int> { val s = todas().filter { it.usuario.equals(usuario, true) }; return s.count { it.gano > 0 } to s.count { it.gano < 0 } }
}
