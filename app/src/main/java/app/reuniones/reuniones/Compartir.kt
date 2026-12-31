package app.reuniones.reuniones

import app.reuniones.conversaciones.Conversacion
import app.reuniones.conversaciones.Mensaje
import app.reuniones.conversaciones.PALABRA_AUTOR
import app.reuniones.conversaciones.TipoDeMensaje
import app.reuniones.conversaciones.textoVisible
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ESPANOL = Locale.forLanguageTag("es-AR")
private val FECHA = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy · HH:mm", ESPANOL)
private val DIA = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", ESPANOL)
private val HORA = DateTimeFormatter.ofPattern("HH:mm", ESPANOL)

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
    return conPartes(encabezado(reunion, textos.sinTitulo, nombres, zona), resumen.conNombres(nombres), textos)
}

/**
 * La Transcripción de una Reunión como texto plano, para compartir o copiar: el título, la fecha, la hora y la
 * duración, y debajo una línea por Segmento con su hora. Usa los [nombres] de los Hablantes; la Transcripción en el
 * teléfono sale sin Hablantes. [segmentos] son los que se ven: con el filtro por persona, solo los suyos.
 */
fun transcripcionParaCompartir(
    reunion: Reunion,
    segmentos: List<Segmento>,
    sinTitulo: String,
    nombres: Map<Int, String> = emptyMap(),
    zona: ZoneId = ZoneId.systemDefault(),
): String = encabezado(reunion, sinTitulo, nombres, zona) + "\n\n" +
    textoTranscripcion(segmentos, nombres, conHablantes = !reunion.enElTelefono)

/** El título con los nombres puestos y, debajo, la fecha, la hora y la duración. */
private fun encabezado(reunion: Reunion, sinTitulo: String, nombres: Map<Int, String>, zona: ZoneId): String {
    val titulo = reunion.titulo?.let { conNombres(it, nombres) } ?: sinTitulo
    return "$titulo\n" + FECHA.format(reunion.inicio.atZone(zona)) + " · " + duracion(reunion)
}

/**
 * El Resumen de una Conversación como texto plano: solo el Resumen, nunca los mensajes. Lleva el título y, debajo,
 * los días, los mensajes y los audios («27–28 de diciembre · 14 mensajes · 4 audios»), y las cuatro partes de siempre.
 * Los Autores salen con sus nombres.
 */
fun textoParaCompartir(conversacion: Conversacion, resumen: Resumen, textos: TextosParaCompartir): String {
    return conPartes(
        encabezado(conversacion, conversacion.cantidadDeMensajes, conversacion.cantidadDeAudios),
        resumen.conNombres(conversacion.nombresDeAutores, PALABRA_AUTOR),
        textos,
    )
}

/**
 * Los mensajes de una Conversación como texto plano, para compartir o copiar: el mismo encabezado que su Resumen y
 * los mensajes separados por día, cada uno con su hora y su Autor. Un audio lleva su marca y su Transcripción, si la
 * tiene. [mensajes] son los que se ven: con el filtro por persona, solo los suyos, y el encabezado cuenta solo esos.
 */
fun mensajesParaCompartir(conversacion: Conversacion, mensajes: List<Mensaje>): String {
    val nombres = conversacion.nombresDeAutores
    val dias = mensajes.groupBy { it.fecha.toLocalDate() }.map { (dia, suyos) ->
        DIA.format(dia) + "\n" + suyos.joinToString("\n") { m ->
            val texto = listOfNotNull(m.textoVisible(), m.audio?.transcripcion).joinToString(" ")
            "[${HORA.format(m.fecha)}] ${nombres[m.autor] ?: "$PALABRA_AUTOR ${m.autor}"}: $texto"
        }
    }
    val encabezado = encabezado(conversacion, mensajes.size, mensajes.count { it.tipo == TipoDeMensaje.AUDIO })
    return (listOf(encabezado) + dias).joinToString("\n\n")
}

/** El título con los nombres puestos y, debajo, los días y cuántos mensajes y audios hay. */
private fun encabezado(conversacion: Conversacion, mensajes: Int, audios: Int): String {
    val cuentas = listOfNotNull(
        diasDelChat(conversacion.primerMensaje.toLocalDate(), conversacion.ultimoMensaje.toLocalDate()),
        if (mensajes == 1) "1 mensaje" else "%,d mensajes".format(ESPANOL, mensajes),
        audios.takeIf { it > 0 }?.let { if (it == 1) "1 audio" else "%,d audios".format(ESPANOL, it) },
    ).joinToString(" · ")
    return "${conNombres(conversacion.titulo, conversacion.nombresDeAutores, PALABRA_AUTOR)}\n$cuentas"
}

/** «28 de diciembre», «27–28 de diciembre» o «30 de noviembre – 2 de diciembre»; con el año si los días son de años distintos. */
private fun diasDelChat(primero: LocalDate, ultimo: LocalDate): String {
    val mes = DateTimeFormatter.ofPattern("MMMM", ESPANOL)
    return when {
        primero == ultimo -> "${ultimo.dayOfMonth} de ${mes.format(ultimo)}"
        YearMonth.from(primero) == YearMonth.from(ultimo) -> "${primero.dayOfMonth}–${ultimo.dayOfMonth} de ${mes.format(ultimo)}"
        primero.year == ultimo.year -> "${primero.dayOfMonth} de ${mes.format(primero)} – ${ultimo.dayOfMonth} de ${mes.format(ultimo)}"
        else -> "${primero.dayOfMonth} de ${mes.format(primero)} de ${primero.year} – ${ultimo.dayOfMonth} de ${mes.format(ultimo)} de ${ultimo.year}"
    }
}

/** El encabezado y las cuatro partes del Resumen ya con los nombres puestos. */
private fun conPartes(encabezado: String, r: Resumen, textos: TextosParaCompartir): String {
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
    return (listOf(encabezado) + partes).joinToString("\n\n")
}

private fun parte(nombre: String, puntos: List<String>, textos: TextosParaCompartir): String =
    nombre.uppercase() + "\n" +
        if (puntos.isEmpty()) textos.parteVacia(nombre) else puntos.joinToString("\n") { "- $it" }

private fun duracion(reunion: Reunion): String {
    val s = reunion.duracion.seconds.coerceAtLeast(0)
    val h = s / 3600
    return if (h > 0) "%d:%02d:%02d".format(h, (s % 3600) / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}
