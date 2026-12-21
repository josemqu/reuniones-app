package app.reuniones.reuniones

import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * El [Saldo](GLOSSARY.md) de ElevenLabs: los créditos que le quedan a la cuenta hasta su tope, y cuándo se renueva.
 */
data class Saldo(
    /** Los créditos que quedan. Nunca baja de cero. */
    val creditos: Long,
    /** El tope de créditos del período. */
    val tope: Long,
    /** Cuándo vuelve a llenarse el tope. */
    val renovacion: Instant,
) {
    /** Los minutos de audio que alcanzan con [creditos], según [Precios.ELEVENLABS_CREDITOS_POR_HORA]. */
    val minutosDeAudio: Long get() = creditos * 60 / Precios.ELEVENLABS_CREDITOS_POR_HORA

    /** Saldo bajo: alcanza para menos de 1 hora de audio. 999 créditos es bajo, 1000 no. */
    val esBajo: Boolean get() = creditos < Precios.ELEVENLABS_CREDITOS_POR_HORA

    /** Lo que queda del tope, de 0 a 1. Para la barra. */
    val fraccionDelTope: Float get() = if (tope <= 0) 0f else (creditos.toFloat() / tope).coerceIn(0f, 1f)

    companion object {
        /** Saldo = tope - gastados (`character_limit - character_count` de ElevenLabs). */
        fun de(tope: Long, gastados: Long, renovacion: Instant) =
            Saldo(creditos = (tope - gastados).coerceAtLeast(0), tope = tope, renovacion = renovacion)
    }
}

/** De dónde sale el [Saldo]. En la app es el pedido HTTP a ElevenLabs; en los tests, un doble. */
interface LectorDeSaldo {
    /** @throws FalloDeServicio si no se pudo leer (sin permiso, sin conexión, etc.). */
    suspend fun leer(): Saldo
}

/** Un [Saldo] y cuándo se leyó. */
data class LecturaDeSaldo(val saldo: Saldo, val leidaEn: Instant)

/** Guarda la última [LecturaDeSaldo] para mostrarla sin conexión. En la app son preferencias; en los tests, un doble. */
interface AlmacenDeLecturaDeSaldo {
    fun leer(): LecturaDeSaldo?
    fun guardar(lectura: LecturaDeSaldo)
    fun descartar()
}

/** Lo que Ajustes puede mostrar del Saldo. */
sealed interface EstadoDeSaldo {
    data object Cargando : EstadoDeSaldo
    data class Disponible(val saldo: Saldo) : EstadoDeSaldo
    data object SinPermiso : EstadoDeSaldo
    /** [ultima] es la última lectura guardada, o null si nunca se pudo leer. */
    data class SinConexion(val ultima: LecturaDeSaldo?) : EstadoDeSaldo
    data object NoDisponible : EstadoDeSaldo
}

/** Pide el Saldo, guarda cada lectura correcta y lo convierte en un [EstadoDeSaldo]. Nunca tira un error. */
class ConsultaDeSaldo(
    private val lector: LectorDeSaldo,
    private val almacen: AlmacenDeLecturaDeSaldo,
    private val reloj: Reloj,
    private val sinSaldo: AlmacenDeSinSaldo = AlmacenDeSinSaldoEnMemoria(),
) {
    private val _lectura = MutableStateFlow(almacen.leer())
    private val _sinSaldo = MutableStateFlow(sinSaldo.leer())

    /** Si ElevenLabs rechazó el último pedido por falta de crédito. Se borra con una Transcripción que sale bien o con una lectura con Saldo. */
    val sinSaldoElevenLabs: StateFlow<Boolean> = _sinSaldo.asStateFlow()

    /** Pone o borra la marca «Sin Saldo» de ElevenLabs. */
    fun marcarSinSaldo(marcada: Boolean) {
        if (_sinSaldo.value == marcada) return
        sinSaldo.guardar(marcada)
        _sinSaldo.value = marcada
    }

    /** La última lectura guardada. Se ve sin conexión y cambia con cada lectura nueva. */
    val lectura: StateFlow<LecturaDeSaldo?> = _lectura.asStateFlow()

    /** Olvida la lectura guardada: se usa cuando cambia la clave, porque era de otra cuenta. */
    fun descartar() {
        almacen.descartar()
        _lectura.value = null
    }

    suspend fun consultar(): EstadoDeSaldo = try {
        val saldo = lector.leer()
        val lectura = LecturaDeSaldo(saldo, reloj.ahora())
        almacen.guardar(lectura)
        _lectura.value = lectura
        if (saldo.creditos > 0) marcarSinSaldo(false)
        EstadoDeSaldo.Disponible(saldo)
    } catch (e: FalloDeServicio) {
        when (e.tipo) {
            TipoFallo.SIN_PERMISO -> EstadoDeSaldo.SinPermiso
            TipoFallo.SIN_CONEXION -> EstadoDeSaldo.SinConexion(almacen.leer())
            else -> EstadoDeSaldo.NoDisponible
        }
    }
}
