package pe.botonera.live.chat

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView

/** Primera pantalla para quien recién instala la app: usuario, seguir al creador y PIN. */
class PuertaActivity : Activity() {

    private lateinit var puerta: Puerta
    private lateinit var cuerpo: LinearLayout
    private var pin = ""
    private var ocupado = ""
    private var error = ""

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        puerta = Puerta(this)
        cuerpo = columna(20)
        setContentView(ScrollView(this).apply { setBackgroundColor(Tema.FONDO); fitsSystemWindows = true; isFillViewport = true; addView(cuerpo) })
        pin = b?.getString("pin").orEmpty()
        if (puerta.bloqueo.isEmpty()) {
            ocupado = "Conectando. Puede tardar hasta un minuto."
            Puerta.aparte({ puerta.config() }) { e -> if (!isDestroyed) { ocupado = ""; if (e != null && puerta.seguir.isEmpty()) error = e; arma() } }
        }
        arma()
    }

    override fun onSaveInstanceState(b: Bundle) { super.onSaveInstanceState(b); b.putString("pin", pin) }

    private fun arma() {
        cuerpo.removeAllViews()
        cuerpo.pon(letra(getString(R.string.app_name), 28f, Tema.TEXTO, true), arriba = 24)
        cuerpo.pon(letra("Lee en voz alta los comentarios de tu live de TikTok.", 16f, Tema.SUAVE), arriba = 4)

        if (puerta.bloqueo.isNotEmpty()) {
            val t = cuerpo.pon(tarjeta(), arriba = 24)
            t.pon(letra("Acceso en pausa", 18f, Tema.TEXTO, true))
            t.pon(letra(puerta.bloqueo, 15f, Tema.SUAVE), arriba = 6)
            if (error.isNotEmpty()) t.pon(letra(error, 14f, Tema.ROJO), arriba = 10)
            t.pon(boton(if (ocupado.isEmpty()) "Volver a comprobar" else ocupado) {
                if (ocupado.isEmpty()) { ocupado = "Comprobando"; error = ""; arma()
                    Puerta.aparte({ puerta.reintenta() }) { e -> ocupado = ""; error = e.orEmpty(); if (!isDestroyed) { if (puerta.cerrada) arma() else pasa() } } }
            }, arriba = 14)
            return
        }
        if (ocupado.isNotEmpty()) cuerpo.pon(letra(ocupado, 14f, Tema.AMBAR), arriba = 16)

        val u = cuerpo.pon(tarjeta(), arriba = 20)
        u.pon(letra("1. Tu usuario de TikTok", 17f, Tema.TEXTO, true))
        u.pon(campoTexto(puerta.usuario, "@tuusuario") { puerta.usuario = TikTokLive.limpiaUsuario(it) }.apply {
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_VARIATION_URI
        }, arriba = 10)

        var paso = 2
        if (puerta.seguir.isNotEmpty()) {
            val s = cuerpo.pon(tarjeta(), arriba = 12)
            s.pon(letra("${paso++}. Sigue a @${puerta.seguir}", 17f, Tema.TEXTO, true))
            s.pon(letra("Es quien creó esta app. Se abrirá su perfil en TikTok; síguelo y vuelve aquí.", 14f, Tema.SUAVE), arriba = 4)
            s.pon(boton(if (puerta.siguio) "Abrir su perfil otra vez" else "Seguir en TikTok", !puerta.siguio) {
                if (abreEnlace("https://www.tiktok.com/@${puerta.seguir}")) { puerta.siguio = true; arma() }
            }, arriba = 12)
        }

        val p = cuerpo.pon(tarjeta(), arriba = 12)
        p.pon(letra("$paso. PIN de esta semana", 17f, Tema.TEXTO, true))
        p.pon(letra("Son 8 números. Pídeselo a quien te invitó. Solo se usa una vez.", 14f, Tema.SUAVE), arriba = 4)
        val campo: EditText = campoTexto(pin, "00000000") { pin = it.filter { c -> c.isDigit() } }
        campo.setSingleLine(true)
        campo.inputType = InputType.TYPE_CLASS_NUMBER
        campo.filters = arrayOf(InputFilter.LengthFilter(8))
        campo.textSize = 24f
        campo.gravity = Gravity.CENTER
        campo.letterSpacing = 0.2f
        p.pon(campo, arriba = 10)
        if (error.isNotEmpty()) p.pon(letra(error, 14f, Tema.ROJO), arriba = 10)
        p.pon(boton("Entrar", true) { entra() }, arriba = 14)

        if (puerta.equipo.isNotEmpty()) cuerpo.pon(boton("Unirme al equipo") { abreEnlace(puerta.equipo) }, arriba = 12)
        cuerpo.pon(letra("Al entrar, quien administra la app verá tu usuario, si tocaste «Seguir», el modelo de tu celular, la versión, y cuándo y cuántas veces la abres.", 13f, Tema.SUAVE), arriba = 20)
        cuerpo.pon(boton("Ver qué pasa con los datos") { Privacidad.muestra(this) }, arriba = 10)
    }

    private fun entra() {
        if (ocupado.isNotEmpty()) return
        error = when {
            puerta.usuario.length < 2 -> "Escribe tu usuario de TikTok."
            puerta.seguir.isNotEmpty() && !puerta.siguio -> "Primero toca «Seguir en TikTok»."
            pin.length != 8 -> "El PIN tiene 8 números."
            else -> ""
        }
        if (error.isNotEmpty()) { arma(); return }
        currentFocus?.let { (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(it.windowToken, 0) }
        ocupado = "Comprobando el PIN"
        arma()
        val x = pin
        Puerta.aparte({ puerta.entra(x) }) { e ->
            ocupado = ""
            error = e.orEmpty()
            if (!isDestroyed) { if (puerta.cerrada) arma() else pasa() }
        }
    }

    private fun pasa() {
        // Su propio usuario queda puesto, listo para leer su live.
        val a = Ajustes(this)
        if (a.usuario.isEmpty()) a.usuario = puerta.usuario
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}

/** Abre un enlace web. Solo https. */
fun Activity.abreEnlace(u: String): Boolean {
    if (!u.startsWith("https://")) return false
    return try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))); true } catch (_: Exception) { aviso("No se pudo abrir el enlace"); false }
}
