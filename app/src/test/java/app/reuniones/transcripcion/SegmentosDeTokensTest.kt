package app.reuniones.transcripcion

import app.reuniones.reuniones.Segmento
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Los tiempos de los tokens arman los tiempos de cada Segmento, para que las Menciones lleven al audio justo. */
class SegmentosDeTokensTest {

    private val diezSegundos = 160_000L

    @Test
    fun cortaEnCadaOracionYUsaElTiempoDelPrimerToken() {
        val segmentos = segmentosDeTramo(
            desde = diezSegundos,
            muestras = 64_000,
            texto = "Hola a todos. Empezamos.",
            tokens = listOf("▁Hola", "▁a", "▁todos", ".", "▁Empe", "zamos", "."),
            tiempos = listOf(0.1f, 0.5f, 0.6f, 0.9f, 1.5f, 1.7f, 2.0f),
        )

        assertEquals(
            listOf(
                Segmento(1, Duration.ofMillis(10_100), Duration.ofMillis(11_500), "Hola a todos."),
                Segmento(1, Duration.ofMillis(11_500), Duration.ofMillis(14_000), "Empezamos."),
            ),
            segmentos,
        )
    }

    @Test
    fun unPuntoDentroDeUnNumeroNoCortaLaOracion() {
        val segmentos = segmentosDeTramo(
            desde = 0,
            muestras = 32_000,
            texto = "Son 3.5 millones.",
            tokens = listOf("▁Son", "▁3", ".", "5", "▁millones", "."),
            tiempos = listOf(0.1f, 0.4f, 0.6f, 0.7f, 1.0f, 1.5f),
        )

        assertEquals(1, segmentos.size)
        assertEquals("Son 3.5 millones.", segmentos.single().texto)
    }

    @Test
    fun unTramoSinPuntuacionEsUnSoloSegmentoQueTerminaDondeTerminaElTramo() {
        val segmentos = segmentosDeTramo(
            desde = 16_000,
            muestras = 32_000,
            texto = "buenas tardes",
            tokens = listOf("▁buenas", "▁tardes"),
            tiempos = listOf(0.2f, 0.8f),
        )

        assertEquals(listOf(Segmento(1, Duration.ofMillis(1_200), Duration.ofMillis(3_000), "buenas tardes")), segmentos)
    }

    @Test
    fun siFaltanLosTiemposUsaElTramoEntero() {
        val segmentos = segmentosDeTramo(
            desde = 32_000,
            muestras = 16_000,
            texto = "  hola  ",
            tokens = emptyList(),
            tiempos = emptyList(),
        )

        assertEquals(listOf(Segmento(1, Duration.ofMillis(2_000), Duration.ofMillis(3_000), "hola")), segmentos)
    }

    @Test
    fun siNoCoincidenLosTiemposConLosTokensUsaElTramoEntero() {
        val segmentos = segmentosDeTramo(
            desde = 0,
            muestras = 16_000,
            texto = "hola que tal",
            tokens = listOf("▁hola", "▁que", "▁tal"),
            tiempos = listOf(0.1f),
        )

        assertEquals(listOf(Segmento(1, Duration.ZERO, Duration.ofMillis(1_000), "hola que tal")), segmentos)
    }

    @Test
    fun sinTextoNoHaySegmentos() {
        assertTrue(segmentosDeTramo(0, 16_000, "   ", emptyList(), emptyList()).isEmpty())
    }
}
