package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** El usuario elige si la Transcripción se hace en el teléfono (gratis, sin Hablantes) o en la nube (ElevenLabs). */
class TranscribirEnElTelefonoTest {

    private val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
    private val grabador = GrabadorFalso()
    private val nube = TranscriptorFalso()
    private val telefono = TranscriptorEnElTelefonoFalso()
    private val modelo = AlmacenDelModeloFalso()
    private val formas = AlmacenDeFormaEnMemoria()
    private val cola = ColaFalsa()
    private val resumidor = ResumidorFalso()
    private val repositorio = RepositorioEnMemoria()
    private val reuniones = Reuniones(
        repositorio, grabador, reloj, nube, resumidor, cola,
        transcriptorEnElTelefono = telefono, almacenDelModelo = modelo, almacenDeForma = formas,
    )

    private suspend fun grabada(duracion: Duration = Duration.ofMinutes(60)): Reunion {
        val reunion = reuniones.iniciar()
        reloj.avanzar(duracion)
        reuniones.terminar()
        return reunion
    }

    private suspend fun reunion(id: Long) = reuniones.reunion(id).first()!!

    @Test
    fun laPrimeraVezVieneMarcadaLaNube() = runTest {
        grabada()

        assertEquals(FormaDeTranscripcion.EN_LA_NUBE, reuniones.porConfirmarTranscripcion.value!!.marcada)
    }

    @Test
    fun despuesVieneMarcadaLaUltimaFormaUsada() = runTest {
        val primera = grabada()
        reuniones.transcribir(primera.id, FormaDeTranscripcion.EN_EL_TELEFONO)

        grabada()

        assertEquals(FormaDeTranscripcion.EN_EL_TELEFONO, reuniones.porConfirmarTranscripcion.value!!.marcada)
    }

    @Test
    fun laUltimaFormaSeCambiaAlElegirOtra() = runTest {
        reuniones.transcribir(grabada().id, FormaDeTranscripcion.EN_EL_TELEFONO)
        reuniones.transcribir(grabada().id, FormaDeTranscripcion.EN_LA_NUBE)

        grabada()

        assertEquals(FormaDeTranscripcion.EN_LA_NUBE, reuniones.porConfirmarTranscripcion.value!!.marcada)
    }

    @Test
    fun ahoraNoNoCambiaLaUltimaForma() = runTest {
        grabada()
        reuniones.dejarSinTranscribir(reuniones.porConfirmarTranscripcion.value!!.reunion.id)

        grabada()

        assertEquals(FormaDeTranscripcion.EN_LA_NUBE, reuniones.porConfirmarTranscripcion.value!!.marcada)
    }

    @Test
    fun elTelefonoTardaUnosQuinceMinutosPorHoraDeAudio() = runTest {
        grabada(Duration.ofMinutes(60))
        assertEquals(Duration.ofMinutes(15), reuniones.porConfirmarTranscripcion.value!!.tiempoEnElTelefono)

        grabada(Duration.ofMinutes(38))
        assertEquals(Duration.ofSeconds(9 * 60 + 30), reuniones.porConfirmarTranscripcion.value!!.tiempoEnElTelefono)
    }

    @Test
    fun laPreguntaDiceSiElModeloEstaListoYCuantoPesa() = runTest {
        modelo.listo = false
        modelo.peso = 672_000_000L
        grabada()
        val sinModelo = reuniones.porConfirmarTranscripcion.value!!
        assertFalse(sinModelo.modeloListo)
        assertEquals(672_000_000L, sinModelo.pesoDelModelo)

        modelo.listo = true
        grabada()
        assertTrue(reuniones.porConfirmarTranscripcion.value!!.modeloListo)
    }

    @Test
    fun conElTelefonoYElModeloListoNoSeLlamaAElevenLabs() = runTest {
        modelo.listo = true
        val reunion = grabada()

        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_EL_TELEFONO)
        val resultado = reuniones.procesar(reunion.id)

        assertEquals(ResultadoProcesamiento.TERMINADO, resultado)
        assertEquals(listOf(reunion(reunion.id).rutaGrabacion), telefono.transcritas)
        assertTrue(nube.transcritas.isEmpty())
        assertEquals(EstadoReunion.LISTA, reunion(reunion.id).estado)
        assertEquals(FormaDeTranscripcion.EN_EL_TELEFONO, reunion(reunion.id).forma)
        assertEquals(telefono.segmentos, reuniones.transcripcion(reunion.id).first())
    }

    @Test
    fun laTranscripcionEnLaNubeSigueIgual() = runTest {
        val reunion = grabada()

        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_LA_NUBE)
        reuniones.procesar(reunion.id)

        assertEquals(1, nube.transcritas.size)
        assertTrue(telefono.transcritas.isEmpty())
        assertEquals(FormaDeTranscripcion.EN_LA_NUBE, reunion(reunion.id).forma)
    }

    @Test
    fun sinModeloLaReunionEsperaYNoLlamaANadie() = runTest {
        modelo.listo = false
        val reunion = grabada()

        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_EL_TELEFONO)
        val resultado = reuniones.procesar(reunion.id)

        assertEquals(ResultadoProcesamiento.REINTENTAR_MAS_TARDE, resultado)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, reunion(reunion.id).estado)
        assertTrue(telefono.transcritas.isEmpty())
        assertTrue(nube.transcritas.isEmpty())
    }

    @Test
    fun laEsperaDelModeloNoCuentaComoIntentoFallido() = runTest {
        modelo.listo = false
        val reunion = grabada()
        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_EL_TELEFONO)

        repeat(Reuniones.INTENTOS_AUTOMATICOS + 2) { reuniones.procesar(reunion.id) }
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, reunion(reunion.id).estado)

        modelo.listo = true
        reuniones.procesar(reunion.id)
        assertEquals(EstadoReunion.LISTA, reunion(reunion.id).estado)
    }

    @Test
    fun siFallaEnElTelefonoNuncaPasaSolaALaNube() = runTest {
        modelo.listo = true
        telefono.falla = TipoFallo.FALLO_EN_EL_TELEFONO
        val reunion = grabada()
        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_EL_TELEFONO)

        repeat(Reuniones.INTENTOS_AUTOMATICOS + 1) { reuniones.procesar(reunion.id) }

        assertEquals(EstadoReunion.CON_ERROR, reunion(reunion.id).estado)
        assertEquals(FormaDeTranscripcion.EN_EL_TELEFONO, reunion(reunion.id).forma)
        assertTrue(nube.transcritas.isEmpty())
    }

    @Test
    fun laTranscripcionEnElTelefonoNoSumaUsoDeElevenLabs() = runTest {
        modelo.listo = true
        val reunion = grabada()
        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_EL_TELEFONO)
        reuniones.procesar(reunion.id)

        assertNull(repositorio.costo(reunion.id)?.segundosAudio)
    }

    @Test
    fun elBotonDeSinTranscribirAbreLaMismaPregunta() = runTest {
        val reunion = grabada()
        reuniones.dejarSinTranscribir(reunion.id)
        assertNull(reuniones.porConfirmarTranscripcion.value)

        reuniones.preguntarSiTranscribir(reunion.id)

        val pregunta = reuniones.porConfirmarTranscripcion.value!!
        assertEquals(reunion.id, pregunta.reunion.id)
        assertEquals(EstadoReunion.SIN_TRANSCRIBIR, reunion(reunion.id).estado)
        assertTrue(cola.programadas.isEmpty())
    }

    @Test
    fun elBotonDeSinTranscribirNoPreguntaSiLaReunionYaSeProceso() = runTest {
        val reunion = grabada()
        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_LA_NUBE)

        reuniones.preguntarSiTranscribir(reunion.id)

        assertNull(reuniones.porConfirmarTranscripcion.value)
    }

    @Test
    fun laTranscripcionEnElTelefonoVaALaColaSinPedirInternet() = runTest {
        val enElTelefono = grabada()
        val enLaNube = grabada()

        reuniones.transcribir(enElTelefono.id, FormaDeTranscripcion.EN_EL_TELEFONO)
        reuniones.transcribir(enLaNube.id, FormaDeTranscripcion.EN_LA_NUBE)

        assertEquals(listOf(enElTelefono.id), cola.sinInternet)
    }

    @Test
    fun elResumenDeUnaReunionDelTelefonoVuelveALaColaAEsperarInternet() = runTest {
        modelo.listo = true
        resumidor.falla = TipoFallo.SIN_CONEXION
        val reunion = grabada()
        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_EL_TELEFONO)
        cola.sinInternet.clear()

        val resultado = reuniones.procesar(reunion.id, exigiaInternet = false)

        assertEquals(ResultadoProcesamiento.TERMINADO, resultado)
        assertEquals(listOf(reunion.id), cola.reprogramadas)
        assertTrue(cola.sinInternet.isEmpty())
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, reunion(reunion.id).estado)
    }

    @Test
    fun sinConexionConInternetExigidoReintentaConLaDemoraDeLaCola() = runTest {
        modelo.listo = true
        resumidor.falla = TipoFallo.SIN_CONEXION
        val reunion = grabada()
        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_EL_TELEFONO)

        val resultado = reuniones.procesar(reunion.id, exigiaInternet = true)

        assertEquals(ResultadoProcesamiento.REINTENTAR_MAS_TARDE, resultado)
        assertTrue(cola.reprogramadas.isEmpty())
    }

    @Test
    fun unaReunionDelTelefonoYaTranscritaVuelveALaColaPidiendoInternet() = runTest {
        modelo.listo = true
        resumidor.falla = TipoFallo.SIN_CONEXION
        val reunion = grabada()
        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_EL_TELEFONO)
        reuniones.procesar(reunion.id)
        cola.sinInternet.clear()
        cola.programadas.clear()

        reuniones.recuperarInterrumpidas()

        assertEquals(listOf(reunion.id), cola.programadas)
        assertTrue(cola.sinInternet.isEmpty())
    }

    @Test
    fun reintentarUnaReunionDelTelefonoTampocoPideInternet() = runTest {
        modelo.listo = true
        telefono.falla = TipoFallo.FALLO_EN_EL_TELEFONO
        val reunion = grabada()
        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_EL_TELEFONO)
        repeat(Reuniones.INTENTOS_AUTOMATICOS + 1) { reuniones.procesar(reunion.id) }
        cola.sinInternet.clear()

        reuniones.reintentar(reunion.id)

        assertEquals(listOf(reunion.id), cola.sinInternet)
    }
}
