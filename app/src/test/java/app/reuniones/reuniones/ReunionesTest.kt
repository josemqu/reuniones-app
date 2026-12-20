package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReunionesTest {

    private val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
    private val grabador = GrabadorFalso()
    private val transcriptor = TranscriptorFalso()
    private val cola = ColaFalsa()

    private fun reuniones(iniciales: List<Reunion> = emptyList()) =
        Reuniones(RepositorioEnMemoria(iniciales), grabador, reloj, transcriptor, ResumidorFalso(), cola)

    @Test
    fun alEmpezarNoHayReuniones() = runTest {
        assertTrue(reuniones().lista().first().isEmpty())
    }

    @Test
    fun laListaVaDeLaMasNuevaALaMasVieja() = runTest {
        val vieja = reunion(id = 1, inicio = "2026-12-15T10:00:00Z")
        val nueva = reunion(id = 2, inicio = "2026-12-18T10:05:00Z")

        val lista = reuniones(listOf(vieja, nueva)).lista().first()

        assertEquals(listOf(2L, 1L), lista.map { it.id })
    }

    @Test
    fun iniciarCreaUnaReunionQueEstaGrabando() = runTest {
        val reuniones = reuniones()

        reuniones.iniciar()

        val reunion = reuniones.lista().first().single()
        assertEquals(EstadoReunion.GRABANDO, reunion.estado)
        assertEquals(Instant.parse("2026-12-18T10:05:00Z"), reunion.inicio)
        assertEquals(reunion.id, grabador.grabandoReunion)
    }

    @Test
    fun terminarGuardaLaReunionConSuDuracionYSuGrabacion() = runTest {
        val reuniones = reuniones()
        val iniciada = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(47).plusSeconds(12))

        reuniones.terminar()

        val reunion = reuniones.lista().first().single()
        assertEquals(iniciada.id, reunion.id)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, reunion.estado)
        assertEquals(Duration.ofMinutes(47).plusSeconds(12), reunion.duracion)
        assertEquals("grabaciones/${iniciada.id}/grabacion.m4a", reunion.rutaGrabacion)
        assertEquals(null, grabador.grabandoReunion)
    }

    @Test
    fun unaGrabacionDeMenosDe30SegundosPreguntaSiSeDescarta() = runTest {
        val reuniones = reuniones()
        val iniciada = reuniones.iniciar()
        reloj.avanzar(Duration.ofSeconds(29))

        reuniones.terminar()

        assertEquals(iniciada.id, reuniones.porConfirmarDescarte.value?.id)
    }

    @Test
    fun unaGrabacionDe30SegundosOMasNoPregunta() = runTest {
        val reuniones = reuniones()
        reuniones.iniciar()
        reloj.avanzar(Duration.ofSeconds(30))

        reuniones.terminar()

        assertEquals(null, reuniones.porConfirmarDescarte.value)
    }

    @Test
    fun descartarSacaLaReunionDeLaListaYBorraSuGrabacion() = runTest {
        val reuniones = reuniones()
        val iniciada = reuniones.iniciar()
        reloj.avanzar(Duration.ofSeconds(10))
        reuniones.terminar()

        reuniones.descartar(iniciada.id)

        assertTrue(reuniones.lista().first().isEmpty())
        assertEquals(listOf(iniciada.id), grabador.carpetasBorradas)
        assertEquals(null, reuniones.porConfirmarDescarte.value)
    }

    @Test
    fun conservarUnaGrabacionCortaLaDejaEnLaLista() = runTest {
        val reuniones = reuniones()
        val iniciada = reuniones.iniciar()
        reloj.avanzar(Duration.ofSeconds(10))
        reuniones.terminar()

        reuniones.conservar(iniciada.id)

        assertEquals(listOf(iniciada.id), reuniones.lista().first().map { it.id })
        assertTrue(grabador.carpetasBorradas.isEmpty())
        assertEquals(null, reuniones.porConfirmarDescarte.value)
    }

    @Test
    fun mientrasGrabaSeVeLaReunionEnCursoYElTiempoGrabado() = runTest {
        val reuniones = reuniones()
        val iniciada = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(12).plusSeconds(4))

        assertEquals(iniciada.id, reuniones.enCurso.value?.id)
        assertEquals(Duration.ofMinutes(12).plusSeconds(4), reuniones.tiempoGrabado())

        reuniones.terminar()

        assertEquals(null, reuniones.enCurso.value)
        assertEquals(Duration.ZERO, reuniones.tiempoGrabado())
    }

    @Test
    fun iniciarDosVecesNoEmpiezaOtraReunion() = runTest {
        val reuniones = reuniones()
        val primera = reuniones.iniciar()

        val segunda = reuniones.iniciar()

        assertEquals(primera.id, segunda.id)
        assertEquals(1, reuniones.lista().first().size)
    }

    @Test
    fun alAbrirUnaReunionTerminadaTieneSuGrabacion() = runTest {
        val reuniones = reuniones()
        val iniciada = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(5))
        reuniones.terminar()

        val abierta = reuniones.reunion(iniciada.id).first()

        assertEquals("grabaciones/${iniciada.id}/grabacion.m4a", abierta?.rutaGrabacion)
        assertEquals(Duration.ofMinutes(5), abierta?.duracion)
    }

    @Test
    fun siElMicrofonoNoArrancaNoQuedaUnaReunionGrabando() = runTest {
        val reuniones = reuniones()
        grabador.fallarAlIniciar = true

        runCatching { reuniones.iniciar() }

        assertTrue(reuniones.lista().first().isEmpty())
        assertEquals(null, reuniones.enCurso.value)
    }

    @Test
    fun siElMicrofonoFallaAlTerminarSeProcesaLoQueQuedoEnDisco() = runTest {
        val reuniones = reuniones()
        val iniciada = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        grabador.enDisco[iniciada.id] = Duration.ofMinutes(9)
        grabador.fallarAlTerminar = true

        reuniones.terminar()

        assertEquals(null, reuniones.enCurso.value)
        val terminada = reuniones.reunion(iniciada.id).first()
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, terminada?.estado)
        assertEquals(Duration.ofMinutes(9), terminada?.duracion)
        assertEquals(listOf(iniciada.id), cola.programadas)
    }

    @Test
    fun siElMicrofonoFallaAlTerminarSinAudioEnDiscoNoQuedaUnaReunionGrabando() = runTest {
        val reuniones = reuniones()
        val iniciada = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        grabador.fallarAlTerminar = true

        reuniones.terminar()

        assertEquals(null, reuniones.enCurso.value)
        assertEquals(null, reuniones.reunion(iniciada.id).first())
    }

    @Test
    fun pausarDejaLaReunionPausadaYElTiempoNoAvanza() = runTest {
        val reuniones = reuniones()
        val iniciada = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))

        reuniones.pausar()
        reloj.avanzar(Duration.ofMinutes(5))

        assertEquals(EstadoReunion.PAUSADA, reuniones.enCurso.value?.estado)
        assertEquals(EstadoReunion.PAUSADA, reuniones.reunion(iniciada.id).first()?.estado)
        assertTrue(grabador.pausado)
        assertEquals(Duration.ofMinutes(10), reuniones.tiempoGrabado())
    }

    @Test
    fun reanudarSigueLaMismaGrabacionYLaDuracionNoCuentaLasPausas() = runTest {
        val reuniones = reuniones()
        val iniciada = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        reuniones.pausar()
        reloj.avanzar(Duration.ofMinutes(5))

        reuniones.reanudar()
        reloj.avanzar(Duration.ofMinutes(20))
        assertEquals(EstadoReunion.GRABANDO, reuniones.enCurso.value?.estado)
        assertFalse(grabador.pausado)
        assertEquals(iniciada.id, grabador.grabandoReunion)
        reuniones.terminar()

        val reunion = reuniones.reunion(iniciada.id).first()
        assertEquals(Duration.ofMinutes(30), reunion?.duracion)
        assertEquals("grabaciones/${iniciada.id}/grabacion.m4a", reunion?.rutaGrabacion)
    }

    @Test
    fun terminarEnPausaNoCuentaLaUltimaPausa() = runTest {
        val reuniones = reuniones()
        val iniciada = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        reuniones.pausar()
        reloj.avanzar(Duration.ofHours(1))

        reuniones.terminar()

        val reunion = reuniones.reunion(iniciada.id).first()
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, reunion?.estado)
        assertEquals(Duration.ofMinutes(10), reunion?.duracion)
    }

    @Test
    fun unaLlamadaPausaLaGrabacionYAlCortarSigueSola() = runTest {
        val reuniones = reuniones()
        reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))

        reuniones.pausarPorLlamada()
        assertEquals(EstadoReunion.PAUSADA, reuniones.enCurso.value?.estado)
        assertTrue(reuniones.pausadaPorLlamada.value)
        assertTrue(grabador.pausado)
        reloj.avanzar(Duration.ofMinutes(3))

        reuniones.reanudarTrasLlamada()
        reloj.avanzar(Duration.ofMinutes(2))

        assertEquals(EstadoReunion.GRABANDO, reuniones.enCurso.value?.estado)
        assertFalse(reuniones.pausadaPorLlamada.value)
        assertFalse(grabador.pausado)
        assertEquals(Duration.ofMinutes(12), reuniones.tiempoGrabado())
    }

    @Test
    fun siElUsuarioPausoAntesDeLaLlamadaAlCortarSigueEnPausa() = runTest {
        val reuniones = reuniones()
        reuniones.iniciar()
        reuniones.pausar()

        reuniones.pausarPorLlamada()
        assertFalse(reuniones.pausadaPorLlamada.value)
        reuniones.reanudarTrasLlamada()

        assertEquals(EstadoReunion.PAUSADA, reuniones.enCurso.value?.estado)
        assertTrue(grabador.pausado)
    }

    @Test
    fun siElUsuarioSigueDuranteLaLlamadaAlCortarNoCambiaNada() = runTest {
        val reuniones = reuniones()
        reuniones.iniciar()
        reuniones.pausarPorLlamada()

        reuniones.reanudar()
        assertFalse(reuniones.pausadaPorLlamada.value)
        reuniones.pausar()
        reuniones.reanudarTrasLlamada()

        assertEquals(EstadoReunion.PAUSADA, reuniones.enCurso.value?.estado)
    }

    @Test
    fun unaLlamadaSinGrabacionEnCursoNoHaceNada() = runTest {
        val reuniones = reuniones()

        reuniones.pausarPorLlamada()
        reuniones.reanudarTrasLlamada()

        assertEquals(null, reuniones.enCurso.value)
        assertFalse(reuniones.pausadaPorLlamada.value)
        assertTrue(reuniones.lista().first().isEmpty())
    }

    @Test
    fun terminarDuranteUnaPausaPorLlamadaOlvidaLaLlamada() = runTest {
        val reuniones = reuniones()
        reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        reuniones.pausarPorLlamada()

        reuniones.terminar()
        reuniones.reanudarTrasLlamada()

        assertEquals(null, reuniones.enCurso.value)
        assertFalse(reuniones.pausadaPorLlamada.value)
        assertEquals(null, grabador.grabandoReunion)
    }

    private fun reunion(id: Long, inicio: String) = Reunion(
        id = id,
        titulo = null,
        inicio = Instant.parse(inicio),
        duracion = Duration.ofMinutes(30),
        estado = EstadoReunion.LISTA,
    )
}
