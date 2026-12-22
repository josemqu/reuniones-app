package app.reuniones.transcripcion

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** Pasar el audio de la Grabación a 16 kHz mono, en pedazos, sin guardar todo el audio en memoria. */
class RemuestreadorTest {

    private fun pasar(hz: Int, canales: Int, entrada: ShortArray, pedazo: Int = entrada.size): ShortArray {
        val remuestreador = Remuestreador(hz, canales)
        val salida = ArrayList<Short>()
        var i = 0
        while (i < entrada.size) {
            val n = minOf(pedazo, entrada.size - i)
            val buffer = ShortArray(n / canales * 16000 / hz + 2)
            val escritas = remuestreador.procesar(entrada.copyOfRange(i, i + n), n, buffer)
            for (j in 0 until escritas) salida += buffer[j]
            i += n
        }
        return salida.toShortArray()
    }

    @Test
    fun a48kHzPromediaDeATresMuestras() {
        val salida = pasar(48000, 1, shortArrayOf(3, 6, 9, 100, 100, 100))

        assertArrayEquals(shortArrayOf(6, 100), salida)
    }

    @Test
    fun conDosCanalesPromediaLosCanales() {
        val salida = pasar(16000, 2, shortArrayOf(10, 20, 30, 50))

        assertArrayEquals(shortArrayOf(15, 40), salida)
    }

    @Test
    fun a16kHzDejaElAudioIgual() {
        val salida = pasar(16000, 1, shortArrayOf(1, -2, 300, -32768, 32767))

        assertArrayEquals(shortArrayOf(1, -2, 300, -32768, 32767), salida)
    }

    @Test
    fun un_segundoA44100HzDaExactamente16000Muestras() {
        val salida = pasar(44100, 1, ShortArray(44100) { 5 })

        assertEquals(16000, salida.size)
        assertEquals(5, salida.first().toInt())
        assertEquals(5, salida.last().toInt())
    }

    @Test
    fun elResultadoNoDependeDeComoSeCortaLaEntrada() {
        val entrada = ShortArray(44100 * 2) { ((it * 37) % 2000 - 1000).toShort() }

        val entera = pasar(44100, 2, entrada)
        val enPedazos = pasar(44100, 2, entrada, pedazo = 1000)

        assertArrayEquals(entera, enPedazos)
    }
}
