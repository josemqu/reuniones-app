package app.reuniones.reuniones

import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val FECHA = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy · HH:mm", Locale.forLanguageTag("es-AR"))

/**
 * Los textos fijos del texto compartido. El núcleo no sabe de Android: la app los arma desde strings.xml.
 * [parteVacia] recibe el nombre de la parte (por ejemplo "Decisiones") y devuelve qué decir si no tiene puntos.
 */
class TextosParaCompartir(
    val sinTitulo: String,
    val temas: String,
    val decisiones: String,
    val tareas: String,
    val pendientes: String,
    val parteVacia: (String) -> String,
)

/**
 * El Resumen como texto plano para mandar a otra app (mensajería, mail, notas): título, fecha,
 * hora y duración, y las cuatro partes: Temas, Decisiones, Tareas y Pendientes.
 * Usa los [nombres] de los Hablantes. Se lee bien sin la app.
 */
fun textoParaCompartir(
    reunion: Reunion,
    resumen: Resumen,
    textos: TextosParaCompartir,
    nombres: Map<Int, String> = emptyMap(),
    zona: ZoneId = ZoneId.systemDefault(),
): String {
    val r = resumen.conNombres(nombres)
    val titulo = reunion.titulo?.let { conNombres(it, nombres) } ?: textos.sinTitulo
    val fecha = FECHA.format(reunion.inicio.atZone(zona)) + " · " + duracion(reunion)
    val tareas = r.tareas.map { t ->
        val detalle = listOfNotNull(t.responsable, t.fecha).joinToString(" · ")
        if (detalle.isEmpty()) t.descripcion else "${t.descripcion} ($detalle)"
    }
    val partes = listOf(
        parte(textos.temas, r.temas, textos),
        parte(textos.decisiones, r.decisiones.map { it.texto }, textos),
        parte(textos.tareas, tareas, textos),
        parte(textos.pendientes, r.pendientes.map { it.texto }, textos),
    )
    return (listOf("$titulo\n$fecha") + partes).joinToString("\n\n")
}

private fun parte(nombre: String, puntos: List<String>, textos: TextosParaCompartir): String =
    nombre.uppercase() + "\n" +
        if (puntos.isEmpty()) textos.parteVacia(nombre) else puntos.joinToString("\n") { "- $it" }

private fun duracion(reunion: Reunion): String {
    val s = reunion.duracion.seconds.coerceAtLeast(0)
    val h = s / 3600
    return if (h > 0) "%d:%02d:%02d".format(h, (s % 3600) / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}
