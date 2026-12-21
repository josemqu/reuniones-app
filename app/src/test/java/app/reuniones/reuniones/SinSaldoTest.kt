package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** La marca «Sin Saldo» de Anthropic: se pone cuando rechaza un Resumen por falta de crédito y se borra con un Resumen que sale bien. */
class SinSaldoTest {

    private val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
    private val transcriptor = TranscriptorFalso()
    private val resumidor = ResumidorFalso()
    private val almacen = AlmacenDeSinSaldoEnMemoria()
    private val reuniones = Reuniones(
        RepositorioEnMemoria(), GrabadorFalso(), reloj, transcriptor, resumidor, ColaFalsa(),
        sinSaldo = almacen,
    )

    private suspend fun grabada(): Reunion {
        val reunion = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        reuniones.terminarYTranscribir()
        return reunion
    }

    @Test
    fun alPrincipioNoHayMarca() {
        assertFalse(reuniones.anthropicSinSaldo())
    }

    @Test
    fun unRechazoDeAnthropicPorFaltaDeCreditoPoneLaMarcaYLaReunionQuedaConErrorSinReintentar() = runTest {
        val reunion = grabada()
        resumidor.falla = TipoFallo.SIN_CREDITOS

        val resultado = reuniones.procesar(reunion.id)

        assertTrue(reuniones.anthropicSinSaldo())
        assertEquals(ResultadoProcesamiento.TERMINADO, resultado)
        val actual = reuniones.reunion(reunion.id).first()!!
        assertEquals(EstadoReunion.CON_ERROR, actual.estado)
        assertEquals(TipoFallo.SIN_CREDITOS, actual.error?.tipo)
    }

    @Test
    fun laMarcaSobreviveAlCierreDeLaApp() = runTest {
        val reunion = grabada()
        resumidor.falla = TipoFallo.SIN_CREDITOS
        reuniones.procesar(reunion.id)

        val despues = Reuniones(RepositorioEnMemoria(), GrabadorFalso(), reloj, transcriptor, resumidor, ColaFalsa(), sinSaldo = almacen)

        assertTrue(despues.anthropicSinSaldo())
    }

    @Test
    fun unResumenQueSaleBienBorraLaMarca() = runTest {
        val reunion = grabada()
        resumidor.falla = TipoFallo.SIN_CREDITOS
        reuniones.procesar(reunion.id)
        resumidor.falla = null
        reuniones.reintentar(reunion.id)

        reuniones.procesar(reunion.id)

        assertFalse(reuniones.anthropicSinSaldo())
    }

    @Test
    fun otroFalloDeAnthropicNoPoneLaMarca() = runTest {
        val reunion = grabada()
        resumidor.falla = TipoFallo.CLAVE_INVALIDA

        reuniones.procesar(reunion.id)

        assertFalse(reuniones.anthropicSinSaldo())
    }

    @Test
    fun unFalloQueNoEsDeAnthropicNoBorraLaMarca() = runTest {
        val reunion = grabada()
        resumidor.falla = TipoFallo.SIN_CREDITOS
        reuniones.procesar(reunion.id)
        resumidor.falla = TipoFallo.SERVIDOR

        reuniones.reintentar(reunion.id)
        reuniones.procesar(reunion.id)

        assertTrue(reuniones.anthropicSinSaldo())
    }

    @Test
    fun laFaltaDeCreditoDeElevenLabsNoPoneLaMarcaDeAnthropic() = runTest {
        val reunion = grabada()
        transcriptor.falla = TipoFallo.SIN_CREDITOS

        reuniones.procesar(reunion.id)

        assertFalse(reuniones.anthropicSinSaldo())
    }

    @Test
    fun unResumenQueSaleBienNoVuelveAEscribirLaMarcaSiYaEstabaBorrada() = runTest {
        val escrituras = EscriturasContadas()
        val propias = Reuniones(RepositorioEnMemoria(), GrabadorFalso(), reloj, transcriptor, resumidor, ColaFalsa(), sinSaldo = escrituras)
        val reunion = propias.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        propias.terminarYTranscribir()

        propias.procesar(reunion.id)

        assertEquals(0, escrituras.cantidad)
    }
}

private class EscriturasContadas : AlmacenDeSinSaldo {
    var cantidad = 0
    private var marcada = false
    override fun leer() = marcada
    override fun guardar(marcada: Boolean) { cantidad++; this.marcada = marcada }
}
