package app.reuniones.claves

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
 * Lo que la pantalla de Ajustes y el aviso de clave faltante necesitan.
 * Muestra solo la versión oculta de una clave; la entera sale únicamente para probarla.
 */
class Ajustes(private val claves: Claves) {

    /**
     * Guarda la clave sin espacios ni saltos de línea. Un valor vacío borra la clave.
     * Devuelve false si no se pudo guardar; nunca tira un error (la pantalla muestra el aviso).
     */
    fun guardar(proveedor: Proveedor, valor: String): Boolean {
        val limpia = valor.trim()
        return try {
            if (limpia.isEmpty()) claves.borrar(proveedor) else claves.guardar(proveedor, limpia)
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
}
