package app.reuniones.reuniones

/**
 * Dónde se guarda la marca «Sin Saldo» de Anthropic (ver GLOSSARY.md, Saldo).
 * Anthropic no informa el Saldo: la marca solo dice que rechazó el último Resumen por falta de crédito.
 * En la app es SharedPreferences, para que sobreviva al cierre; en los tests, un doble.
 */
interface AlmacenDeSinSaldo {
    fun leer(): Boolean
    fun guardar(marcada: Boolean)
}

/** Una marca que vive solo mientras vive la app. Es el valor por defecto del núcleo. */
class AlmacenDeSinSaldoEnMemoria : AlmacenDeSinSaldo {
    private var marcada = false
    override fun leer() = marcada
    override fun guardar(marcada: Boolean) { this.marcada = marcada }
}
