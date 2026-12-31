package app.reuniones.reuniones

import java.time.Duration

/** Lo que dijo un Hablante sin que hable otro en el medio. [hablante] empieza en 1 ("Hablante 1"). */
data class Segmento(
    val hablante: Int,
    val inicio: Duration,
    val fin: Duration,
    val texto: String,
)

/** Dónde empieza el Segmento en la Grabación, en milisegundos: a donde va el audio al tocarlo. */
fun Segmento.inicioEnMs(): Int = inicio.toMillis().coerceIn(0, Int.MAX_VALUE.toLong()).toInt()

/**
 * Índice del Segmento que suena en [instante] de la Grabación: el último que ya empezó.
 * En un silencio entre dos Segmentos sigue marcado el anterior. Null antes del primero o sin Segmentos.
 */
fun List<Segmento>.indiceSonandoEn(instante: Duration): Int? =
    indexOfLast { it.inicio <= instante }.takeIf { it >= 0 }

/** La línea sobre la Transcripción: de cuándo a cuándo hablan y quiénes, en orden de aparición. Los Hablantes con el mismo nombre van una vez. */
data class CabeceraTranscripcion(val desde: Duration, val hasta: Duration, val hablantes: List<String>)

/** Null si no hay Segmentos. */
fun cabeceraTranscripcion(segmentos: List<Segmento>, nombres: Map<Int, String>): CabeceraTranscripcion? {
    if (segmentos.isEmpty()) return null
    return CabeceraTranscripcion(
        desde = segmentos.first().inicio,
        hasta = segmentos.maxOf { it.fin },
        hablantes = personasDe(segmentos, nombres).map { it.nombre },
    )
}

/** Pasa una Grabación a texto separado por Hablante. La implementación usa ElevenLabs. */
interface Transcriptor {
    /**
     * Devuelve los segmentos de la Transcripción, en orden. Vacío si no se detectó voz.
     * Sin [conHablantes] no se pide separar las voces: es un audio de una sola persona.
     * [alSubir] recibe cuánto se subió del audio, de 0 a 1, mientras se sube.
     * @throws FalloDeServicio si el servicio no pudo transcribir.
     */
    suspend fun transcribir(rutaGrabacion: String, conHablantes: Boolean = true, alSubir: (Float) -> Unit = {}): Transcrita
}

/** Lo que devuelve el [Transcriptor]: los segmentos y cuántos segundos de audio se mandaron (el uso que cobra ElevenLabs). */
data class Transcrita(val segmentos: List<Segmento>, val segundosAudio: Double?)

/** De qué forma se hace la Transcripción de una Reunión. El usuario elige cada vez; la app nunca cambia sola de una a otra. */
enum class FormaDeTranscripcion {
    /** Con un modelo que la app descarga una vez. No gasta Saldo, tarda más y sale sin Hablantes (todos los Segmentos son del Hablante 1). */
    EN_EL_TELEFONO,

    /** Con ElevenLabs. Gasta Saldo y sale con Hablantes. */
    EN_LA_NUBE,
}

/**
 * Pasa una Grabación a texto con el modelo que está en el teléfono, sin internet.
 * Es el puerto que implementa el adaptador de sherpa-onnx.
 */
interface TranscriptorEnElTelefono {
    /**
     * Devuelve los Segmentos de la Transcripción, en orden, todos del Hablante 1 (el modelo no distingue voces).
     * Vacío si no se detectó voz. [alAvanzar] recibe cuánto se transcribió, de 0 a 1.
     * Solo se llama con el modelo listo ([AlmacenDelModelo.estaListo]); [AlmacenDelModelo.rutaDeArchivos] dice dónde están sus archivos.
     * @throws FalloDeServicio con [TipoFallo.FALLO_EN_EL_TELEFONO] si no pudo transcribir.
     */
    suspend fun transcribir(rutaGrabacion: String, alAvanzar: (Float) -> Unit = {}): List<Segmento>
}

/**
 * Los archivos del modelo de Transcripción en el teléfono (Parakeet más Silero VAD).
 * Es el puerto que usan el adaptador de la descarga, Ajustes y el transcriptor.
 */
interface AlmacenDelModelo {
    /** Si están todos los archivos, completos. Un archivo a medio bajar (`.part`) no cuenta. */
    fun estaListo(): Boolean

    /** Cuánto pesa el modelo entero, en bytes: lo que hay que bajar si falta, o lo que ocupa si está. */
    fun pesoEnBytes(): Long

    /** La carpeta con los archivos del modelo, o null si todavía no [estaListo]. */
    fun rutaDeArchivos(): String?

    /** Borra todos los archivos del modelo, también los `.part` de una descarga a medias. */
    fun borrar()
}

/** Un almacén sin modelo: lo que usa la app hasta que exista la descarga. Dice que falta y cuánto pesaría. */
object SinModelo : AlmacenDelModelo {
    /** Unos 672 MB entre Parakeet TDT 0.6B v3 int8 y Silero VAD. */
    const val PESO_APROXIMADO_EN_BYTES = 672_000_000L

    override fun estaListo() = false
    override fun pesoEnBytes() = PESO_APROXIMADO_EN_BYTES
    override fun rutaDeArchivos(): String? = null
    override fun borrar() = Unit
}

/** Un transcriptor en el teléfono que siempre dice que falta el modelo. Va junto a [SinModelo]. */
object SinTranscriptorEnElTelefono : TranscriptorEnElTelefono {
    override suspend fun transcribir(rutaGrabacion: String, alAvanzar: (Float) -> Unit): List<Segmento> =
        throw FalloDeServicio(TipoFallo.FALTA_EL_MODELO, "Falta descargar el modelo")
}

/** Dónde se guarda con qué forma se transcribió por última vez. No hay un ajuste aparte: sale de lo que el usuario elige. */
interface AlmacenDeFormaDeTranscripcion {
    /** Null si el usuario nunca transcribió. */
    fun ultima(): FormaDeTranscripcion?
    fun guardar(forma: FormaDeTranscripcion)
}

class AlmacenDeFormaEnMemoria(private var forma: FormaDeTranscripcion? = null) : AlmacenDeFormaDeTranscripcion {
    override fun ultima() = forma
    override fun guardar(forma: FormaDeTranscripcion) {
        this.forma = forma
    }
}

/** Si la Reunión se transcribe en el teléfono. Es el único lugar donde se decide: el resto del código pregunta acá. */
internal val Reunion.enElTelefono: Boolean get() = forma == FormaDeTranscripcion.EN_EL_TELEFONO

/** Cuánto tarda la Transcripción en el teléfono: unos 15 minutos por hora de audio, es decir 15 segundos por minuto, con la pantalla apagada (medido en el S23 Ultra). */
internal const val SEGUNDOS_POR_MINUTO_EN_EL_TELEFONO = 15.0

/** Cuánto tarda la Transcripción en el teléfono con [duracion] de audio, a razón de [SEGUNDOS_POR_MINUTO_EN_EL_TELEFONO]. */
fun tiempoDeTranscribirEnElTelefono(duracion: Duration): Duration =
    Duration.ofMillis((duracion.toMillis() * SEGUNDOS_POR_MINUTO_EN_EL_TELEFONO / 60.0).toLong())

/** Por qué falló un servicio externo (ElevenLabs o Anthropic). */
enum class TipoFallo(val reintentable: Boolean) {
    FALTA_CLAVE(reintentable = false),
    CLAVE_INVALIDA(reintentable = false),

    /** El servicio dice que no hay créditos o saldo (ElevenLabs `quota_exceeded`, Anthropic `billing_error`). Reintentar no sirve. */
    SIN_CREDITOS(reintentable = false),

    /** La clave es válida pero no tiene permiso para esto (`missing_permissions`, `permission_error`). */
    SIN_PERMISO(reintentable = false),
    LIMITE_DE_USO(reintentable = true),
    SERVIDOR(reintentable = true),
    SIN_CONEXION(reintentable = true),

    /** El servicio rechazó el pedido (por ejemplo, un archivo que no entiende). Reintentar no sirve. */
    RECHAZADO(reintentable = false),

    /** La Reunión no tiene Grabación para mandar. */
    SIN_GRABACION(reintentable = false),

    /** La Grabación pesa más de lo que acepta el servicio ([Reuniones.LIMITE_AUDIO_BYTES]). Reintentar no sirve. */
    AUDIO_MUY_GRANDE(reintentable = false),

    /** La Transcripción en el teléfono necesita el modelo y todavía no está. La Reunión espera: no cuenta como intento. */
    FALTA_EL_MODELO(reintentable = true),

    /** El transcriptor en el teléfono no pudo transcribir (audio que no entiende, modelo roto). */
    FALLO_EN_EL_TELEFONO(reintentable = true),

    /** La descarga del modelo falló (sin espacio, o el archivo ya no está). Reintentar baja el modelo de nuevo. */
    FALLO_LA_DESCARGA(reintentable = false),

    /**
     * Claude cortó el Resumen de una Conversación porque llegó al máximo de tokens de salida.
     * Cada intento se cobra y el siguiente cortaría igual: no se reintenta solo, el usuario decide.
     */
    RESUMEN_CORTADO(reintentable = false),
}

/**
 * Un servicio externo no pudo hacer su parte. El mensaje nunca incluye la clave.
 * [costo] es el uso que el servicio igual informó (y cobró), si lo informó.
 */
class FalloDeServicio(
    val tipo: TipoFallo,
    mensaje: String,
    causa: Throwable? = null,
    val costo: Costo? = null,
    /** El mensaje que el servicio dio para explicar el rechazo, si lo dio. Nunca incluye la clave. */
    val detalle: String? = null,
) : Exception(mensaje, causa)

/**
 * La Transcripción como texto: una línea por segmento, "[0:12:05] Hablante 2: texto".
 * Sin [nombres] es el formato que recibe el Resumidor. Con [nombres], cada Hablante
 * que tiene nombre aparece con su nombre (para mostrar o compartir).
 * Sin [conHablantes] (Transcripción en el teléfono) la línea es solo "[0:12:05] texto".
 */
fun textoTranscripcion(segmentos: List<Segmento>, nombres: Map<Int, String> = emptyMap(), conHablantes: Boolean = true): String =
    segmentos.joinToString("\n") { s ->
        val total = s.inicio.seconds
        val hora = "[%d:%02d:%02d]".format(total / 3600, (total % 3600) / 60, total % 60)
        if (conHablantes) "$hora ${nombreHablante(s.hablante, nombres)}: ${s.texto}" else "$hora ${s.texto}"
    }
