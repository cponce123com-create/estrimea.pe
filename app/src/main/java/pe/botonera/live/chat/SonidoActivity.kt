package pe.botonera.live.chat

import android.app.Activity
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors
import kotlin.math.abs

/** Elige, recorta y prueba el audio de un regalo. */
class SonidoActivity : Activity() {

    private lateinit var regalo: Regalo
    private lateinit var cuerpo: LinearLayout
    private lateinit var imagenes: Imagenes
    private val hilo = Handler(Looper.getMainLooper())
    private val trabajo = Executors.newSingleThreadExecutor()
    private val parlante = Parlante()

    private var audio: VozNatural.Audio? = null
    private var titulo = ""
    private var esNuevo = false
    /** El tipo de live para el que se pone este audio, y el número con que se guarda. */
    private var para = TipoLive.CLASICO
    private var num = 0L
    /** El que trae la app, tal como está, si es el que se está viendo. */
    private var fabrica: Sonido? = null
    private var volumen = 100
    private var gracias = true
    private var nombre = ""
    private var ocupado = ""
    /** Lo marcado antes de abrir otro archivo, por si ese falla. */
    private var antes = 0 to 15_000
    private var error = ""

    private var onda: OndaView? = null
    private var tiempos: TextView? = null
    private var escucha: TextView? = null
    private var sonando = false
    private var suenaDesde = 0

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Motor.prepara(this)
        volumeControlStream = AudioManager.STREAM_MUSIC
        val id = intent.getLongExtra("id", 0)
        regalo = Motor.catalogo.busca(id) ?: Regalo(id, intent.getStringExtra("nombre").orEmpty(), intent.getIntExtra("monedas", 0), intent.getStringExtra("imagen").orEmpty())
        imagenes = Imagenes(this)
        para = TipoLive.de(intent.getIntExtra("tipo", 0))
        num = Sonidos.clave(id, para)
        nombre = Motor.sonidos.nombre(id)
        cuerpo = columna(16)
        setContentView(ScrollView(this).apply { setBackgroundColor(Tema.FONDO); fitsSystemWindows = true; isFillViewport = true; addView(cuerpo) })
        abreActual()
        if (b == null && intent.getBooleanExtra("elige", false)) eligeArchivo()
    }

    /** Muestra el audio que suena ahora con este regalo. */
    private fun abreActual() {
        val id = num
        val s = Motor.sonidos.de(id)
        fabrica = s?.takeIf { it.deFabrica }
        if (s != null) {
            titulo = s.titulo; volumen = s.volumen; gracias = s.gracias
            // Si no está el original, por ejemplo tras recuperar un perfil, se edita el corte ya hecho.
            val o = Motor.sonidos.original(id)
            if (!s.deFabrica && o.exists()) carga(s.desdeMs, s.hastaMs) { Audios.abre(o.path) } else { volumen = 100; carga(0, s.duraMs) { Motor.sonidos.lee(s) } }
        } else { audio = null; esNuevo = false; arma() }
    }

    override fun onStop() { calla(); super.onStop() }
    override fun onDestroy() {
        imagenes.cierra(); trabajo.shutdown()
        if (isFinishing) Motor.sonidos.temporal(num).delete()
        super.onDestroy()
    }

    private fun arma(desde: Int = 0, hasta: Int = 0) {
        cuerpo.removeAllViews()
        onda = null; tiempos = null; escucha = null
        val f = cuerpo.pon(fila())
        f.pon(icono(R.drawable.ic_volver, "Volver") { finish() }, 48, 48)
        if (regalo.id > 0) imagenes.pon(f.pon(ImageView(this), 48, 48, izquierda = 4), regalo)
        val t = columna()
        t.pon(letra(regalo.nombre, 20f, Tema.TEXTO, true))
        val esRango = regalo.id < 0
        val esJuego = Sonidos.DE_JUEGOS.any { it.id == regalo.id }
        t.pon(letra(if (esJuego) "Batallas y juegos" else if (esRango) "Para los regalos sin audio propio" else if (regalo.monedas == 1) "1 moneda" else "${regalo.monedas} monedas", 14f, Tema.SUAVE), arriba = 2)
        if (para != TipoLive.CLASICO) t.pon(letra("Solo en ${para.nombre}", 14f, Tema.MENTA, true), arriba = 2)
        f.pon(t, 0, -2, 1f, izquierda = 12)

        val a = audio
        val c = cuerpo.pon(tarjeta(), arriba = 16)
        if (ocupado.isNotEmpty()) { c.pon(letra(ocupado, 15f, Tema.AMBAR)); return }
        if (error.isNotEmpty()) c.pon(letra(error, 14f, Tema.ROJO))
        if (a == null) {
            c.pon(letra("Sin audio", 17f, Tema.TEXTO, true), arriba = if (error.isEmpty()) 0 else 12)
            c.pon(letra("Elige una canción, un efecto o un video de tu celular. Después lo recortas a tu gusto.", 14f, Tema.SUAVE), arriba = 4)
            c.pon(boton("Elegir audio", true) { eligeArchivo() }, arriba = 14)
        } else {
            c.pon(letra(titulo, 16f, Tema.TEXTO, true).apply { maxLines = 2 })
            if (fabrica != null) c.pon(letra("Viene con Estrimea. Puedes recortarlo, cambiarlo o quitarlo.", 14f, Tema.SUAVE), arriba = 4)
            tiempos = c.pon(letra("", 14f, Tema.MENTA), arriba = 4)
            val o = OndaView(this)
            o.background = forma(Tema.FONDO, dp(14))
            o.clipToOutline = true
            o.contentDescription = "Recorte del audio"
            o.pon(a, desde, hasta)
            o.alCambiar = { pintaTiempos() }
            onda = c.pon(o, -1, 130, arriba = 12)
            c.pon(letra("Arrastra las dos marcas. Para más precisión, acerca con dos dedos.", 13f, Tema.SUAVE), arriba = 8)
            escucha = c.pon(boton("Escuchar el corte", true) { if (sonando) calla() else toca() }, arriba = 12)
            val p = c.pon(fila(), arriba = 8)
            p.pon(boton("Empieza aquí") { ahora()?.let { o.marca(it, o.hastaMs) } }, 0, -2, 1f)
            p.pon(boton("Termina aquí") { ahora()?.let { o.marca(o.desdeMs, it); calla() } }, 0, -2, 1f, izquierda = 8)
            c.pon(ajuste("Inicio") { o.marca((o.desdeMs + it).coerceAtMost(o.hastaMs - 100), o.hastaMs) }, arriba = 8)
            c.pon(ajuste("Final") { o.marca(o.desdeMs, o.hastaMs + it) }, arriba = 4)
            val z = c.pon(fila(), arriba = 8)
            z.pon(boton("Acercar") { o.acerca(2f) }, 0, -2, 1f)
            z.pon(boton("Alejar") { o.acerca(0.5f) }, 0, -2, 1f, izquierda = 8)
            c.pon(deslizador("Volumen", 10, 200, volumen, { "$it %" }) { volumen = it }, arriba = 14)
            c.pon(interruptor(if (esJuego) "Decir también la frase" else "Agradecer también con voz", if (esJuego) "Primero suena el audio y después la voz." else "Primero suena el audio y después el agradecimiento.", gracias) { gracias = it }, arriba = 8)
            pintaTiempos()
        }

        if (!esRango) {
            val n = cuerpo.pon(tarjeta(), arriba = 12)
            n.pon(letra("Cómo se dice", 17f, Tema.TEXTO, true))
            n.pon(letra("Cámbialo si el nombre suena raro o está en otro idioma.", 14f, Tema.SUAVE), arriba = 4)
            n.pon(campoTexto(nombre, regalo.nombre) { nombre = it }.apply { setSingleLine(true) }, arriba = 10)
        }

        cuerpo.pon(boton("Guardar", true) { guarda(false) }, arriba = 16)
        cuerpo.pon(boton("Guardar y probar como en el live") { guarda(true) }, arriba = 8)
        if (a != null) {
            cuerpo.pon(boton("Elegir otro audio") { eligeArchivo() }, arriba = 8)
            cuerpo.pon(boton("Quitar el audio") { calla(); Motor.sonidos.quita(num); audio = null; esNuevo = false; fabrica = null; arma() }, arriba = 8)
        }
        if (fabrica == null && Motor.sonidos.tieneFabrica(num))
            cuerpo.pon(boton("Volver al audio de Estrimea") { calla(); Motor.sonidos.restaura(num); error = ""; esNuevo = false; abreActual() }, arriba = 8)
    }

    private fun ajuste(t: String, mueve: (Int) -> Unit): View {
        val f = fila()
        f.pon(letra(t, 15f, Tema.SUAVE), 0, -2, 1f)
        for ((s, ms) in listOf("−1 s" to -1000, "−0,1" to -100, "+0,1" to 100, "+1 s" to 1000))
            f.pon(boton(s) { mueve(ms) }.apply { textSize = 14f; setPadding(0, 0, 0, 0); minHeight = dp(48); contentDescription = "$t $s" }, 60, 48, izquierda = 6)
        return f
    }

    private fun seg(ms: Int): String = if (ms >= 60_000) "%d:%04.1f".format(ms / 60_000, ms % 60_000 / 1000f) else "%.1f s".format(ms / 1000f)

    private fun pintaTiempos() { onda?.let { tiempos?.text = "De ${seg(it.desdeMs)} a ${seg(it.hastaMs)}: dura ${seg(it.hastaMs - it.desdeMs)}" } }

    // ---------- Escuchar ----------

    private fun ahora(): Int? = if (sonando) suenaDesde + parlante.posicionMs else { aviso("Tócalo mientras lo escuchas"); null }

    private fun toca() {
        val a = audio ?: return
        val o = onda ?: return
        suenaDesde = o.desdeMs
        val d = o.desdeMs; val h = o.hastaMs; val v = volumen
        sonando = true
        escucha?.text = "Detener"
        parlante.suena(listOf(Parlante.Parte(1f) { Audios.corta(a, d, h, v) })) {
            sonando = false
            onda?.cursorMs = -1
            escucha?.text = "Escuchar el corte"
        }
        hilo.post(sigueCursor)
    }

    private val sigueCursor = object : Runnable {
        override fun run() { if (sonando) { onda?.cursorMs = suenaDesde + parlante.posicionMs; hilo.postDelayed(this, 40) } }
    }

    private fun calla() = parlante.corta()

    // ---------- Elegir, abrir y guardar ----------

    private fun eligeArchivo() {
        calla()
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("audio/*", "video/*"))
        try { startActivityForResult(i, 1) } catch (_: Exception) { aviso("Tu celular no tiene un explorador de archivos") }
    }

    override fun onActivityResult(pedido: Int, resultado: Int, datos: Intent?) {
        super.onActivityResult(pedido, resultado, datos)
        val u = datos?.data ?: return
        if (pedido != 1 || resultado != RESULT_OK) return
        onda?.let { antes = it.desdeMs to it.hastaMs }
        ocupado = "Abriendo el audio"
        error = ""
        arma()
        val nuevo = nombreArchivo(u)
        trabajo.execute {
            val f = Motor.sonidos.temporal(num)
            val r = try {
                contentResolver.openInputStream(u)?.use { e -> f.outputStream().use { e.copyTo(it) } } ?: throw java.io.IOException("No se pudo abrir ese archivo.")
                Audios.abre(f.path)
            } catch (e: Throwable) { hilo.post { falla(e) }; return@execute }
            hilo.post {
                if (isDestroyed) return@post
                ocupado = ""; audio = r; titulo = nuevo; esNuevo = true; fabrica = null
                arma(0, minOf(15_000, (r.muestras.size.toLong() * 1000 / r.hz).toInt()))
            }
        }
    }

    private fun carga(desde: Int, hasta: Int, abre: () -> VozNatural.Audio) {
        ocupado = "Abriendo el audio"
        arma()
        trabajo.execute {
            val r = try { abre() } catch (e: Throwable) { hilo.post { falla(e) }; return@execute }
            hilo.post { if (!isDestroyed) { ocupado = ""; audio = r; arma(desde, hasta) } }
        }
    }

    private fun falla(e: Throwable) {
        if (isDestroyed) return
        ocupado = ""
        error = if (e is java.io.IOException && e.message?.endsWith(".") == true) e.message!! else "No se pudo abrir ese audio. Prueba con otro formato, como MP3."
        arma(antes.first, antes.second)
    }

    private fun nombreArchivo(u: Uri): String {
        val n = try {
            contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        } catch (_: Exception) { null }
        return (n ?: "Audio").substringBeforeLast('.').replace('_', ' ').take(60)
    }

    private fun guarda(prueba: Boolean) {
        calla()
        val id = num
        Motor.sonidos.ponNombre(regalo.id, nombre)
        val a = audio
        val o = onda
        if (a == null || o == null) { listo(prueba); return }
        // Sin cambios, sigue siendo el de la app y se renueva cuando ella lo renueve.
        val deLaApp = fabrica
        if (deLaApp != null && volumen == 100 && gracias == deLaApp.gracias && o.desdeMs == 0 && abs(o.hastaMs - deLaApp.hastaMs) < 60) { listo(prueba); return }
        val s = Sonido(id, titulo, o.desdeMs, o.hastaMs, volumen, gracias)
        val nuevo = esNuevo
        ocupado = "Guardando"
        arma()
        trabajo.execute {
            val bien = try {
                Audios.escribeWav(Motor.sonidos.corte(id), Audios.corta(a, s.desdeMs, s.hastaMs, s.volumen))
                if (!nuevo && !Motor.sonidos.original(id).exists()) Audios.escribeWav(Motor.sonidos.original(id), a)
                if (nuevo) { val f = Motor.sonidos.original(id); f.delete(); if (!Motor.sonidos.temporal(id).renameTo(f)) throw java.io.IOException("No se pudo guardar.") }
                true
            } catch (_: Throwable) { false }
            hilo.post {
                ocupado = ""
                if (bien) { Motor.sonidos.guarda(s); esNuevo = false; fabrica = null }
                if (!isDestroyed) {
                    error = if (bien) "" else "No se pudo guardar. Revisa si queda espacio en el celular."
                    if (bien && !prueba) listo(false) else { arma(s.desdeMs, s.hastaMs); if (bien) listo(true) }
                }
            }
        }
    }

    private fun listo(prueba: Boolean) {
        if (prueba) Motor.pruebaRegalo(regalo, para) else { aviso("Guardado"); finish() }
    }
}
