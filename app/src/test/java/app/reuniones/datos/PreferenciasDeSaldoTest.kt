package app.reuniones.datos

import android.content.SharedPreferences
import app.reuniones.reuniones.LecturaDeSaldo
import app.reuniones.reuniones.Saldo
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PreferenciasDeSaldoTest {
    private val prefs = PreferenciasEnMemoria()
    private val lectura = LecturaDeSaldo(
        Saldo(creditos = 500, tope = 10_000, renovacion = Instant.ofEpochSecond(1_800_000_000)),
        leidaEn = Instant.ofEpochSecond(1_700_000_000),
    )

    @Test
    fun `descartar la lectura no borra las marcas de Sin Saldo`() {
        val lecturas = AlmacenDeLecturaDeSaldoPreferencias(prefs)
        val anthropic = AlmacenDeSinSaldoPreferencias(prefs)
        val elevenLabs = AlmacenDeSinSaldoPreferencias(prefs, ClavesDeSaldo.ELEVENLABS_SIN_SALDO)
        anthropic.guardar(true)
        elevenLabs.guardar(true)
        lecturas.guardar(lectura)

        lecturas.descartar()

        assertNull(lecturas.leer())
        assertTrue(anthropic.leer())
        assertTrue(elevenLabs.leer())
    }

    @Test
    fun `la lectura guardada se vuelve a leer igual`() {
        val lecturas = AlmacenDeLecturaDeSaldoPreferencias(prefs)
        lecturas.guardar(lectura)
        assertEquals(lectura, lecturas.leer())
    }

    @Test
    fun `las marcas de los dos servicios son independientes`() {
        val anthropic = AlmacenDeSinSaldoPreferencias(prefs)
        val elevenLabs = AlmacenDeSinSaldoPreferencias(prefs, ClavesDeSaldo.ELEVENLABS_SIN_SALDO)
        anthropic.guardar(true)
        assertTrue(anthropic.leer())
        assertFalse(elevenLabs.leer())
    }
}

/** SharedPreferences en memoria, para probar los adaptadores sin Android. */
private class PreferenciasEnMemoria : SharedPreferences {
    private val datos = mutableMapOf<String, Any>()

    override fun getAll(): MutableMap<String, *> = datos.toMutableMap()
    override fun getString(key: String?, defValue: String?) = datos[key] as? String ?: defValue
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
    override fun getInt(key: String?, defValue: Int) = datos[key] as? Int ?: defValue
    override fun getLong(key: String?, defValue: Long) = datos[key] as? Long ?: defValue
    override fun getFloat(key: String?, defValue: Float) = datos[key] as? Float ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean) = datos[key] as? Boolean ?: defValue
    override fun contains(key: String?) = datos.containsKey(key)
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private val cambios = mutableListOf<() -> Unit>()
        private fun poner(k: String?, v: Any) = apply { cambios += { datos[k!!] = v } }
        override fun putString(k: String?, v: String?) = poner(k, v ?: "")
        override fun putStringSet(k: String?, v: MutableSet<String>?) = this
        override fun putInt(k: String?, v: Int) = poner(k, v)
        override fun putLong(k: String?, v: Long) = poner(k, v)
        override fun putFloat(k: String?, v: Float) = poner(k, v)
        override fun putBoolean(k: String?, v: Boolean) = poner(k, v)
        override fun remove(k: String?) = apply { cambios += { datos.remove(k) } }
        override fun clear() = apply { cambios += { datos.clear() } }
        override fun commit(): Boolean { cambios.forEach { it() }; return true }
        override fun apply() { commit() }
    }
}
