package app.reuniones.datos

import android.content.Context
import android.content.SharedPreferences
import app.reuniones.reuniones.AlmacenDeFormaDeTranscripcion
import app.reuniones.reuniones.FormaDeTranscripcion

/** Guarda en SharedPreferences con qué forma se transcribió la última vez. No es un dato sensible. */
class AlmacenDeFormaPreferencias internal constructor(private val prefs: SharedPreferences) : AlmacenDeFormaDeTranscripcion {
    constructor(context: Context) : this(context.applicationContext.getSharedPreferences("transcripcion", Context.MODE_PRIVATE))

    override fun ultima(): FormaDeTranscripcion? =
        prefs.getString(CLAVE, null)?.let { nombre -> FormaDeTranscripcion.entries.firstOrNull { it.name == nombre } }

    override fun guardar(forma: FormaDeTranscripcion) {
        prefs.edit().putString(CLAVE, forma.name).apply()
    }

    private companion object {
        const val CLAVE = "ultima_forma"
    }
}
