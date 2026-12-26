package pe.botonera.live.chat

/** Algo que se vende. Los precios van en céntimos; 0 es «sin precio». */
class Producto(val id: Int, val nombre: String, val precio: Int, val opciones: List<Opcion> = emptyList(), val agotado: Boolean = false) {
    /** Un sabor, una talla o un color. Con [precio] mayor que 0, cuesta distinto. */
    class Opcion(val nombre: String, val agotada: Boolean = false, val precio: Int = 0)

    val hay: Boolean get() = !agotado && (opciones.isEmpty() || opciones.any { !it.agotada })
    val disponibles: List<Opcion> get() = if (agotado) emptyList() else opciones.filter { !it.agotada }

    fun con(agotado: Boolean = this.agotado, opciones: List<Opcion> = this.opciones) = Producto(id, nombre, precio, opciones, agotado)

    companion object {
        /** «grande 12, chico 8.50»: una opción puede traer su precio al final. Conserva lo que estaba agotado. */
        fun opciones(t: String, antes: List<Opcion> = emptyList()): List<Opcion> = t.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }.map { x ->
            val m = CON_PRECIO.matchEntire(x)
            // «Talla 38» y «38» son tallas, no precios.
            val (n, p) = if (m != null && !TALLA.containsMatchIn(m.groupValues[1])) m.groupValues[1].replace(COLA, "").trim() to centimos(m.groupValues[2]) else x to 0
            Opcion(n, antes.any { it.agotada && it.nombre.equals(n, true) }, p)
        }.distinctBy { it.nombre.lowercase() }.take(40)

        /** Varios de una vez, uno por línea: «Blusas 10» o «Marcianos 1: mango, papaya». Los precios pueden ir con «a», «S/» y «soles». */
        fun varios(t: String): List<Producto> = t.split('\n').mapNotNull { l ->
            val x = l.trim().trimStart('-', '•', '*', ' ')
            if (x.isEmpty()) return@mapNotNull null
            val (antes, op) = if (':' in x) x.substringBefore(':') to x.substringAfter(':') else x to ""
            val m = CON_PRECIO.matchEntire(antes.trim().trimEnd('.', ','))
            val nombre = limpio((m?.groupValues?.get(1)?.replace(COLA, "") ?: antes).trim().trimEnd(',', '-', ' '))
            if (nombre.none { it.isLetter() }) null else Producto(0, nombre, if (m != null) centimos(m.groupValues[2]) else 0, opciones(op))
        }

        fun escribe(o: List<Opcion>): String = o.joinToString(", ") { it.nombre + if (it.precio > 0) " " + monto(it.precio) else "" }

        fun centimos(t: String): Int {
            val m = Regex("\\d{1,6}(?:[.,]\\d{1,2})?").find(t) ?: return 0
            val (a, b) = (m.value.replace(',', '.') + ".").split('.')
            return a.toInt() * 100 + b.padEnd(2, '0').toInt()
        }

        /** Para la pantalla: 1250 es «12.50». */
        fun monto(c: Int): String = if (c % 100 == 0) "${c / 100}" else "${c / 100}.${(c % 100).toString().padStart(2, '0')}"

        /** Para la voz: 150 es «un sol cincuenta». */
        fun soles(c: Int): String {
            val s = c / 100; val r = c % 100
            return when {
                s == 0 -> Numeros.cosa(r.toLong(), "céntimo", "céntimos", false)
                r == 0 -> Numeros.cosa(s.toLong(), "sol", "soles", false)
                else -> Numeros.cosa(s.toLong(), "sol", "soles", false) + " " + Numeros.solo(r.toLong())
            }
        }

        private val CON_PRECIO = Regex("(.*[^\\d\\s.,].*?)\\s+(?:a\\s+)?(?:[sS]/\\.?\\s?)?(\\d{1,6}(?:[.,]\\d{1,2})?)(?:\\s+sol(?:es)?)?")
        /** Lo que une el nombre con el precio: «a», «S/», «por». */
        private val COLA = Regex("(\\s+(a|por|x|cuesta|cuestan|[sS]/\\.?|-))+\\s*$")
        private val TALLA = Regex("^(talla|número|numero|nro|modelo)$", RegexOption.IGNORE_CASE)

        fun lista(t: String): List<Producto> = t.split('\n').mapNotNull { l ->
            val c = l.split('\t')
            if (c.size != 5) return@mapNotNull null
            Producto(c[0].toIntOrNull() ?: return@mapNotNull null, c[1], c[2].toIntOrNull() ?: 0, c[4].split('|').mapNotNull { x ->
                val o = x.split('~'); if (o.size == 3) Opcion(o[0], o[1] == "1", o[2].toIntOrNull() ?: 0) else null }, c[3] == "1")
        }

        fun guarda(l: List<Producto>): String = l.joinToString("\n") { p -> "${p.id}\t${limpio(p.nombre)}\t${p.precio}\t${if (p.agotado) 1 else 0}\t" +
            p.opciones.joinToString("|") { "${limpio(it.nombre)}~${if (it.agotada) 1 else 0}~${it.precio}" } }

        fun limpio(t: String): String = t.map { if (it < ' ' || it == '|' || it == '~') ' ' else it }.joinToString("").trim().take(60)
    }
}

/** Lo que pidió una persona en el live. */
class Pedido(val usuario: String, val nombre: String, val hora: Long, val cosas: List<Cosa>, val pagado: Boolean = false, val entregado: Boolean = false) {
    class Cosa(val cuanto: Int, val que: String, val precio: Int)

    val total: Int get() = cosas.sumOf { it.cuanto * it.precio }
    fun con(cosas: List<Cosa> = this.cosas, pagado: Boolean = this.pagado, entregado: Boolean = this.entregado) = Pedido(usuario, nombre, hora, cosas, pagado, entregado)
    fun escrito(): String = cosas.joinToString("\n") { "${it.cuanto} × ${it.que}" + if (it.precio > 0) ": S/ ${Producto.monto(it.cuanto * it.precio)}" else "" }

    companion object {
        fun lista(t: String): List<Pedido> = t.split('\n').mapNotNull { l ->
            val c = l.split('\t')
            if (c.size != 6) return@mapNotNull null
            Pedido(c[0], c[1], c[2].toLongOrNull() ?: 0, c[5].split('|').mapNotNull { x -> val o = x.split('~'); if (o.size == 3) Cosa(o[0].toIntOrNull() ?: 1, o[1], o[2].toIntOrNull() ?: 0) else null }, c[3] == "1", c[4] == "1")
        }
        fun guarda(l: List<Pedido>): String = l.joinToString("\n") { p -> "${Producto.limpio(p.usuario)}\t${Producto.limpio(p.nombre)}\t${p.hora}\t${if (p.pagado) 1 else 0}\t${if (p.entregado) 1 else 0}\t" +
            p.cosas.joinToString("|") { "${it.cuanto}~${Producto.limpio(it.que)}~${it.precio}" } }
    }
}

/** Una pregunta que la app no supo contestar. */
class Duda(val usuario: String, val nombre: String, val texto: String, val hora: Long)

/**
 * El asistente de ventas: conoce el catálogo, contesta lo que preguntan, anota lo que piden y arma el comercial.
 * Solo dice lo que está escrito en el catálogo. No depende de Android.
 */
class Tienda(private val lee: (String) -> String, private val guarda: (String, String) -> Unit, private val rubro: () -> Rubro = { Rubro.OTRO }) {

    enum class Rubro(val numero: Int, val nombre: String, val opciones: String, val ejemplo: String, val variantes: String, val trato: String) {
        COMIDA(1, "Comida", "Sabores o tamaños", "Marcianos", "maracuyá, mango, papaya", "Caseros"),
        ROPA(2, "Ropa", "Tallas o colores", "Blusas", "S, M, L", "Amigas"),
        BELLEZA(3, "Belleza", "Tonos o tipos", "Labiales", "rojo, rosado, nude", "Amigas"),
        OTRO(0, "Otra cosa", "Opciones", "Tazas", "grande 15, chica 10", "Caseros");
        companion object { fun de(n: Int) = values().firstOrNull { it.numero == n } ?: OTRO }
    }

    class Resultado(val dice: String, val clave: String, val pedido: Boolean = false)

    // ---------- Catálogo ----------

    var productos: List<Producto> get() = Producto.lista(lee("catalogo")); set(v) = guarda("catalogo", Producto.guarda(v))
    fun producto(id: Int): Producto? = productos.firstOrNull { it.id == id }
    fun pon(p: Producto): Producto {
        val l = productos
        val x = if (p.id > 0) p else Producto((l.maxOfOrNull { it.id } ?: 0) + 1, p.nombre, p.precio, p.opciones, p.agotado)
        productos = if (l.any { it.id == x.id }) l.map { if (it.id == x.id) x else it } else l + x
        return x
    }
    fun quita(id: Int) { productos = productos.filter { it.id != id } }

    // ---------- Oferta ----------

    var ofertaId = 0; private set
    var ofertaPrecio = 0; private set
    var ofertaHasta = 0L; private set
    private var ofertaAvisos = 0

    fun precio(p: Producto, o: Producto.Opcion? = null): Int = if (ofertaHasta > 0 && p.id == ofertaId) ofertaPrecio else if (o != null && o.precio > 0) o.precio else p.precio

    fun ofrece(p: Producto, precio: Int, minutos: Int, ahora: Long): Dicho {
        ofertaId = p.id; ofertaPrecio = precio; ofertaHasta = ahora + 6_000 + minutos * 60_000L; ofertaAvisos = if (minutos > 2) 0 else 1
        val antes = if (p.precio > precio) " Antes, ${Producto.soles(p.precio)}." else ""
        val t = "${mayus(p.nombre)} a ${Producto.soles(precio)}, solo por ${Numeros.cosa(minutos.toLong(), "minuto", "minutos", false)}.$antes ${comoPedir(p)}"
        return Dicho("¡Oferta relámpago! $t", OFERTA, resto = t)
    }

    fun cortaOferta() { ofertaHasta = 0 }

    /** Una vez por segundo: recuerda la oferta y avisa cuando acaba. */
    fun tic(ahora: Long): Dicho? {
        if (ofertaHasta <= 0) return null
        val p = producto(ofertaId) ?: run { ofertaHasta = 0; return null }
        val queda = ofertaHasta - ahora
        if (queda <= 0) { ofertaHasta = 0; return Dicho("Se acabó la oferta de ${minus(p.nombre)}." + if (p.precio > 0) " Vuelve a su precio de siempre: ${Producto.soles(p.precio)}." else "") }
        if (ofertaAvisos < 2 && queda <= 60_000) { ofertaAvisos = 2; return Dicho("¡Último minuto de la oferta! ${mayus(p.nombre)} a ${Producto.soles(ofertaPrecio)}.") }
        return null
    }

    // ---------- Pedidos y dudas ----------

    var pedidos: List<Pedido> get() = Pedido.lista(lee("pedidos")); private set(v) = guarda("pedidos", Pedido.guarda(v.takeLast(300)))
    fun cambia(p: Pedido, nuevo: Pedido?) { pedidos = pedidos.mapNotNull { if (it.usuario == p.usuario && it.hora == p.hora) nuevo else it } }
    fun borraPedidos() { pedidos = emptyList(); falta.clear() }

    /** Suma cosas al pedido abierto de esa persona o empieza uno. Lo ya pagado no se toca. */
    fun anota(usuario: String, nombre: String, cosas: List<Pedido.Cosa>, ahora: Long): Pedido {
        val u = usuario.lowercase()
        val abierto = pedidos.lastOrNull { it.usuario == u && !it.pagado && !it.entregado && ahora - it.hora < 12 * 3_600_000L }
        val junto = ArrayList(abierto?.cosas ?: emptyList())
        for (c in cosas) {
            val i = junto.indexOfFirst { it.que == c.que && it.precio == c.precio }
            if (i >= 0) junto[i] = Pedido.Cosa((junto[i].cuanto + c.cuanto).coerceAtMost(999), c.que, c.precio) else junto.add(c)
        }
        val p = Pedido(u, nombre, abierto?.hora ?: ahora, junto)
        if (abierto != null) cambia(abierto, p) else pedidos = pedidos + p
        return p
    }

    /** Se guardan: si el celular cierra la app, no se pierde ninguna. */
    val dudas: List<Duda> get() = lee("dudas").split('\n').mapNotNull { l -> val c = l.split('\t'); if (c.size == 4) Duda(c[0], c[1], c[2], c[3].toLongOrNull() ?: 0) else null }
    private fun guardaDudas(l: List<Duda>) = guarda("dudas", l.takeLast(40).joinToString("\n") { d -> listOf(d.usuario, d.nombre, d.texto).joinToString("\t") { x -> x.map { if (it < ' ') ' ' else it }.joinToString("") } + "\t${d.hora}" })
    fun duda(d: Duda) { val l = dudas; if (l.none { it.usuario == d.usuario && it.texto == d.texto }) guardaDudas(l + d) }
    fun resuelve(d: Duda) = guardaDudas(dudas.filterNot { it.usuario == d.usuario && it.texto == d.texto && it.hora == d.hora })

    /** Para probar: contesta aunque acabe de decir lo mismo. */
    fun sinEspera() { dicho.clear(); ultimo = "" }

    /** Empieza un live. [mismo]: es el de antes, que se cortó. */
    fun olvida(mismo: Boolean = false) { if (!mismo) guarda("dudas", ""); dicho.clear(); falta.clear(); ofertaHasta = 0; vuelta = 0 }

    // ---------- Entender ----------

    private val dicho = HashMap<String, Long>()
    /** Quien pidió sin decir la opción, qué pidió y hasta cuándo se espera su respuesta. */
    private class Falta(val producto: Producto, val cuanto: Int, val hasta: Long)
    private val falta = HashMap<String, Falta>()
    private var ultimo = ""
    private var ultimoMs = 0L

    /** [varios]: nombró algo que calza con más de un producto, como «vestido». */
    private class Hallado(val producto: Producto, val opcion: Producto.Opcion?, val porNombre: Boolean, val varios: List<Producto> = emptyList())

    /** Qué producto y qué opción nombra un texto ya en llano. */
    private fun halla(t: String, l: List<Producto>): Hallado? {
        val p = t.split(' ').map { raiz(it) }
        fun esta(que: String): Int { val q = enLlano(que).split(' ').filter { it.isNotEmpty() && it !in VACIAS }.map { raiz(it) }; return if (q.isNotEmpty() && q.all { x -> p.any { parecido(it, x) } }) q.sumOf { it.length } else 0 }
        fun algo(que: String): Int = enLlano(que).split(' ').filter { it.length > 3 && it !in VACIAS }.map { raiz(it) }.filter { x -> p.any { parecido(it, x) } }.sumOf { it.length }
        fun <T> mejores(cosas: List<T>, nombre: (T) -> String): List<T> {
            // Primero el nombre completo más largo que calce: «polo manga larga» antes que «polo». Si no, el que comparta más palabras.
            for (como in listOf<(String) -> Int>({ esta(it) }, { algo(it) })) {
                val m = cosas.map { it to como(nombre(it)) }.filter { it.second > 0 }
                val tope = m.maxOfOrNull { it.second } ?: continue
                return m.filter { it.second == tope }.map { it.first }
            }
            return emptyList()
        }
        val nombrados = mejores(l) { it.nombre }
        // Una talla como «M» o «32» solo vale después del producto o de una palabra que la anuncie; si no, puede ser una cantidad.
        fun corta(o: Producto.Opcion, x: Producto): Boolean {
            val i = p.lastIndexOf(raiz(enLlano(o.nombre)))
            if (i < 0) return false
            val nombre = enLlano(x.nombre).split(' ').map { raiz(it) }
            return p.size <= 2 || (i > 0 && p[i - 1] in ANUNCIA) || p.take(i).any { w -> w.length > 2 && nombre.any { parecido(w, it) } }
        }
        fun opcion(x: Producto): Producto.Opcion? = x.opciones.map { it to if (it.nombre.length <= 3) (if (corta(it, x)) 1 else 0) else 0 }.firstOrNull { it.second > 0 }?.first ?: mejores(x.opciones.filter { it.nombre.length > 3 }) { it.nombre }.let { m -> m.firstOrNull { !it.agotada } ?: m.firstOrNull() }
        if (nombrados.isNotEmpty()) {
            val x = nombrados.firstOrNull { it.opciones.isNotEmpty() && opcion(it) != null } ?: nombrados.firstOrNull { it.hay } ?: nombrados[0]
            return Hallado(x, opcion(x), true, if (nombrados.size > 1 && opcion(x) == null) nombrados else emptyList())
        }
        for (x in l.sortedByDescending { it.hay }) opcion(x)?.let { return Hallado(x, it, false) }
        return null
    }

    /**
     * Lo que hay que decir ante un comentario, o null si no es para la tienda.
     * [ya]: se entendió, pero se acaba de contestar lo mismo, así que [Resultado.dice] llega vacío.
     */
    fun llega(usuario: String, nombre: String, mensaje: String, ahora: Long): Resultado? {
        val l = productos
        if (l.isEmpty()) return null
        val u = usuario.lowercase()
        val t = enLlano(mensaje).split(' ').joinToString(" ") { if (it == "q" || it == "k") "que" else it }
        if (t.isEmpty()) return null
        val conT = " $t "
        val pregunta = '?' in mensaje
        if (PIROPO.containsMatchIn(conT)) return null
        falta[u]?.let { f ->
            if (ahora > f.hasta) falta.remove(u)
            else if (t.count { it == ' ' } < 4) f.producto.disponibles.firstOrNull { o -> halla(t, listOf(Producto(1, "\u0000", 0, listOf(o)))) != null }?.let { o ->
                falta.remove(u)
                return confirma(u, nombre, listOf(cosa(f.producto, o, f.cuanto)), ahora)
            }
        }
        // «Quiero dos», «me puede separar una blusa» y también, sin más, «2 de mango».
        val pide = !pregunta && NO_PIDE.none { " $it " in conT } && (PIDE.any { " $it " in conT } || (EMPIEZA_CON.find(t)?.takeIf { CUENTA.none { " $it " in conT } }?.let { m -> CANTIDADES[m.groupValues[1]] ?: m.groupValues[1].toIntOrNull() } ?: 0) in 1..200)
        if (pide) {
            pedido(u, nombre, t, l, ahora)?.let { return it }
            val hay = l.filter { it.hay }
            // «Yo quiero uno», sin decir qué.
            if (hay.isNotEmpty() && t.split(' ').all { it in GENERICAS || it in QUIERE }) return contesta("elige", nombre, "¿Qué te gustaría? ${todo(l, 5)}", ahora)
            if (hay.isNotEmpty() && Regex("(?:\\d{1,3}|${CANTIDADES.keys.joinToString("|")}) de [a-z]{4,}").containsMatchIn(t)) return contesta("no hay", nombre, "De eso no tenemos por ahora. ${todo(l, 5)}", ahora)
        }
        if (CANCELA.any { " $it " in conT }) {
            val p = pedidos.lastOrNull { it.usuario == u && !it.pagado && !it.entregado } ?: return null
            cambia(p, null); falta.remove(u)
            return Resultado("Listo, $nombre. Tu pedido quedó cancelado.", "cancela:$u", true)
        }
        val precio = PRECIO.any { " $it " in conT }
        val lista = LISTA.any { " $it " in conT }
        val hay = HAY.any { " $it " in conT }
        val x = halla(t, l)
        if (x == null) {
            // «¿Hay de fresa?», cuando fresa no está en el catálogo.
            if (hay) Regex(" (?:de|sabor|talla|color|en|tamano) ([a-z0-9]{1,14}) ").find(conT)?.groupValues?.get(1)?.let { w ->
                val con = l.filter { it.disponibles.isNotEmpty() }
                if (w !in SIN_SENTIDO && con.size == 1) return contesta("no:$w", nombre, "De eso no tenemos por ahora. Hay ${conOpciones(con[0])}.", ahora)
            }
            if (lista || (precio && (pregunta || SOLO_PRECIO.any { " $it " in conT }) && t.split(' ').all { it in GENERICAS })) return contesta("lista", nombre, todo(l, 5), ahora)
            return null
        }
        if (!(precio || lista || hay || pregunta)) return null
        if (x.varios.isNotEmpty()) return contesta("varios:" + x.varios.joinToString { "${it.id}" }, nombre, "Tenemos ${unir(x.varios.filter { it.hay }.ifEmpty { return contesta("nada", nombre, "Ya no hay por ahora.", ahora) }.take(5).map { minus(it.nombre) + seguido(it) })}.", ahora)
        val p = x.producto; val o = x.opcion
        val clave = "${p.id}:${o?.nombre.orEmpty()}:$precio"
        if (p.agotado || (o != null && o.agotada) || !p.hay) {
            val otras = if (o != null && !p.agotado && p.disponibles.isNotEmpty()) " Todavía hay ${unir(p.disponibles.map { decirOpcion(it) })}." else l.filter { it.hay && it.id != p.id }.let { if (it.isEmpty()) "" else " Tenemos ${unir(it.take(3).map { q -> minus(q.nombre) })}." }
            return contesta(clave, nombre, "Ya no hay ${entero(p, o)} por ahora.$otras", ahora)
        }
        if (o != null) return contesta(clave, nombre, "Sí, hay ${entero(p, o)}${aCuanto(p, o)}.", ahora)
        return contesta(clave, nombre, "Sí, hay ${conOpciones(p)}.", ahora)
    }

    private fun contesta(clave: String, nombre: String, texto: String, ahora: Long): Resultado {
        val antes = dicho[clave]
        if (antes != null && ahora - antes in 0..Contesta.ESPERA) return Resultado("", clave)
        dicho[clave] = ahora
        return Resultado("Hola, $nombre. $texto", clave)
    }

    private fun pedido(u: String, nombre: String, t: String, l: List<Producto>, ahora: Long): Resultado? {
        if (ultimo == "$u|$t" && ahora - ultimoMs < 20_000) return Resultado("", "repetido", true)
        val cosas = ArrayList<Pedido.Cosa>()
        val sinOpcion = ArrayList<Pair<Producto, Int>>()
        var agotado = ""
        var deAntes: Producto? = null
        for (parte in t.split(Regex(" y | mas | tambien ")).filter { it.isNotBlank() }) {
            val previo = deAntes
            // «Dos de mango y uno de papaya»: lo segundo es del mismo producto.
            val x = (if (previo != null) halla(parte, l).let { h -> if (h == null || h.porNombre) h else halla(parte, listOf(previo)) ?: h } else halla(parte, l)) ?: continue
            deAntes = x.producto
            val n = cuantos(parte, x)
            when {
                x.varios.isNotEmpty() -> return contesta("cual:" + x.varios.joinToString { "${it.id}" }, nombre, "¿Cuál te gustaría? Hay ${unir(x.varios.filter { it.hay }.take(5).map { minus(it.nombre) + seguido(it) })}.", ahora).let { Resultado(it.dice, it.clave, true) }
                !x.producto.hay || x.opcion?.agotada == true -> agotado = entero(x.producto, x.opcion)
                x.opcion == null && x.producto.disponibles.size > 1 -> sinOpcion.add(x.producto to n)
                else -> cosas.add(cosa(x.producto, x.opcion ?: x.producto.disponibles.firstOrNull(), n))
            }
        }
        if (cosas.isEmpty() && sinOpcion.isEmpty() && agotado.isEmpty()) return null
        ultimo = "$u|$t"; ultimoMs = ahora
        if (cosas.isEmpty() && sinOpcion.isEmpty()) return Resultado("Lo siento, $nombre. Ya no hay $agotado por ahora.", "agotado", true)
        val pide = sinOpcion.firstOrNull()
        if (pide != null) falta[u] = Falta(pide.first, pide.second, ahora + 3 * 60_000L)
        val cual = if (pide != null) " ¿${mayus(minus(pide.first.nombre))} de cuál? Hay ${unir(pide.first.disponibles.map { decirOpcion(it) })}." else ""
        if (cosas.isEmpty()) return Resultado("$nombre, claro que sí.$cual", "cual", true)
        val r = confirma(u, nombre, cosas, ahora)
        return Resultado(r.dice + cual + if (agotado.isNotEmpty()) " Pero ya no hay $agotado por ahora." else "", r.clave, true)
    }

    private fun confirma(u: String, nombre: String, cosas: List<Pedido.Cosa>, ahora: Long): Resultado {
        val p = anota(u, nombre, cosas, ahora)
        val total = if (p.cosas.all { it.precio > 0 }) (if (p.cosas.size > cosas.size) " En total, " else " Son ") + Producto.soles(p.total) + "." else ""
        return Resultado("Anotado, $nombre: ${unir(cosas.map { hablado(it) })}.$total", "pedido", true)
    }

    private fun cosa(p: Producto, o: Producto.Opcion?, n: Int) = Pedido.Cosa(n, nombreCon(p, o) + if (o != null) " ${nexo(o)}${o.nombre}" else "", precio(p, o))

    private fun hablado(c: Pedido.Cosa): String {
        val q = decirTallas(minus(c.que))
        return if (c.cuanto == 1) singular(q).let { articulo(it) + it } else plural(q).let { Numeros.antes(c.cuanto.toLong(), it.substringBefore(' ').endsWith("as")) + " " + it }
    }

    private fun articulo(t: String) = if (t.substringBefore(' ').let { it.endsWith("a") || it.endsWith("ión") }) "una " else "un "

    private fun cuantos(parte: String, x: Hallado): Int {
        // El número de una talla no es una cantidad: «quiero el pantalón 32».
        val talla = x.opcion?.nombre?.let { enLlano(it).split(' ') } ?: emptyList()
        for (w in parte.split(' ')) { if (w in talla) continue; (CANTIDADES[w] ?: w.toIntOrNull())?.let { if (it in 1..200) return it } }
        return 1
    }

    // ---------- Decir ----------

    private fun nexo(o: Producto.Opcion): String = if (TALLAS.matches(o.nombre.trim())) "talla " else when (rubro()) { Rubro.COMIDA -> if (enLlano(o.nombre) in TAMANOS) "" else "de "; Rubro.ROPA, Rubro.BELLEZA -> if (enLlano(o.nombre).startsWith("talla")) "" else "en "; else -> "" }
    private fun decirOpcion(o: Producto.Opcion): String = decirTallas((if (TALLAS.matches(o.nombre.trim())) "talla " else "") + minus(o.nombre)).removePrefix("talla ")
    /** «Torta grande», pero «marcianos de mango». */
    private fun nombreCon(p: Producto, o: Producto.Opcion?) = if (o != null && enLlano(o.nombre) in TAMANOS) singular(p.nombre) else p.nombre
    private fun entero(p: Producto, o: Producto.Opcion?): String = decirTallas(minus(nombreCon(p, o)) + if (o != null) " ${nexo(o)}${minus(o.nombre)}" else "")
    private fun aCuanto(p: Producto, o: Producto.Opcion? = null): String = precio(p, o).let { if (it > 0) ", a ${Producto.soles(it)}" else "" }

    /** «marcianos de maracuyá, mango y papaya, a un sol». */
    fun conOpciones(p: Producto, tope: Int = 8): String {
        val o = p.disponibles
        if (o.isEmpty()) return minus(p.nombre) + seguido(p)
        val propios = o.any { it.precio > 0 && it.precio != p.precio } && ofertaHasta <= 0
        if (propios) return "${minus(p.nombre)}: " + unir(o.take(tope).map { decirOpcion(it) + aCuanto(p, it).replace(", a", " a") })
        val tallas = o.all { TALLAS.matches(it.nombre.trim()) }
        val como = if (tallas) (if (o.size == 1) "en talla " else "en tallas ") else nexo(o[0]).ifEmpty { "en " }
        return "${minus(p.nombre)} $como${unir(o.take(tope).map { decirOpcion(it) })}${if (o.size > tope) " y más" else ""}${aCuanto(p)}"
    }

    /** El precio sin pausa; si las opciones cuestan distinto, desde cuánto. */
    private fun seguido(p: Producto): String {
        val x = if (ofertaHasta > 0 && p.id == ofertaId) emptyList() else p.disponibles.map { precio(p, it) }.filter { it > 0 }
        return if (x.distinct().size > 1) " desde ${Producto.soles(x.minOrNull()!!)}" else (x.firstOrNull() ?: precio(p)).let { if (it > 0) " a ${Producto.soles(it)}" else "" }
    }

    private fun todo(l: List<Producto>, tope: Int): String {
        val hay = l.filter { it.hay }
        if (hay.isEmpty()) return "Por ahora se nos agotó todo."
        if (hay.size == 1) return "Tenemos ${conOpciones(hay[0])}."
        return "Tenemos ${unir(hay.take(tope).map { minus(it.nombre) + seguido(it) })}" + if (hay.size > tope) ", y más cosas." else "."
    }

    private fun comoPedir(p: Producto) = "Para pedir, escriban: quiero ${singular(entero(p, p.disponibles.firstOrNull())).let { articulo(it) + it }}."
    /** Lo que escribiría un cliente, sin las letras de las tallas en palabras. */
    fun ejemploDePedido(p: Producto): String { val o = p.disponibles.firstOrNull(); return (if (o != null && enLlano(o.nombre) in TAMANOS) "Quiero 1 " + minus(nombreCon(p, o)) else "Quiero 2 " + plural(minus(p.nombre))) + if (o != null) " ${nexo(o)}${o.nombre}" else "" }

    private var vuelta = 0

    /** El comercial de turno: rota los productos, el anuncio propio y los recordatorios. Null si no hay nada que anunciar. */
    fun comercial(trato: String, anuncio: String, recuerdos: List<String>): Dicho? {
        val hay = productos.filter { it.hay }
        val a = mayus(trato.trim().ifEmpty { rubro().trato })
        val t = ArrayList<String>()
        if (hay.size > 1) t.add("¡$a, aprovechen! ${todo(hay, 4)}")
        for (p in hay) t.add(if (t.size % 2 == 0) "¡$a, aprovechen que tenemos ${conOpciones(p, 5)}! ${comoPedir(p)}" else "¡Atención, ${minus(a)}! Hay ${conOpciones(p, 5)}. ${comoPedir(p)}")
        for (l in anuncio.split('\n').map { it.trim() }.filter { it.isNotEmpty() }) t.add(l)
        if (hay.isNotEmpty() || t.isNotEmpty()) for (r in recuerdos.filter { it.isNotBlank() && !Regex("^(por ahora )?(no|todavia no|aun no) ").containsMatchIn(enLlano(it) + " ") }) t.add("$a, un dato: ${minus(r.trim())}".let { if (it.last().isLetterOrDigit()) "$it." else it })
        if (t.isEmpty()) return null
        val x = t[vuelta++ % t.size]
        return Dicho(x, COMERCIAL)
    }

    companion object {
        const val OFERTA = -224L
        const val COMERCIAL = -225L
        const val PEDIDO = -226L

        private val PIDE = listOf("quiero", "quisiera", "dame", "deme", "me llevo", "apartame", "apartamelo", "aparteme", "separame", "separeme", "anotame", "anoteme", "me das", "para mi", "me separas", "me apartas", "pido", "vendeme", "resérvame", "reservame", "mandame", "enviame", "separar", "apartar", "reservar", "quiero comprar", "me separa", "me aparta", "me guarda", "guardame", "me anota", "me vende", "deseo")
        private val EMPIEZA_CON = Regex("^(?:yo |a mi |hola |casera |casero |amiga |senora )?([a-z]+|\\d{1,3}) (?:de |del |la |el |[a-z]{4,})")
        private val NO_PIDE = listOf("quiero ver", "quiero saber", "quiero preguntar", "cuanto", "precio", "no quiero", "un saludo", "saludame", "quisiera saber", "quisiera ver", "ya no",
            "quiero verte", "quisiera verte", "quiero que", "quiero ir", "quiero ser", "quiero estar", "quiero bailar", "quiero cantar", "quiero decir", "quiero decirte", "quiero conocerte")
        /** «Una blusa así tenía mi hermana» no es un pedido, aunque empiece con cantidad. */
        private val CUENTA = listOf("tenia", "tengo", "tuve", "tiene", "compre", "use", "uso", "usaba", "vi", "perdi")
        /** «Te queda lindo ese vestido» es un piropo, no pregunta si quedan. */
        private val PIROPO = Regex(" (?:te|le) quedan? (?:muy |super |re |tan |bien |lind|bonit|hermos|genial|perfect|precios|espectacular|chevere|mejor |guap|divin)")
        private val CANCELA = listOf("cancela mi pedido", "cancelar mi pedido", "ya no quiero", "cancelame", "cancele mi pedido", "anula mi pedido")
        private val PRECIO = listOf("cuanto", "cuantos soles", "precio", "precios", "a como", "costo", "cuesta", "cuestan", "vale", "valen", "sale", "salen")
        private val SOLO_PRECIO = listOf("cuanto", "cuantos", "precio", "precios", "a como", "costo")
        private val LISTA = listOf("que sabores", "que sabor", "cuales son los sabores", "que tienes", "que tiene", "que tienen", "que vendes", "que venden", "que vende", "que productos", "que hay", "que modelos", "que tallas", "que colores", "que tonos", "que opciones", "catalogo",
            "que ofreces", "que ofrecen", "de que sabores", "de que sabor", "de que son", "cuales tienes", "cuales tienen", "que mas tienes", "que mas hay", "sabores")
        private val HAY = listOf("hay", "tienes", "tiene", "tienen", "queda", "quedan", "tendra", "tendran", "tendras", "vendes", "venden", "te queda", "les queda", "habra", "disponible", "aun hay", "todavia hay")
        /** Con esto y nada más, «cuánto cuesta» pregunta por lo que se está vendiendo. */
        private val GENERICAS = (listOf("cuanto", "cuantos", "soles", "sol", "a", "como", "precio", "precios", "costo", "cuesta", "cuestan", "vale", "valen", "sale", "salen", "esta", "estan", "es", "son", "el", "la", "los", "las", "de", "del", "eso", "esos", "esas", "esto", "estos", "esta", "ese", "esa",
            "todo", "todos", "producto", "productos", "cada", "uno", "una", "cu", "por", "favor", "porfa", "porfavor", "me", "das", "da", "dan", "dame", "hola", "buenas", "tardes", "noches", "dias", "buenos", "amiga", "amigo", "casera", "casero", "caserita", "senora", "seno", "y", "que", "cual", "tiene", "tienen", "xfa", "pls", "x")).toSet()
        private val QUIERE = setOf("yo", "quiero", "quisiera", "uno", "una", "un", "comprar", "pedir", "comprarte", "comprarles", "deseo", "hacer", "pedido", "llevar", "me", "anotame", "vendeme", "apartame", "separame", "dos", "tres")
        private val ANUNCIA = setOf("talla", "en", "de", "la", "el", "numero", "color", "tamano")
        private val VACIAS = setOf("de", "del", "la", "el", "los", "las", "con", "para", "en", "un", "una", "y", "a")
        private val SIN_SENTIDO = setOf("todo", "verdad", "nuevo", "donde", "que", "cual", "ti", "mi", "eso", "esos", "esas", "la", "el", "los", "las", "vivo", "live", "edad", "venta", "oferta", "tu", "casa", "hoy", "serio", "stock", "tienda", "peru", "lima")
        private val TAMANOS = setOf("grande", "chico", "chica", "mediano", "mediana", "pequeno", "pequena", "familiar", "personal", "entero", "entera", "media", "medio")
        private val TALLAS = Regex("(?:xxs|xs|s|m|l|xl|xxl|xxxl|2xl|3xl|\\d{1,2})", RegexOption.IGNORE_CASE)
        private val CANTIDADES = mapOf("un" to 1, "una" to 1, "uno" to 1, "dos" to 2, "tres" to 3, "cuatro" to 4, "cinco" to 5, "seis" to 6, "siete" to 7, "ocho" to 8, "nueve" to 9, "diez" to 10, "doce" to 12, "quince" to 15, "veinte" to 20, "par" to 2, "docena" to 12)
        private val LETRAS = mapOf("xxs" to "doble equis ese", "xs" to "equis ese", "s" to "ese", "m" to "eme", "l" to "ele", "xl" to "equis ele", "xxl" to "doble equis ele", "xxxl" to "triple equis ele", "2xl" to "dos equis ele", "3xl" to "tres equis ele")
        private val TALLA_EN = Regex("\\btalla (xxs|xs|s|m|l|xl|xxl|xxxl|2xl|3xl)\\b", RegexOption.IGNORE_CASE)

        /** Las letras de una talla se dicen por su nombre: «talla eme». */
        fun decirTallas(t: String): String = TALLA_EN.replace(t) { "talla " + LETRAS.getValue(it.groupValues[1].lowercase()) }

        fun unir(l: List<String>): String = if (l.size < 2) l.joinToString("") else l.dropLast(1).joinToString(", ") + (if (Regex("^h?i(?!e)", RegexOption.IGNORE_CASE).containsMatchIn(l.last())) " e " else " y ") + l.last()

        private fun mayus(t: String) = t.replaceFirstChar { it.uppercase() }
        /** «Marcianos» en medio de una frase; «Nike» se queda igual si no va sola la primera mayúscula. */
        private fun minus(t: String) = if (t.length > 1 && t[1].isUpperCase()) t else t.replaceFirstChar { it.lowercase() }

        /** Une singular y plural: «marciano» y «marcianos», «pantalón» y «pantalones». */
        private fun raiz(w: String): String = if (w.length > 5 && w.endsWith("es") && w[w.length - 3] in "nrldz") w.dropLast(2) else if (w.length > 3 && w.endsWith("s")) w.dropLast(1) else if (w.length > 4 && w.endsWith("e") && w[w.length - 2] in "nrld") w.dropLast(1) else w

        /** Perdona una letra equivocada en palabras largas: «maracuya» y «maracuja». */
        private fun parecido(a: String, b: String): Boolean {
            if (a == b) return true
            if (a.length < 5 || b.length < 5 || kotlin.math.abs(a.length - b.length) > 1) return false
            var i = 0; while (i < minOf(a.length, b.length) && a[i] == b[i]) i++
            var j = 0; while (j < minOf(a.length, b.length) - i && a[a.length - 1 - j] == b[b.length - 1 - j]) j++
            return maxOf(a.length, b.length) - i - j <= 1 && i > 0
        }

        private fun porPalabra(t: String, f: (String) -> String): String {
            val p = t.split(' ').toMutableList()
            for (i in p.indices) { if (p[i] in setOf("de", "con", "para", "en", "talla", "sin", "a")) break; p[i] = f(p[i]) }
            return p.joinToString(" ")
        }
        private fun vocal(c: Char) = c.lowercaseChar() in "aeiouáéíóú"
        fun singular(t: String): String = porPalabra(t) { w -> when {
            w.endsWith("iones") || w.endsWith("ones") -> w.dropLast(4) + "ón"
            w.length > 4 && w.endsWith("es") && w[w.length - 3] in "rlnd" && vocal(w[w.length - 4]) -> w.dropLast(2)
            w.length > 3 && w.endsWith("s") && vocal(w[w.length - 2]) -> w.dropLast(1)
            else -> w } }
        fun plural(t: String): String = porPalabra(t) { w -> when { w.isEmpty() || w.last().lowercaseChar() == 's' || w.last().isDigit() -> w; w.endsWith("ón") -> w.dropLast(2) + "ones"; vocal(w.last()) -> w + "s"; w.endsWith("z") -> w.dropLast(1) + "ces"; w.last().isLetter() -> w + "es"; else -> w } }
    }
}
