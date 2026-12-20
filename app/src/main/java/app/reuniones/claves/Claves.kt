package app.reuniones.claves

/** Los servicios externos que piden una clave. */
enum class Proveedor { ELEVENLABS, ANTHROPIC }

/** Guarda y lee las claves. Sabe nada de pantallas ni de cifrado. */
interface Claves {
    fun leer(proveedor: Proveedor): String?
    fun guardar(proveedor: Proveedor, valor: String)
    fun borrar(proveedor: Proveedor)
}

/**
 * Lo que la pantalla de Ajustes y el aviso de clave faltante necesitan.
 * Nunca devuelve una clave entera: solo la versión oculta.
 */
class Ajustes(private val claves: Claves) {

    /** Guarda la clave sin espacios ni saltos de línea. Un valor vacío borra la clave. */
    fun guardar(proveedor: Proveedor, valor: String) {
        val limpia = valor.trim()
        if (limpia.isEmpty()) claves.borrar(proveedor) else claves.guardar(proveedor, limpia)
    }

    /** La clave oculta salvo los últimos caracteres, o null si no hay clave. */
    fun vista(proveedor: Proveedor): String? {
        val clave = claves.leer(proveedor) ?: return null
        val visibles = if (clave.length >= 12) 4 else clave.length / 3
        return "••••" + clave.takeLast(visibles)
    }

    /** Los proveedores sin clave guardada, en orden fijo. */
    fun faltantes(): List<Proveedor> = Proveedor.entries.filter { claves.leer(it).isNullOrEmpty() }
}
