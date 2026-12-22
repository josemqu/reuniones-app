package app.reuniones.reuniones

import java.time.Duration

/** Cuánto avanzó el paso que se está haciendo, de 0 a 1. Es una estimación: no llega a 1 hasta que el paso termina. */
data class AvanceDePaso(val paso: PasoProcesamiento, val fraccion: Float, val subiendo: Boolean = false)

/**
 * Un paso en curso (Transcribir o Resumir), medido con la marca del [Reloj].
 * [subida]: cuánto se subió del audio, de 0 a 1. Vacío si el paso no sube nada o todavía no empezó a subir.
 * [finSubida]: la marca en que terminó la subida.
 * [real]: cuánto avanzó el paso, de 0 a 1, según el propio transcriptor (el del teléfono). Vacío hasta que avisa:
 * mientras tanto el círculo sigue la estimación por tiempo.
 */
internal data class PasoEnCurso(
    val paso: PasoProcesamiento,
    val inicio: Duration,
    val esperado: Duration,
    val subida: Float? = null,
    val finSubida: Duration? = null,
    val real: Float? = null,
) {
    /**
     * Mientras sube el audio, el círculo muestra la subida real en su primer tramo ([TRAMO_SUBIDA]).
     * Después avanza según el tiempo esperado del paso y se frena en [TOPE] hasta que el paso termina.
     */
    fun avance(ahora: Duration): AvanceDePaso {
        val fraccion = when {
            real != null -> real
            finSubida != null -> {
                val restante = maxOf(esperado - (finSubida - inicio), RESTANTE_MINIMO)
                TRAMO_SUBIDA + (1 - TRAMO_SUBIDA) * proporcion(ahora - finSubida, restante)
            }
            subida != null -> TRAMO_SUBIDA * subida
            else -> proporcion(ahora - inicio, esperado)
        }
        return AvanceDePaso(paso, fraccion.coerceIn(0f, TOPE), subiendo = finSubida == null && subida != null)
    }

    private fun proporcion(pasado: Duration, total: Duration): Float =
        if (total.isZero || total.isNegative) 1f else pasado.toMillis().toFloat() / total.toMillis()

    companion object {
        /** Hasta dónde llega la estimación: el resto lo completa el paso al terminar. */
        const val TOPE = 0.95f

        /** La parte del círculo de Transcribir que muestra la subida del audio. */
        const val TRAMO_SUBIDA = 0.3f

        /** Aunque la subida tarde más de lo esperado, a la transcripción le queda al menos este tiempo. */
        private val RESTANTE_MINIMO: Duration = Duration.ofSeconds(5)
    }
}

/**
 * Cuánto se espera que tarde un paso con [audio] de Grabación.
 * Usa los segundos de trabajo por minuto de audio de las últimas [MUESTRAS] Reuniones que ya hicieron ese paso
 * (la mediana, para que una Reunión rara no mueva la estimación). Sin datos, usa el valor por defecto del paso.
 */
internal fun tiempoEsperado(
    paso: PasoProcesamiento,
    audio: Duration,
    anteriores: List<Reunion>,
    forma: FormaDeTranscripcion = FormaDeTranscripcion.EN_LA_NUBE,
): Duration {
    // Lo que tardó el teléfono no sirve para estimar la nube, y al revés.
    val ritmos = anteriores
        .filter { paso != PasoProcesamiento.TRANSCRIBIR || (it.forma == FormaDeTranscripcion.EN_EL_TELEFONO) == (forma == FormaDeTranscripcion.EN_EL_TELEFONO) }
        .sortedByDescending { it.inicio }
        .mapNotNull { r ->
            val tardo = tiempoDe(paso, r) ?: return@mapNotNull null
            val minutos = r.duracion.toMillis() / 60_000.0
            if (minutos <= 0.0) null else tardo.toMillis() / 1000.0 / minutos
        }
        .take(MUESTRAS)
        .sorted()
    val porMinuto = if (ritmos.isEmpty()) {
        when {
            paso == PasoProcesamiento.TRANSCRIBIR && forma == FormaDeTranscripcion.EN_EL_TELEFONO -> SEGUNDOS_POR_MINUTO_EN_EL_TELEFONO
            paso == PasoProcesamiento.TRANSCRIBIR -> SEGUNDOS_POR_MINUTO_TRANSCRIBIR
            else -> SEGUNDOS_POR_MINUTO_RESUMIR
        }
    } else if (ritmos.size % 2 == 1) {
        ritmos[ritmos.size / 2]
    } else {
        (ritmos[ritmos.size / 2 - 1] + ritmos[ritmos.size / 2]) / 2
    }
    val estimado = Duration.ofMillis((porMinuto * audio.toMillis() / 60.0).toLong())
    return maxOf(estimado, ESPERADO_MINIMO)
}

private fun tiempoDe(paso: PasoProcesamiento, reunion: Reunion): Duration? = when (paso) {
    PasoProcesamiento.TRANSCRIBIR -> reunion.tiempoTranscribir
    PasoProcesamiento.RESUMIR -> reunion.tiempoResumir
    PasoProcesamiento.UNIR_PEDAZOS -> null
}

/** Cuántas Reuniones anteriores se miran para estimar. */
private const val MUESTRAS = 10

/** Sin datos: ElevenLabs tarda unos segundos por minuto de audio, contando la subida. */
private const val SEGUNDOS_POR_MINUTO_TRANSCRIBIR = 4.0

/** Sin datos: el teléfono tarda unos 15 minutos por hora de audio, es decir 15 segundos por minuto. */
private const val SEGUNDOS_POR_MINUTO_EN_EL_TELEFONO = 15.0

/** Sin datos: Claude escribe el Resumen más rápido; lo que más pesa es el largo de la Transcripción. */
private const val SEGUNDOS_POR_MINUTO_RESUMIR = 1.5

/** Ningún paso se estima en menos que esto, aunque el audio sea corto. */
private val ESPERADO_MINIMO: Duration = Duration.ofSeconds(15)
