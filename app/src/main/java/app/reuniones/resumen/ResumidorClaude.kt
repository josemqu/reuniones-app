package app.reuniones.resumen

import app.reuniones.reuniones.Costo
import app.reuniones.reuniones.FalloDeServicio
import app.reuniones.reuniones.Mencion
import app.reuniones.reuniones.Punto
import app.reuniones.reuniones.Resumen
import app.reuniones.reuniones.Resumida
import app.reuniones.reuniones.Resumidor
import app.reuniones.reuniones.Tarea
import app.reuniones.reuniones.TipoFallo
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import app.reuniones.servicios.SERVICIO_ANTHROPIC
import app.reuniones.servicios.claveDe
import app.reuniones.servicios.enviar
import app.reuniones.servicios.mencionAJson
import app.reuniones.servicios.puntosDesdeJson
import app.reuniones.servicios.tareasDesdeJson
import okhttp3.RequestBody.Companion.toRequestBody

/** Versión de la API de Anthropic que usa la app (también para probar la clave). */
internal const val VERSION_API_ANTHROPIC = "2026-10-21"

/**
 * Resumidor con Claude Sonnet: manda la Transcripción con el prompt y el esquema de salida
 * estructurada fijados en script-prueba/ (copiados en resources/resumen/).
 * [clave] se lee en cada envío, así una clave nueva de Ajustes sirve sin reiniciar la app.
 * Nunca registra la clave ni los encabezados.
 */
class ResumidorClaude(
    private val clave: () -> String?,
    private val urlBase: String = "https://api.anthropic.com",
    private val cliente: OkHttpClient = clientePorDefecto,
) : Resumidor {

    override suspend fun resumir(transcripcion: String, conHablantes: Boolean): Resumida = withContext(Dispatchers.IO) {
        val clave = claveDe(SERVICIO, clave)
        val cuerpo = buildJsonObject {
            put("model", MODELO)
            put("max_tokens", MAX_TOKENS)
            putJsonArray("messages") {
                add(
                    buildJsonObject {
                        put("role", "user")
                        put("content", (if (conHablantes) PROMPT else PROMPT_SIN_HABLANTES).replace("{{TRANSCRIPCION}}", transcripcion))
                    },
                )
            }
            putJsonObject("output_config") {
                putJsonObject("format") {
                    put("type", "json_schema")
                    put("schema", ESQUEMA)
                }
            }
        }
        val pedido = Request.Builder()
            .url(urlBase.trimEnd('/') + "/v1/messages")
            .header("x-api-key", clave)
            .header("anthropic-version", VERSION_API)
            .post(cuerpo.toString().toRequestBody("application/json".toMediaType()))
            .build()

        leer(cliente.enviar(SERVICIO, pedido))
    }

    private fun leer(json: String): Resumida = try {
        val respuesta = Json.parseToJsonElement(json).jsonObject
        val uso = uso(respuesta)
        // Cortada por largo: el JSON del Resumen quedó incompleto. Otro intento puede salir bien.
        // Claude igual cobró los tokens.
        if (respuesta["stop_reason"]?.jsonPrimitive?.contentOrNull == "max_tokens") {
            throw FalloDeServicio(TipoFallo.SERVIDOR, "Claude cortó el Resumen por largo", costo = uso)
        }
        val texto = respuesta["content"]!!.jsonArray
            .map { it.jsonObject }
            .first { it["type"]?.jsonPrimitive?.contentOrNull == "text" }["text"]!!
            .jsonPrimitive.content
        val resumen = Json.parseToJsonElement(texto).jsonObject
        Resumida(
            resumen = Resumen(
                titulo = resumen["titulo"]!!.jsonPrimitive.content,
                temas = textos(resumen["temas"]),
                decisiones = puntos(resumen["decisiones"]),
                tareas = tareas(resumen["tareas"]),
                pendientes = puntos(resumen["pendientes"]),
            ),
            tokensEntrada = uso?.tokensEntrada,
            tokensSalida = uso?.tokensSalida,
        )
    } catch (e: IllegalArgumentException) {
        // JSON roto (SerializationException es un IllegalArgumentException).
        throw noSeEntiende(e)
    } catch (e: NullPointerException) {
        // Falta una parte del esquema.
        throw noSeEntiende(e)
    } catch (e: NoSuchElementException) {
        // Ningún bloque de texto en la respuesta.
        throw noSeEntiende(e)
    }

    /** Los tokens del campo "usage" de la respuesta. Vacío si la respuesta no lo trae. */
    private fun uso(respuesta: JsonObject): Costo? {
        val uso = respuesta["usage"] as? JsonObject ?: return null
        val entrada = uso["input_tokens"]?.jsonPrimitive?.longOrNull
        val salida = uso["output_tokens"]?.jsonPrimitive?.longOrNull
        return if (entrada == null && salida == null) null else Costo(tokensEntrada = entrada, tokensSalida = salida)
    }

    private fun noSeEntiende(causa: Exception) =
        FalloDeServicio(TipoFallo.SERVIDOR, "Claude mandó una respuesta que no se entiende", causa)

    private fun textos(lista: JsonElement?): List<String> =
        (lista as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }

    /** Las Tareas, con la hora de su línea de la Transcripción como Mención. */
    private fun tareas(lista: JsonElement?): List<Tarea> =
        tareasDesdeJson(lista).zip((lista as? JsonArray).orEmpty()).map { (tarea, json) ->
            tarea.copy(mencion = Mencion.desdeHora((json.jsonObject["mencion"] as? JsonPrimitive)?.contentOrNull))
        }

    /** Decisiones o Pendientes: objetos con texto y la hora de su línea de la Transcripción. */
    private fun puntos(lista: JsonElement?): List<Punto> =
        puntosDesdeJson(
            JsonArray(
                (lista as? JsonArray).orEmpty().map { punto ->
                    // Claude manda la hora ("[0:12:05]"); puntosDesdeJson lee la Mención guardada, en milisegundos.
                    val hora = ((punto as? JsonObject)?.get("mencion") as? JsonPrimitive)?.contentOrNull
                    if (punto is JsonObject) JsonObject(punto + ("mencion" to mencionAJson(Mencion.desdeHora(hora)))) else punto
                },
            ),
        )

    private companion object {
        const val SERVICIO = SERVICIO_ANTHROPIC
        const val MODELO = "claude-sonnet-5-5"
        const val MAX_TOKENS = 8000
        const val VERSION_API = VERSION_API_ANTHROPIC

        val PROMPT: String by lazy { recurso("prompt.md") }

        /** El prompt para una Transcripción sin Hablantes (la que se hace en el teléfono). */
        val PROMPT_SIN_HABLANTES: String by lazy { recurso("prompt-sin-hablantes.md") }
        val ESQUEMA: JsonObject by lazy { Json.parseToJsonElement(recurso("esquema.json")).jsonObject }

        fun recurso(nombre: String): String =
            checkNotNull(ResumidorClaude::class.java.getResource("/resumen/$nombre")) { "Falta $nombre" }.readText()

        /** Resumir una Reunión larga puede tardar unos minutos. */
        val clientePorDefecto: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.MINUTES)
                .callTimeout(10, TimeUnit.MINUTES)
                .build()
        }
    }
}
