package app.reuniones.reuniones

import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val FECHA = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy · HH:mm", Locale.forLanguageTag("es-AR"))

/**
 * El Resumen como texto plano para mandar a otra app (mensajería, mail, notas): título, fecha,
 * hora y duración, y las cuatro partes en el orden de la pantalla. Usa los [nombres] de los Hablantes.
 * Se lee bien sin la app.
 */
fun textoParaCompartir(
    reunion: Reunion,
    resumen: Resumen,
    nombres: Map<Int, String> = emptyMap(),
    zona: ZoneId = ZoneId.systemDefault(),
): String {
    val r = resumen.conNombres(nombres)
    val titulo = reunion.titulo?.let { conNombres(it, nombres) } ?: "Reunión sin título"
    val fecha = FECHA.format(reunion.inicio.atZone(zona)) + " · " + duracion(reunion)
    val tareas = r.tareas.map { t ->
        val detalle = listOfNotNull(t.responsable, t.fecha).joinToString(" · ")
        if (detalle.isEmpty()) t.descripcion else "${t.descripcion} ($detalle)"
    }
    val partes = listOf(
        parte("Decisiones", r.decisiones),
        parte("Tareas", tareas),
        parte("Pendientes", r.pendientes),
        parte("Temas", r.temas),
    )
    return (listOf("$titulo\n$fecha") + partes).joinToString("\n\n")
}

private fun parte(nombre: String, puntos: List<String>): String =
    nombre.uppercase() + "\n" +
        if (puntos.isEmpty()) "No hay $nombre en esta Reunión." else puntos.joinToString("\n") { "- $it" }

private fun duracion(reunion: Reunion): String {
    val s = reunion.duracion.seconds.coerceAtLeast(0)
    val h = s / 3600
    return if (h > 0) "%d:%02d:%02d".format(h, (s % 3600) / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}
