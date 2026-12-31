package app.reuniones.conversaciones

import app.reuniones.reuniones.Resumen
import app.reuniones.reuniones.claveDeNombre
import app.reuniones.reuniones.conNombres
import app.reuniones.reuniones.nombresParaElegir
import app.reuniones.reuniones.personaDe
import app.reuniones.reuniones.vocesDe

/** Cómo se escribe un Autor en el Resumen guardado: «Autor 2». La app pone el nombre al mostrarlo. */
const val PALABRA_AUTOR = "Autor"

/** El nombre de cada Autor por su número: el que puso el usuario o, si no, el de WhatsApp. */
fun List<Autor>.nombres(): Map<Int, String> = associate { it.numero to it.nombre }

/**
 * Una persona de la Conversación: [autor] la representa (el de número más chico con su nombre) y da su color;
 * [autores] son todos sus Autores. Dos Autores con el mismo nombre (sin contar mayúsculas ni espacios en los bordes) son una persona.
 */
data class PersonaDeConversacion(val autor: Int, val nombre: String, val autores: List<Int>)

/** Las personas de la Conversación, en orden de aparición. */
fun List<Autor>.personas(): List<PersonaDeConversacion> {
    val nombres = nombres()
    return map { personaDe(it.numero, nombres) }.distinct().map { PersonaDeConversacion(it, nombres.getValue(it), vocesDe(it, nombres)) }
}

/** El Autor que representa a la persona de [autor]. */
fun List<Autor>.representanteDe(autor: Int): Int = personaDe(autor, nombres())

/**
 * Los mensajes de la persona [persona] (el Autor que la representa, ver [personas]); todos si es null.
 * El mensaje [mostrar] se ve siempre, aunque sea de otra persona: así una Mención a un mensaje oculto lo muestra igual.
 */
fun List<Mensaje>.visibles(autores: List<Autor>, persona: Int?, mostrar: Int? = null): List<Mensaje> {
    if (persona == null) return this
    val suyos = autores.personas().firstOrNull { it.autor == persona }?.autores?.toSet() ?: return this
    return filter { it.autor in suyos || it.numero == mostrar }
}

/** El Resumen con el nombre de cada Autor donde dice «Autor N», también en las Tareas. El Resumen guardado no cambia. */
fun Resumen.conNombresDe(autores: List<Autor>): Resumen = conNombres(autores.nombres(), PALABRA_AUTOR)

/** Los nombres que el usuario puso a los Autores de [conversaciones], de la Conversación más nueva a la más vieja, sin repetir. */
fun nombresUsados(conversaciones: List<Conversacion>): List<String> =
    conversaciones.sortedByDescending { it.ultimoMensaje }
        .flatMap { c -> c.autores.sortedBy { it.numero }.mapNotNull { it.nombrePuesto?.trim()?.takeIf(String::isNotEmpty) } }
        .distinctBy(::claveDeNombre)
