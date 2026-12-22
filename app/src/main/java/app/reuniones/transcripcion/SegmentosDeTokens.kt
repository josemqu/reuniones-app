package app.reuniones.transcripcion

import app.reuniones.reuniones.Segmento
import java.time.Duration
import kotlin.math.roundToLong

/** El modelo pone esta marca al empezar cada palabra. */
private const val MARCA_DE_PALABRA = '▁'
private const val MUESTRAS_POR_SEGUNDO = 16_000L

/**
 * Arma los Segmentos de un tramo con voz. La Transcripción en el teléfono sale sin Hablantes: todos son del Hablante 1.
 *
 * [desde] y [muestras] son la posición y el largo del tramo en la Grabación, a 16 kHz. [tokens] y [tiempos] son
 * lo que dice el modelo, con el tiempo de cada token en segundos desde el comienzo del tramo.
 * Corta en cada oración. Cada Segmento empieza cuando empieza su primer token y termina donde empieza el siguiente
 * (el último, donde termina el tramo). Sin tiempos que coincidan con los tokens, el tramo entero es un Segmento.
 */
fun segmentosDeTramo(desde: Long, muestras: Int, texto: String, tokens: List<String>, tiempos: List<Float>): List<Segmento> {
    val inicioDelTramo = enMilisegundos(desde)
    val finDelTramo = enMilisegundos(desde + muestras)
    fun tramoEntero(): List<Segmento> {
        val limpio = texto.trim().replace(Regex("\\s+"), " ")
        return if (limpio.isEmpty()) emptyList() else listOf(segmento(inicioDelTramo, finDelTramo, limpio))
    }
    if (tokens.isEmpty() || tokens.size != tiempos.size) return tramoEntero()

    val oraciones = mutableListOf<IntRange>()
    var primero = 0
    for (i in tokens.indices) {
        val terminaOracion = tokens[i].last() in ".?!" && (i == tokens.lastIndex || tokens[i + 1].startsWith(MARCA_DE_PALABRA))
        if (terminaOracion) {
            oraciones += primero..i
            primero = i + 1
        }
    }
    if (primero <= tokens.lastIndex) oraciones += primero..tokens.lastIndex

    val inicios = oraciones.map { inicioDelTramo + (tiempos[it.first] * 1000).roundToLong() }
    return oraciones.mapIndexedNotNull { n, rango ->
        val frase = tokens.subList(rango.first, rango.last + 1).joinToString("").replace(MARCA_DE_PALABRA, ' ').trim()
        if (frase.isEmpty()) return@mapIndexedNotNull null
        val inicio = inicios[n].coerceIn(inicioDelTramo, finDelTramo)
        val fin = if (n < oraciones.lastIndex) inicios[n + 1] else finDelTramo
        segmento(inicio, fin.coerceAtLeast(inicio), frase)
    }
}

private fun enMilisegundos(muestras: Long) = muestras * 1000 / MUESTRAS_POR_SEGUNDO

private fun segmento(inicioMs: Long, finMs: Long, texto: String) =
    Segmento(hablante = 1, inicio = Duration.ofMillis(inicioMs), fin = Duration.ofMillis(finMs), texto = texto)
