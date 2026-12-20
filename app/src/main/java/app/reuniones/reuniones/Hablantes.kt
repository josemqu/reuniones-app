package app.reuniones.reuniones

/** Cómo se llama un Hablante al mostrarlo: su nombre, si el usuario le puso uno, o "Hablante N". */
fun nombreHablante(hablante: Int, nombres: Map<Int, String>): String = nombres[hablante] ?: "Hablante $hablante"

/**
 * Cambia cada "Hablante N" del texto por el nombre de ese Hablante. Compara el número entero:
 * "Hablante 1" no cambia "Hablante 10". Los Hablantes sin nombre quedan como están.
 */
fun conNombres(texto: String, nombres: Map<Int, String>): String =
    if (nombres.isEmpty()) {
        texto
    } else {
        HABLANTE.replace(texto) { m -> m.groupValues[1].toIntOrNull()?.let { nombres[it] } ?: m.value }
    }

/** El Resumen con los nombres de los Hablantes en todas sus partes, también en el responsable de las Tareas. */
fun Resumen.conNombres(nombres: Map<Int, String>): Resumen {
    fun String.n() = conNombres(this, nombres)
    return copy(
        titulo = titulo.n(),
        temas = temas.map { it.n() },
        decisiones = decisiones.map { it.n() },
        tareas = tareas.map { it.copy(descripcion = it.descripcion.n(), responsable = it.responsable?.n(), fecha = it.fecha?.n()) },
        pendientes = pendientes.map { it.n() },
    )
}

private val HABLANTE = Regex("""\bHablante (\d+)(?!\d)""")

/** La letra del imán de un Hablante: la inicial de su nombre, o "H" si todavía es "Hablante N". */
fun inicialHablante(hablante: Int, nombres: Map<Int, String>): String =
    nombreHablante(hablante, nombres).trim().firstOrNull()?.uppercase() ?: "H"

/** Qué Hablante es el responsable guardado de una Tarea ("Hablante 2" es el 2). Null si es un nombre o no hay. */
fun hablanteDeResponsable(responsable: String?): Int? =
    responsable?.let { Regex("""Hablante (\d+)""").matchEntire(it.trim()) }?.groupValues?.get(1)?.toIntOrNull()
