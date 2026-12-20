package app.reuniones.ui

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ESPANOL = Locale.forLanguageTag("es-AR")
private val DIA = DateTimeFormatter.ofPattern("EEE d MMM", ESPANOL)
private val HORA = DateTimeFormatter.ofPattern("HH:mm", ESPANOL)

/** "47:12" o "1:02:05". */
fun formatoDuracion(duracion: Duration): String {
    val segundos = duracion.seconds.coerceAtLeast(0)
    val h = segundos / 3600
    val m = (segundos % 3600) / 60
    val s = segundos % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** "jue 18 dic". */
fun formatoDia(instante: Instant): String =
    DIA.format(instante.atZone(ZoneId.systemDefault())).replace(".", "")

/** "10:05". */
fun formatoHora(instante: Instant): String = HORA.format(instante.atZone(ZoneId.systemDefault()))
