package app.reuniones.claves

import app.reuniones.reuniones.Configuracion
import app.reuniones.reuniones.EstadoDeClave

/** Los servicios externos que piden una clave. */
enum class Proveedor { ELEVENLABS, ANTHROPIC }

/** Guarda y lee las claves. Sabe nada de pantallas ni de cifrado. */
interface Claves {
    fun leer(proveedor: Proveedor): String?
    /** @throws Exception si no se pudo guardar. */
    fun guardar(proveedor: Proveedor, valor: String)
    /** @throws Exception si no se pudo borrar. */
    fun borrar(proveedor: Proveedor)
}

/**
 * Dónde se guarda qué claves dijo el servicio que no son válidas, para que Ajustes no lo olvide al salir.
 * En la app es SharedPreferences; en los tests, un doble.
 */
interface AlmacenDeClavesInvalidas {
    fun leer(proveedor: Proveedor): Boolean
    fun guardar(proveedor: Proveedor, invalida: Boolean)
}

/** Unas marcas que viven solo mientras vive la app. */
class AlmacenDeClavesInvalidasEnMemoria : AlmacenDeClavesInvalidas {
    private val invalidas = mutableSetOf<Proveedor>()
    override fun leer(proveedor: Proveedor) = proveedor in invalidas
    override fun guardar(proveedor: Proveedor, invalida: Boolean) {
        if (invalida) invalidas += proveedor else invalidas -= proveedor
    }
}

/**
 * Lo que la pantalla de Ajustes y el aviso de clave faltante necesitan.
 * Muestra solo la versión oculta de una clave; la entera sale únicamente para probarla.
 */
class Ajustes(
    private val claves: Claves,
    private val invalidas: AlmacenDeClavesInvalidas = AlmacenDeClavesInvalidasEnMemoria(),
) {

    /**
     * Guarda la clave sin espacios ni saltos de línea. Un valor vacío borra la clave.
     * Devuelve false si no se pudo guardar; nunca tira un error (la pantalla muestra el aviso).
     */
    fun guardar(proveedor: Proveedor, valor: String): Boolean {
        val limpia = valor.trim()
        return try {
            if (limpia.isEmpty()) claves.borrar(proveedor) else claves.guardar(proveedor, limpia)
            // Es otra clave: lo que se sabía de la anterior ya no vale.
            invalidas.guardar(proveedor, false)
            true
        } catch (_: Exception) {
            false
        }
    }

    /** La clave entera, solo para probarla contra el servicio. Null si no hay o no se puede leer. */
    fun clave(proveedor: Proveedor): String? = leer(proveedor)

    private fun leer(proveedor: Proveedor): String? =
        try { claves.leer(proveedor)?.takeIf { it.isNotEmpty() } } catch (_: Exception) { null }

    /** La clave oculta salvo los últimos caracteres, o null si no hay clave. */
    fun vista(proveedor: Proveedor): String? {
        val clave = leer(proveedor) ?: return null
        val visibles = if (clave.length >= 12) 4 else clave.length / 3
        return "••••" + clave.takeLast(visibles)
    }

    /** Los proveedores sin clave guardada, en orden fijo. */
    fun faltantes(): List<Proveedor> = Proveedor.entries.filter { leer(it) == null }

    /**
     * Anota lo que dijo el servicio al probar [clave]. Sin conexión o sin respuesta no se sabe nada nuevo: no cambia nada.
     * Si mientras tanto se guardó otra clave, el resultado no es de la actual y se descarta.
     */
    fun anotar(proveedor: Proveedor, clave: String, resultado: PruebaDeClave) {
        if (leer(proveedor) != clave) return
        when (resultado) {
            PruebaDeClave.SIN_CONEXION, PruebaDeClave.NO_RESPONDIO -> Unit
            else -> invalidas.guardar(proveedor, resultado == PruebaDeClave.NO_ES_VALIDA)
        }
    }

    fun estado(proveedor: Proveedor): EstadoDeClave = when {
        leer(proveedor) == null -> EstadoDeClave.FALTA
        invalidas.leer(proveedor) -> EstadoDeClave.INVALIDA
        else -> EstadoDeClave.GUARDADA
    }

    fun configuracion(modeloListo: Boolean) = Configuracion(
        elevenLabs = estado(Proveedor.ELEVENLABS),
        anthropic = estado(Proveedor.ANTHROPIC),
        modeloListo = modeloListo,
    )
}
