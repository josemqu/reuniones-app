package app.reuniones.servicios

import app.reuniones.reuniones.FalloDeServicio
import app.reuniones.reuniones.TipoFallo
import java.io.IOException
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * La clave de un servicio, leída en cada envío (así una clave nueva de Ajustes sirve sin reiniciar).
 * @throws FalloDeServicio con [TipoFallo.FALTA_CLAVE] si no hay clave.
 */
internal fun claveDe(servicio: String, clave: () -> String?): String =
    clave()?.takeIf { it.isNotBlank() } ?: throw FalloDeServicio(TipoFallo.FALTA_CLAVE, "Falta la clave de $servicio")

/** Qué tipo de fallo es una respuesta HTTP sin éxito, mirando solo el código. */
internal fun tipoDeFallo(codigo: Int): TipoFallo = when {
    codigo == 401 || codigo == 403 -> TipoFallo.CLAVE_INVALIDA
    codigo == 429 -> TipoFallo.LIMITE_DE_USO
    codigo >= 500 || codigo == 408 -> TipoFallo.SERVIDOR
    else -> TipoFallo.RECHAZADO
}

/** Por qué falló una respuesta HTTP: el [tipo] y el mensaje del servicio ([detalle]), si vino. */
internal data class MotivoDeFallo(val tipo: TipoFallo, val detalle: String?)

private const val LARGO_MAXIMO_DETALLE = 300

/** El nombre con que Anthropic va en [enviar]. */
internal const val SERVICIO_ANTHROPIC = "Anthropic"

/**
 * Lee el cuerpo del error para saber el motivo real. Los dos servicios mandan JSON:
 * - ElevenLabs: `{"detail":{"status":"quota_exceeded","message":"..."}}`
 * - Anthropic: `{"type":"error","error":{"type":"billing_error","message":"..."}}`
 * Solo los 401, 402 y 403 se miran por el cuerpo: un 401 de ElevenLabs puede ser clave inválida,
 * sin créditos, sin permiso u otra cosa. Un 401/403 que no se entiende queda como clave inválida.
 * El cuerpo no lleva la clave: se usa solo para clasificar y para el mensaje del servicio.
 */
internal fun motivoDeFallo(codigo: Int, cuerpo: String, esAnthropic: Boolean = false): MotivoDeFallo {
    val objeto = runCatching { Json.parseToJsonElement(cuerpo) as? JsonObject }.getOrNull()
    val elevenLabs = objeto?.get("detail") as? JsonObject
    val anthropic = objeto?.get("error") as? JsonObject
    val detalle = ((elevenLabs ?: anthropic)?.get("message") as? JsonPrimitive)?.contentOrNull
        ?.trim()?.take(LARGO_MAXIMO_DETALLE)?.takeIf { it.isNotEmpty() }
    val motivo = ((elevenLabs?.get("status") ?: anthropic?.get("type")) as? JsonPrimitive)?.contentOrNull
    if (esAnthropic && faltaDeCredito(codigo, cuerpo, detalle)) return MotivoDeFallo(TipoFallo.SIN_CREDITOS, detalle)
    if (codigo != 401 && codigo != 402 && codigo != 403) return MotivoDeFallo(tipoDeFallo(codigo), detalle)
    val tipo = when (motivo) {
        "invalid_api_key", "authentication_error" -> TipoFallo.CLAVE_INVALIDA
        "quota_exceeded", "billing_error" -> TipoFallo.SIN_CREDITOS
        "missing_permissions", "permission_error" -> TipoFallo.SIN_PERMISO
        else -> if (detalle != null || codigo == 402) TipoFallo.RECHAZADO else TipoFallo.CLAVE_INVALIDA
    }
    return MotivoDeFallo(tipo, detalle)
}

/**
 * Anthropic también avisa la falta de crédito fuera de los 401/402/403 (solo se mira con `esAnthropic`):
 * un 400 con "credit balance" en el mensaje, y un 429 con `enforced_spend_limit_reached`.
 * (El 400 viene de reportes de la comunidad, sin verificar.)
 */
private fun faltaDeCredito(codigo: Int, cuerpo: String, detalle: String?): Boolean = when (codigo) {
    400 -> detalle?.contains("credit balance", ignoreCase = true) == true
    429 -> cuerpo.contains("enforced_spend_limit_reached")
    else -> false
}

/**
 * Manda el [pedido] y devuelve el cuerpo de la respuesta.
 * Un código de error o un corte de la conexión (aunque sea a mitad de la subida) terminan en
 * [FalloDeServicio]. El mensaje dice solo el servicio y el código: nunca la clave ni los encabezados.
 */
internal fun OkHttpClient.enviar(servicio: String, pedido: Request): String = try {
    newCall(pedido).execute().use { respuesta ->
        if (!respuesta.isSuccessful) respuesta.fallar(servicio)
        respuesta.body?.string().orEmpty()
    }
} catch (e: IOException) {
    throw FalloDeServicio(TipoFallo.SIN_CONEXION, "No se pudo hablar con $servicio", e)
}

/**
 * Como [enviar], pero lee la respuesta línea por línea mientras llega (una respuesta en chorro, `text/event-stream`).
 * Sirve para respuestas que tardan minutos: no hay un límite de tiempo para el pedido entero, solo para cada pausa
 * entre dos líneas ([OkHttpClient.readTimeoutMillis], como mucho [PAUSA_MAXIMA_EN_CHORRO]).
 * Si la conexión se corta antes de que el servicio conteste, es [TipoFallo.SIN_CONEXION]. Si se corta ya empezada la respuesta,
 * el servicio pudo cobrarla: es [TipoFallo.SERVIDOR], que cuenta como intento y no se reintenta sin límite.
 * [porLinea] puede lanzar una excepción para cortar la lectura; se relanza tal cual.
 */
internal fun OkHttpClient.enviarEnChorro(servicio: String, pedido: Request, porLinea: (String) -> Unit) {
    val pausa = readTimeoutMillis.takeIf { it > 0 }?.coerceAtMost(PAUSA_MAXIMA_EN_CHORRO) ?: PAUSA_MAXIMA_EN_CHORRO
    val cliente = newBuilder().callTimeout(0, TimeUnit.MILLISECONDS).readTimeout(pausa.toLong(), TimeUnit.MILLISECONDS).build()
    var respondio = false
    try {
        cliente.newCall(pedido).execute().use { respuesta ->
            if (!respuesta.isSuccessful) respuesta.fallar(servicio)
            respondio = true
            val fuente = respuesta.body?.source() ?: return
            while (true) porLinea(fuente.readUtf8Line() ?: break)
        }
    } catch (e: IOException) {
        throw FalloDeServicio(if (respondio) TipoFallo.SERVIDOR else TipoFallo.SIN_CONEXION, "Se cortó la conexión con $servicio", e)
    }
}

/** La pausa más larga que se espera entre dos líneas de una respuesta en chorro: dos minutos. */
internal const val PAUSA_MAXIMA_EN_CHORRO = 120_000

private fun Response.fallar(servicio: String): Nothing {
    val motivo = motivoDeFallo(code, body?.string().orEmpty(), esAnthropic = servicio == SERVICIO_ANTHROPIC)
    throw FalloDeServicio(motivo.tipo, "$servicio respondió $code", detalle = motivo.detalle)
}
