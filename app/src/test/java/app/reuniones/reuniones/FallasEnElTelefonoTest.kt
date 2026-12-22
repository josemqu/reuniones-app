package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cuando la Transcripción en el teléfono falla, y rehacerla en la nube para tener los Hablantes. */
class FallasEnElTelefonoTest {

    private val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
    private val nube = TranscriptorFalso()
    private val telefono = TranscriptorEnElTelefonoFalso()
    private val modelo = AlmacenDelModeloFalso().apply { listo = true }
    private val descargador = DescargadorFalso()
    private val resumidor = ResumidorFalso()
    private val cola = ColaFalsa()
    private val repositorio = RepositorioEnMemoria()
    private val reuniones = Reuniones(
        repositorio, GrabadorFalso(), reloj, nube, resumidor, cola,
        transcriptorEnElTelefono = telefono, almacenDelModelo = modelo, descargador = descargador,
    )

    private suspend fun pedida(forma: FormaDeTranscripcion): Reunion {
        val reunion = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(60))
        reuniones.terminar()
        reuniones.transcribir(reunion.id, forma)
        return reunion
    }

    private suspend fun reunion(id: Long) = reuniones.reunion(id).first()!!

    @Test
    fun siFallaEnElTelefonoReintentaUnaVezYDespuesOfreceLasDosSalidas() = runTest {
        telefono.falla = TipoFallo.FALLO_EN_EL_TELEFONO
        val reunion = pedida(FormaDeTranscripcion.EN_EL_TELEFONO)

        assertEquals(ResultadoProcesamiento.REINTENTAR_MAS_TARDE, reuniones.procesar(reunion.id))
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, reunion(reunion.id).estado)
        assertEquals(ResultadoProcesamiento.TERMINADO, reuniones.procesar(reunion.id))

        val actual = reunion(reunion.id)
        assertEquals(EstadoReunion.CON_ERROR, actual.estado)
        assertEquals(2, telefono.transcritas.size)
        assertEquals(listOf(AccionDeError.REINTENTAR, AccionDeError.TRANSCRIBIR_EN_LA_NUBE), actual.error!!.acciones())
        assertTrue(nube.transcritas.isEmpty())
    }

    @Test
    fun unaDescargaQueFallaOfreceLasMismasDosSalidas() = runTest {
        val reunion = pedida(FormaDeTranscripcion.EN_EL_TELEFONO)
        modelo.listo = false
        descargador.estado.value = EstadoDeLaDescarga.Fallida("Falta espacio: liberá unos 700 MB")

        reuniones.procesar(reunion.id)

        val error = reunion(reunion.id).error!!
        assertEquals(TipoFallo.FALLO_LA_DESCARGA, error.tipo)
        assertEquals(listOf(AccionDeError.REINTENTAR, AccionDeError.TRANSCRIBIR_EN_LA_NUBE), error.acciones())
        assertTrue(nube.transcritas.isEmpty())
    }

    @Test
    fun unErrorDeLaNubeNoOfreceTranscribirEnLaNube() {
        val error = ErrorProcesamiento(PasoProcesamiento.TRANSCRIBIR, TipoFallo.SERVIDOR)

        assertEquals(listOf(AccionDeError.REINTENTAR), error.acciones())
    }

    @Test
    fun transcribirEnLaNubeDesdeElErrorVuelveAProcesarConElevenLabs() = runTest {
        telefono.falla = TipoFallo.FALLO_EN_EL_TELEFONO
        val reunion = pedida(FormaDeTranscripcion.EN_EL_TELEFONO)
        repeat(2) { reuniones.procesar(reunion.id) }
        cola.reprogramadas.clear()
        cola.sinInternet.clear()

        reuniones.transcribirEnLaNube(reunion.id)

        val actual = reunion(reunion.id)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, actual.estado)
        assertEquals(FormaDeTranscripcion.EN_LA_NUBE, actual.forma)
        assertNull(actual.error)
        assertEquals(listOf(reunion.id), cola.reprogramadas)
        assertTrue(cola.sinInternet.isEmpty())
        reuniones.procesar(reunion.id)
        assertEquals(EstadoReunion.LISTA, reunion(reunion.id).estado)
        assertEquals(1, nube.transcritas.size)
    }

    @Test
    fun rehacerEnLaNubeReemplazaLaTranscripcionYElResumen() = runTest {
        val reunion = pedida(FormaDeTranscripcion.EN_EL_TELEFONO)
        reuniones.procesar(reunion.id)
        val delTelefono = reuniones.transcripcion(reunion.id).first()
        val resumenDelTelefono = reuniones.resumen(reunion.id).first()
        nube.segmentos = listOf(
            Segmento(1, Duration.ZERO, Duration.ofSeconds(3), "Hola a todos."),
            Segmento(2, Duration.ofSeconds(3), Duration.ofSeconds(6), "Hola, ¿cómo andan?"),
        )
        resumidor.resumen = resumidor.resumen.copy(titulo = "Resumen con Hablantes")

        reuniones.transcribirEnLaNube(reunion.id)
        reuniones.procesar(reunion.id)

        assertEquals(EstadoReunion.LISTA, reunion(reunion.id).estado)
        assertEquals(FormaDeTranscripcion.EN_LA_NUBE, reunion(reunion.id).forma)
        assertEquals(nube.segmentos, reuniones.transcripcion(reunion.id).first())
        assertNotEquals(delTelefono, reuniones.transcripcion(reunion.id).first())
        assertEquals("Resumen con Hablantes", reuniones.resumen(reunion.id).first()!!.titulo)
        assertNotEquals(resumenDelTelefono, reuniones.resumen(reunion.id).first())
        assertEquals(true, resumidor.conHablantes.last())
        assertEquals(600.0, repositorio.costo(reunion.id)!!.segundosAudio!!, 0.0)
    }

    @Test
    fun elAvisoDeRehacerEnLaNubeSumaLaTranscripcionYElResumen() = runTest {
        val reunion = pedida(FormaDeTranscripcion.EN_EL_TELEFONO)
        reuniones.procesar(reunion.id)
        reuniones.marcarTarea(reunion.id, 0, resumidor.resumen.tareas[0], hecha = true)

        val aviso = reuniones.avisoDeTranscribirEnLaNube(reunion.id)!!

        assertEquals(1, aviso.tareasHechas)
        // 1 hora de ElevenLabs (US$ 0,20) más el Resumen de 2000 tokens de entrada y 500 de salida (US$ 0,009).
        assertEquals(0.209, aviso.dolares, 1e-9)
    }

    @Test
    fun unaReunionHechaEnLaNubeNoOfreceRehacerEnElTelefonoNiEnLaNube() = runTest {
        val reunion = pedida(FormaDeTranscripcion.EN_LA_NUBE)
        reuniones.procesar(reunion.id)
        cola.reprogramadas.clear()

        assertNull(reuniones.avisoDeTranscribirEnLaNube(reunion.id))
        reuniones.transcribirEnLaNube(reunion.id)

        assertTrue(cola.reprogramadas.isEmpty())
        assertEquals(FormaDeTranscripcion.EN_LA_NUBE, reunion(reunion.id).forma)
        assertTrue(telefono.transcritas.isEmpty())
    }

    @Test
    fun noSePuedeRehacerEnLaNubeMientrasSeProcesa() = runTest {
        val reunion = pedida(FormaDeTranscripcion.EN_EL_TELEFONO)

        assertNull(reuniones.avisoDeTranscribirEnLaNube(reunion.id))
    }
}
