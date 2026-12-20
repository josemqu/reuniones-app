package app.reuniones.servicios

import app.reuniones.reuniones.FalloDeServicio
import app.reuniones.reuniones.TipoFallo
import java.io.IOException
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * La clave de un servicio, leída en cada envío (así una clave nueva de Ajustes sirve sin reiniciar).
 * @throws FalloDeServicio con [TipoFallo.FALTA_CLAVE] si no hay clave.
 */
internal fun claveDe(servicio: String, clave: () -> String?): String =
    clave()?.takeIf { it.isNotBlank() } ?: throw FalloDeServicio(TipoFallo.FALTA_CLAVE, "Falta la clave de $servicio")

/** Qué tipo de fallo es una respuesta HTTP sin éxito. */
internal fun tipoDeFallo(codigo: Int): TipoFallo = when {
    codigo == 401 || codigo == 403 -> TipoFallo.CLAVE_INVALIDA
    codigo == 429 -> TipoFallo.LIMITE_DE_USO
    codigo >= 500 || codigo == 408 -> TipoFallo.SERVIDOR
    else -> TipoFallo.RECHAZADO
}

/**
 * Manda el [pedido] y devuelve el cuerpo de la respuesta.
 * Un código de error o un corte de la conexión (aunque sea a mitad de la subida) terminan en
 * [FalloDeServicio]. El mensaje dice solo el servicio y el código: nunca la clave ni los encabezados.
 */
internal fun OkHttpClient.enviar(servicio: String, pedido: Request): String = try {
    newCall(pedido).execute().use { respuesta ->
        if (!respuesta.isSuccessful) {
            throw FalloDeServicio(tipoDeFallo(respuesta.code), "$servicio respondió ${respuesta.code}")
        }
        respuesta.body?.string().orEmpty()
    }
} catch (e: IOException) {
    throw FalloDeServicio(TipoFallo.SIN_CONEXION, "No se pudo hablar con $servicio", e)
}
