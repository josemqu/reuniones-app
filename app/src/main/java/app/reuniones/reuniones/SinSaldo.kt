package app.reuniones.reuniones

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Dónde se guarda la marca «Sin Saldo» de Anthropic (ver GLOSSARY.md, Saldo).
 * Anthropic no informa el Saldo: la marca solo dice que rechazó el último Resumen por falta de crédito.
 * En la app es SharedPreferences, para que sobreviva al cierre; en los tests, un doble.
 */
interface AlmacenDeSinSaldo {
    fun leer(): Boolean
    fun guardar(marcada: Boolean)
}

/**
 * La marca «Sin Saldo» de Anthropic, compartida: la escriben quien resume una Reunión y quien resume una Conversación,
 * y la lee el aviso de la Lista. Una sola instancia por app, así los dos ven lo mismo.
 */
class SinSaldoDeAnthropic(private val almacen: AlmacenDeSinSaldo = AlmacenDeSinSaldoEnMemoria()) {
    private val _marcada = MutableStateFlow(almacen.leer())

    /** Si Anthropic rechazó el último Resumen por falta de crédito. */
    val marcada: StateFlow<Boolean> = _marcada.asStateFlow()

    /** Pone o saca la marca. Solo escribe en el almacén si cambia. */
    fun marcar(marcada: Boolean) {
        if (_marcada.value == marcada) return
        almacen.guardar(marcada)
        _marcada.value = marcada
    }
}

/** Una marca que vive solo mientras vive la app. Es el valor por defecto del núcleo. */
class AlmacenDeSinSaldoEnMemoria : AlmacenDeSinSaldo {
    private var marcada = false
    override fun leer() = marcada
    override fun guardar(marcada: Boolean) { this.marcada = marcada }
}
