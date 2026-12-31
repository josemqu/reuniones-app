package app.reuniones.reuniones

/** Cómo se llama un Hablante al mostrarlo: su nombre, si el usuario le puso uno, o "Hablante N". */
fun nombreHablante(hablante: Int, nombres: Map<Int, String>): String = nombres[hablante] ?: "Hablante $hablante"

/**
 * Cambia cada "Hablante N" del texto por el nombre de ese Hablante. Compara el número entero:
 * "Hablante 1" no cambia "Hablante 10". Los Hablantes sin nombre quedan como están.
 */
fun conNombres(texto: String, nombres: Map<Int, String>, palabra: String = "Hablante"): String =
    if (nombres.isEmpty()) {
        texto
    } else {
        palabraNumerada(palabra).replace(texto) { m -> m.groupValues[1].toIntOrNull()?.let { nombres[it] } ?: m.value }
    }

/** El Resumen con los nombres de los Hablantes en todas sus partes, también en el responsable de las Tareas. */
fun Resumen.conNombres(nombres: Map<Int, String>, palabra: String = "Hablante"): Resumen {
    fun String.n() = conNombres(this, nombres, palabra)
    return copy(
        titulo = titulo.n(),
        temas = temas.map { it.n() },
        decisiones = decisiones.map { it.copy(texto = it.texto.n()) },
        tareas = tareas.map { it.copy(descripcion = it.descripcion.n(), responsable = it.responsable?.n(), fecha = it.fecha?.n()) },
        pendientes = pendientes.map { it.copy(texto = it.texto.n()) },
    )
}

private val HABLANTE = Regex("""\bHablante (\d+)(?!\d)""")

private fun palabraNumerada(palabra: String): Regex = if (palabra == "Hablante") HABLANTE else Regex("""\b${Regex.escape(palabra)} (\d+)(?!\d)""")

/** Para comparar nombres: no cuentan las mayúsculas ni los espacios al principio o al final. */
internal fun claveDeNombre(nombre: String): String = nombre.trim().lowercase()

/**
 * Los Hablantes de la misma persona que [hablante], él incluido, de menor a mayor.
 * Dos Hablantes con el mismo nombre son la misma persona. Uno sin nombre es solo él.
 */
fun vocesDe(hablante: Int, nombres: Map<Int, String>): List<Int> {
    val clave = nombres[hablante]?.let(::claveDeNombre) ?: return listOf(hablante)
    return nombres.filterValues { claveDeNombre(it) == clave }.keys.sorted()
}

/** El Hablante que representa a la persona de [hablante]: el de número más chico con su mismo nombre. Da su color. */
fun personaDe(hablante: Int, nombres: Map<Int, String>): Int = vocesDe(hablante, nombres).first()

/** Una persona que habla en la Reunión: [hablante] la representa (ver [personaDe]) y [voces] son todos sus Hablantes. */
data class Persona(val hablante: Int, val nombre: String, val voces: List<Int>)

/** Las personas que hablan en los Segmentos, en orden de aparición. Los Hablantes con el mismo nombre son una sola. */
fun personasDe(segmentos: List<Segmento>, nombres: Map<Int, String>): List<Persona> =
    segmentos.map { personaDe(it.hablante, nombres) }.distinct()
        .map { Persona(it, nombreHablante(it, nombres), vocesDe(it, nombres)) }

/**
 * Los nombres para elegir al nombrar un Hablante, sin repetir: primero los de la primera Reunión de
 * [porReunion] (la que se está viendo), después los de las demás, en ese orden. Dentro de cada una, por número de Hablante.
 */
fun nombresParaElegir(porReunion: List<Map<Int, String>>): List<String> =
    porReunion.flatMap { nombres -> nombres.entries.sortedBy { it.key }.map { it.value.trim() } }
        .filter { it.isNotEmpty() }
        .distinctBy(::claveDeNombre)

/** La letra del imán de un Hablante: la inicial de su nombre, o "H" si todavía es "Hablante N". */
fun inicialHablante(hablante: Int, nombres: Map<Int, String>): String =
    nombreHablante(hablante, nombres).trim().firstOrNull()?.uppercase() ?: "H"

/** Qué Hablante es el responsable guardado de una Tarea ("Hablante 2" es el 2). Null si es un nombre o no hay. */
fun hablanteDeResponsable(responsable: String?, palabra: String = "Hablante"): Int? =
    responsable?.let { Regex("""${Regex.escape(palabra)} (\d+)""").matchEntire(it.trim()) }?.groupValues?.get(1)?.toIntOrNull()
