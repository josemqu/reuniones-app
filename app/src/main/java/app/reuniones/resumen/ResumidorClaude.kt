package app.reuniones.resumen

import app.reuniones.reuniones.FalloDeServicio
import app.reuniones.reuniones.Resumen
import app.reuniones.reuniones.Resumidor
import app.reuniones.reuniones.Tarea
import app.reuniones.reuniones.TipoFallo
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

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

    override suspend fun resumir(transcripcion: String): Resumen = withContext(Dispatchers.IO) {
        val clave = clave()?.takeIf { it.isNotBlank() }
            ?: throw FalloDeServicio(TipoFallo.FALTA_CLAVE, "Falta la clave de Anthropic")
        val cuerpo = buildJsonObject {
            put("model", MODELO)
            put("max_tokens", MAX_TOKENS)
            putJsonArray("messages") {
                add(
                    buildJsonObject {
                        put("role", "user")
                        put("content", PROMPT.replace("{{TRANSCRIPCION}}", transcripcion))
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

        val texto = try {
            cliente.newCall(pedido).execute().use { respuesta ->
                val codigo = respuesta.code
                if (!respuesta.isSuccessful) {
                    val tipo = when {
                        codigo == 401 || codigo == 403 -> TipoFallo.CLAVE_INVALIDA
                        codigo == 429 -> TipoFallo.LIMITE_DE_USO
                        codigo >= 500 || codigo == 408 -> TipoFallo.SERVIDOR
                        else -> TipoFallo.RECHAZADO
                    }
                    throw FalloDeServicio(tipo, "Anthropic respondió $codigo")
                }
                respuesta.body?.string().orEmpty()
            }
        } catch (e: IOException) {
            throw FalloDeServicio(TipoFallo.SIN_CONEXION, "No se pudo hablar con Anthropic", e)
        }
        leer(texto)
    }

    private fun leer(json: String): Resumen = try {
        val respuesta = Json.parseToJsonElement(json).jsonObject
        // Cortada por largo: el JSON del Resumen quedó incompleto. Otro intento puede salir bien.
        if (respuesta["stop_reason"]?.jsonPrimitive?.contentOrNull == "max_tokens") {
            throw FalloDeServicio(TipoFallo.SERVIDOR, "Claude cortó el Resumen por largo")
        }
        val texto = respuesta["content"]!!.jsonArray
            .map { it.jsonObject }
            .first { it["type"]?.jsonPrimitive?.contentOrNull == "text" }["text"]!!
            .jsonPrimitive.content
        val resumen = Json.parseToJsonElement(texto).jsonObject
        Resumen(
            titulo = resumen["titulo"]!!.jsonPrimitive.content,
            temas = textos(resumen["temas"]),
            decisiones = textos(resumen["decisiones"]),
            tareas = (resumen["tareas"] as? JsonArray).orEmpty().map {
                val tarea = it.jsonObject
                Tarea(
                    descripcion = tarea["descripcion"]!!.jsonPrimitive.content,
                    responsable = textoONulo(tarea["responsable"]),
                    fecha = textoONulo(tarea["fecha"]),
                )
            },
            pendientes = textos(resumen["pendientes"]),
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

    private fun noSeEntiende(causa: Exception) =
        FalloDeServicio(TipoFallo.SERVIDOR, "Claude mandó una respuesta que no se entiende", causa)

    private fun textos(lista: JsonElement?): List<String> =
        (lista as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }

    private fun textoONulo(valor: JsonElement?): String? =
        (valor as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.takeIf { it.isNotBlank() }

    private companion object {
        const val MODELO = "claude-sonnet-5-5"
        const val MAX_TOKENS = 8000
        const val VERSION_API = "2026-10-21"

        val PROMPT: String by lazy { recurso("prompt.md") }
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
