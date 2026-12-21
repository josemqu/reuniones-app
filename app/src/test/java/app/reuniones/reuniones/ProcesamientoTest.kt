package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lo que pasa con una Reunión después de terminar la Grabación: Transcripción, errores y reintentos. */
class ProcesamientoTest {

    private val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
    private val grabador = GrabadorFalso()
    private val transcriptor = TranscriptorFalso()
    private val resumidor = ResumidorFalso()
    private val cola = ColaFalsa()
    private val reuniones = Reuniones(RepositorioEnMemoria(), grabador, reloj, transcriptor, resumidor, cola)

    private suspend fun grabada(duracion: Duration = Duration.ofMinutes(10)): Reunion {
        val reunion = reuniones.iniciar()
        reloj.avanzar(duracion)
        reuniones.terminar()
        return reunion
    }

    private suspend fun estado(id: Long) = reuniones.reunion(id).first()?.estado

    @Test
    fun alTerminarLaGrabacionSeMandaAProcesar() = runTest {
        val reunion = grabada()

        assertEquals(listOf(reunion.id), cola.programadas)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, estado(reunion.id))
    }

    @Test
    fun unaGrabacionCortaNoSeProcesaHastaQueSeConserva() = runTest {
        val corta = grabada(Duration.ofSeconds(10))
        assertTrue(cola.programadas.isEmpty())

        reuniones.conservar(corta.id)

        assertEquals(listOf(corta.id), cola.programadas)
    }

    @Test
    fun unaGrabacionCortaDescartadaNoSeProcesa() = runTest {
        val corta = grabada(Duration.ofSeconds(10))

        reuniones.descartar(corta.id)

        assertTrue(cola.programadas.isEmpty())
    }

    @Test
    fun procesarTranscribeLaGrabacionYDejaLaReunionLista() = runTest {
        val reunion = grabada()
        transcriptor.segmentos = listOf(
            Segmento(1, Duration.ZERO, Duration.ofSeconds(5), "Bueno, arranquemos."),
            Segmento(2, Duration.ofSeconds(6), Duration.ofSeconds(9), "Dale."),
        )

        val resultado = reuniones.procesar(reunion.id)

        assertEquals(ResultadoProcesamiento.TERMINADO, resultado)
        assertEquals(EstadoReunion.LISTA, estado(reunion.id))
        assertEquals(listOf("grabaciones/${reunion.id}/grabacion.m4a"), transcriptor.transcritas)
        assertEquals(transcriptor.segmentos, reuniones.transcripcion(reunion.id).first())
    }

    @Test
    fun mientrasTranscribeLaReunionEstaTranscribiendo() = runTest {
        val reunion = grabada()
        var visto: EstadoReunion? = null
        transcriptor.durante = { visto = estado(reunion.id) }

        reuniones.procesar(reunion.id)

        assertEquals(EstadoReunion.TRANSCRIBIENDO, visto)
    }

    @Test
    fun antesDeProcesarNoHayTranscripcion() = runTest {
        val reunion = grabada()

        assertEquals(null, reuniones.transcripcion(reunion.id).first())
    }

    @Test
    fun unaTranscripcionVaciaDejaLaReunionListaSinSegmentos() = runTest {
        val reunion = grabada()
        transcriptor.segmentos = emptyList()

        reuniones.procesar(reunion.id)

        assertEquals(EstadoReunion.LISTA, estado(reunion.id))
        assertEquals(emptyList<Segmento>(), reuniones.transcripcion(reunion.id).first())
    }

    @Test
    fun unFalloPasajeroVuelveAEsperarParaReintentarSolo() = runTest {
        val reunion = grabada()
        transcriptor.falla = TipoFallo.SERVIDOR

        val resultado = reuniones.procesar(reunion.id)

        assertEquals(ResultadoProcesamiento.REINTENTAR_MAS_TARDE, resultado)
        val ahora = reuniones.reunion(reunion.id).first()!!
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, ahora.estado)
        assertEquals(null, ahora.error)
    }

    @Test
    fun siSigueFallandoQuedaConErrorParaReintentarAMano() = runTest {
        val reunion = grabada()
        transcriptor.falla = TipoFallo.SERVIDOR

        repeat(Reuniones.INTENTOS_AUTOMATICOS - 1) { reuniones.procesar(reunion.id) }

        val resultado = reuniones.procesar(reunion.id)

        assertEquals(ResultadoProcesamiento.TERMINADO, resultado)
        val ahora = reuniones.reunion(reunion.id).first()!!
        assertEquals(EstadoReunion.CON_ERROR, ahora.estado)
        assertEquals(ErrorProcesamiento(PasoProcesamiento.TRANSCRIBIR, TipoFallo.SERVIDOR), ahora.error)
    }

    @Test
    fun elMensajeDelServicioQuedaEnElError() = runTest {
        val reunion = grabada()
        transcriptor.falla = TipoFallo.RECHAZADO
        transcriptor.detalleFalla = "Free Tier usage disabled."

        reuniones.procesar(reunion.id)

        val ahora = reuniones.reunion(reunion.id).first()!!
        assertEquals(
            ErrorProcesamiento(PasoProcesamiento.TRANSCRIBIR, TipoFallo.RECHAZADO, "Free Tier usage disabled."),
            ahora.error,
        )
    }

    @Test
    fun sinCreditosQuedaConErrorSinReintentarSola() = runTest {
        val reunion = grabada()
        transcriptor.falla = TipoFallo.SIN_CREDITOS

        assertEquals(ResultadoProcesamiento.TERMINADO, reuniones.procesar(reunion.id))
        assertEquals(EstadoReunion.CON_ERROR, reuniones.reunion(reunion.id).first()!!.estado)
    }

    @Test
    fun unaClaveInvalidaQuedaConErrorSinReintentarSola() = runTest {
        val reunion = grabada()
        transcriptor.falla = TipoFallo.CLAVE_INVALIDA

        val resultado = reuniones.procesar(reunion.id)

        assertEquals(ResultadoProcesamiento.TERMINADO, resultado)
        val ahora = reuniones.reunion(reunion.id).first()!!
        assertEquals(EstadoReunion.CON_ERROR, ahora.estado)
        assertEquals(ErrorProcesamiento(PasoProcesamiento.TRANSCRIBIR, TipoFallo.CLAVE_INVALIDA), ahora.error)
    }

    @Test
    fun reintentarBorraElErrorYVuelveAProcesar() = runTest {
        val reunion = grabada()
        transcriptor.falla = TipoFallo.CLAVE_INVALIDA
        reuniones.procesar(reunion.id)

        reuniones.reintentar(reunion.id)

        val ahora = reuniones.reunion(reunion.id).first()!!
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, ahora.estado)
        assertEquals(null, ahora.error)
        assertEquals(listOf(reunion.id), cola.reprogramadas)

        transcriptor.falla = null
        reuniones.procesar(reunion.id)
        assertEquals(EstadoReunion.LISTA, estado(reunion.id))
    }

    @Test
    fun unReintentoNoVuelveAMandarLaGrabacionYaTranscrita() = runTest {
        val reunion = grabada()
        reuniones.procesar(reunion.id)

        reuniones.procesar(reunion.id)

        assertEquals(1, transcriptor.transcritas.size)
        assertEquals(EstadoReunion.LISTA, estado(reunion.id))
    }

    @Test
    fun unaReunionConErrorNoSeProcesaSinReintentar() = runTest {
        val reunion = grabada()
        transcriptor.falla = TipoFallo.CLAVE_INVALIDA
        reuniones.procesar(reunion.id)
        transcriptor.falla = null

        reuniones.procesar(reunion.id)

        assertEquals(EstadoReunion.CON_ERROR, estado(reunion.id))
        assertEquals(1, transcriptor.transcritas.size)
    }

    @Test
    fun procesarUnaReunionDescartadaNoHaceNada() = runTest {
        val reunion = grabada()
        reuniones.descartar(reunion.id)

        val resultado = reuniones.procesar(reunion.id)

        assertEquals(ResultadoProcesamiento.TERMINADO, resultado)
        assertTrue(transcriptor.transcritas.isEmpty())
    }

    @Test
    fun siLaAppSeCerroMientrasTranscribiaSeVuelveATranscribir() = runTest {
        val reunion = grabada()
        transcriptor.durante = { throw kotlinx.coroutines.CancellationException("Android cortó el trabajo") }
        runCatching { reuniones.procesar(reunion.id) }
        transcriptor.durante = {}

        reuniones.procesar(reunion.id)

        assertEquals(EstadoReunion.LISTA, estado(reunion.id))
        assertEquals(2, transcriptor.transcritas.size)
    }

    @Test
    fun despuesDeTranscribirResumeLaTranscripcion() = runTest {
        val reunion = grabada()
        transcriptor.segmentos = listOf(
            Segmento(1, Duration.ZERO, Duration.ofSeconds(5), "Bueno, arranquemos."),
            Segmento(2, Duration.ofSeconds(66), Duration.ofSeconds(69), "Dale."),
        )

        reuniones.procesar(reunion.id)

        assertEquals(listOf("[0:00:00] Hablante 1: Bueno, arranquemos.\n[0:01:06] Hablante 2: Dale."), resumidor.resumidas)
        assertEquals(resumidor.resumen, reuniones.resumen(reunion.id).first())
        assertEquals(EstadoReunion.LISTA, estado(reunion.id))
    }

    @Test
    fun laReunionTomaElTituloSugeridoPorElResumen() = runTest {
        val reunion = grabada()
        assertEquals(null, reuniones.reunion(reunion.id).first()?.titulo)

        reuniones.procesar(reunion.id)

        assertEquals("Organización de la feria de libros", reuniones.reunion(reunion.id).first()?.titulo)
    }

    @Test
    fun antesDeProcesarNoHayResumen() = runTest {
        val reunion = grabada()

        assertEquals(null, reuniones.resumen(reunion.id).first())
    }

    @Test
    fun mientrasResumeLaReunionEstaResumiendo() = runTest {
        val reunion = grabada()
        var visto: EstadoReunion? = null
        resumidor.durante = { visto = estado(reunion.id) }

        reuniones.procesar(reunion.id)

        assertEquals(EstadoReunion.RESUMIENDO, visto)
    }

    @Test
    fun siLaTranscripcionSalioVaciaNoSePideResumen() = runTest {
        val reunion = grabada()
        transcriptor.segmentos = emptyList()

        reuniones.procesar(reunion.id)

        assertTrue(resumidor.resumidas.isEmpty())
        assertEquals(null, reuniones.resumen(reunion.id).first())
        assertEquals(EstadoReunion.LISTA, estado(reunion.id))
    }

    @Test
    fun unaClaveInvalidaAlResumirQuedaConErrorEnElResumen() = runTest {
        val reunion = grabada()
        resumidor.falla = TipoFallo.CLAVE_INVALIDA

        val resultado = reuniones.procesar(reunion.id)

        assertEquals(ResultadoProcesamiento.TERMINADO, resultado)
        val ahora = reuniones.reunion(reunion.id).first()!!
        assertEquals(EstadoReunion.CON_ERROR, ahora.estado)
        assertEquals(ErrorProcesamiento(PasoProcesamiento.RESUMIR, TipoFallo.CLAVE_INVALIDA), ahora.error)
        assertEquals(transcriptor.segmentos, reuniones.transcripcion(reunion.id).first())
    }

    @Test
    fun unFalloPasajeroAlResumirVuelveAEsperar() = runTest {
        val reunion = grabada()
        resumidor.falla = TipoFallo.LIMITE_DE_USO

        val resultado = reuniones.procesar(reunion.id)

        assertEquals(ResultadoProcesamiento.REINTENTAR_MAS_TARDE, resultado)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, estado(reunion.id))
    }

    @Test
    fun alReintentarElResumenNoSeVuelveATranscribir() = runTest {
        val reunion = grabada()
        resumidor.falla = TipoFallo.CLAVE_INVALIDA
        reuniones.procesar(reunion.id)

        reuniones.reintentar(reunion.id)
        resumidor.falla = null
        reuniones.procesar(reunion.id)

        assertEquals(1, transcriptor.transcritas.size)
        assertEquals(2, resumidor.resumidas.size)
        assertEquals(EstadoReunion.LISTA, estado(reunion.id))
        assertEquals(resumidor.resumen, reuniones.resumen(reunion.id).first())
    }

    @Test
    fun unaReunionYaResumidaNoSeVuelveAResumir() = runTest {
        val reunion = grabada()
        reuniones.procesar(reunion.id)

        reuniones.procesar(reunion.id)

        assertEquals(1, resumidor.resumidas.size)
    }

    @Test
    fun descartarBorraElResumen() = runTest {
        val reunion = grabada()
        reuniones.procesar(reunion.id)

        reuniones.descartar(reunion.id)

        assertEquals(null, reuniones.resumen(reunion.id).first())
    }

    @Test
    fun losPedazosSeUnenEnUnSoloAudioAntesDeTranscribir() = runTest {
        val reunion = grabada()
        transcriptor.durante = { assertEquals(listOf(reunion.rutaGrabacion()), grabador.unidas) }

        reuniones.procesar(reunion.id)

        assertEquals(listOf(reunion.rutaGrabacion()), transcriptor.transcritas)
    }

    @Test
    fun unReintentoNoVuelveAUnirLosPedazos() = runTest {
        val reunion = grabada()
        transcriptor.falla = TipoFallo.SERVIDOR
        reuniones.procesar(reunion.id)
        transcriptor.falla = null

        reuniones.procesar(reunion.id)

        assertEquals(1, grabador.unidas.size)
        assertEquals(EstadoReunion.LISTA, estado(reunion.id))
    }

    @Test
    fun siNoSePuedenUnirLosPedazosQuedaConErrorSinTranscribir() = runTest {
        val reunion = grabada()
        grabador.fallarAlUnir = true

        reuniones.procesar(reunion.id)

        assertEquals(EstadoReunion.CON_ERROR, estado(reunion.id))
        assertEquals(PasoProcesamiento.UNIR_PEDAZOS, reuniones.reunion(reunion.id).first()?.error?.paso)
        assertTrue(transcriptor.transcritas.isEmpty())
    }

    private suspend fun Reunion.rutaGrabacion() = reuniones.reunion(id).first()?.rutaGrabacion
}
