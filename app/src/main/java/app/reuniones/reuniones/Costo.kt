package app.reuniones.reuniones

/**
 * El uso de los servicios externos para procesar una Reunión, sumando todos los intentos.
 * Cada campo vacío (null) es "sin datos" de ese servicio: no es lo mismo que cero.
 */
data class Costo(
    /** Segundos de audio enviados a ElevenLabs. ElevenLabs cobra por duración, no por tokens. */
    val segundosAudio: Double? = null,
    /** Tokens de entrada que usó Claude. */
    val tokensEntrada: Long? = null,
    /** Tokens de salida que usó Claude. */
    val tokensSalida: Long? = null,
) {
    /** Suma dos Costos. Un campo queda sin datos solo si los dos están sin datos. */
    operator fun plus(otro: Costo) = Costo(
        segundosAudio = sumar(segundosAudio, otro.segundosAudio, Double::plus),
        tokensEntrada = sumar(tokensEntrada, otro.tokensEntrada, Long::plus),
        tokensSalida = sumar(tokensSalida, otro.tokensSalida, Long::plus),
    )

    private fun <T> sumar(a: T?, b: T?, mas: (T, T) -> T): T? =
        if (a == null) b else if (b == null) a else mas(a, b)
}

/**
 * Los precios de los servicios, en dólares. Están fijos en el código: si cambian, hay que sacar un APK nuevo.
 * Por eso los dólares que muestra la app son estimados.
 */
object Precios {
    /**
     * ElevenLabs Speech to Text (Scribe v3, transcripción por lotes): US$ 0,20 por hora de audio, cobrado por segundo.
     * Fuente: https://elevenlabs.io/pricing/api (revisado el 2026-12-20; bajó de US$ 0,22 el 2026-11-17).
     */
    const val ELEVENLABS_DOLARES_POR_HORA = 0.20
}

/**
 * Las estadísticas de una Reunión. Cada parte vacía (null) es "sin datos".
 * Se calculan del Costo guardado con los [Precios] de este APK.
 */
data class Estadisticas(
    /** Lo que se mandó a transcribir. Vacío en las Reuniones de antes de las estadísticas. */
    val elevenLabs: CostoElevenLabs? = null,
) {
    companion object {
        fun de(costo: Costo?): Estadisticas = Estadisticas(
            elevenLabs = costo?.segundosAudio?.let { segundos ->
                CostoElevenLabs(minutos = segundos / 60, dolares = segundos / 3600 * Precios.ELEVENLABS_DOLARES_POR_HORA)
            },
        )
    }
}

/** El Costo de ElevenLabs: minutos de audio enviados y dólares estimados. */
data class CostoElevenLabs(val minutos: Double, val dolares: Double)
