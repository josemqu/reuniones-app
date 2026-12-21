package app.reuniones.datos

import android.content.Context
import app.reuniones.reuniones.AlmacenDeSinSaldo

/** Guarda la marca «Sin Saldo» de Anthropic en SharedPreferences (no es un dato sensible). */
class AlmacenDeSinSaldoPreferencias(context: Context) : AlmacenDeSinSaldo {
    private val prefs = context.getSharedPreferences("saldo", Context.MODE_PRIVATE)

    override fun leer(): Boolean = prefs.getBoolean("anthropic_sin_saldo", false)

    override fun guardar(marcada: Boolean) {
        prefs.edit().putBoolean("anthropic_sin_saldo", marcada).apply()
    }
}
