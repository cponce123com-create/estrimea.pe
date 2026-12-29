package pe.botonera.live.chat

import android.Manifest
import android.app.Activity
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
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors

/** Un momento del live: lo narra tu voz o la de la app, y lleva el efecto que elijas. */
class MomentoActivity : Activity() {

    private lateinit var m: Sonidos.Companion.Momento
    private lateinit var cuerpo: LinearLayout
    private lateinit var rollo: ScrollView
    private val hilo = Handler(Looper.getMainLooper())
    private val trabajo = Executors.newSingleThreadExecutor()
    private val parlante = Parlante()
    private val grabadora = Grabadora()

    private var error = ""
    private var ocupado = ""
    private var eligiendo = false
    private var suena = 0L
    private var suenaEfecto = ""
    private var micro: ImageView? = null
    private var aro: View? = null
    private var tiempo: TextView? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Motor.prepara(this)
        volumeControlStream = AudioManager.STREAM_MUSIC
        val id = intent.getLongExtra("id", 0)
        m = Sonidos.DE_JUEGOS.firstOrNull { it.id == id } ?: run { finish(); return }
        eligiendo = b?.getBoolean("eligiendo") ?: false
        cuerpo = columna(16)
        rollo = ScrollView(this).apply { setBackgroundColor(Tema.FONDO); fitsSystemWindows = true; isFillViewport = true; addView(cuerpo) }
        setContentView(rollo)
    }

    override fun onSaveInstanceState(b: Bundle) { super.onSaveInstanceState(b); b.putBoolean("eligiendo", eligiendo) }
    override fun onResume() { super.onResume(); if (this::cuerpo.isInitialized) arma() }
    override fun onStop() { grabadora.termina(); calla(); Motor.lector.grabando = false; super.onStop() }
    override fun onDestroy() { trabajo.shutdown(); super.onDestroy() }

    private fun calla() { parlante.corta(); Motor.callaEfectos(); if (!Motor.encendido) Motor.lector.calla() }

    private fun arma() {
        val y = rollo.scrollY
        cuerpo.removeAllViews()
        micro = null; aro = null; tiempo = null
        val f = cuerpo.pon(fila())
        f.pon(icono(R.drawable.ic_volver, "Volver") { finish() }, 44, 48)
        f.pon(ImageView(this).apply { setImageResource(m.dibujo); imageTintList = ColorStateList.valueOf(m.color) }, 30, 30, izquierda = 4)
        f.pon(letra(m.nombre, 21f, Tema.TEXTO, true), 0, -2, 1f, izquierda = 10)
        f.pon(icono(R.drawable.ic_leer, "Escuchar como en el live", Tema.SOBRE_MENTA) { parlante.corta(); Motor.pruebaRegalo(Regalo(m.id, m.nombre, 0, "")) }.apply {
            background = toque(forma(Tema.MENTA, dp(24)), dp(24)) }, 48, 48)
        voz()
        efecto()
        rollo.post { rollo.scrollTo(0, y) }
    }

    // ---------- La voz ----------

    private fun voz() {
        val s = Motor.sonidos
        val t = cuerpo.pon(tarjeta(), arriba = 14)
        t.pon(letra("La voz", 14f, Tema.SUAVE, true))
        if (m.fijo.isEmpty()) t.pon(letra("Aquí la app no habla: solo suena lo que pongas.", 15f, Tema.SUAVE), arriba = 6)
        else t.pon(letra("«${m.fijo}»", 19f, Tema.TEXTO, true).apply { setLineSpacing(0f, 1.1f) }, arriba = 6)
        val tomas = s.tomas(m.id)
        for ((i, id) in tomas.withIndex()) {
            val f = t.pon(fila().apply { background = forma(Tema.PIEZA_ALTA, dp(16)) }, arriba = if (i == 0) 14 else 8)
            f.pon(icono(if (suena == id) R.drawable.ic_parar else R.drawable.ic_leer, "Escuchar tu voz ${i + 1}", Tema.MENTA) { if (suena == id) parlante.corta() else toca(id) }, 52, 52)
            f.pon(letra(if (tomas.size == 1) "Tu voz" else "Tu voz ${i + 1}", 16f, Tema.TEXTO, true), 0, -2, 1f)
            f.pon(letra("%.1f s".format((s.propio(id)?.duraMs ?: 0) / 1000f), 14f, Tema.SUAVE), -2)
            f.pon(icono(R.drawable.ic_borrar, "Borrar tu voz ${i + 1}", Tema.SUAVE) { parlante.corta(); s.quita(id); arma() }, 52, 52)
        }
        if (error.isNotEmpty()) t.pon(letra(error, 14f, Tema.AMBAR), arriba = 12)
        if (s.tomaLibre(m.id) != null) {
            val caja = FrameLayout(this)
            aro = View(this).apply { background = forma(0x33FF6F70, dp(60)); alpha = 0f }
            caja.addView(aro, FrameLayout.LayoutParams(dp(92), dp(92), Gravity.CENTER))
            micro = ImageView(this).apply {
                setImageResource(R.drawable.ic_voces); scaleType = ImageView.ScaleType.CENTER; imageTintList = ColorStateList.valueOf(Tema.TEXTO)
                background = toque(forma(Tema.ROJO, dp(40)), dp(40)); contentDescription = "Grabar mi voz"
                setOnClickListener { if (grabadora.grabando) grabadora.termina() else pideMicro() }
            }
            caja.addView(micro, FrameLayout.LayoutParams(dp(76), dp(76), Gravity.CENTER))
            t.pon(caja, -1, 116, arriba = 8)
            tiempo = t.pon(letra(ocupado.ifEmpty { if (tomas.isEmpty()) "Toca y dilo con tu voz" else "Graba otra: se van turnando" }, 15f, Tema.SUAVE).apply { gravity = Gravity.CENTER })
        } else t.pon(letra("Tienes ${Sonidos.TOMAS} grabaciones y se van turnando. Borra una para grabar otra.", 14f, Tema.SUAVE), arriba = 12)
        if (tomas.isNotEmpty() && m.resto.isNotEmpty())
            t.pon(interruptor("Que la app complete", "Después de ti dice lo que cambia: «${m.resto}»", s.completa(m.id)) { s.ponModo(m.id, completa = it) }, arriba = 10)
    }

    private fun toca(id: Long) {
        calla()
        suena = id
        val s = Motor.sonidos.propio(id) ?: return
        parlante.suena(listOf(Parlante.Parte(1f) { Motor.sonidos.lee(s) })) { if (suena == id) { suena = 0; if (!isDestroyed) arma() } }
        arma()
    }

    private fun pideMicro() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) graba()
        else requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 7)
    }

    override fun onRequestPermissionsResult(pedido: Int, permisos: Array<out String>, r: IntArray) {
        if (pedido != 7 || r.isEmpty()) return
        if (r[0] == PackageManager.PERMISSION_GRANTED) { graba(); return }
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
        aro?.alpha = 1f
        tiempo?.apply { text = "Grabando. Toca para terminar"; setTextColor(Tema.ROJO) }
        grabadora.graba({ nivel, s ->
            aro?.apply { val e = 0.85f + nivel * 0.45f; scaleX = e; scaleY = e }
            tiempo?.text = "Grabando 0:${s.toString().padStart(2, '0')}. Toca para terminar"
        }) { a, e ->
            Motor.lector.grabando = false
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val id = Motor.sonidos.tomaLibre(m.id)
            if (a == null || id == null) { error = e; if (!isDestroyed) arma(); return@graba }
            ocupado = "Guardando"
            if (!isDestroyed) arma()
            guarda({ Audios.escribeWav(Motor.sonidos.corte(id), a) }) {
                Motor.sonidos.guarda(Sonido(id, "Mi voz: ${m.nombre}", 0, (a.muestras.size * 1000L / a.hz).toInt(), 100, true))
                if (!isDestroyed) toca(id)
            }
        }
    }

    private fun guarda(hace: () -> Unit, alFin: () -> Unit) {
        val tarea = Runnable {
            val bien = try { hace(); true } catch (_: Throwable) { false }
            hilo.post { ocupado = ""; error = if (bien) "" else "No se pudo guardar. Revisa si queda espacio en el celular."; if (bien) alFin(); if (!isDestroyed) arma() }
        }
        if (trabajo.isShutdown) Thread(tarea).start() else trabajo.execute(tarea)
    }

    // ---------- El efecto ----------

    private fun efecto() {
        val s = Motor.sonidos
        val hay = s.de(m.id)
        val t = cuerpo.pon(tarjeta(), arriba = 12)
        t.pon(letra("El efecto", 14f, Tema.SUAVE, true))
        val f = t.pon(fila(), arriba = 4)
        f.pon(icono(if (suenaEfecto == "este") R.drawable.ic_parar else R.drawable.ic_leer, "Escuchar el efecto", if (hay != null) Tema.MENTA else Tema.PIEZA_ALTA) {
            if (hay != null) { if (suenaEfecto == "este") parlante.corta() else tocaEfecto("este") { s.lee(hay) } } }, 48, 48)
        f.pon(letra(hay?.titulo ?: "Sin efecto", 18f, if (hay != null) Tema.TEXTO else Tema.SUAVE, true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, 0, -2, 1f, izquierda = 4)
        if (hay != null) {
            t.pon(letra("Cómo suena", 14f, Tema.SUAVE), arriba = 8)
            t.pon(elige(listOf(Sonidos.FONDO to "Con la voz", Sonidos.ANTES to "Antes", Sonidos.SOLO to "Sin voz"), { s.modo(m.id) }) { s.ponModo(m.id, modo = it) }, arriba = 6)
        }
        val b = t.pon(fila(), arriba = 14)
        b.pon(ficha(R.drawable.ic_efectos, "Cambiar", Tema.MENTA, 54) { eligiendo = !eligiendo; arma() }, 0, -2, 1f)
        b.pon(ficha(R.drawable.ic_carpeta, "De mi celular", Tema.AMBAR, 54) { edita(true) }, 0, -2, 1f)
        if (hay != null) {
            b.pon(ficha(R.drawable.ic_cortar, "Recortar", persona, 54) { edita(false) }, 0, -2, 1f)
            b.pon(ficha(R.drawable.ic_borrar, "Quitar", Tema.ROJO, 54) { parlante.corta(); s.quita(m.id); arma() }, 0, -2, 1f)
        }
        if (!eligiendo) return
        t.pon(letra("Toca uno para usarlo", 14f, Tema.SUAVE), arriba = 14)
        t.rejilla(s.efectos.map { e ->
            val si = hay?.titulo == e.titulo
            fila().apply {
                background = toque(forma(Tema.PIEZA_ALTA, dp(14), if (si) Tema.MENTA else Tema.PIEZA_ALTA, dp(2)), dp(14))
                pon(icono(if (suenaEfecto == e.archivo) R.drawable.ic_parar else R.drawable.ic_leer, "Escuchar: ${e.titulo}", Tema.MENTA) {
                    if (suenaEfecto == e.archivo) parlante.corta() else tocaEfecto(e.archivo) { s.lee(e) } }, 42, 50)
                pon(letra(e.titulo, 14f, Tema.TEXTO, true).apply { maxLines = 2 }, 0, -2, 1f)
                contentDescription = "Usar: ${e.titulo}" + if (si) ", elegido" else ""
                setOnClickListener { usa(e) }
            }
        }, 2, 8, 8)
    }

    private val persona = Tema.persona("recortar")

    private fun tocaEfecto(cual: String, abre: () -> VozNatural.Audio) {
        calla()
        suenaEfecto = cual
        parlante.suena(listOf(Parlante.Parte(1f) { abre() })) { if (suenaEfecto == cual) { suenaEfecto = ""; if (!isDestroyed) arma() } }
        arma()
    }

    private fun usa(e: Sonidos.Efecto) {
        val s = Motor.sonidos
        val modo = s.modo(m.id)
        eligiendo = false
        if (s.deSerie(m.id)?.archivo == e.archivo) { s.restaura(m.id); tocaEfecto("este") { s.lee(e) }; return }
        guarda({ Audios.escribeWav(s.corte(m.id), s.lee(e)) }) {
            s.original(m.id).delete()
            s.guarda(Sonido(m.id, e.titulo, 0, e.ms, 100, true)); s.ponModo(m.id, modo = modo)
            if (!isDestroyed) tocaEfecto("este") { s.lee(s.propio(m.id)!!) }
        }
    }

    private fun edita(elige: Boolean) {
        parlante.corta()
        startActivity(Intent(this, SonidoActivity::class.java).putExtra("id", m.id).putExtra("nombre", m.nombre).putExtra("elige", elige))
    }
}
