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
    /** Cuánto habló cada Hablante, del que más al que menos. Vacío: sin datos (sin Transcripción o sin voz). */
    val hablantes: List<TiempoHablante> = emptyList(),
) {
    companion object {
        fun de(
            costo: Costo?,
            transcripcion: List<Segmento>? = null,
            nombres: Map<Int, String> = emptyMap(),
        ): Estadisticas = Estadisticas(
            hablantes = tiempoPorHablante(transcripcion, nombres),
            elevenLabs = costo?.segundosAudio?.let { segundos ->
                CostoElevenLabs(minutos = segundos / 60, dolares = segundos / 3600 * Precios.ELEVENLABS_DOLARES_POR_HORA)
            },
        )
    }
}

/** Lo que habló un Hablante: su nombre (el que le puso el usuario) y el porcentaje del tiempo hablado, de 0 a 100. */
data class TiempoHablante(val nombre: String, val porcentaje: Double)

/** La duración de los Segmentos de cada Hablante sobre el total. Se calcula, no se guarda. */
private fun tiempoPorHablante(transcripcion: List<Segmento>?, nombres: Map<Int, String>): List<TiempoHablante> {
    val segundos = transcripcion.orEmpty()
        .groupBy { it.hablante }
        .mapValues { (_, segmentos) -> segmentos.sumOf { (it.fin - it.inicio).toMillis() } / 1000.0 }
    val total = segundos.values.sum()
    if (total <= 0.0) return emptyList()
    return segundos.entries
        .sortedWith(compareByDescending<Map.Entry<Int, Double>> { it.value }.thenBy { it.key })
        .map { (hablante, s) -> TiempoHablante(nombreHablante(hablante, nombres), s / total * 100) }
}

/** El Costo de ElevenLabs: minutos de audio enviados y dólares estimados. */
data class CostoElevenLabs(val minutos: Double, val dolares: Double)
