package app.reuniones.datos

import android.content.Context
import app.reuniones.reuniones.AlmacenDeSinSaldo

/** Guarda una marca «Sin Saldo» (la de Anthropic por defecto, o la de [clave]) en SharedPreferences (no es un dato sensible). */
class AlmacenDeSinSaldoPreferencias(context: Context, private val clave: String = "anthropic_sin_saldo") : AlmacenDeSinSaldo {
    private val prefs = context.getSharedPreferences("saldo", Context.MODE_PRIVATE)

    override fun leer(): Boolean = prefs.getBoolean(clave, false)

    override fun guardar(marcada: Boolean) {
        prefs.edit().putBoolean(clave, marcada).apply()
    }
}
