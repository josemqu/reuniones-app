package app.reuniones.datos

import android.content.Context
import app.reuniones.reuniones.AlmacenDeTema

/** Guarda el Tema en SharedPreferences (no es un dato sensible). */
class AlmacenDeTemaPreferencias(context: Context) : AlmacenDeTema {
    private val prefs = context.getSharedPreferences("apariencia", Context.MODE_PRIVATE)

    override fun leer(): String? = prefs.getString("tema", null)

    override fun guardar(valor: String) {
        prefs.edit().putString("tema", valor).apply()
    }
}
