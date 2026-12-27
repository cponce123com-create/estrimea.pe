package pe.botonera.live.chat

/** Contesta en voz alta las preguntas que se repiten en un live, para que quien transmite no tenga que hacerlo. No depende de Android. */
class Contesta(private val texto: (clave: String) -> String, private val propias: () -> String) {

    /** [frases] bastan por sí solas. Las [cortas] solo cuentan si el mensaje es breve o lleva signo de pregunta. */
    class Tema(val clave: String, val nombre: String, val pista: String, val frases: List<String>, val cortas: List<String> = emptyList())

    private val dicho = HashMap<String, Long>()

    fun olvida() = dicho.clear()

    /** La respuesta, o null si no es una pregunta conocida, no tiene respuesta escrita o se acaba de contestar. */
    fun responde(mensaje: String, nombre: String, ahora: Long): String? = busca(mensaje)?.let { (clave, r) -> cierra(clave, r, nombre, ahora) }

    /** Sabe contestar esto, aunque lo acabe de decir. */
    fun conoce(mensaje: String): Boolean = busca(mensaje) != null

    private fun busca(mensaje: String): Pair<String, String>? {
        val t = enLlano(Filtro.habla(mensaje))
        if (t.isEmpty()) return null
        val breve = '?' in mensaje || t.count { it == ' ' } < 3
        for ((claves, respuesta) in lista(propias())) {
            if (claves.any { val k = enLlano(it); k.isNotEmpty() && " $k " in " $t " && (' ' in k || breve) }) return "propia:" + claves[0] to respuesta
        }
        for (x in TEMAS) {
            val r = texto(x.clave).trim()
            if (r.isEmpty()) continue
            if (x.frases.any { " $it " in " $t " } || (breve && x.cortas.any { " $it " in " $t " })) return x.clave to if (x.clave == LUGAR) lugar(r) else r
        }
        return null
    }

    private fun cierra(clave: String, respuesta: String, nombre: String, ahora: Long): String? {
        // Si varias personas preguntan lo mismo a la vez, basta una respuesta.
        val antes = dicho[clave]
        if (antes != null && ahora - antes in 0..ESPERA) return null
        dicho[clave] = ahora
        val r = respuesta.trim().replaceFirstChar { it.uppercase() }
        return "Hola, $nombre. $r" + if (r.last().isLetterOrDigit()) "." else ""
    }

    companion object {
        private val SALUDOS = listOf("como estas", "como esta", "como estan", "como te va", "que tal", "todo bien", "como te llamas", "como se llama", "que haces", "me lees", "me escuchas", "me saludas")
        private val DUDA = listOf("cuanto", "precio", "tienes", "tienen", "hay", "venden", "vendes", "hacen", "haces", "envian", "donde", "cuando", "como", "puedo", "aceptan", "se puede", "cual", "cuales",
            "hasta que", "a que", "de que", "que marca", "que material", "que medida", "que medidas", "que ofertas", "es nuevo", "es original", "son nuevos", "son nuevas", "son originales", "tu whatsapp", "tu numero", "su numero", "numero de", "aceptas", "envias", "entregan", "puedes", "me puedes", "cambia", "cambiame", "ya yapee", "ya pague", "ya te yapee", "ya te pague", "ya deposite", "ya hice el", "ya te hice el", "rebaja", "me rebajas", "descuento", "precio por", "contraentrega", "pago contra", "contra entrega", "pago al recibir")

        /** Parece una pregunta de verdad, de las que conviene contestar. */
        fun esDuda(mensaje: String): Boolean {
            val t = " ${enLlano(mensaje)} "
            if (t.count { it.isLetter() } < 4 || SALUDOS.any { " $it " in t }) return false
            return '?' in mensaje || DUDA.any { t.startsWith(" $it ") }
        }

        const val LUGAR = "lugar"
        const val ESPERA = 30_000L

        /** Si solo escribió la ciudad, se arma la frase. */
        fun lugar(r: String): String {
            val p = enLlano(r).split(' ').firstOrNull().orEmpty()
            return if (p in setOf("estoy", "estamos", "soy", "somos", "nos", "me", "en", "te", "les", "transmito", "transmitimos", "vivo", "vivimos", "hoy", "ahora")) r else "Nos encontramos en $r"
        }

        /** «palabras, otras palabras = respuesta», una por línea. */
        fun lista(t: String): List<Pair<List<String>, String>> = t.split('\n').mapNotNull { l ->
            val i = l.indexOf('=')
            if (i < 1) return@mapNotNull null
            val c = l.substring(0, i).split(',').map { it.trim() }.filter { it.isNotEmpty() }
            val r = l.substring(i + 1).trim()
            if (c.isEmpty() || r.isEmpty()) null else c to r
        }

        private fun f(t: String) = t.split(',').map { it.trim() }

        val TEMAS = listOf(
            Tema(LUGAR, "¿De dónde eres? ¿Dónde estás?", "San Ramón, Chanchamayo",
                f("de donde eres, de donde son, de donde es usted, de donde es, de donde transmites, de donde transmiten, de donde estas, desde donde, donde estas, donde estan, donde te encuentras, donde se encuentran, donde queda, donde quedan, " +
                    "donde vives, donde es eso, en que ciudad, en que lugar, en que parte, que ciudad, que lugar es, en que pais, que pais, de que ciudad, de que pais, de que parte, donde recojo, donde puedo recoger, donde es la tienda, donde esta la tienda, donde tienes tu tienda, tienda fisica, tienen tienda, tienes tienda, tienen local, tienes local, donde los encuentro, donde te encuentro, donde te ubicas, donde se ubican"), f("ubicacion, direccion, donde es")),
            Tema("envio", "¿Hacen envíos?", "Sí, enviamos a todo el Perú por agencia",
                f("hacen envios, hace envios, haces envios, hacen envio, hace envio, envian a, envias a, hacen delivery, haces delivery, tienen delivery, cuanto el envio, costo de envio, envios a, cuesta el envio, precio del envio, sale el envio, es el envio, esta el envio, entregan a domicilio, hacen entregas, envio gratis"), f("envios, envio, delivery")),
            Tema("precio", "¿Cuánto cuesta?", "Los polos están a 25 soles y las casacas a 80",
                f("cuanto cuesta, cuanto cuestan, cuanto vale, cuanto valen, cuanto esta, cuanto estan, cuanto sale, a cuanto, que precio, cual es el precio, a como, precio por favor, me das precio"), f("precio, precios, costo, cuanto, cuanto es")),
            Tema("pago", "¿Cómo se paga?", "Puedes pagar con Yape, Plin o transferencia",
                f("como pago, como se paga, como puedo pagar, aceptan yape, tienen yape, aceptan plin, aceptan tarjeta, metodos de pago, metodo de pago, formas de pago, forma de pago, como te pago, como les pago, como le pago, donde pago, donde deposito, donde yapeo, numero yapeo, numero de yape, numero de plin, numero de cuenta"), f("yape, plin")),
            Tema("compra", "¿Cómo compro? ¿WhatsApp?", "Escríbeme por mensaje interno y coordinamos",
                f("como compro, como puedo comprar, como comprar, como pido, como hago mi pedido, como hago el pedido, tu whatsapp, su whatsapp, tu numero, su numero, como te contacto, como los contacto, donde compro, como te compro, como les compro, como le compro, como hago para comprar, como se compra, como hago un pedido, como se pide"), f("whatsapp, whatsap, wasap, watsap")),
            Tema("talla", "¿Qué tallas o colores hay?", "Tenemos de la S a la XL, en negro, blanco y azul",
                f("que tallas, que talla, tienen talla, hay talla, hay en talla, que colores, en otro color, en que colores, en que tallas"), f("tallas, talla, colores")),
            Tema("hora", "¿Hasta qué hora?", "Estamos en vivo hasta las 10 de la noche",
                f("hasta que hora, a que hora, que horario, que dias"), f("horario, horarios")),
            Tema("cancion", "¿Qué canción es?", "Escribe aquí la canción que está sonando",
                f("que cancion es, cual es la cancion, como se llama la cancion, nombre de la cancion, que musica es, como se llama esa cancion, como se llama el tema"), f("cancion")))
    }
}
