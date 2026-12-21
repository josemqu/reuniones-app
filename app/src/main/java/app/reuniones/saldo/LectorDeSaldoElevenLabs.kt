package app.reuniones.saldo

import app.reuniones.reuniones.FalloDeServicio
import app.reuniones.reuniones.LectorDeSaldo
import app.reuniones.reuniones.Saldo
import app.reuniones.reuniones.TipoFallo
import app.reuniones.servicios.claveDe
import app.reuniones.servicios.enviar
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Lee el Saldo con `GET /v1/user/subscription`. El pedido no gasta créditos.
 * Pide el permiso `user_read`: sin él, ElevenLabs responde 401 `missing_permissions`.
 * Nunca registra la clave ni los encabezados.
 */
class LectorDeSaldoElevenLabs(
    private val url: String = "https://api.elevenlabs.io",
    private val clave: () -> String?,
    private val cliente: OkHttpClient = clientePorDefecto,
) : LectorDeSaldo {

    override suspend fun leer(): Saldo = withContext(Dispatchers.IO) {
        val pedido = Request.Builder()
            .url(url.trimEnd('/') + "/v1/user/subscription")
            .header("xi-api-key", claveDe("ElevenLabs", clave))
            .get().build()
        val cuerpo = cliente.enviar("ElevenLabs", pedido)
        val json = runCatching { Json.parseToJsonElement(cuerpo) as? JsonObject }.getOrNull()
        fun numero(campo: String) = (json?.get(campo) as? JsonPrimitive)?.longOrNull
        Saldo.de(
            tope = numero("character_limit") ?: respuestaIncompleta(),
            gastados = numero("character_count") ?: respuestaIncompleta(),
            renovacion = Instant.ofEpochSecond(numero("next_character_count_reset_unix") ?: respuestaIncompleta()),
        )
    }

    private fun respuestaIncompleta(): Nothing =
        throw FalloDeServicio(TipoFallo.RECHAZADO, "ElevenLabs respondió sin los datos del Saldo")

    private companion object {
        val clientePorDefecto: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .callTimeout(30, TimeUnit.SECONDS)
                .build()
        }
    }
}
