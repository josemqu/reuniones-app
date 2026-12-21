package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cargar un audio que ya estaba en el teléfono. Se procesa como una Reunión grabada cuando el usuario lo pide. */
class CargarTest {

    private val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
    private val grabador = GrabadorFalso()
    private val transcriptor = TranscriptorFalso()
    private val resumidor = ResumidorFalso()
    private val cola = ColaFalsa()
    private val reuniones = Reuniones(RepositorioEnMemoria(), grabador, reloj, transcriptor, resumidor, cola)

    @Test
    fun cargarCreaUnaReunionConElNombreYLaFechaDelArchivoSinTranscribir() = runTest {
        val audio = AudioFalso("Obra calle Paz.mp3", fecha = Instant.parse("2026-12-10T15:30:00Z"), duracion = Duration.ofMinutes(42))

        val reunion = reuniones.cargar(audio)

        val guardada = reuniones.reunion(reunion.id).first()!!
        assertEquals("Obra calle Paz", guardada.titulo)
        assertEquals(Instant.parse("2026-12-10T15:30:00Z"), guardada.inicio)
        assertEquals(Duration.ofMinutes(42), guardada.duracion)
        assertEquals(EstadoReunion.SIN_TRANSCRIBIR, guardada.estado)
        assertEquals(true, guardada.cargada)
        assertEquals(emptyList<Long>(), cola.programadas)
    }

    @Test
    fun unaReunionCargadaSeProcesaSinUnirPedazos() = runTest {
        val reunion = reuniones.cargarYTranscribir(AudioFalso("reunion.m4a"))

        reuniones.procesar(reunion.id)

        assertEquals(EstadoReunion.LISTA, reuniones.reunion(reunion.id).first()!!.estado)
        assertEquals(emptyList<String>(), grabador.unidas)
        assertEquals(listOf("grabaciones/${reunion.id}/reunion.m4a"), transcriptor.transcritas)
        assertEquals(resumidor.resumen, reuniones.resumen(reunion.id).first())
    }

    @Test
    fun unAudioQueNoSePuedeLeerNoDejaNadaYAvisa() = runTest {
        val error = runCatching { reuniones.cargar(AudioFalso("roto.ogg", ilegible = true)) }.exceptionOrNull()

        assertTrue(error is java.io.IOException)
        assertEquals(emptyList<Reunion>(), reuniones.lista().first())
        assertEquals(emptyList<Long>(), cola.programadas)
        assertEquals(1, grabador.carpetasBorradas.size)
    }

    @Test
    fun unAudioSinFechaTomaLaDeAhora() = runTest {
        val reunion = reuniones.cargar(AudioFalso("nota de voz", fecha = null))

        assertEquals(reloj.ahora(), reunion.inicio)
        assertEquals("nota de voz", reunion.titulo)
    }

    @Test
    fun unAudioMasGrandeQueElLimiteDeElevenLabsQuedaConUnErrorClaroSinCopiarlo() = runTest {
        val reunion = reuniones.cargar(AudioFalso("congreso.wav", bytes = Reuniones.LIMITE_AUDIO_BYTES + 1))

        val guardada = reuniones.reunion(reunion.id).first()!!
        assertEquals(EstadoReunion.CON_ERROR, guardada.estado)
        assertEquals(ErrorProcesamiento(PasoProcesamiento.TRANSCRIBIR, TipoFallo.AUDIO_MUY_GRANDE), guardada.error)
        assertEquals("congreso", guardada.titulo)
        assertEquals(emptyMap<Long, String>(), grabador.cargadas)
        assertEquals(emptyList<Long>(), cola.programadas)
    }

    @Test
    fun reintentarUnAudioDemasiadoGrandeNoHaceNada() = runTest {
        val reunion = reuniones.cargar(AudioFalso("congreso.wav", bytes = Reuniones.LIMITE_AUDIO_BYTES + 1))

        reuniones.reintentar(reunion.id)

        assertEquals(EstadoReunion.CON_ERROR, reuniones.reunion(reunion.id).first()!!.estado)
        assertEquals(emptyList<Long>(), cola.reprogramadas)
    }

    @Test
    fun borrarUnaReunionCargadaBorraLaCopiaDelAudio() = runTest {
        val reunion = reuniones.cargar(AudioFalso("reunion.m4a"))

        reuniones.borrar(reunion.id)

        assertEquals(listOf(reunion.id), grabador.carpetasBorradas)
        assertEquals(emptyList<Reunion>(), reuniones.lista().first())
    }
}
