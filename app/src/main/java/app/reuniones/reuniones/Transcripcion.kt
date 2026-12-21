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
     * [alSubir] recibe cuánto se subió del audio, de 0 a 1, mientras se sube.
     * @throws FalloDeServicio si el servicio no pudo transcribir.
     */
    suspend fun transcribir(rutaGrabacion: String, alSubir: (Float) -> Unit = {}): Transcrita
}

/** Lo que devuelve el [Transcriptor]: los segmentos y cuántos segundos de audio se mandaron (el uso que cobra ElevenLabs). */
data class Transcrita(val segmentos: List<Segmento>, val segundosAudio: Double?)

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
 */
fun textoTranscripcion(segmentos: List<Segmento>, nombres: Map<Int, String> = emptyMap()): String =
    segmentos.joinToString("\n") { s ->
        val total = s.inicio.seconds
        "[%d:%02d:%02d] %s: %s".format(total / 3600, (total % 3600) / 60, total % 60, nombreHablante(s.hablante, nombres), s.texto)
    }
