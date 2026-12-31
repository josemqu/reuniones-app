package app.reuniones.datos

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** En qué está la base al arrancar la app. Solo con [Lista] se puede mostrar o tocar una Reunión. */
sealed interface EstadoDeLaBase {
    data object Preparando : EstadoDeLaBase
    data object Lista : EstadoDeLaBase

    /** La base vieja sigue guardada. [faltan]: los bytes que hay que liberar, si no se actualizó por falta de espacio. */
    data class NoSePudo(val detalle: String, val faltan: Long? = null) : EstadoDeLaBase
}

/**
 * Abre la base al arrancar, sin riesgo para lo guardado. Si hay que actualizarla, antes hace una copia
 * ([CopiaDeLaBase]); si la versión nueva no abre, vuelve a poner la copia.
 *
 * Mientras existe una copia completa, nadie usó la base nueva: recién se entrega cuando la copia ya se descartó.
 * Por eso, si la app se cierra a mitad de camino, al abrir otra vez alcanza con volver a poner la copia y empezar de nuevo.
 *
 * [abrir] abre y actualiza la base. Si falla, tiene que dejarla cerrada.
 */
class PreparacionDeLaBase<B : Any>(
    private val archivo: File,
    private val version: Int,
    private val abrir: () -> B,
    private val cerrar: (B) -> Unit,
    disco: Disco = DiscoDelTelefono,
    private val despachador: CoroutineDispatcher = Dispatchers.IO,
) {
    private val copia = CopiaDeLaBase(archivo, disco)
    private val mutex = Mutex()
    private val _estado = MutableStateFlow<EstadoDeLaBase>(EstadoDeLaBase.Preparando)
    val estado: StateFlow<EstadoDeLaBase> = _estado.asStateFlow()

    /** La base abierta, o null mientras no está lista. */
    @Volatile
    var base: B? = null
        private set

    /** Espera a que la base esté lista y dice si se puede usar. Si ya falló, no insiste: eso lo pide el usuario con [reintentar]. */
    suspend fun preparar(): Boolean {
        if (base != null) return true
        mutex.withLock { if (_estado.value == EstadoDeLaBase.Preparando) intentar() }
        return base != null
    }

    /** Hace algo una sola vez, apenas la base esté lista: ahora, o cuando un [reintentar] salga bien. */
    suspend fun cuandoEsteLista(hacer: suspend () -> Unit) {
        preparar()
        estado.first { it == EstadoDeLaBase.Lista }
        hacer()
    }

    suspend fun reintentar(): Boolean {
        mutex.withLock {
            if (base == null) {
                _estado.value = EstadoDeLaBase.Preparando
                intentar()
            }
        }
        return base != null
    }

    // No se cancela a mitad de camino: quedaría una base abierta que nadie tiene.
    private suspend fun intentar() = withContext(NonCancellable + despachador) {
        try {
            copia.limpiarRestos()
            copia.volverAPoner()
            if (archivo.exists() && versionGuardada(archivo) != version) copia.hacer()
            val abierta = abrir()
            try {
                copia.descartar()
            } catch (e: Exception) {
                cerrar(abierta)
                throw e
            }
            base = abierta
            _estado.value = EstadoDeLaBase.Lista
        } catch (e: FaltaEspacio) {
            _estado.value = EstadoDeLaBase.NoSePudo(detalle(e), faltan = e.faltan)
        } catch (e: Exception) {
            // Si tampoco se puede volver a poner, la copia queda en su carpeta y se intenta en la próxima vuelta.
            val alVolver = runCatching { copia.volverAPoner() }.exceptionOrNull()
            _estado.value = EstadoDeLaBase.NoSePudo(listOfNotNull(e, alVolver).joinToString("\n") { detalle(it) })
        }
    }

    private fun detalle(e: Throwable): String =
        generateSequence(e) { it.cause }.take(3).joinToString("\n") { "${it.javaClass.simpleName}: ${it.message.orEmpty()}" }
}
