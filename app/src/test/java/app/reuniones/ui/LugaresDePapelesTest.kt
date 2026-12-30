package app.reuniones.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LugaresDePapelesTest {
    private val titulos = listOf(60, 40, 40)
    private val cuerpos = listOf(140, 160, 260)
    private val total = 700

    private fun lugares(arriba: Int, alto: Int = 500, apilar: Boolean = true) = lugaresDePapeles(titulos, cuerpos, arriba, alto, apilar)

    @Test
    fun `sin desplazar, los papeles van uno debajo del otro`() {
        assertEquals(listOf(LugarDePapel(0, 60, 0), LugarDePapel(200, 240, 0), LugarDePapel(400, 440, 0)), lugares(0))
    }

    @Test
    fun `mientras la pila no llego arriba nada se frena`() {
        assertEquals(lugares(0), lugares(-120))
    }

    @Test
    fun `al desplazar, cada titulo frena debajo de los anteriores`() {
        val l = lugares(200)
        assertEquals(200, l[0].titulo)
        assertEquals(260, l[1].titulo)
        assertEquals(400, l[2].titulo)
    }

    @Test
    fun `un papel que entra en la pantalla frena entero, sin texto bajo su titulo`() {
        val l = lugares(150)
        assertEquals(LugarDePapel(150, 210, 0), l[0])
    }

    @Test
    fun `un papel mas alto que la pantalla corre hasta que se ve su final`() {
        // Título 50 y cuerpo 950 en una pantalla de 500.
        val alto = 500
        fun l(arriba: Int) = lugaresDePapeles(listOf(50, 50), listOf(950, 400), arriba, alto, true)[0]
        assertEquals(LugarDePapel(300, 50, 300), l(300))
        // El final llega al borde de abajo a los 500 de desplazamiento; desde ahí el papel frena.
        assertEquals(500 + alto, l(500).cuerpo + 950)
        assertEquals(600 + alto, l(600).cuerpo + 950)
    }

    @Test
    fun `no quedan huecos entre papeles ni se pasan del final`() {
        for (arriba in -100..total step 7) {
            val l = lugares(arriba)
            l.zipWithNext().forEachIndexed { i, (este, siguiente) ->
                assertTrue(siguiente.titulo <= maxOf(este.cuerpo + cuerpos[i], este.titulo + titulos[i]))
            }
            l.forEachIndexed { i, lugar ->
                assertTrue(lugar.titulo + titulos[i] <= total)
                assertTrue(lugar.cuerpo + cuerpos[i] <= total)
            }
        }
    }

    @Test
    fun `los papeles de abajo no asoman por el borde rasgado del ultimo`() {
        for (arriba in 0..total step 7) {
            val l = lugaresDePapeles(titulos, cuerpos, arriba, 500, true, borde = 24)
            assertTrue(l[0].cuerpo + cuerpos[0] <= total - 24)
            assertTrue(l[1].cuerpo + cuerpos[1] <= total - 24)
        }
    }

    @Test
    fun `sin apilar, todo queda en su lugar natural`() {
        assertEquals(lugares(0), lugares(300, apilar = false))
    }
}
