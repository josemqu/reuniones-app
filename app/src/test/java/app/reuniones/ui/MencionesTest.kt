package app.reuniones.ui

import app.reuniones.reuniones.Mencion
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MencionesTest {

    private val mencion = Mencion(Duration.ofSeconds(5))

    private fun escucha(etiqueta: ((Mencion) -> String?)? = null) =
        EscuchaDeMenciones(suena = { false }, onTocar = {}, etiqueta = etiqueta)

    @Test
    fun sinEtiquetaPropiaElChipDiceLaHoraDeLaGrabacion() {
        assertEquals("0:05", escucha().textoDelChip(mencion))
    }

    @Test
    fun conEtiquetaPropiaElChipDiceEsa() {
        assertEquals("14:27", escucha { "14:27" }.textoDelChip(mencion))
    }

    /** El Resumen puede llegar antes que los mensajes: hasta que se sepa la hora no hay chip, y la pantalla no se cierra. */
    @Test
    fun sinElMensajeTodaviaNoHayChip() {
        assertNull(escucha { null }.textoDelChip(mencion))
        assertNull(escucha { "" }.textoDelChip(mencion))
    }
}
