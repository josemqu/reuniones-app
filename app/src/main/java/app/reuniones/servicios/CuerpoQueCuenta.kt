package app.reuniones.servicios

import okhttp3.MediaType
import okhttp3.RequestBody
import okio.Buffer
import okio.BufferedSink
import okio.ForwardingSink
import okio.Sink
import okio.buffer

/**
 * Envuelve un cuerpo de pedido y avisa cuánto se mandó, de 0 a 1, mientras OkHttp lo escribe.
 * Avisa solo cuando cambia el porcentaje entero, para no avisar miles de veces.
 * Si el pedido se reintenta, la cuenta vuelve a empezar.
 */
internal class CuerpoQueCuenta(
    private val cuerpo: RequestBody,
    private val alEnviar: (Float) -> Unit,
) : RequestBody() {
    override fun contentType(): MediaType? = cuerpo.contentType()

    override fun contentLength(): Long = cuerpo.contentLength()

    override fun writeTo(sink: BufferedSink) {
        val total = contentLength()
        var enviados = 0L
        var ultimoPorcentaje = -1
        val contador = object : ForwardingSink(sink as Sink) {
            override fun write(source: Buffer, byteCount: Long) {
                super.write(source, byteCount)
                enviados += byteCount
                if (total > 0) {
                    val porcentaje = (enviados * 100 / total).toInt().coerceAtMost(100)
                    if (porcentaje != ultimoPorcentaje) {
                        ultimoPorcentaje = porcentaje
                        alEnviar(porcentaje / 100f)
                    }
                }
            }
        }.buffer()
        cuerpo.writeTo(contador)
        contador.flush()
        if (total <= 0) alEnviar(1f)
    }
}
