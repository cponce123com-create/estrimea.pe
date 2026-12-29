package pe.botonera.live.chat

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.widget.LinearLayout
import android.widget.ScrollView

/** Evita que el celular cierre la app en pleno live para ahorrar batería. */
object Cuidado {

    /** Lo que hay que activar en cada marca, además del permiso de batería, y la pantalla donde está. */
    class Marca(val pasos: String, val boton: String, vararg val pantallas: Pair<String, String>)

    fun marca(fabricante: String = Build.MANUFACTURER.orEmpty()): Marca? {
        val f = fabricante.lowercase()
        return when {
            listOf("xiaomi", "redmi", "poco").any { it in f } -> Marca("Activa «Inicio automático» para Strimea.pe.", "Abrir inicio automático",
                "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity")
            listOf("huawei", "honor").any { it in f } -> Marca("En «Inicio de aplicaciones», pon Strimea.pe en manual y activa las tres opciones.", "Abrir inicio de aplicaciones",
                "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
                "com.hihonor.systemmanager" to "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity")
            listOf("oppo", "realme", "oneplus").any { it in f } -> Marca("Permite el inicio automático y la actividad en segundo plano de Strimea.pe.", "Abrir ajustes de la app",
                "com.coloros.safecenter" to "com.coloros.safecenter.startupapp.StartupAppListActivity")
            "vivo" in f -> Marca("Permite el inicio en segundo plano de Strimea.pe.", "Abrir ajustes de la app",
                "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")
            listOf("tecno", "infinix", "itel", "transsion").any { it in f } -> Marca("Permite el inicio automático de Strimea.pe en los ajustes de la app o en Phone Master.", "Abrir ajustes de la app")
            "samsung" in f -> Marca("En Batería, elige «Sin restricciones».", "Abrir ajustes de la app")
            else -> null
        }
    }

    fun libre(c: Context): Boolean = try {
        (c.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(c.packageName)
    } catch (_: Exception) { true }

    fun ajustesApp(c: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}"))

    /** Si la lectura que empezó en [desde] la cortó el celular, y no una actualización ni un reinicio. */
    fun corto(c: Context, desde: Long): Boolean = try {
        val encendido = System.currentTimeMillis() - SystemClock.elapsedRealtime()
        desde > encendido && desde > c.packageManager.getPackageInfo(c.packageName, 0).lastUpdateTime
    } catch (_: Exception) { false }

    /** Las instrucciones y sus botones. */
    fun pinta(a: Activity, t: LinearLayout) {
        val m = marca()
        t.pon(a.letra("Muchos celulares cierran las apps que no están en pantalla para ahorrar batería.", 14f, Tema.SUAVE), arriba = 4)
        if (libre(a)) t.pon(a.letra("Listo: tu celular ya no la restringe por batería.", 14f, Tema.MENTA), arriba = 10)
        else t.pon(a.boton("Permitir que siga activa", true) {
            abre(a, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${a.packageName}")), Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), ajustesApp(a))
        }, arriba = 12)
        if (m != null) {
            t.pon(a.letra("En tu celular falta un paso más. ${m.pasos} El nombre puede variar un poco.", 14f, Tema.SUAVE), arriba = 14)
            t.pon(a.boton(m.boton) {
                abre(a, *(m.pantallas.map { Intent().setClassName(it.first, it.second) } + ajustesApp(a)).toTypedArray())
            }, arriba = 10)
        }
    }

    private fun abre(a: Activity, vararg i: Intent) {
        for (x in i) try { a.startActivity(x); return } catch (_: Exception) {}
        a.aviso("Búscalo en los ajustes de tu celular, en Batería.")
    }
}

/** Qué pasa con los datos. Si cambias esto, cambia también servidor/privacidad.html. */
object Privacidad {
    const val LICENCIA = "https://www.openslr.org/73/"
    const val CREDITO = "Se generan en tu celular con Pocket TTS, de Kyutai (CC BY 4.0), e imitan grabaciones de voluntarios peruanos publicadas por Google en OpenSLR 73 (CC BY-SA 4.0). Los nombres son inventados. No las uses para engañar ni para hacerte pasar por otra persona."

    private val PARTES = listOf(
        "En tu celular" to "La app procesa comentarios, nombres y fotos del chat para acompañar el live. Algunas preguntas, pedidos y datos de batallas pueden guardarse en tu dispositivo. " +
            "Tu tienda, sus pedidos, las fotos que elijas y tus canciones se guardan solo aquí; el catálogo sale cuando tú lo compartes. " +
            "Tus ajustes, tus audios y la lista de personas en silencio se quedan aquí, igual que los resultados de tus batallas y un registro técnico de las últimas, que solo sale si tú lo exportas. También los pedidos y las preguntas del modo Venta: solo salen si tú compartes la lista. El micrófono solo se enciende cuando lo tocas para grabar tu voz, y lo que grabas se queda en tu celular. Las voces naturales se generan sin internet; las del celular dependen de su propio motor de voz.",
        "Con quién se conecta" to "Con TikTok, para recibir el chat, los regalos y las fotos. Con Euler Stream, un servicio externo que firma la conexión: recibe el número de la sala del live y tu llave, si pusiste una. " +
            "Como en cualquier página web, ambos ven tu dirección de internet. No se pide tu contraseña de TikTok.",
        "Si entraste con PIN" to "Quien administra la app ve el usuario que escribiste, si tocaste «Seguir», el modelo de tu celular, la versión, y cuándo y cuántas veces la abriste. " +
            "Sirve para dar o pausar el acceso. Se guarda en un servidor alojado en Render y Neon. Puedes pedirle que borre tus datos; al hacerlo, pierdes el acceso.",
        "Consultas de privacidad" to "Escríbenos a elcarloponce@gmail.com para consultas o solicitudes sobre tus datos. Los plazos de conservación de servicios externos dependen de sus políticas.",
        "Las voces" to CREDITO,
        "TikTok" to "Strimea.pe es independiente. No pertenece a TikTok ni está aprobada por ellos.")

    fun muestra(a: Activity) {
        val c = a.columna(20)
        for ((titulo, texto) in PARTES) {
            c.pon(a.letra(titulo, 16f, Tema.TEXTO, true), arriba = if (c.childCount == 0) 0 else 16)
            c.pon(a.letra(texto, 14f, Tema.SUAVE), arriba = 4)
        }
        val d = AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert).setTitle("Privacidad")
            .setView(ScrollView(a).apply { addView(c) })
            .setPositiveButton("Cerrar", null)
            .setNeutralButton("Licencia de las voces") { _, _ -> a.abreEnlace(LICENCIA) }
            .create()
        d.window?.setBackgroundDrawable(android.graphics.drawable.InsetDrawable(forma(Tema.PIEZA, a.dp(20)), a.dp(16)))
        d.show()
        d.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(Tema.MENTA)
        d.getButton(AlertDialog.BUTTON_NEUTRAL)?.setTextColor(Tema.SUAVE)
    }
}
