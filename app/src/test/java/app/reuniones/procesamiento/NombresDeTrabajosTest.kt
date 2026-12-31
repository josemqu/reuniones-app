package app.reuniones.procesamiento

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NombresDeTrabajosTest {
    @Test
    fun `el trabajo de una Conversacion se llama procesar-conversacion-numero`() {
        assertEquals("procesar-conversacion-7", nombreDelTrabajo(TRABAJO_DE_CONVERSACION, 7))
    }

    @Test
    fun `el trabajo de una Reunion no cambia`() {
        assertEquals("procesar-7", nombreDelTrabajo(TRABAJO_DE_REUNION, 7))
    }

    @Test
    fun `una Reunion y una Conversacion con el mismo numero no se pisan`() {
        assertNotEquals(nombreDelTrabajo(TRABAJO_DE_REUNION, 1), nombreDelTrabajo(TRABAJO_DE_CONVERSACION, 1))
        // Ni el trabajo de una Reunión puede parecerse al de una Conversación, sea cual sea el número.
        (1L..1000L).forEach { assertNotEquals(nombreDelTrabajo(TRABAJO_DE_REUNION, it), nombreDelTrabajo(TRABAJO_DE_CONVERSACION, it)) }
    }

    @Test
    fun `las notificaciones de Conversaciones usan otro rango que las de Reuniones`() {
        // Con las Reuniones que alguien pueda llegar a tener, los dos rangos no se tocan.
        val ultimaDeReunion = NOTIFICACION_DE_REUNION + 900_000
        assertTrue(NOTIFICACION_DE_CONVERSACION + 1 > ultimaDeReunion)
        assertNotEquals(NOTIFICACION_DE_REUNION + 1, NOTIFICACION_DE_CONVERSACION + 1)
    }
}
