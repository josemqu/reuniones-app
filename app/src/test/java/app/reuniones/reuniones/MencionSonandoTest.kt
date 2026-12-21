package app.reuniones.reuniones

import java.time.Duration
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cuándo el chip de una Mención muestra que su audio está sonando. */
class MencionSonandoTest {

    private val segmentos = listOf(
        Segmento(1, Duration.ofSeconds(50), Duration.ofSeconds(60), "antes"),
        Segmento(2, Duration.ofSeconds(65), Duration.ofSeconds(80), "mencionado"),
        Segmento(1, Duration.ofSeconds(80), Duration.ofSeconds(90), "después"),
    )
    private val mencion = Mencion(Duration.ofSeconds(65))

    private fun suena(segundos: Long, sonando: Boolean = true) =
        mencion.suenaEn(Duration.ofSeconds(segundos), sonando, segmentos)

    @Test
    fun suenaDesdeTresSegundosAntesDelSegmentoHastaQueTermina() {
        assertTrue(suena(62))
        assertTrue(suena(65))
        assertTrue(suena(79))
    }

    @Test
    fun noSuenaAntesNiDespuesDeSuSegmento() {
        assertFalse(suena(61))
        assertFalse(suena(80))
    }

    @Test
    fun enPausaNoSuena() {
        assertFalse(suena(70, sonando = false))
    }
}
