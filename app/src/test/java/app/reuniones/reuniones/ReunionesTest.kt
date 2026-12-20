package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReunionesTest {

    @Test
    fun alEmpezarNoHayReuniones() {
        val reuniones = Reuniones(RepositorioEnMemoria())

        assertTrue(reuniones.lista().isEmpty())
    }

    @Test
    fun laListaVaDeLaMasNuevaALaMasVieja() {
        val vieja = reunion(id = 1, inicio = "2026-12-15T10:00:00Z")
        val nueva = reunion(id = 2, inicio = "2026-12-18T10:05:00Z")
        val reuniones = Reuniones(RepositorioEnMemoria(listOf(vieja, nueva)))

        assertEquals(listOf(2L, 1L), reuniones.lista().map { it.id })
    }

    private fun reunion(id: Long, inicio: String) = Reunion(
        id = id,
        titulo = null,
        inicio = Instant.parse(inicio),
        duracion = Duration.ofMinutes(30),
        estado = EstadoReunion.LISTA,
    )
}
