package app.reuniones.datos

import android.content.Context
import app.reuniones.reuniones.AlmacenDeLecturaDeSaldo
import app.reuniones.reuniones.LecturaDeSaldo
import app.reuniones.reuniones.Saldo
import java.time.Instant

/** Guarda la última lectura del Saldo en SharedPreferences (no es un dato sensible). */
class AlmacenDeLecturaDeSaldoPreferencias(context: Context) : AlmacenDeLecturaDeSaldo {
    private val prefs = context.applicationContext.getSharedPreferences("saldo", Context.MODE_PRIVATE)

    override fun leer(): LecturaDeSaldo? {
        if (!prefs.contains("leida_en")) return null
        return LecturaDeSaldo(
            saldo = Saldo(
                creditos = prefs.getLong("creditos", 0),
                tope = prefs.getLong("tope", 0),
                renovacion = Instant.ofEpochSecond(prefs.getLong("renovacion", 0)),
            ),
            leidaEn = Instant.ofEpochSecond(prefs.getLong("leida_en", 0)),
        )
    }

    override fun guardar(lectura: LecturaDeSaldo) {
        prefs.edit()
            .putLong("creditos", lectura.saldo.creditos)
            .putLong("tope", lectura.saldo.tope)
            .putLong("renovacion", lectura.saldo.renovacion.epochSecond)
            .putLong("leida_en", lectura.leidaEn.epochSecond)
            .apply()
    }

    override fun descartar() {
        prefs.edit().clear().apply()
    }
}
