package app.reuniones.resumen

import app.reuniones.conversaciones.ResumidorDeConversacion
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
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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
import app.reuniones.servicios.enviarEnChorro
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
) : Resumidor, ResumidorDeConversacion {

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

    /**
     * Resume los mensajes de un chat (ver [app.reuniones.conversaciones.pedidoDeResumen]). Admite hasta [MAX_TOKENS_CONVERSACION] tokens de salida.
     * Va en chorro (`stream`): una salida tan larga puede tardar más de los 10 minutos que se esperan una respuesta entera,
     * y las redes cortan una conexión callada. Si Claude corta por largo, lanza [TipoFallo.RESUMEN_CORTADO] con el uso que se cobró.
     */
    override suspend fun resumirConversacion(mensajes: String, dias: String): Resumida = withContext(Dispatchers.IO) {
        val clave = claveDe(SERVICIO, clave)
        val cuerpo = buildJsonObject {
            put("model", MODELO)
            put("max_tokens", MAX_TOKENS_CONVERSACION)
            put("stream", true)
            putJsonArray("messages") {
                add(
                    buildJsonObject {
                        put("role", "user")
                        put("content", pedidoCompleto(mensajes, dias))
                    },
                )
            }
            putJsonObject("output_config") {
                putJsonObject("format") {
                    put("type", "json_schema")
                    put("schema", ESQUEMA_CONVERSACION)
                }
            }
        }
        val pedido = Request.Builder()
            .url(urlBase.trimEnd('/') + "/v1/messages")
            .header("x-api-key", clave)
            .header("anthropic-version", VERSION_API)
            .header("accept", "text/event-stream")
            .post(cuerpo.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val contexto = currentCoroutineContext()
        val respuesta = RespuestaEnChorro()
        try {
            cliente.enviarEnChorro(SERVICIO, pedido) { linea ->
                // Un trabajo que Android cortó deja de leer enseguida.
                contexto.ensureActive()
                respuesta.linea(linea)
            }
        } catch (e: FalloDeServicio) {
            // Se cortó a mitad de la respuesta: lo que Claude ya dijo que usó, se cobró. Si no llegó a decirlo, no se sabe.
            throw respuesta.uso()?.let { FalloDeServicio(e.tipo, e.message.orEmpty(), e, costo = it, detalle = e.detalle) } ?: e
        }
        leerConversacion(respuesta)
    }

    /** Lo que se le manda a Claude: las instrucciones, con los días y los mensajes puestos. */
    override fun pedidoCompleto(mensajes: String, dias: String): String =
        PROMPT_CONVERSACION.replace("{{DIAS}}", dias).replace("{{MENSAJES}}", mensajes)

    private fun leerConversacion(respuesta: RespuestaEnChorro): Resumida = try {
        val uso = respuesta.uso()
        // Cortada por largo: el JSON quedó incompleto y otro intento cortaría igual. Claude igual cobró los tokens.
        if (respuesta.parada == "max_tokens") {
            throw FalloDeServicio(TipoFallo.RESUMEN_CORTADO, "Claude cortó el Resumen por largo", costo = uso)
        }
        check(respuesta.parada != null) { "La respuesta terminó antes de tiempo" }
        val resumen = Json.parseToJsonElement(respuesta.texto.toString()).jsonObject
        Resumida(
            resumen = Resumen(
                // El título de una Conversación es el nombre del chat: el de Claude no se pide ni se usa.
                titulo = "",
                temas = textos(resumen["temas"]),
                // La Mención es el número de un mensaje, guardado como los milisegundos de [Mencion].
                decisiones = puntosDesdeJson(resumen["decisiones"]),
                tareas = tareasDesdeJson(resumen["tareas"]),
                pendientes = puntosDesdeJson(resumen["pendientes"]),
            ),
            tokensEntrada = uso?.tokensEntrada,
            tokensSalida = uso?.tokensSalida,
        )
    } catch (e: IllegalArgumentException) {
        // JSON roto (SerializationException es un IllegalArgumentException).
        throw noSeEntiende(e, respuesta.uso())
    } catch (e: IllegalStateException) {
        // La respuesta se cortó sin decir cómo terminó.
        throw noSeEntiende(e, respuesta.uso())
    } catch (e: NullPointerException) {
        throw noSeEntiende(e, respuesta.uso())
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

    /** [costo]: lo que Claude dijo que usó, si se sabe. */
    private fun noSeEntiende(causa: Exception, costo: Costo? = null) =
        FalloDeServicio(TipoFallo.SERVIDOR, "Claude mandó una respuesta que no se entiende", causa, costo)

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

    /** Lo que llega de una respuesta en chorro: el texto que Claude escribe de a pedazos, cómo terminó y los tokens que usó. */
    private class RespuestaEnChorro {
        val texto = StringBuilder()
        var parada: String? = null
        private var entrada: Long? = null
        private var salida: Long? = null

        fun linea(linea: String) {
            if (!linea.startsWith("data:")) return
            // Una línea que no es JSON se ignora: si faltaba algo importante, el Resumen no se entiende y falla después.
            val evento = runCatching { Json.parseToJsonElement(linea.removePrefix("data:").trim()).jsonObject }.getOrNull() ?: return
            when (evento["type"]?.jsonPrimitive?.contentOrNull) {
                "message_start" -> (evento["message"] as? JsonObject)?.let { leerUso(it["usage"]) }
                "content_block_delta" -> (evento["delta"] as? JsonObject)?.let { delta ->
                    if (delta["type"]?.jsonPrimitive?.contentOrNull == "text_delta") delta["text"]?.jsonPrimitive?.contentOrNull?.let(texto::append)
                }
                "message_delta" -> {
                    (evento["delta"] as? JsonObject)?.get("stop_reason")?.jsonPrimitive?.contentOrNull?.let { parada = it }
                    leerUso(evento["usage"])
                }
                "error" -> throw errorEnElChorro(evento["error"] as? JsonObject)
            }
        }

        private fun leerUso(uso: JsonElement?) {
            val objeto = uso as? JsonObject ?: return
            objeto["input_tokens"]?.jsonPrimitive?.longOrNull?.let { entrada = it }
            objeto["output_tokens"]?.jsonPrimitive?.longOrNull?.let { salida = it }
        }

        fun uso(): Costo? = if (entrada == null && salida == null) null else Costo(tokensEntrada = entrada, tokensSalida = salida)

        /** Un error que llega ya empezada la respuesta (por ejemplo `overloaded_error`). */
        private fun errorEnElChorro(error: JsonObject?): FalloDeServicio {
            val tipo = when (error?.get("type")?.jsonPrimitive?.contentOrNull) {
                "rate_limit_error" -> TipoFallo.LIMITE_DE_USO
                "billing_error" -> TipoFallo.SIN_CREDITOS
                else -> TipoFallo.SERVIDOR
            }
            return FalloDeServicio(tipo, "Anthropic cortó la respuesta con un error")
        }
    }

    private companion object {
        const val SERVICIO = SERVICIO_ANTHROPIC
        const val MODELO = "claude-sonnet-5-5"
        const val MAX_TOKENS = 8000

        /** El Resumen de una Conversación admite más salida que el de una Reunión. */
        const val MAX_TOKENS_CONVERSACION = 32_000
        const val VERSION_API = VERSION_API_ANTHROPIC

        val PROMPT: String by lazy { recurso("prompt.md") }

        /** El prompt para una Transcripción sin Hablantes (la que se hace en el teléfono). */
        val PROMPT_SIN_HABLANTES: String by lazy { recurso("prompt-sin-hablantes.md") }
        val ESQUEMA: JsonObject by lazy { Json.parseToJsonElement(recurso("esquema.json")).jsonObject }

        /** El prompt de un chat de WhatsApp, con sus mensajes numerados, y su esquema, con la Mención como número de mensaje. */
        val PROMPT_CONVERSACION: String by lazy { recurso("prompt-conversacion.md") }
        val ESQUEMA_CONVERSACION: JsonObject by lazy { Json.parseToJsonElement(recurso("esquema-conversacion.json")).jsonObject }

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
