package app.reuniones.ui

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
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

/** "jue 18 dic". */
fun formatoDia(dia: LocalDate): String = DIA.format(dia).replace(".", "")

/** "vie 27 dic – sáb 28 dic". De un solo día, como [formatoDia]. */
fun formatoDias(primero: LocalDate, ultimo: LocalDate): String =
    if (primero == ultimo) formatoDia(ultimo) else formatoDia(primero) + " – " + formatoDia(ultimo)

/** Un número en castellano: punto de miles (también desde 1.000) y coma decimal. DecimalFormat no es seguro entre hilos. */
private fun numeroEspanol(patron: String) =
    DecimalFormat(patron, DecimalFormatSymbols(ESPANOL)).apply { roundingMode = RoundingMode.HALF_UP }

/** "999", "2.400" o "50.000": un entero con punto de miles. */
fun formatoEntero(numero: Long): String = numeroEspanol("#,##0").format(numero)

/** "30", "1,5" o "1.234,5": minutos con un decimal si hace falta. */
fun formatoMinutos(minutos: Double): String = numeroEspanol("#,##0.#").format(minutos)

/** "US$ 0,10". Menos de un centavo (pero algo): "menos de US$ 0,01". */
fun formatoDolares(dolares: Double): String =
    if (dolares > 0 && dolares < 0.005) "menos de US$ 0,01" else "US$ %.2f".format(ESPANOL, dolares)

/** "unos US$ 0,10", para decir un precio estimado dentro de una frase. Menos de un centavo ya es aproximado: "menos de US$ 0,01". */
fun formatoDolaresAproximados(dolares: Double): String = formatoDolares(dolares).let { if (it.startsWith("menos")) it else "unos $it" }

/** "6 h 20 min", "1 h" o "25 min". */
fun formatoHorasDeAudio(minutos: Long): String {
    val h = minutos / 60
    val m = minutos % 60
    return when {
        h == 0L -> "$m min"
        m == 0L -> "$h h"
        else -> "$h h $m min"
    }
}

/** La línea de la Lista cuando un servicio rechazó un pedido por falta de crédito. */
fun textoDeAvisoSinSaldo(servicio: String): String = "Sin Saldo en $servicio"

/** La línea de la Lista cuando el Saldo de ElevenLabs es bajo. */
fun textoDeAvisoDeSaldoBajo(minutos: Long): String =
    "Saldo bajo en ElevenLabs: alcanza para ${formatoHorasDeAudio(minutos)} de audio"

private val DIA_Y_MES = DateTimeFormatter.ofPattern("d MMM", ESPANOL)

/** "4 ene": el día y el mes sin el punto de la abreviatura. */
private fun diaYMes(instante: Instant, zona: ZoneId): String =
    DIA_Y_MES.format(instante.atZone(zona)).replace(".", "")

/** "4 ene". */
fun formatoRenovacion(instante: Instant): String = diaYMes(instante, ZoneId.systemDefault())

/** "hoy, 10:05", "ayer, 18:40" o "4 ene, 18:40": cuándo se leyó un dato, visto desde [ahora]. */
fun formatoCuandoSeLeyo(leida: Instant, ahora: Instant, zona: ZoneId = ZoneId.systemDefault()): String {
    val dia = leida.atZone(zona).toLocalDate()
    val hoy = ahora.atZone(zona).toLocalDate()
    val hora = HORA.format(leida.atZone(zona))
    return when (dia) {
        hoy -> "hoy, $hora"
        hoy.minusDays(1) -> "ayer, $hora"
        else -> diaYMes(leida, zona) + ", $hora"
    }
}

/** "10:05". */
fun formatoHora(instante: Instant): String = HORA.format(instante.atZone(ZoneId.systemDefault()))

/** "10:05". */
fun formatoHora(fecha: LocalDateTime): String = HORA.format(fecha)

/** El peso de un archivo en megabytes, redondeado: "672 MB". */
fun formatoMegabytes(bytes: Long): String = "${formatoEntero(Math.round(bytes / 1_000_000.0))} MB"