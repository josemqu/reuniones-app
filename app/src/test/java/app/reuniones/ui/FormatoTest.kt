package app.reuniones.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** Los números grandes se muestran en castellano: punto de miles y coma decimal. */
class FormatoTest {

    @Test
    fun losEnterosLlevanPuntoDeMilesTambienDesdeLosMil() {
        assertEquals("999", formatoEntero(999))
        assertEquals("2.400", formatoEntero(2_400))
        assertEquals("50.000", formatoEntero(50_000))
        assertEquals("1.250.000", formatoEntero(1_250_000))
    }

    @Test
    fun losMinutosLlevanPuntoDeMilesYComaDecimal() {
        assertEquals("30", formatoMinutos(30.0))
        assertEquals("1,5", formatoMinutos(1.5))
        assertEquals("1.234,5", formatoMinutos(1234.5))
        assertEquals("2.400", formatoMinutos(2400.0))
    }
}
