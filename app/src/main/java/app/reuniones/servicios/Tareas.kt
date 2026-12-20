package app.reuniones.servicios

import app.reuniones.reuniones.Tarea
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Las Tareas de una lista JSON de objetos con descripcion, responsable y fecha.
 * Es el formato del esquema del Resumen y el que guarda la base.
 * Un responsable o una fecha vacíos quedan sin dato.
 * @throws IllegalArgumentException si a una Tarea le falta la descripción.
 */
fun tareasDesdeJson(lista: JsonElement?): List<Tarea> =
    (lista as? JsonArray).orEmpty().map {
        val tarea = it as? JsonObject ?: throw IllegalArgumentException("Una Tarea no es un objeto")
        Tarea(
            descripcion = textoONulo(tarea["descripcion"]) ?: throw IllegalArgumentException("Una Tarea no tiene descripción"),
            responsable = textoONulo(tarea["responsable"]),
            fecha = textoONulo(tarea["fecha"]),
        )
    }

/** Las Tareas como lista JSON, en el mismo formato que lee [tareasDesdeJson]. */
fun tareasAJson(tareas: List<Tarea>): JsonArray = JsonArray(
    tareas.map {
        JsonObject(
            mapOf(
                "descripcion" to JsonPrimitive(it.descripcion),
                "responsable" to JsonPrimitive(it.responsable),
                "fecha" to JsonPrimitive(it.fecha),
            ),
        )
    },
)

private fun textoONulo(valor: JsonElement?): String? =
    (valor as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.takeIf { it.isNotBlank() }
