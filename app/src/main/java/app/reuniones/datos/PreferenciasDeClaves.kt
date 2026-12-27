package app.reuniones.datos

import android.content.Context
import app.reuniones.claves.AlmacenDeClavesInvalidas
import app.reuniones.claves.Proveedor

/** Guarda qué claves no son válidas en SharedPreferences. Nunca guarda la clave: solo sí o no por servicio. */
class AlmacenDeClavesInvalidasPreferencias(context: Context) : AlmacenDeClavesInvalidas {
    private val prefs = context.applicationContext.getSharedPreferences("claves_invalidas", Context.MODE_PRIVATE)

    override fun leer(proveedor: Proveedor): Boolean = prefs.getBoolean(proveedor.name, false)

    override fun guardar(proveedor: Proveedor, invalida: Boolean) {
        prefs.edit().putBoolean(proveedor.name, invalida).apply()
    }
}
