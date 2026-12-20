package app.reuniones.transcripcion

import app.reuniones.reuniones.FalloDeServicio
import app.reuniones.reuniones.Segmento
import app.reuniones.reuniones.TipoFallo
import app.reuniones.reuniones.Transcriptor
import java.io.File
import java.io.IOException
import java.time.Duration
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody

/**
 * Transcriptor con ElevenLabs Scribe v3: manda la Grabación entera y separa por Hablante.
 * [clave] se lee en cada envío, así una clave nueva de Ajustes sirve sin reiniciar la app.
 * Nunca registra la clave ni los encabezados.
 */
class TranscriptorElevenLabs(
    private val clave: () -> String?,
    private val urlBase: String = "https://api.elevenlabs.io",
    private val cliente: OkHttpClient = clientePorDefecto,
) : Transcriptor {

    override suspend fun transcribir(rutaGrabacion: String): List<Segmento> = withContext(Dispatchers.IO) {
        val clave = clave()?.takeIf { it.isNotBlank() }
            ?: throw FalloDeServicio(TipoFallo.FALTA_CLAVE, "Falta la clave de ElevenLabs")
        val archivo = File(rutaGrabacion)
        val cuerpo = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("model_id", "scribe_v3")
            .addFormDataPart("language_code", "spa")
            .addFormDataPart("diarize", "true")
            .addFormDataPart("tag_audio_events", "false")
            .addFormDataPart("timestamps_granularity", "word")
            .addFormDataPart("file", archivo.name, archivo.asRequestBody("audio/mp4".toMediaType()))
            .build()
        val pedido = Request.Builder()
            .url(urlBase.trimEnd('/') + "/v1/speech-to-text")
            .header("xi-api-key", clave)
            .post(cuerpo)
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
                    throw FalloDeServicio(tipo, "ElevenLabs respondió $codigo")
                }
                respuesta.body?.string().orEmpty()
            }
        } catch (e: IOException) {
            throw FalloDeServicio(TipoFallo.SIN_CONEXION, "No se pudo hablar con ElevenLabs", e)
        }
        segmentos(texto)
    }

    private fun segmentos(json: String): List<Segmento> {
        val palabras = try {
            (Json.parseToJsonElement(json).jsonObject["words"] as? JsonArray).orEmpty()
        } catch (e: IllegalArgumentException) {
            throw FalloDeServicio(TipoFallo.SERVIDOR, "ElevenLabs mandó una respuesta que no se entiende", e)
        }
        // Los Hablantes se numeran por orden de aparición: el primero que habla es "Hablante 1".
        val numeros = mutableMapOf<String, Int>()
        val resultado = mutableListOf<Armado>()
        for (elemento in palabras) {
            val palabra = elemento as? JsonObject ?: continue
            val tipo = palabra["type"]?.jsonPrimitive?.contentOrNull
            if (tipo != "word" && tipo != "spacing") continue
            val id = palabra["speaker_id"]?.jsonPrimitive?.contentOrNull ?: "desconocido"
            val hablante = numeros.getOrPut(id) { numeros.size + 1 }
            val texto = palabra["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val inicio = palabra["start"]?.jsonPrimitive?.doubleOrNull ?: 0.0
            val fin = palabra["end"]?.jsonPrimitive?.doubleOrNull ?: inicio
            val ultimo = resultado.lastOrNull()
            if (ultimo != null && ultimo.hablante == hablante) {
                ultimo.texto.append(texto)
                ultimo.fin = fin
            } else if (tipo == "word") {
                resultado += Armado(hablante, inicio, fin, StringBuilder(texto))
            }
        }
        return resultado
            .map { Segmento(it.hablante, segundos(it.inicio), segundos(it.fin), it.texto.toString().trim()) }
            .filter { it.texto.isNotEmpty() }
    }

    private class Armado(val hablante: Int, val inicio: Double, var fin: Double, val texto: StringBuilder)

    private fun segundos(valor: Double): Duration = Duration.ofMillis((valor * 1000).toLong())

    private companion object {
        /** Una Grabación de una hora pesa unos 30 MB: subirla y transcribirla puede tardar varios minutos. */
        val clientePorDefecto: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.MINUTES)
                .readTimeout(30, TimeUnit.MINUTES)
                .callTimeout(0, TimeUnit.MILLISECONDS)
                .build()
        }
    }
}
