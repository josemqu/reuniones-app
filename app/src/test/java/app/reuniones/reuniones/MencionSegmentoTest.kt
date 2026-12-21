package app.reuniones.reuniones

import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A qué frase de la Transcripción lleva una Mención cuando la Grabación se borró. */
class MencionSegmentoTest {

    private val segmentos = listOf(
        Segmento(1, Duration.ofSeconds(50), Duration.ofSeconds(60), "antes"),
        Segmento(2, Duration.ofSeconds(65), Duration.ofSeconds(80), "mencionado"),
        Segmento(1, Duration.ofSeconds(80), Duration.ofSeconds(90), "después"),
    )

    @Test
    fun llevaAlSegmentoQueEmpiezaEnEsaHora() {
        assertEquals(1, Mencion(Duration.ofSeconds(65)).indiceEn(segmentos))
    }

    @Test
    fun unSegmentoQueEmpiezaAMitadDeSegundoCuentaComoEmpezadoEnEseSegundo() {
        val conMilisegundos = listOf(Segmento(1, Duration.ofMillis(65_400), Duration.ofSeconds(80), "mencionado"))

        assertEquals(0, Mencion(Duration.ofSeconds(65)).indiceEn(conMilisegundos))
    }

    @Test
    fun sinSegmentoEnEsaHoraNoLleva() {
        assertNull(Mencion(Duration.ofSeconds(70)).indiceEn(segmentos))
    }
}
