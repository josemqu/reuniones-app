package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Las estadísticas de una Reunión: qué porcentaje del tiempo habló cada Hablante. */
class EstadisticasHablantesTest {

    private val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
    private val transcriptor = TranscriptorFalso()
    private val reuniones = Reuniones(RepositorioEnMemoria(), GrabadorFalso(), reloj, transcriptor, ResumidorFalso(), ColaFalsa())

    private fun segmento(hablante: Int, desde: Long, hasta: Long) =
        Segmento(hablante, Duration.ofSeconds(desde), Duration.ofSeconds(hasta), "texto")

    private suspend fun procesada(vararg segmentos: Segmento): Reunion {
        val reunion = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(30))
        reuniones.terminarYTranscribir()
        transcriptor.segmentos = segmentos.toList()
        reuniones.procesar(reunion.id)
        return reunion
    }

    private suspend fun hablantes(id: Long) = reuniones.estadisticas(id).first().hablantes

    @Test
    fun elPorcentajeDeCadaHablanteEsSuTiempoSobreElTiempoHablado() = runTest {
        // Hablante 1: 30 s + 30 s = 60 s. Hablante 2: 30 s. Hablante 3: 10 s. Total: 100 s.
        val reunion = procesada(segmento(1, 0, 30), segmento(2, 30, 60), segmento(1, 60, 90), segmento(3, 90, 100))

        val porcentajes = hablantes(reunion.id).associate { it.nombre to it.porcentaje }

        assertEquals(setOf("Hablante 1", "Hablante 2", "Hablante 3"), porcentajes.keys)
        assertEquals(60.0, porcentajes.getValue("Hablante 1"), 1e-9)
        assertEquals(30.0, porcentajes.getValue("Hablante 2"), 1e-9)
        assertEquals(10.0, porcentajes.getValue("Hablante 3"), 1e-9)
    }

    @Test
    fun losHablantesVienenDelQueMasHabloAlQueMenos() = runTest {
        val reunion = procesada(segmento(1, 0, 10), segmento(2, 10, 50), segmento(3, 50, 70))

        assertEquals(listOf("Hablante 2", "Hablante 3", "Hablante 1"), hablantes(reunion.id).map { it.nombre })
    }

    @Test
    fun siElUsuarioRenombraUnHablanteCambiaElNombre() = runTest {
        val reunion = procesada(segmento(1, 0, 75), segmento(2, 75, 100))
        assertEquals("Hablante 1", hablantes(reunion.id).first().nombre)

        reuniones.nombrarHablante(reunion.id, 1, "Ana")

        val lista = hablantes(reunion.id)
        assertEquals(listOf("Ana", "Hablante 2"), lista.map { it.nombre })
        assertEquals(75.0, lista.first().porcentaje, 1e-9)
    }

    @Test
    fun sinTranscripcionNoHayDatos() = runTest {
        val reunion = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(1))
        reuniones.terminarYTranscribir()

        assertTrue(hablantes(reunion.id).isEmpty())
    }

    @Test
    fun siNadieHabloNoHayDatos() = runTest {
        val reunion = procesada()

        assertTrue(hablantes(reunion.id).isEmpty())
    }
}
