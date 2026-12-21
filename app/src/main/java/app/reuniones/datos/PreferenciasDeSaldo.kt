package app.reuniones.datos

import android.content.Context
import android.content.SharedPreferences
import app.reuniones.reuniones.AlmacenDeLecturaDeSaldo
import app.reuniones.reuniones.AlmacenDeSinSaldo
import app.reuniones.reuniones.LecturaDeSaldo
import app.reuniones.reuniones.Saldo
import java.time.Instant

/** El archivo de preferencias del Saldo y sus claves. Todo el Saldo (lectura y marcas) vive en el mismo archivo. */
internal object ClavesDeSaldo {
    const val ARCHIVO = "saldo"
    const val ANTHROPIC_SIN_SALDO = "anthropic_sin_saldo"
    const val ELEVENLABS_SIN_SALDO = "elevenlabs_sin_saldo"
    const val CREDITOS = "creditos"
    const val TOPE = "tope"
    const val RENOVACION = "renovacion"
    const val LEIDA_EN = "leida_en"

    fun abrir(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)
}

/** Guarda la última lectura del Saldo en SharedPreferences (no es un dato sensible). */
class AlmacenDeLecturaDeSaldoPreferencias internal constructor(private val prefs: SharedPreferences) : AlmacenDeLecturaDeSaldo {
    constructor(context: Context) : this(ClavesDeSaldo.abrir(context))

    override fun leer(): LecturaDeSaldo? {
        if (!prefs.contains(ClavesDeSaldo.LEIDA_EN)) return null
        return LecturaDeSaldo(
            saldo = Saldo(
                creditos = prefs.getLong(ClavesDeSaldo.CREDITOS, 0),
                tope = prefs.getLong(ClavesDeSaldo.TOPE, 0),
                renovacion = Instant.ofEpochSecond(prefs.getLong(ClavesDeSaldo.RENOVACION, 0)),
            ),
            leidaEn = Instant.ofEpochSecond(prefs.getLong(ClavesDeSaldo.LEIDA_EN, 0)),
        )
    }

    override fun guardar(lectura: LecturaDeSaldo) {
        prefs.edit()
            .putLong(ClavesDeSaldo.CREDITOS, lectura.saldo.creditos)
            .putLong(ClavesDeSaldo.TOPE, lectura.saldo.tope)
            .putLong(ClavesDeSaldo.RENOVACION, lectura.saldo.renovacion.epochSecond)
            .putLong(ClavesDeSaldo.LEIDA_EN, lectura.leidaEn.epochSecond)
            .apply()
    }

    /** Borra solo la lectura: las marcas «Sin Saldo» comparten el archivo y no se tocan. */
    override fun descartar() {
        prefs.edit()
            .remove(ClavesDeSaldo.CREDITOS)
            .remove(ClavesDeSaldo.TOPE)
            .remove(ClavesDeSaldo.RENOVACION)
            .remove(ClavesDeSaldo.LEIDA_EN)
            .apply()
    }
}

/** Guarda una marca «Sin Saldo» (la de Anthropic por defecto, o la de [clave]) en SharedPreferences (no es un dato sensible). */
class AlmacenDeSinSaldoPreferencias internal constructor(
    private val prefs: SharedPreferences,
    private val clave: String = ClavesDeSaldo.ANTHROPIC_SIN_SALDO,
) : AlmacenDeSinSaldo {
    constructor(context: Context, clave: String = ClavesDeSaldo.ANTHROPIC_SIN_SALDO) : this(ClavesDeSaldo.abrir(context), clave)

    override fun leer(): Boolean = prefs.getBoolean(clave, false)

    override fun guardar(marcada: Boolean) {
        prefs.edit().putBoolean(clave, marcada).apply()
    }
}
