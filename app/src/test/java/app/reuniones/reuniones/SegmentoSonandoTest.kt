package app.reuniones.reuniones

import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Qué Segmento de la Transcripción suena en un instante de la Grabación. */
class SegmentoSonandoTest {

    private fun segmento(desde: Long, hasta: Long) =
        Segmento(1, Duration.ofSeconds(desde), Duration.ofSeconds(hasta), "texto")

    private val segmentos = listOf(segmento(2, 10), segmento(10, 20), segmento(25, 30))

    private fun en(segundos: Long) = segmentos.indiceSonandoEn(Duration.ofSeconds(segundos))

    @Test
    fun `tocar un Segmento lleva el audio a su inicio en milisegundos`() {
        val segmento = Segmento(1, Duration.ofMillis(12_345), Duration.ofSeconds(20), "texto")

        assertEquals(12_345, segmento.inicioEnMs())
    }

    @Test
    fun `el inicio de un Segmento cae en ese mismo Segmento`() {
        val inicio = segmentos[1].inicioEnMs()

        assertEquals(1, segmentos.indiceSonandoEn(Duration.ofMillis(inicio.toLong())))
    }

    @Test
    fun `dentro de un Segmento suena ese Segmento`() {
        assertEquals(0, en(5))
        assertEquals(1, en(15))
        assertEquals(2, en(27))
    }

    @Test
    fun `en el límite entre dos Segmentos suena el que empieza`() {
        assertEquals(1, en(10))
        assertEquals(0, en(2))
    }

    @Test
    fun `en un silencio sigue marcado el último Segmento que empezó`() {
        assertEquals(1, en(22))
        assertEquals(2, en(40))
    }

    @Test
    fun `antes del primer Segmento no hay ninguno`() {
        assertNull(en(0))
        assertNull(en(1))
    }

    @Test
    fun `sin Segmentos no hay ninguno`() {
        assertNull(emptyList<Segmento>().indiceSonandoEn(Duration.ofSeconds(5)))
    }
}
