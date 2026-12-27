package pe.botonera.live.chat

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/** Las pantallas de la rockola: lo que suena, el repertorio y la cola. [agrega] abre el explorador para elegir canciones. */
class PantallaRockola(private val a: Activity, private val ir: (String) -> Unit, private val otraVez: () -> Unit, private val agrega: () -> Unit) {
    private val s get() = Motor.ajustes
    private val r get() = Motor.rockola
    private val color = TipoLive.ROCKOLA.color
    /** Cómo va la copia de las canciones; vacío si no se está copiando. */
    var copiando = ""
    private var ahora: TextView? = null
    private var vistos = ""

    fun arma(c: LinearLayout, que: String) { ahora = null; if (que == "canciones") canciones(c) else cola(c); vistos = firma() }

    private fun firma() = "${r.cola.size}:${r.suena?.id}:${Motor.musicaEnPausa}:${Motor.oyendo}:$copiando"
    fun pinta() { if (firma() != vistos) otraVez() else ahora?.text = Motor.comoVaLaRockola(false) }

    /** Cuándo hay que volver a armar la pantalla principal. */
    fun clave() = "${Motor.encendido}:${r.canciones.size}:${r.cola.size}:${Motor.musicaEnPausa}:${r.suena?.id}"

    fun principal(c: LinearLayout) {
        ahora = null
        val n = r.canciones.size
        val lista = a.ficha(R.drawable.ic_rockola, "Canciones", color) { ir("canciones") }.insignia(a, n)
        val ajustar = a.ficha(R.drawable.ic_ajustes, "Ajustar", Tema.SUAVE) { ir("tipo") }
        if (n == 0) {
            c.pon(a.letra("Arma tu rockola", 18f, Tema.TEXTO, true))
            nota(c, "Elige tus MP3, todos de una vez. Cada canción recibe un número y tu público la pide con un regalo.")
            c.pon(a.boton("Elegir mis canciones", true) { agrega() }, arriba = 12)
            c.rejilla(listOf(ajustar), 4, 4, 10); return
        }
        val anuncia = a.ficha(R.drawable.ic_anuncio, "Invitar", color) { if (Motor.fase == Fase.EN_VIVO) Motor.lanza(Accion.ROCKOLA)?.let { a.aviso(it) } else Motor.pruebaRockola() }
        if (!Motor.encendido) {
            c.pon(a.letra("Tu rockola está lista", 18f, Tema.TEXTO, true))
            nota(c, "Se pide con un regalo de ${Motor.rangoDeMonedas()}. Conéctate a tu live y empieza sola.")
            c.rejilla(listOf(lista, anuncia, ajustar), 4, 4, 10); return
        }
        // Lo que suena ya se lee arriba, junto a la cuenta.
        c.rejilla(listOf(pausa(a) { otraVez() }, a.ficha(R.drawable.ic_saltar, "Siguiente", color) { Motor.siguienteCancion() }, a.ficha(R.drawable.ic_cola, "Cola", Tema.AMBAR) { ir("cola") }.insignia(a, r.cola.size), lista), 4, 4, 0)
        c.rejilla(listOf(anuncia) + TipoLive.ROCKOLA.acciones.filter { it != Accion.ROCKOLA }.map { x -> a.ficha(x.dibujo, x.nombre, color) { Motor.lanza(x)?.let { a.aviso(it) } } } + ajustar, 4, 4, 6)
    }

    // ---------- Repertorio ----------

    private fun canciones(c: LinearLayout) {
        val l = r.canciones
        if (copiando.isNotEmpty()) c.pon(a.tarjeta()).pon(a.letra(copiando, 16f, Tema.MENTA, true))
        else c.pon(a.boton(if (l.isEmpty()) "Elegir mis canciones" else "Agregar canciones", true) { agrega() })
        if (l.isEmpty()) { nota(c, "Puedes marcar muchas a la vez. Se copian a la app, así que luego puedes borrar o mover los archivos.", 12); return }
        nota(c, if (Motor.encendido) "Toca una para ponerla. Si suena una que alguien pidió, va enseguida." else "Toca una para escucharla.", 12)
        for ((i, x) in l.withIndex()) {
            val si = Motor.oyendo == x.id || r.suena?.id == x.id
            val f = c.pon(a.fila().apply { background = toque(forma(if (si) Tema.PIEZA_ALTA else Tema.PIEZA, a.dp(14)), a.dp(14)); setPadding(a.dp(12), a.dp(4), a.dp(4), a.dp(4)); minimumHeight = a.dp(58) }, arriba = 6)
            f.pon(a.letra("${i + 1}", 18f, color, true).apply { gravity = Gravity.CENTER }, 34)
            val n = f.pon(a.columna(), 0, -2, 1f, izquierda = 8)
            n.pon(a.letra(x.nombre, 16f, Tema.TEXTO, true).apply { maxLines = 2 })
            n.pon(a.letra(Rockola.reloj(x.ms) + if (si) " · sonando" else "", 13f, if (si) Tema.MENTA else Tema.SUAVE), arriba = 1)
            f.pon(a.icono(R.drawable.ic_editar, "Editar ${x.nombre}", Tema.SUAVE) { edita(x, i + 1) }, 46, 46)
            f.contentDescription = "${i + 1}. ${x.nombre}"
            f.setOnClickListener { Motor.tocaDeLaLista(x.id)?.let { m -> a.aviso(m) }; otraVez() }
        }
        c.pon(a.boton("Enviar la lista") {
            try { a.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, r.escrita()), "Enviar por")) } catch (_: Exception) { a.aviso("No se pudo compartir") }
        }, arriba = 14)
        nota(c, "Para que tu público la vea, compártela en tu grupo o en un video.", 6)
    }

    private fun edita(x: Cancion, numero: Int) {
        val c = a.columna(20)
        var nombre = x.nombre; var n = "$numero"
        c.pon(a.letra("Nombre", 15f, Tema.SUAVE))
        c.pon(a.campoTexto(nombre, "Grupo - Canción") { nombre = it }.apply { contentDescription = "Nombre de la canción"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES }, arriba = 6)
        nota(c, "Así la dirá la app.", 4)
        c.pon(a.letra("Número", 15f, Tema.SUAVE), arriba = 12)
        c.pon(a.campoTexto(n, "1") { n = it }.apply { contentDescription = "Número de la canción"; inputType = InputType.TYPE_CLASS_NUMBER }, arriba = 6)
        val v = AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert).setTitle("Editar canción").setView(c)
            .setPositiveButton("Guardar") { _, _ -> r.renombra(x.id, nombre); n.toIntOrNull()?.let { if (it != numero) r.mueve(x.id, it) }; otraVez() }
            .setNeutralButton("Quitar") { _, _ -> Motor.borraCancion(x.id); otraVez() }.setNegativeButton("Cancelar", null).create()
        v.window?.setBackgroundDrawable(android.graphics.drawable.InsetDrawable(forma(Tema.PIEZA, a.dp(20)), a.dp(16)))
        v.show()
        v.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(Tema.MENTA); v.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(Tema.SUAVE); v.getButton(AlertDialog.BUTTON_NEUTRAL)?.setTextColor(Tema.ROJO)
    }

    // ---------- Cola ----------

    private fun cola(c: LinearLayout) {
        val t = c.pon(a.tarjeta())
        ahora = t.pon(a.letra(Motor.comoVaLaRockola(true), 16f, Tema.TEXTO, true).apply { setLineSpacing(0f, 1.2f) })
        val l = r.cola
        if (l.isEmpty()) { nota(c, "Cuando alguien mande el regalo y elija, aparecerá aquí.", 12); return }
        for ((i, x) in l.withIndex()) {
            val f = c.pon(a.fila().apply { background = forma(Tema.PIEZA, a.dp(14)); setPadding(a.dp(12), a.dp(6), a.dp(4), a.dp(6)); minimumHeight = a.dp(58) }, arriba = 8)
            f.pon(a.letra("${i + 1}", 18f, color, true).apply { gravity = Gravity.CENTER }, 34)
            val n = f.pon(a.columna(), 0, -2, 1f, izquierda = 8)
            n.pon(a.letra(if (x.cancion == 0) "Está eligiendo" else "${r.numero(x.cancion)}. ${r.cancion(x.cancion)?.nombre.orEmpty()}", 16f, if (x.cancion == 0) Tema.AMBAR else Tema.TEXTO, true).apply { maxLines = 2 })
            n.pon(a.letra(if (x.usuario.isEmpty()) "La pusiste tú" else Filtro.nombreEscrito(x.nombre, x.usuario), 13f, Tema.SUAVE), arriba = 1)
            f.pon(a.icono(R.drawable.ic_borrar, "Quitar de la cola", Tema.SUAVE) {
                AlertDialog.Builder(a).setTitle("¿Quitarla de la cola?").setMessage(if (x.usuario.isEmpty()) null else "La ganó con su regalo.").setPositiveButton("Quitar") { _, _ -> r.quitaDeLaCola(x); otraVez() }.setNegativeButton("Cancelar", null).show()
            }, 46, 46)
        }
    }

    /** Lo que se cambia una vez: qué regalo vale, el volumen y qué pasa cuando nadie pide. */
    fun ajustes(t: LinearLayout) {
        t.pon(a.letra("Qué regalo pide una canción", 16f), arriba = 16)
        val f = t.pon(a.fila(), arriba = 8)
        val sirven = a.letra("", 14f, Tema.MENTA)
        fun di() { val x = Motor.regalosDeRockola(6); sirven.text = if (x.isEmpty()) "Los nombres aparecerán cuando la app baje la lista de regalos." else "Sirven: ${x.joinToString(", ")}." }
        fun numero(k: String, dice: String): EditText = a.campoTexto("${s.numeroLive(k)}", "20") { x -> x.toIntOrNull()?.let { if (it > 0) s.ponNumeroLive(k, it) }; di() }.apply { inputType = InputType.TYPE_CLASS_NUMBER; contentDescription = dice; filters = arrayOf(android.text.InputFilter.LengthFilter(6)) }
        f.pon(a.letra("De", 15f, Tema.SUAVE), -2); f.pon(numero("rock_min", "Desde cuántas monedas"), 0, -2, 1f, izquierda = 8)
        f.pon(a.letra("a", 15f, Tema.SUAVE), -2, izquierda = 8); f.pon(numero("rock_max", "Hasta cuántas monedas"), 0, -2, 1f, izquierda = 8); f.pon(a.letra("monedas", 15f, Tema.SUAVE), -2, izquierda = 8)
        t.pon(sirven, arriba = 8); di()
        nota(t, "Varios regalos pequeños seguidos también valen si juntos llegan a esa cantidad.", 4)
        t.pon(a.deslizador("Volumen de la música", 10, 100, s.numeroLive("rock_volumen"), { "$it %" }) { s.ponNumeroLive("rock_volumen", it) }, arriba = 14)
        t.pon(a.interruptor("Leer comentarios mientras suena", "La música baja sola cuando habla la voz. Apagado, los comentarios solo se ven en la pantalla.", s.numeroLive("rock_lee") == 1) { s.ponNumeroLive("rock_lee", if (it) 1 else 0) }, arriba = 8)
        t.pon(a.interruptor("Música aunque nadie pida", "Sigue con canciones al azar. Si alguien pide, la suya entra al toque.", s.numeroLive("rock_sola") == 1) { s.ponNumeroLive("rock_sola", if (it) 1 else 0) })
    }

    private fun nota(t: LinearLayout, x: String, arriba: Int = 4) = t.pon(a.letra(x, 14f, Tema.SUAVE), arriba = arriba)

    companion object {
        val PANTALLAS = mapOf("canciones" to "Tus canciones", "cola" to "Cola de canciones")

        fun pausa(c: android.content.Context, lado: Int = 60, al: () -> Unit) = Motor.musicaEnPausa.let { p -> c.ficha(if (p) R.drawable.ic_leer else R.drawable.ic_pausa, if (p) "Seguir canción" else "Pausar canción", TipoLive.ROCKOLA.color, lado) { Motor.musicaEnPausa = !p; al() } }
    }
}
