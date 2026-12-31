package app.reuniones.transcripcion

import app.reuniones.reuniones.FalloDeServicio
import app.reuniones.reuniones.Reuniones
import app.reuniones.reuniones.Segmento
import app.reuniones.reuniones.TipoFallo
import app.reuniones.reuniones.Transcrita
import app.reuniones.reuniones.Transcriptor
import java.io.File
import java.time.Duration
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import app.reuniones.servicios.CuerpoQueCuenta
import app.reuniones.servicios.claveDe
import app.reuniones.servicios.enviar
import okhttp3.RequestBody.Companion.asRequestBody

/**
 * Transcriptor con ElevenLabs Scribe v3: manda el audio entero y, si se pide, separa por Hablante.
 * [clave] se lee en cada envío, así una clave nueva de Ajustes sirve sin reiniciar la app.
 * Nunca registra la clave ni los encabezados.
 */
class TranscriptorElevenLabs(
    private val clave: () -> String?,
    private val urlBase: String = "https://api.elevenlabs.io",
    private val cliente: OkHttpClient = clientePorDefecto,
) : Transcriptor {

    override suspend fun transcribir(
        rutaGrabacion: String,
        conHablantes: Boolean,
        alSubir: (Float) -> Unit,
    ): Transcrita = withContext(Dispatchers.IO) {
        val clave = claveDe(SERVICIO, clave)
        val archivo = File(rutaGrabacion)
        if (archivo.length() > Reuniones.LIMITE_AUDIO_BYTES) {
            throw FalloDeServicio(TipoFallo.AUDIO_MUY_GRANDE, "La Grabación pesa más de lo que acepta ElevenLabs")
        }
        val cuerpo = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("model_id", "scribe_v3")
            .addFormDataPart("language_code", "spa")
            .addFormDataPart("diarize", conHablantes.toString())
            .addFormDataPart("tag_audio_events", "false")
            .addFormDataPart("timestamps_granularity", "word")
            .addFormDataPart("file", archivo.name, archivo.asRequestBody(tipoDeAudio(archivo).toMediaType()))
            .build()
        val pedido = Request.Builder()
            .url(urlBase.trimEnd('/') + "/v1/speech-to-text")
            .header("xi-api-key", clave)
            .post(CuerpoQueCuenta(cuerpo, alSubir))
            .build()

        transcrita(cliente.enviar(SERVICIO, pedido))
    }

    /**
     * El uso es la duración del audio (`audio_duration_secs`): ElevenLabs cobra por segundo de audio, no por tokens.
     * Si la respuesta no la trae, se estima con el fin de la última palabra. Si tampoco hay palabras, el uso queda sin datos (null), no en cero.
     */
    private fun transcrita(json: String): Transcrita {
        val respuesta = try {
            Json.parseToJsonElement(json).jsonObject
        } catch (e: IllegalArgumentException) {
            throw FalloDeServicio(TipoFallo.SERVIDOR, "ElevenLabs mandó una respuesta que no se entiende", e)
        }
        val palabras = (respuesta["words"] as? JsonArray).orEmpty()
        val duracion = (respuesta["audio_duration_secs"] as? JsonPrimitive)?.doubleOrNull
            ?: palabras.mapNotNull { (it as? JsonObject)?.get("end")?.jsonPrimitive?.doubleOrNull }.maxOrNull()
        return Transcrita(segmentos(palabras), duracion)
    }

    private fun segmentos(palabras: List<JsonElement>): List<Segmento> {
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

    /** El tipo del archivo por su extensión. Un audio cargado puede ser mp3, ogg, wav y otros. */
    private fun tipoDeAudio(archivo: File): String = when (archivo.extension.lowercase()) {
        "m4a", "mp4", "aac" -> "audio/mp4"
        "mp3" -> "audio/mpeg"
        "ogg", "oga" -> "audio/ogg"
        "opus" -> "audio/opus"
        "wav" -> "audio/wav"
        "flac" -> "audio/flac"
        "webm" -> "audio/webm"
        "amr" -> "audio/amr"
        "3gp" -> "audio/3gpp"
        else -> "application/octet-stream"
    }

    private class Armado(val hablante: Int, val inicio: Double, var fin: Double, val texto: StringBuilder)

    private fun segundos(valor: Double): Duration = Duration.ofMillis((valor * 1000).toLong())

    private companion object {
        const val SERVICIO = "ElevenLabs"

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
