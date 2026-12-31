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
    /** Tokens de entrada del último Resumen que Claude escribió bien. No suma: el Resumen nuevo reemplaza al anterior. */
    val tokensEntradaUltimoResumen: Long? = null,
    /** Tokens de salida del último Resumen que Claude escribió bien. */
    val tokensSalidaUltimoResumen: Long? = null,
) {
    /**
     * Suma dos Costos. Un campo queda sin datos solo si los dos están sin datos.
     * Los tokens del último Resumen no se suman: queda el del Costo más nuevo ([otro]), si trae.
     */
    operator fun plus(otro: Costo) = Costo(
        segundosAudio = sumar(segundosAudio, otro.segundosAudio, Double::plus),
        tokensEntrada = sumar(tokensEntrada, otro.tokensEntrada, Long::plus),
        tokensSalida = sumar(tokensSalida, otro.tokensSalida, Long::plus),
        tokensEntradaUltimoResumen = otro.tokensEntradaUltimoResumen ?: tokensEntradaUltimoResumen,
        tokensSalidaUltimoResumen = otro.tokensSalidaUltimoResumen ?: tokensSalidaUltimoResumen,
    )

    private fun <T> sumar(a: T?, b: T?, mas: (T, T) -> T): T? =
        if (a == null) b else if (b == null) a else mas(a, b)
}

/**
 * Los dólares de un servicio como se muestran: a centavos. Algo menos de medio centavo se muestra "menos de US$ 0,01" y suma un centavo.
 * Así el total mostrado siempre es la suma de lo mostrado.
 */
internal fun dolaresMostrados(dolares: Double): Double {
    val centavos = Math.round(dolares * 100)
    return if (centavos == 0L && dolares > 0) 0.01 else centavos / 100.0
}

/** La suma de los servicios con datos, a centavos. Vacío si ninguno tiene datos. */
internal fun totalMostrado(elevenLabs: CostoElevenLabs?, claude: CostoClaude?): Double? =
    if (elevenLabs == null && claude == null) null
    else Math.round(((elevenLabs?.dolares?.let(::dolaresMostrados) ?: 0.0) + (claude?.dolares?.let(::dolaresMostrados) ?: 0.0)) * 100) / 100.0

/**
 * Los precios de los servicios, en dólares. Están fijos en el código: si cambian, hay que sacar un APK nuevo.
 * Por eso los dólares que muestra la app son estimados.
 */
object Precios {
    /** El mes en que se revisaron los precios de abajo. Lo muestra la nota de las estadísticas. */
    const val REVISADOS = "diciembre de 2026"

    /**
     * ElevenLabs Speech to Text (Scribe v3, transcripción por lotes): US$ 0,20 por hora de audio, cobrado por segundo.
     * Fuente: https://elevenlabs.io/pricing/api (revisado el 2026-12-20; bajó de US$ 0,22 el 2026-11-17).
     */
    const val ELEVENLABS_DOLARES_POR_HORA = 0.20

    /**
     * Claude Sonnet 5.5 (el modelo de ResumidorClaude), precio base sin caché ni lotes: US$ 2 por millón de tokens de entrada.
     * Fuente: https://platform.claude.com/docs/en/about-claude/pricing (revisado el 2026-12-20).
     */
    const val CLAUDE_DOLARES_POR_MILLON_ENTRADA = 2.0

    /** Lo mismo, para los tokens de salida: US$ 10 por millón. Misma fuente. */
    const val CLAUDE_DOLARES_POR_MILLON_SALIDA = 10.0

    /** Lo que se estima que cuesta transcribir una Grabación de esta duración. */
    fun dolaresDeTranscribir(duracion: java.time.Duration): Double =
        duracion.toMillis() / 3_600_000.0 * ELEVENLABS_DOLARES_POR_HORA

    /** ElevenLabs: unos 1000 créditos por hora de audio. Es una sola medición con la clave real, no un precio publicado. */
    const val ELEVENLABS_CREDITOS_POR_HORA = 1000
}

/**
 * Las estadísticas de una Reunión. Cada parte vacía (null) es "sin datos".
 * Se calculan del Costo guardado con los [Precios] de este APK.
 */
data class Estadisticas(
    /** Lo que se mandó a transcribir. Vacío en las Reuniones de antes de las estadísticas. */
    val elevenLabs: CostoElevenLabs? = null,
    /** Lo que Claude usó para resumir. Vacío si todavía no resumió o en las Reuniones viejas. */
    val claude: CostoClaude? = null,
    /** Cuánto habló cada Hablante, del que más al que menos. Vacío: sin datos (sin Transcripción o sin voz). */
    val hablantes: List<TiempoHablante> = emptyList(),
    /**
     * Los minutos de audio que se transcribieron en el teléfono: no gastaron en ningún servicio (US$ 0) y no suman al [totalDolares].
     * Vacío si la Transcripción no se hizo en el teléfono.
     */
    val minutosEnElTelefono: Double? = null,
    /** Si la Transcripción tiene Hablantes. Una Transcripción en el teléfono no los tiene: no hay tiempo por Hablante. */
    val conHablantes: Boolean = true,
) {
    /** La suma de los servicios con datos, cada uno redondeado a centavos. Vacío si ninguno tiene datos. */
    val totalDolares: Double? = totalMostrado(elevenLabs, claude)

    companion object {
        fun de(
            costo: Costo?,
            transcripcion: List<Segmento>? = null,
            nombres: Map<Int, String> = emptyMap(),
            /** La duración de la Grabación, si la Transcripción se hizo en el teléfono. */
            enElTelefono: java.time.Duration? = null,
        ): Estadisticas = Estadisticas(
            hablantes = if (enElTelefono != null) emptyList() else tiempoPorHablante(transcripcion, nombres),
            minutosEnElTelefono = enElTelefono?.let { it.toMillis() / 60_000.0 },
            conHablantes = enElTelefono == null,
            elevenLabs = costo?.segundosAudio?.let { segundos ->
                CostoElevenLabs(minutos = segundos / 60, dolares = segundos / 3600 * Precios.ELEVENLABS_DOLARES_POR_HORA)
            },
            // Sin los dos datos no hay Costo de Claude: no se inventan ceros.
            claude = costo?.let { c -> c.tokensEntrada?.let { entrada -> c.tokensSalida?.let { salida -> entrada to salida } } }?.let { (entrada, salida) ->
                CostoClaude(
                    tokensEntrada = entrada,
                    tokensSalida = salida,
                    dolares = dolaresDeClaude(entrada, salida),
                )
            },
        )

        /**
         * Lo que costó el último Resumen que Claude escribió, no todos los intentos juntos. Vacío sin datos.
         * Las Reuniones de antes de guardar ese dato tienen un solo Resumen: ahí vale el Costo de Claude entero.
         */
        fun dolaresDelUltimoResumen(costo: Costo?): Double? {
            costo ?: return null
            val entrada = costo.tokensEntradaUltimoResumen ?: costo.tokensEntrada ?: return null
            val salida = costo.tokensSalidaUltimoResumen ?: costo.tokensSalida ?: return null
            return dolaresDeClaude(entrada, salida)
        }

        private fun dolaresDeClaude(entrada: Long, salida: Long) =
            entrada / 1e6 * Precios.CLAUDE_DOLARES_POR_MILLON_ENTRADA + salida / 1e6 * Precios.CLAUDE_DOLARES_POR_MILLON_SALIDA
    }
}

/** El Costo de Claude: tokens de entrada y de salida, y dólares estimados. */
data class CostoClaude(val tokensEntrada: Long, val tokensSalida: Long, val dolares: Double)
/** Lo que habló un Hablante: su nombre (el que le puso el usuario) y el porcentaje del tiempo hablado, de 0 a 100. */
data class TiempoHablante(val nombre: String, val porcentaje: Double)

/** La duración de los Segmentos de cada persona sobre el total: los Hablantes con el mismo nombre suman juntos. Se calcula, no se guarda. */
private fun tiempoPorHablante(transcripcion: List<Segmento>?, nombres: Map<Int, String>): List<TiempoHablante> {
    val segundos = transcripcion.orEmpty()
        .groupBy { personaDe(it.hablante, nombres) }
        .mapValues { (_, segmentos) -> segmentos.sumOf { (it.fin - it.inicio).toMillis() } / 1000.0 }
    val total = segundos.values.sum()
    if (total <= 0.0) return emptyList()
    return segundos.entries
        .sortedWith(compareByDescending<Map.Entry<Int, Double>> { it.value }.thenBy { it.key })
        .map { (hablante, s) -> TiempoHablante(nombreHablante(hablante, nombres), s / total * 100) }
}

/**
 * Lo que se gastó en todas las Reuniones juntas. Cada servicio vacío (null) es "sin datos" en todas.
 * [reunionesSinDatos]: Reuniones terminadas sin ningún dato de Costo (las de antes de las estadísticas). No suman.
 */
data class EstadisticasGlobales(
    val elevenLabs: CostoElevenLabs? = null,
    val claude: CostoClaude? = null,
    val reunionesSinDatos: Int = 0,
) {
    /** La suma de los servicios con datos, cada uno redondeado a centavos. Vacío si ninguno tiene datos. */
    val totalDolares: Double? = totalMostrado(elevenLabs, claude)

    companion object {
        /** Suma las estadísticas de cada Reunión con su Costo guardado (null: sin datos). */
        internal fun de(reuniones: List<Pair<Reunion, Costo?>>): EstadisticasGlobales =
            deCostos(reuniones.map { it.second }, sinDatos = reuniones.count { (reunion, costo) -> costo == null && reunion.estado == EstadoReunion.LISTA })

        /** Suma los Costos guardados (null: sin datos). [sinDatos] es cuántos terminaron sin ningún dato y no suman. */
        internal fun deCostos(costos: List<Costo?>, sinDatos: Int = 0): EstadisticasGlobales {
            val todas = costos.map { Estadisticas.de(it) }
            return EstadisticasGlobales(
                elevenLabs = todas.mapNotNull { it.elevenLabs }.reduceOrNull { a, b ->
                    CostoElevenLabs(a.minutos + b.minutos, a.dolares + b.dolares)
                },
                claude = todas.mapNotNull { it.claude }.reduceOrNull { a, b ->
                    CostoClaude(a.tokensEntrada + b.tokensEntrada, a.tokensSalida + b.tokensSalida, a.dolares + b.dolares)
                },
                reunionesSinDatos = sinDatos,
            )
        }
    }
}

/** El Costo de ElevenLabs: minutos de audio enviados y dólares estimados. */
data class CostoElevenLabs(val minutos: Double, val dolares: Double)
