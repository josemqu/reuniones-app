package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Cuándo la app reintenta sola y cuándo muestra el error.
 * Sin internet espera y reintenta sin límite; solo los fallos del servicio cuentan como intentos.
 */
class ReintentosTest {

    private val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
    private val transcriptor = TranscriptorFalso()
    private val resumidor = ResumidorFalso()
    private val reuniones = Reuniones(RepositorioEnMemoria(), GrabadorFalso(), reloj, transcriptor, resumidor, ColaFalsa())

    private suspend fun grabada(): Reunion {
        val reunion = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        reuniones.terminarYTranscribir()
        return reunion
    }

    private suspend fun ahora(id: Long) = reuniones.reunion(id).first()!!

    @Test
    fun sinInternetEsperaYReintentaSinLimite() = runTest {
        val reunion = grabada()
        transcriptor.falla = TipoFallo.SIN_CONEXION

        val resultados = (1..Reuniones.INTENTOS_AUTOMATICOS * 3).map { reuniones.procesar(reunion.id) }

        assertEquals(setOf(ResultadoProcesamiento.REINTENTAR_MAS_TARDE), resultados.toSet())
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, ahora(reunion.id).estado)
        assertEquals(null, ahora(reunion.id).error)
    }

    @Test
    fun losIntentosSinInternetNoCuentanParaElError() = runTest {
        val reunion = grabada()
        transcriptor.falla = TipoFallo.SIN_CONEXION
        repeat(Reuniones.INTENTOS_AUTOMATICOS) { reuniones.procesar(reunion.id) }
        transcriptor.falla = TipoFallo.SERVIDOR

        val resultado = reuniones.procesar(reunion.id)

        assertEquals(ResultadoProcesamiento.REINTENTAR_MAS_TARDE, resultado)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, ahora(reunion.id).estado)
    }

    @Test
    fun cadaFalloDelServicioCuentaHastaMostrarElError() = runTest {
        val reunion = grabada()
        transcriptor.falla = TipoFallo.SERVIDOR

        val resultados = (1..Reuniones.INTENTOS_AUTOMATICOS).map { reuniones.procesar(reunion.id) }

        assertEquals(
            List(Reuniones.INTENTOS_AUTOMATICOS - 1) { ResultadoProcesamiento.REINTENTAR_MAS_TARDE } +
                ResultadoProcesamiento.TERMINADO,
            resultados,
        )
        assertEquals(ErrorProcesamiento(PasoProcesamiento.TRANSCRIBIR, TipoFallo.SERVIDOR), ahora(reunion.id).error)
    }

    @Test
    fun reintentarAManoEmpiezaLaCuentaDeNuevo() = runTest {
        val reunion = grabada()
        transcriptor.falla = TipoFallo.SERVIDOR
        repeat(Reuniones.INTENTOS_AUTOMATICOS) { reuniones.procesar(reunion.id) }

        reuniones.reintentar(reunion.id)
        val resultado = reuniones.procesar(reunion.id)

        assertEquals(ResultadoProcesamiento.REINTENTAR_MAS_TARDE, resultado)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, ahora(reunion.id).estado)
    }

    @Test
    fun unPasoQueSaleBienEmpiezaLaCuentaDeNuevoParaElSiguiente() = runTest {
        val reunion = grabada()
        transcriptor.falla = TipoFallo.SERVIDOR
        repeat(Reuniones.INTENTOS_AUTOMATICOS - 1) { reuniones.procesar(reunion.id) }
        transcriptor.falla = null
        resumidor.falla = TipoFallo.SERVIDOR

        val resultado = reuniones.procesar(reunion.id)

        assertEquals(ResultadoProcesamiento.REINTENTAR_MAS_TARDE, resultado)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, ahora(reunion.id).estado)
    }

    @Test
    fun sinConexionAlResumirVuelveAEsperarSinQuedarResumiendo() = runTest {
        val reunion = grabada()
        resumidor.falla = TipoFallo.SIN_CONEXION

        val resultado = reuniones.procesar(reunion.id)

        assertEquals(ResultadoProcesamiento.REINTENTAR_MAS_TARDE, resultado)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, ahora(reunion.id).estado)
    }

    @Test
    fun siAndroidCortaElTrabajoAMitadLaReunionVuelveAEsperar() = runTest {
        val reunion = grabada()
        transcriptor.durante = { throw kotlinx.coroutines.CancellationException("Android cortó el trabajo") }

        runCatching { reuniones.procesar(reunion.id) }

        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, ahora(reunion.id).estado)
    }

    @Test
    fun unErrorInesperadoDelServicioNoDejaLaReunionTranscribiendo() = runTest {
        val reunion = grabada()
        transcriptor.excepcion = IllegalStateException("respuesta rara")

        val resultado = reuniones.procesar(reunion.id)

        assertEquals(ResultadoProcesamiento.REINTENTAR_MAS_TARDE, resultado)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, ahora(reunion.id).estado)
    }
}
