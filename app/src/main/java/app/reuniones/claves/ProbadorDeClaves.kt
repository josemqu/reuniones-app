package app.reuniones.claves

import app.reuniones.reuniones.TipoFallo
import app.reuniones.resumen.VERSION_API_ANTHROPIC
import app.reuniones.servicios.motivoDeFallo
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** Qué pasó al probar una clave contra su servicio. */
enum class PruebaDeClave { FUNCIONA, NO_ES_VALIDA, SIN_CREDITOS, SIN_PERMISO, RECHAZADA, SIN_CONEXION, NO_RESPONDIO }

/**
 * Prueba una clave con un pedido barato que no gasta saldo: la lista de modelos de cada servicio.
 *
 * ElevenLabs: una clave con permisos limitados (por ejemplo, solo Speech to Text) recibe 401 con
 * `missing_permissions` al pedir los modelos. Esa clave es válida, así que cuenta como que funciona;
 * una clave inventada recibe 401 con `invalid_api_key`.
 * Nunca registra la clave ni los encabezados.
 */
class ProbadorDeClaves(
    private val urlElevenLabs: String = "https://api.elevenlabs.io",
    private val urlAnthropic: String = "https://api.anthropic.com",
    private val cliente: OkHttpClient = clientePorDefecto,
) {

    suspend fun probar(proveedor: Proveedor, clave: String): PruebaDeClave = withContext(Dispatchers.IO) {
        val pedido = when (proveedor) {
            Proveedor.ELEVENLABS -> Request.Builder()
                .url(urlElevenLabs.trimEnd('/') + "/v1/models")
                .header("xi-api-key", clave)
            Proveedor.ANTHROPIC -> Request.Builder()
                .url(urlAnthropic.trimEnd('/') + "/v1/models")
                .header("x-api-key", clave)
                .header("anthropic-version", VERSION_API_ANTHROPIC)
        }.get().build()
        try {
            cliente.newCall(pedido).execute().use { respuesta ->
                if (respuesta.isSuccessful) return@use PruebaDeClave.FUNCIONA
                val motivo = motivoDeFallo(respuesta.code, respuesta.body?.string().orEmpty(), esAnthropic = proveedor == Proveedor.ANTHROPIC)
                when {
                    // Una clave de ElevenLabs con permisos limitados no puede listar modelos, pero es válida.
                    proveedor == Proveedor.ELEVENLABS && motivo.tipo == TipoFallo.SIN_PERMISO -> PruebaDeClave.FUNCIONA
                    motivo.tipo == TipoFallo.CLAVE_INVALIDA -> PruebaDeClave.NO_ES_VALIDA
                    motivo.tipo == TipoFallo.SIN_CREDITOS -> PruebaDeClave.SIN_CREDITOS
                    motivo.tipo == TipoFallo.SIN_PERMISO -> PruebaDeClave.SIN_PERMISO
                    respuesta.code in 400..403 -> PruebaDeClave.RECHAZADA
                    else -> PruebaDeClave.NO_RESPONDIO
                }
            }
        } catch (_: InterruptedIOException) {
            // Se agotó el tiempo: hay conexión, pero el servicio no contestó.
            PruebaDeClave.NO_RESPONDIO
        } catch (_: IOException) {
            PruebaDeClave.SIN_CONEXION
        }
    }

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
