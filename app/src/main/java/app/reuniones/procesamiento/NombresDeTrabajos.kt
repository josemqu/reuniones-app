package app.reuniones.procesamiento

/** El prefijo del trabajo de una Reunión en la cola: `procesar-<número>`. No cambia. */
internal const val TRABAJO_DE_REUNION = "procesar"

/** El prefijo del trabajo de una Conversación en la cola: `procesar-conversacion-<número>`. */
internal const val TRABAJO_DE_CONVERSACION = "procesar-conversacion"

/** El nombre único del trabajo. Una Reunión y una Conversación con el mismo número no se pisan. */
internal fun nombreDelTrabajo(prefijo: String, id: Long): String = "$prefijo-$id"

/** Las notificaciones de las Reuniones usan 1000 + id, desde antes de las Conversaciones. */
internal const val NOTIFICACION_DE_REUNION = 1000

/** Las de las Conversaciones usan otro rango, mucho más arriba: 1.000.000 + id. */
internal const val NOTIFICACION_DE_CONVERSACION = 1_000_000
