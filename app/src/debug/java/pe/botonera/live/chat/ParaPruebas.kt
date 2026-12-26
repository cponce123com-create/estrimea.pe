package pe.botonera.live.chat

import android.content.ContentProvider
import android.content.ContentValues
import android.net.Uri
import java.io.File

/** En la versión de pruebas, usa el servidor simulado si existe el archivo pruebas.txt con su dirección. */
class ParaPruebas : ContentProvider() {
    override fun onCreate(): Boolean {
        val f = File(context!!.filesDir, "pruebas.txt")
        if (f.exists()) { val u = f.readText().trim(); Puntos.tiktok = u; Puntos.firma = u; Puntos.chat = u }
        Puntos.oye = { android.util.Log.i("Dicho", it) }
        return true
    }
    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?) = null
    override fun getType(u: Uri): String? = null
    override fun insert(u: Uri, v: ContentValues?): Uri? = null
    override fun delete(u: Uri, s: String?, a: Array<String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
}
