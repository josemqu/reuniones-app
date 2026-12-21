package app.reuniones.servicios

import app.reuniones.reuniones.Mencion
import app.reuniones.reuniones.Punto
import app.reuniones.reuniones.Tarea
import java.time.Duration
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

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
            mencion = mencionDesdeJson(tarea["mencion"]),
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
                "mencion" to mencionAJson(it.mencion),
            ),
        )
    },
)

/** La Mención guardada: los milisegundos donde empieza su Segmento. Algo que no es un número es sin Mención. */
fun mencionDesdeJson(valor: JsonElement?): Mencion? =
    (valor as? JsonPrimitive)?.takeIf { it !is JsonNull }?.longOrNull?.let { Mencion(Duration.ofMillis(it)) }

fun mencionAJson(mencion: Mencion?): JsonElement = JsonPrimitive(mencion?.inicio?.toMillis())

/** Los puntos (Decisiones o Pendientes) como lista JSON de objetos con texto y mencion. */
fun puntosAJson(puntos: List<Punto>): JsonArray = JsonArray(
    puntos.map { JsonObject(mapOf("texto" to JsonPrimitive(it.texto), "mencion" to mencionAJson(it.mencion))) },
)

/** Lee los puntos guardados. Los viejos, que eran solo texto, quedan sin Mención. */
fun puntosDesdeJson(lista: JsonElement?): List<Punto> =
    (lista as? JsonArray).orEmpty().mapNotNull {
        when (it) {
            is JsonObject -> textoONulo(it["texto"])?.let { t -> Punto(t, mencionDesdeJson(it["mencion"])) }
            is JsonPrimitive -> it.contentOrNull?.let(::Punto)
            else -> null
        }
    }

private fun textoONulo(valor: JsonElement?): String? =
    (valor as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.takeIf { it.isNotBlank() }
