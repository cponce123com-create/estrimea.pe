package pe.botonera.live.chat

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors

/** Un regalo o un botón por monedas: qué suena cuando llega, en qué lives y cómo se dice. */
class RegaloActivity : Activity() {

    private lateinit var r: Regalo
    private lateinit var tipo: TipoLive
    private lateinit var cuerpo: LinearLayout
    private lateinit var rollo: ScrollView
    private lateinit var imagenes: Imagenes
    private val hilo = Handler(Looper.getMainLooper())
    private val trabajo = Executors.newSingleThreadExecutor()
    private val parlante = Parlante()
    private val grabadora = Grabadora()

    /** Lo que se elija vale en todos los tipos de live, no solo en [tipo]. */
    private var todos = false
    private var abierto = NADA
    private var error = ""
    private var ocupado = ""
    private var suena = ""
    private var micro: ImageView? = null
    private var tiempo: TextView? = null

    private val s get() = Motor.sonidos
    private val esNivel get() = r.id < 0
    /** El número con que se guarda lo que se está eligiendo. */
    private val num get() = if (todos) r.id else Sonidos.clave(r.id, tipo)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Motor.prepara(this)
        volumeControlStream = AudioManager.STREAM_MUSIC
        val id = intent.getLongExtra("id", 0)
        r = Motor.catalogo.busca(id) ?: Regalo(id, intent.getStringExtra("nombre").orEmpty(), intent.getIntExtra("monedas", 0), intent.getStringExtra("imagen").orEmpty())
        tipo = TipoLive.de(intent.getIntExtra("tipo", 0))
        val aqui = Sonidos.clave(id, tipo)
        todos = b?.getBoolean("todos") ?: (tipo == TipoLive.CLASICO || (s.propio(aqui) == null && !s.callado(aqui) && !esNivel && (s.propio(id) != null || s.callado(id))))
        imagenes = Imagenes(this)
        cuerpo = columna(16)
        rollo = ScrollView(this).apply { setBackgroundColor(Tema.FONDO); fitsSystemWindows = true; isFillViewport = true; addView(cuerpo) }
        setContentView(rollo)
    }

    override fun onSaveInstanceState(b: Bundle) { super.onSaveInstanceState(b); b.putBoolean("todos", todos) }
    override fun onResume() { super.onResume(); arma() }
    override fun onStop() { grabadora.termina(); calla(); Motor.lector.grabando = false; super.onStop() }
    override fun onDestroy() { imagenes.cierra(); trabajo.shutdown(); super.onDestroy() }

    private fun calla() { parlante.corta(); Motor.callaEfectos(); if (!Motor.encendido) Motor.lector.calla() }

    private fun arma() {
        if (isDestroyed) return
        val y = rollo.scrollY
        cuerpo.removeAllViews()
        micro = null; tiempo = null
        val f = cuerpo.pon(fila())
        f.pon(icono(R.drawable.ic_volver, "Volver") { finish() }, 44, 48)
        val dibujo = f.pon(ImageView(this), 56, 56, izquierda = 4)
        if (esNivel) { dibujo.setImageResource(R.drawable.ic_moneda); dibujo.imageTintList = ColorStateList.valueOf(Tema.AMBAR) } else imagenes.pon(dibujo, r)
        val t = f.pon(columna(), 0, -2, 1f, izquierda = 12)
        t.pon(letra(if (esNivel) r.nombre else Motor.comoSeDice(r), 20f, Tema.TEXTO, true).apply { maxLines = 2 })
        t.pon(letra(listOf(if (esNivel) "" else if (r.monedas == 1) "1 moneda" else "${r.monedas} monedas", tipo.nombre).filter { it.isNotEmpty() }.joinToString(" · "), 14f, tipo.color, true), arriba = 2)
        f.pon(icono(R.drawable.ic_leer, "Escuchar como en el live", Tema.SOBRE_MENTA) { calla(); Motor.pruebaRegalo(r, tipo) }.apply { background = toque(forma(Tema.MENTA, dp(24)), dp(24)) }, 48, 48)
        if (tipo == TipoLive.HINCHAS && !esNivel) equipo()
        sonido()
        donde()
        if (!esNivel) nombre()
        rollo.post { rollo.scrollTo(0, y) }
    }

    /** En el live de hinchas, para qué equipo suma este regalo. */
    private fun equipo() {
        val h = Motor.hinchas
        val t = cuerpo.pon(tarjeta(), arriba = 14)
        t.pon(letra("Para quién es", 14f, Tema.SUAVE, true))
        t.pon(elige(listOf(0 to (h.equipo(0)?.nombre ?: "Mi equipo"), 1 to (h.equipo(1)?.nombre ?: "El rival"), -1 to "Según quién"), { h.ladoDe(r) }) { Motor.ajustes.ponTextoLive("hincha_regalos", h.conLado(r, it)) }, arriba = 8)
    }

    // ---------- Qué suena ----------

    private fun sonido() {
        val t = cuerpo.pon(tarjeta(), arriba = 14)
        t.pon(letra("Qué suena", 14f, Tema.SUAVE, true))
        if (ocupado.isNotEmpty()) { t.pon(letra(ocupado, 17f, Tema.AMBAR, true), arriba = 10); return }
        val callado = s.callado(num)
        val suyo = if (callado) null else s.de(num)
        val otro = if (callado || suyo != null) null else s.para(if (esNivel) Regalo(0, "", r.monedas, "") else r, r.monedas, Motor.catalogo, if (todos) TipoLive.CLASICO else tipo)
        val hay = suyo ?: otro
        val f = t.pon(fila(), arriba = 6)
        f.pon(icono(if (callado) R.drawable.ic_silencio else if (suena == "este") R.drawable.ic_parar else R.drawable.ic_leer, "Escuchar el sonido", if (hay != null) Tema.MENTA else Tema.SUAVE) {
            if (hay != null) toca("este") { s.lee(hay) } }, 48, 48)
        val x = f.pon(columna(), 0, -2, 1f, izquierda = 4)
        x.pon(letra(if (callado) "No suena" else hay?.titulo ?: "Sin sonido", 18f, if (suyo != null) Tema.TEXTO else Tema.SUAVE, true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
        val origen = when {
            callado -> "Solo se agradece con voz."
            suyo?.deFabrica == true -> "Viene con Strimea.pe."
            suyo != null -> if (todos && tipo != TipoLive.CLASICO) "En todos tus lives." else ""
            otro == null -> ""
            !esNivel && otro.id == r.id && !otro.deFabrica -> "Es el que tiene en todos tus lives."
            otro.deFabrica && otro.id > 0 -> "Viene con Strimea.pe."
            else -> "Suena por sus monedas."
        }
        if (origen.isNotEmpty()) x.pon(letra(origen, 13f, Tema.SUAVE), arriba = 2)
        if (error.isNotEmpty()) t.pon(letra(error, 14f, Tema.AMBAR), arriba = 10)

        val b = t.pon(fila(), arriba = 14)
        b.pon(ficha(R.drawable.ic_efectos, "Efectos", Tema.MENTA, 56) { abre(EFECTOS) }, 0, -2, 1f)
        b.pon(ficha(R.drawable.ic_voces, "Mi voz", Tema.ROJO, 56) { abre(VOZ) }, 0, -2, 1f)
        b.pon(ficha(R.drawable.ic_carpeta, "Mi celular", Tema.AMBAR, 56) { edita(true) }, 0, -2, 1f)
        if (!esNivel) b.pon(ficha(R.drawable.ic_silencio, "Que no suene", Tema.SUAVE, 56) { calla(); abierto = NADA; error = ""; s.calla(num); alElegir(); arma() }, 0, -2, 1f)

        if (abierto == VOZ) graba(t)
        if (abierto == EFECTOS) efectos(t, hay?.titulo.orEmpty())
        if (suyo != null && !suyo.deFabrica) t.pon(interruptor("Agradecer también con voz", "Primero suena el audio y después el agradecimiento.", suyo.gracias) {
            s.guarda(Sonido(suyo.id, suyo.titulo, suyo.desdeMs, suyo.hastaMs, suyo.volumen, it)) }, arriba = 10)
        if (suyo != null || callado) {
            val d = t.pon(fila(), arriba = 10)
            if (suyo != null) d.pon(boton("Recortar") { edita(false) }, 0, -2, 1f)
            d.pon(boton(if (callado) "Que vuelva a sonar" else "Quitar") { calla(); if (callado) s.restaura(num) else s.quita(num); arma() }, 0, -2, 1f, izquierda = if (suyo != null) 8 else 0)
        } else if (todos && s.tieneFabrica(r.id)) t.pon(boton("Volver al audio de Strimea.pe") { calla(); s.restaura(r.id); arma() }, arriba = 10)
    }

    private fun abre(que: Int) { if (grabadora.grabando) { grabadora.termina(); return }; calla(); error = ""; abierto = if (abierto == que) NADA else que; arma() }

    private fun toca(cual: String, abre: () -> VozNatural.Audio) {
        if (suena == cual) { parlante.corta(); return }
        calla()
        suena = cual
        parlante.suena(listOf(Parlante.Parte(1f) { abre() })) { if (suena == cual) { suena = ""; arma() } }
        arma()
    }

    /** Los efectos de la app y los audios que ya puso en otros regalos, para no buscarlos otra vez. */
    private fun efectos(t: LinearLayout, puesto: String) {
        val mios = s.prestables(num)
        fun pieza(clave: String, titulo: String, abre: () -> VozNatural.Audio): View = fila().apply {
            val si = titulo == puesto
            background = toque(forma(Tema.PIEZA_ALTA, dp(14), if (si) Tema.MENTA else Tema.PIEZA_ALTA, dp(2)), dp(14))
            pon(icono(if (suena == clave) R.drawable.ic_parar else R.drawable.ic_leer, "Escuchar: $titulo", Tema.MENTA) { toca(clave, abre) }, 42, 50)
            pon(letra(titulo, 14f, Tema.TEXTO, true).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END }, 0, -2, 1f)
            contentDescription = "Usar: $titulo" + if (si) ", elegido" else ""
            setOnClickListener { usa(titulo, null, abre) }
        }
        if (mios.isNotEmpty()) {
            t.pon(letra("Tus audios", 14f, Tema.SUAVE, true), arriba = 14)
            t.rejilla(mios.map { x -> pieza("mio${x.id}", x.titulo) { s.lee(x) } }, 2, 8, 8)
        }
        t.pon(letra("Efectos de Strimea.pe", 14f, Tema.SUAVE, true), arriba = 14)
        t.rejilla(s.efectos.map { e -> pieza(e.archivo, e.titulo) { s.lee(e) } }, 2, 8, 8)
    }

    /** Pone un audio en este regalo. [gracias] nulo deja lo que ya estaba. */
    private fun usa(titulo: String, gracias: Boolean?, abre: () -> VozNatural.Audio) {
        calla()
        val n = num
        val g = gracias ?: s.propio(n)?.gracias ?: true
        ocupado = "Guardando"; error = ""; abierto = NADA
        arma()
        var ms = 0
        val tarea = Runnable {
            val bien = try { val a = abre(); ms = (a.muestras.size * 1000L / a.hz).toInt(); Audios.escribeWav(s.corte(n), a); true } catch (_: Throwable) { false }
            hilo.post {
                ocupado = ""
                if (bien) { s.original(n).delete(); s.guarda(Sonido(n, titulo, 0, ms, 100, g)); if (n == r.id) alElegir() } else error = "No se pudo guardar. Revisa si queda espacio en el celular."
                if (!isDestroyed) { if (bien) s.propio(n)?.let { x -> toca("este") { s.lee(x) } }; arma() }
            }
        }
        if (trabajo.isShutdown) Thread(tarea).start() else trabajo.execute(tarea)
    }

    /** Si vale para todos los lives, ninguno se queda con otro distinto. */
    private fun alElegir() { if (todos && tipo != TipoLive.CLASICO) s.olvidaTipos(r.id) }

    private fun edita(elige: Boolean) {
        calla()
        startActivity(Intent(this, SonidoActivity::class.java).putExtra("id", r.id).putExtra("nombre", r.nombre).putExtra("monedas", r.monedas).putExtra("imagen", r.imagen)
            .putExtra("elige", elige).putExtra("tipo", if (todos) 0 else tipo.numero).putExtra("en_todos", todos && tipo != TipoLive.CLASICO))
    }

    // ---------- Grabar ----------

    private fun graba(t: LinearLayout) {
        micro = ImageView(this).apply {
            setImageResource(R.drawable.ic_voces); scaleType = ImageView.ScaleType.CENTER; imageTintList = ColorStateList.valueOf(Tema.TEXTO)
            background = toque(forma(Tema.ROJO, dp(40)), dp(40)); contentDescription = "Grabar mi voz"
            setOnClickListener { if (grabadora.grabando) grabadora.termina() else pideMicro() }
        }
        t.pon(columna().apply { setGravity(Gravity.CENTER_HORIZONTAL); pon(micro!!, 76, 76) }, arriba = 16)
        tiempo = t.pon(letra("Toca y grábalo", 15f, Tema.SUAVE).apply { gravity = Gravity.CENTER }, arriba = 8)
    }

    private fun pideMicro() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) graba()
        else requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 7)
    }

    override fun onRequestPermissionsResult(pedido: Int, permisos: Array<out String>, d: IntArray) {
        if (pedido != 7 || d.isEmpty()) return
        if (d[0] == PackageManager.PERMISSION_GRANTED) { graba(); return }
        // Si ya no se puede volver a preguntar, el permiso solo se da en los ajustes del celular.
        if (!shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
            aviso("Activa el micrófono en los permisos de Strimea.pe")
            try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) } catch (_: Exception) { }
        } else { error = "Sin el permiso del micrófono no se puede grabar."; arma() }
    }

    private fun graba() {
        calla()
        error = ""
        // Mientras graba, la app no habla: si no, se metería en la grabación.
        Motor.lector.grabando = true
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        micro?.apply { setImageResource(R.drawable.ic_parar); contentDescription = "Terminar la grabación" }
        tiempo?.apply { text = "Grabando. Toca para terminar"; setTextColor(Tema.ROJO) }
        grabadora.graba({ nivel, x ->
            micro?.apply { val e = 0.95f + nivel * 0.2f; scaleX = e; scaleY = e }
            tiempo?.text = "Grabando 0:${x.toString().padStart(2, '0')}. Toca para terminar"
        }) { a, e ->
            Motor.lector.grabando = false
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (a == null) { error = e; arma() } else usa(Sonidos.VOZ, false) { a }
        }
    }

    // ---------- Dónde y cómo se dice ----------

    private fun donde() {
        if (tipo == TipoLive.CLASICO) { cuerpo.pon(letra("Vale en todos tus tipos de live, salvo donde le pongas otro.", 14f, Tema.SUAVE), arriba = 12); return }
        val t = cuerpo.pon(tarjeta(), arriba = 12)
        t.pon(letra("Dónde suena", 14f, Tema.SUAVE, true))
        t.pon(elige(listOf(0 to "Solo en ${tipo.nombre}", 1 to "En todos"), { if (todos) 1 else 0 }) { cambia(it == 1) }, arriba = 8)
    }

    private fun cambia(a: Boolean) {
        if (a == todos) return
        calla(); abierto = NADA; error = ""
        val aqui = Sonidos.clave(r.id, tipo)
        if (!a) { todos = false; arma(); return }
        if (s.propio(aqui) == null && !s.callado(aqui)) { todos = true; arma(); return }
        // Lo que ya eligió aquí pasa a sonar en todos.
        fun ya() { s.aTodos(r.id, tipo); todos = true; arma() }
        if (s.propio(r.id) == null && !s.callado(r.id) && !s.enOtros(r.id, tipo)) { ya(); return }
        AlertDialog.Builder(this).setTitle("¿Que suene en todos?").setMessage("Reemplaza lo que le pusiste en tus otros tipos de live.")
            .setPositiveButton("Sí, en todos") { _, _ -> ya() }.setNegativeButton("Cancelar", null).setOnDismissListener { arma() }.show()
    }

    private fun nombre() {
        val t = cuerpo.pon(tarjeta(), arriba = 12)
        t.pon(letra("Cómo se dice", 14f, Tema.SUAVE, true))
        t.pon(campoTexto(s.nombre(r.id), r.nombre) { s.ponNombre(r.id, it) }.apply { setSingleLine(true); contentDescription = "Cómo se dice" }, arriba = 8)
    }

    private companion object { const val NADA = 0; const val EFECTOS = 1; const val VOZ = 2 }
}
