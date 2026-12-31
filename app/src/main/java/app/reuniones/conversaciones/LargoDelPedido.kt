package app.reuniones.conversaciones

/**
 * Lo máximo que se estima de entrada para un solo Resumen: 600.000 tokens. Claude Sonnet 5.5 acepta 1.000.000;
 * el resto es margen, porque el largo es una estimación.
 */
internal const val LIMITE_DE_TOKENS = 600_000L

private const val TOKENS_POR_MINUTO_DE_AUDIO = 400L

/**
 * Los tokens que se estiman para un pedido: 1 cada 2 caracteres de lo que se manda (alta a propósito: la documentación da unos 2,5),
 * y 400 por minuto de audio. [pedido] es el texto completo, con las instrucciones; los audios cuentan por lo que duran,
 * porque todavía no tienen Transcripción. Redondea hacia arriba.
 */
internal fun tokensEstimados(pedido: String, segundosDeAudio: Long): Long =
    (pedido.length + 1L) / 2 + (segundosDeAudio * TOKENS_POR_MINUTO_DE_AUDIO + 59) / 60
