package pe.botonera.live.chat

import android.app.Activity
import android.text.InputType
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

/** La pestaña Juegos: batallas, trivia, votación y metas. */
class PantallaJuegos(private val a: Activity, private val edita: (Regalo) -> Unit, private val exporta: () -> Unit) {
    private val s get() = Motor.ajustes
    private var marcador: TextView? = null
    private var trivia: TextView? = null
    private var votos: TextView? = null
    private var historia: TextView? = null
    private val avances = HashMap<String, TextView>()

    fun arma(c: LinearLayout) {
        avances.clear(); marcador = null; trivia = null; votos = null; historia = null
        delTipo(c)
        val contestadas = Contesta.TEMAS.count { s.textoLive("resp_${it.clave}").isNotBlank() }
        seccion(c, "Respuestas automáticas", false, if (contestadas == 0) "La app contesta de dónde eres, cuánto cuesta y más" else "$contestadas ${if (contestadas == 1) "respuesta lista" else "respuestas listas"}") { preguntas(it) }
        seccion(c, "Batallas", s.tipoLive == TipoLive.BATALLA || Motor.narrador.activa, "Marcador narrado, predicciones y castigos") { batalla(it) }
        seccion(c, "Trivia", false, "Preguntas por voz con puntos") { trivia(it) }
        seccion(c, "Votación", false, "El público elige escribiendo un número") { votacion(it) }
        seccion(c, "Metas del live", false, "Seguidores, taps, compartidos y público") { metas(it) }
        seccion(c, "Potenciadores", false, "Cómo se nombran los guantes y los demás") { potenciadores(it) }
        seccion(c, "Sonidos", false, "Audios para brindis, sorteos, victorias y más") { sonidos(it) }
    }

    private fun titulo(t: LinearLayout, texto: String) = t.pon(a.letra(texto, 17f, Tema.TEXTO, true))
    /** Una tarjeta que se abre y se cierra tocando su título. Recuerda cómo la dejaste mientras la app siga abierta. */
    private fun seccion(c: LinearLayout, nombre: String, abre: Boolean, resumen: String = "", arma: (LinearLayout) -> Unit) {
        val t = c.pon(a.tarjeta(), arriba = 12)
        pliega(t, nombre, 17f, abre, resumen, arma)
    }

    private fun pliega(t: LinearLayout, nombre: String, tam: Float, abre: Boolean, resumen: String, arma: (LinearLayout) -> Unit) {
        val f = t.pon(a.fila().apply { minimumHeight = a.dp(48); background = toque(null, a.dp(14)) })
        val col = f.pon(a.columna(), 0, -2, 1f)
        col.pon(a.letra(nombre, tam, Tema.TEXTO, true))
        val r = if (resumen.isEmpty()) null else col.pon(a.letra(resumen, 13f, Tema.SUAVE), arriba = 2)
        val flecha = f.pon(a.letra("", 20f, Tema.SUAVE).apply { gravity = Gravity.CENTER }, 32, 32)
        val dentro = t.pon(a.columna())
        var hecho = false
        fun pon(si: Boolean) {
            if (si && !hecho) { hecho = true; arma(dentro) }
            dentro.muestra(si); r?.muestra(!si); flecha.text = if (si) "−" else "+"
            f.contentDescription = "$nombre, ${if (si) "abierto" else "cerrado"}"
        }
        pon(abiertas[nombre] ?: abre)
        f.setOnClickListener { val si = dentro.visibility != android.view.View.VISIBLE; abiertas[nombre] = si; pon(si); pinta() }
    }

    private fun nota(t: LinearLayout, texto: String, arriba: Int = 4) = t.pon(a.letra(texto, 14f, Tema.SUAVE), arriba = arriba)
    private fun avisa(e: String?) { if (e != null) a.aviso(e) else pinta() }

    private fun lineas(valor: String, pista: String, cuantas: Int, alEscribir: (String) -> Unit) = a.campoTexto(valor, pista, alEscribir).apply {
        setSingleLine(false); minLines = cuantas; gravity = Gravity.TOP
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
    }

    /** Una fila de opciones de las que se elige una. */
    private fun opciones(t: LinearLayout, valores: List<Pair<Int, String>>, valor: () -> Int, alElegir: (Int) -> Unit) {
        val f = t.pon(a.fila(), arriba = 8)
        val todas = ArrayList<TextView>()
        fun marca() { for (o in todas) { val si = o.tag == valor(); o.isSelected = si; o.setTextColor(if (si) Tema.SOBRE_MENTA else Tema.TEXTO)
            o.background = toque(forma(if (si) Tema.MENTA else Tema.PIEZA_ALTA, a.dp(14)), a.dp(14)) } }
        for ((i, v) in valores.withIndex()) todas.add(f.pon(a.letra(v.second, 15f, Tema.TEXTO, true).apply {
            gravity = Gravity.CENTER; tag = v.first; setOnClickListener { alElegir(v.first); marca() }
        }, 0, 48, 1f, izquierda = if (i > 0) 6 else 0))
        marca()
    }

    private fun batalla(t: LinearLayout) {
        marcador = t.pon(a.letra("", 16f, Tema.MENTA, true), arriba = 6)
        t.pon(a.interruptor("Narrar las batallas", "Marcador, tiempo, quién más aporta, retos y resultado.", s.narra) { s.narra = it }, arriba = 6)
        t.pon(a.interruptor("Que el público prediga", "Al empezar, votan quién gana. Al final, dice quiénes acertaron.", s.predice) { s.predice = it })
        t.pon(a.interruptor("Recta final sin comentarios", "En los últimos 30 segundos solo habla el narrador.", s.rectaFinal) { s.rectaFinal = it })
        val castigos = lineas(s.castigos, "Un castigo por línea", 3) { s.castigos = it }
        t.pon(a.interruptor("Castigo por votación", "Si perdemos, el público elige entre estos castigos. De dos a cuatro, uno por línea.", s.castiga) { s.castiga = it; castigos.muestra(it) })
        t.pon(castigos, arriba = 6)
        castigos.muestra(s.castiga)
        historia = t.pon(a.letra("", 14f, Tema.SUAVE), arriba = 12)
        if (Motor.registro.hay) {
            nota(t, "¿El narrador se equivocó en algo? Exporta el registro y mándalo a quien hace la app. Lleva los nombres de quienes aportaron.", 12)
            t.pon(a.boton("Exportar registro de batallas") { exporta() }, arriba = 8)
        }
    }

    private var estadoTipo: TextView? = null

    /** Cronómetros, retos y textos del tipo de live elegido. */
    private fun delTipo(c: LinearLayout) {
        val tipo = s.tipoLive
        val t = c.pon(a.tarjeta())
        titulo(t, "Live: ${tipo.nombre}")
        nota(t, "${tipo.para} Se cambia en la pestaña Live.")
        estadoTipo = t.pon(a.letra("", 14f, Tema.MENTA).apply { muestra(false) }, arriba = 8)
        for (par in tipo.acciones.chunked(2)) {
            val f = t.pon(a.fila(), arriba = 8)
            for ((i, x) in par.withIndex()) f.pon(a.boton(x.nombre) { avisa(Motor.lanza(x)) }, 0, -2, 1f, izquierda = if (i > 0) 8 else 0)
        }
        fun reloj(donde: LinearLayout, r: Reloj) {
            donde.pon(a.deslizador(r.nombre, 0, 60, s.minutos(r, tipo), { v -> if (v == 0) "Nunca" else "Cada ${maxOf(v, r.minimo)} min" }) { v ->
                s.ponMinutos(r, tipo, if (v == 0) 0 else maxOf(v, r.minimo)); Motor.animador.reprograma(r.clave) }, arriba = 12)
            donde.pon(a.letra(r.nota, 13f, Tema.SUAVE))
        }
        fun campo(donde: LinearLayout, nombre: String, clave: String, pista: String, lineas: Int = 1) {
            donde.pon(a.letra(nombre, 16f), arriba = 16)
            donde.pon((if (lineas > 1) lineas(s.textoLive(clave), pista, lineas) { s.ponTextoLive(clave, it) } else a.campoTexto(s.textoLive(clave), pista) { s.ponTextoLive(clave, it) }).apply { contentDescription = nombre }, arriba = 8)
        }
        fun retos(donde: LinearLayout) {
            donde.pon(a.interruptor("Cada regalo es un reto", "Después de agradecer, la app dice qué te toca hacer.", s.conRetos(tipo)) { s.ponConRetos(tipo, it) }, arriba = 14)
            nota(donde, "Un reto por línea: desde cuántas monedas, o el nombre del regalo. «50 = baila una salsa», «Rosa = grita como cabra».")
            donde.pon(lineas(s.textoLive("retos"), "50 = baila una salsa", 3) { s.ponTextoLive("retos", it) }.apply { contentDescription = "Retos por regalo" }, arriba = 8)
        }
        // A la vista, lo propio de este live. Lo demás también sirve, pero queda guardado abajo.
        val (suyos, otros) = Reloj.TODOS.partition { it.defecto(tipo) > 0 }
        for (r in suyos) reloj(t, r)
        if (tipo == TipoLive.CHUPI) {
            campo(t, "Qué toca en cada brindis", "brindis", "un sorbo")
            t.pon(a.deslizador("Brindis con trago como máximo", 1, 12, s.numeroLive("brindis_tope"), { "$it" }) { s.ponNumeroLive("brindis_tope", it) }, arriba = 12)
            t.pon(a.letra("Después de esos, los brindis son con agua. Marca tu live para mayores de 18 antes de empezar.", 13f, Tema.SUAVE))
        }
        if (tipo == TipoLive.PODIO) t.pon(a.deslizador("Duración de cada turno", 1, 30, s.numeroLive("turno_min"), { "$it min" }) { s.ponNumeroLive("turno_min", it) }, arriba = 14)
        if (tipo == TipoLive.VENTA) campo(t, "Tu anuncio", "anuncio", "Hacemos envíos a todo el Perú", 2)
        if (tipo == TipoLive.CALLE) retos(t)
        t.pon(android.view.View(a), 1, 12)
        pliega(t, "Más opciones", 16f, false, "Otros cronómetros, ruleta, sorteo y retos") { m ->
            for (r in otros) reloj(m, r)
            if (tipo != TipoLive.VENTA) campo(m, "Tu anuncio", "anuncio", "Hacemos envíos a todo el Perú", 2)
            if (tipo != TipoLive.CALLE) retos(m)
            campo(m, "Opciones de la ruleta", "ruleta", "Una por línea", 3)
            m.pon(a.letra("Que gire sola con regalos desde", 16f), arriba = 16)
            m.pon(a.campoTexto(s.numeroLive("ruleta_desde").let { if (it > 0) "$it" else "" }, "0 monedas: nunca") { s.ponNumeroLive("ruleta_desde", it.toIntOrNull() ?: 0) }.apply { inputType = InputType.TYPE_CLASS_NUMBER }, arriba = 8)
            campo(m, "Palabra para entrar al sorteo", "sorteo_palabra", "yo")
            campo(m, "Qué se sortea", "sorteo_premio", "un saludo especial")
            opciones(m, listOf(30 to "30 s", 60 to "1 min", 180 to "3 min"), { s.numeroLive("sorteo_seg") }) { s.ponNumeroLive("sorteo_seg", it) }
            campo(m, "Tus temas de conversación", "temas_mios", "Uno por línea. Se mezclan con los 50 que trae la app", 2)
        }
    }

    private fun preguntas(t: LinearLayout) {
        t.pon(a.interruptor("Contestar las preguntas de siempre", "La app responde con su voz: «Hola, Rosa. Nos encontramos en San Ramón». Lo que dejes vacío no se contesta.", s.responde) { s.responde = it }, arriba = 6)
        for (x in Contesta.TEMAS) {
            t.pon(a.letra(x.nombre, 16f), arriba = 14)
            t.pon(a.campoTexto(s.textoLive("resp_${x.clave}"), x.pista) { s.ponTextoLive("resp_${x.clave}", it) }.apply { contentDescription = "Respuesta: ${x.nombre}" }, arriba = 6)
        }
        t.pon(a.letra("Otras preguntas", 16f), arriba = 14)
        nota(t, "Una por línea: las palabras que las reconocen y la respuesta. «cuántos años tienes, tu edad = Tengo 35».")
        t.pon(lineas(s.textoLive("respuestas_mias"), "tienes novia, eres soltero = Soltero y sin apuro", 3) { s.ponTextoLive("respuestas_mias", it) }.apply { contentDescription = "Otras preguntas" }, arriba = 8)
    }

    private var verTodos = false

    private fun potenciadores(t: LinearLayout) {
        nota(t, "Cómo los nombra el narrador. Escríbelos con su artículo: «los guantes», «la neblina».")
        fun pon(p: Potenciadores.Tipo) {
            val e = Motor.potenciadores
            val salio = e.visto(p).let { if (it > 0) "Salió el " + java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale("es", "PE")).format(java.util.Date(it)) else null }
            if (p.conocido) t.pon(a.interruptor(p.hace, salio, e.seDice(p)) { e.cambia(p, seDice = it) }, arriba = 12)
            else {
                t.pon(a.letra(p.hace, 16f), arriba = 16)
                t.pon(a.letra((if (salio != null) "$salio. " else "") + "Se anuncia cuando le pones nombre.", 14f, Tema.SUAVE), arriba = 2)
            }
            val f = t.pon(a.fila(), arriba = 4)
            // Lo que se ve en gris es el nombre que se usa si no escribes otro.
            val pista = if (e.propio(p).isEmpty()) e.nombre(p) else Potenciadores({ "" }, {}, { Motor.nombresDelPanel }).nombre(p)
            f.pon(a.campoTexto(e.propio(p), pista) { e.cambia(p, nombre = it) }.apply {
                contentDescription = "Nombre: ${p.hace}"
                filters = arrayOf(android.text.InputFilter.LengthFilter(40))
            }, 0, -2, 1f)
            f.pon(a.icono(R.drawable.ic_leer, "Escuchar: ${p.hace}", Tema.MENTA) { Motor.pruebaPotenciador(p) }, 48, 48, izquierda = 4)
        }
        val otros = ArrayList<Potenciadores.Tipo>()
        for (p in Potenciadores.TIPOS) if (p.conocido && p.numero != 12 || verTodos || Motor.potenciadores.visto(p) > 0 || Motor.potenciadores.propio(p).isNotEmpty()) pon(p) else otros.add(p)
        if (otros.isNotEmpty()) {
            nota(t, "TikTok tiene ${otros.size} más. Los que salgan en tus batallas aparecerán aquí con su fecha, para que les pongas nombre.", 14)
            var b: android.view.View? = null
            b = t.pon(a.boton("Ver todos") { verTodos = true; b?.quita(); for (p in otros) pon(p) }, arriba = 8)
        }
    }

    private fun trivia(t: LinearLayout) {
        nota(t, "La app pregunta por voz. Gana un punto quien responda primero en el chat.")
        trivia = t.pon(a.letra("", 15f, Tema.MENTA), arriba = 8)
        val f = t.pon(a.fila(), arriba = 10)
        f.pon(a.boton("Una pregunta", true) { avisa(Motor.lanzaTrivia(1)) }, 0, -2, 1f)
        f.pon(a.boton("Ronda de 5") { avisa(Motor.lanzaTrivia(5)) }, 0, -2, 1f, izquierda = 8)
        t.pon(a.letra("Preguntar sola cada", 16f), arriba = 14)
        opciones(t, listOf(0 to "Nunca", 5 to "5 min", 10 to "10 min", 20 to "20 min"), { s.triviaCada }) { s.triviaCada = it; Motor.reprogramaTrivia() }
        t.pon(a.letra("Tus propias preguntas", 16f), arriba = 14)
        nota(t, "Una por línea. Después del signo igual, la respuesta. Si hay varias formas válidas, sepáralas con comas.")
        t.pon(lineas(s.preguntas, "¿De dónde soy? = San Ramón, Chanchamayo", 3) { s.preguntas = it }, arriba = 8)
        t.pon(a.interruptor("Usar solo las mías", "Si lo apagas, se mezclan con las que trae la app.", s.soloMias) { s.soloMias = it }, arriba = 6)
    }

    private fun votacion(t: LinearLayout) {
        nota(t, "Cada persona vota escribiendo el número de su opción.")
        t.pon(a.campoTexto(s.votaPregunta, "¿Qué hacemos ahora?") { s.votaPregunta = it }, arriba = 10)
        t.pon(lineas(s.votaOpciones, "De dos a cuatro opciones, una por línea", 2) { s.votaOpciones = it }, arriba = 8)
        opciones(t, listOf(30 to "30 s", 60 to "1 min", 120 to "2 min"), { s.votaSeg }) { s.votaSeg = it }
        votos = t.pon(a.letra("", 15f, Tema.MENTA), arriba = 10)
        t.pon(a.boton("Empezar la votación", true) { avisa(Motor.lanzaVotacion()) }, arriba = 10)
    }

    private fun metas(t: LinearLayout) {
        nota(t, "Avisa a la mitad, cuando falta poco y al llegar. Deja vacío lo que no quieras.")
        for ((clave, nombre) in listOf("seguidores" to "Seguidores nuevos", "taps" to "Taps", "compartidos" to "Compartidos", "publico" to "Personas viendo")) {
            val f = t.pon(a.fila(), arriba = 8)
            val col = f.pon(a.columna(), 0, -2, 1f)
            col.pon(a.letra(nombre, 16f))
            avances[clave] = col.pon(a.letra("", 13f, Tema.MENTA))
            f.pon(a.campoTexto(s.meta(clave).let { if (it > 0) "$it" else "" }, "0") { s.ponMeta(clave, it.toIntOrNull()?.coerceIn(0, 100_000_000) ?: 0); pintaMetas() }.apply {
                inputType = InputType.TYPE_CLASS_NUMBER; gravity = Gravity.CENTER; contentDescription = "Meta: $nombre"
            }, 120, -2, izquierda = 12)
        }
        t.pon(a.letra("Qué harás si llegan", 16f), arriba = 14)
        t.pon(a.campoTexto(s.metaPremio, "bailo una marinera") { s.metaPremio = it }, arriba = 8)
        t.pon(a.interruptor("Poner otra meta al llegar", "Por ejemplo, de 100 pasa a 200.", s.metaSube) { s.metaSube = it }, arriba = 6)
    }

    private fun sonidos(t: LinearLayout) {
        nota(t, "Pon tu propio audio a cada momento, igual que con los regalos. También salen en «Exportar mis audios».")
        for (m in Sonidos.DE_JUEGOS) {
            val r = Regalo(m.id, m.nombre, 0, "")
            val puesto = Motor.sonidos.de(m.id)
            val f = t.pon(a.fila().apply { minimumHeight = a.dp(60); background = toque(null, a.dp(14)); setOnClickListener { edita(r) } }, arriba = 4)
            val col = f.pon(a.columna(), 0, -2, 1f)
            col.pon(a.letra(m.nombre, 16f))
            col.pon(a.letra(puesto?.titulo ?: "Solo la voz", 13f, if (puesto != null) Tema.MENTA else Tema.SUAVE).apply { maxLines = 1 }, arriba = 2)
            f.pon(a.icono(R.drawable.ic_leer, "Escuchar: ${m.nombre}", Tema.MENTA) { Motor.pruebaRegalo(r) }, 48, 48)
        }
    }

    fun pinta() {
        val ahora = System.currentTimeMillis()
        val j = Motor.juegos
        estadoTipo?.apply { val x = Motor.animador.estado(ahora); text = x; muestra(x.isNotEmpty()) }
        marcador?.apply { val m = Motor.narrador.marcador(ahora); text = m; muestra(m.isNotEmpty()) }
        trivia?.apply { val x = estadoTrivia(); text = x; muestra(x.isNotEmpty()) }
        votos?.apply { val x = estadoVotos(ahora).ifEmpty { if (j.pregunta == null && ('·' in j.ultimo || j.ultimo == "Sin votos")) "Resultado: ${j.ultimo}" else "" }; text = x; muestra(x.isNotEmpty()) }
        val todas = Motor.historial.todas()
        historia?.apply {
            muestra(todas.isNotEmpty())
            text = "Tus batallas: ganaste ${todas.count { it.gano > 0 }}, perdiste ${todas.count { it.gano < 0 }} y empataste ${todas.count { it.gano == 0 }}." +
                todas.take(5).joinToString("") { b -> "\n${if (b.gano > 0) "Ganada" else if (b.gano < 0) "Perdida" else "Empate"} contra ${b.rival.ifEmpty { "un rival" }}: ${Numeros.cifra(b.nuestros)} a ${Numeros.cifra(b.suyos)}" }
        }
        pintaMetas()
    }

    private fun pintaMetas() {
        for ((clave, v) in avances) {
            val meta = s.meta(clave)
            val va = Motor.valorMeta(Motor.datos, clave)
            v.muestra(meta > 0 && va >= 0 && Motor.encendido)
            v.text = "Van ${Numeros.cifra(maxOf(0, va))} de ${Numeros.cifra(Motor.metas.actual(clave).takeIf { it > 0 } ?: meta.toLong())}"
        }
    }

    companion object {
        private val abiertas = HashMap<String, Boolean>()

        fun estadoTrivia(): String {
            val j = Motor.juegos
            val p = j.pregunta
            val puntos = j.puntos.values.sortedByDescending { it.puntos }.take(3).joinToString(" · ") { "${it.nombre} ${it.puntos}" }
            return listOf(p?.texto ?: if (j.votacion == null && '·' !in j.ultimo) j.ultimo else "", puntos).filter { it.isNotEmpty() }.joinToString("\n")
        }

        fun estadoVotos(ahora: Long): String {
            val v = Motor.juegos.votacion ?: return ""
            val c = v.cuenta()
            return v.pregunta + v.opciones.withIndex().joinToString("") { (i, o) -> "\n${i + 1}. $o: ${c[i]}" } + "\nCierra en ${maxOf(0, v.finMs - ahora) / 1000} s"
        }
    }
}
