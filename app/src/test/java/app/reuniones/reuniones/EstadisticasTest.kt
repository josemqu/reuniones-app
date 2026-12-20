package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Las estadísticas de una Reunión: el Costo de cada servicio, en uso y en dólares estimados. */
class EstadisticasTest {

    private val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
    private val transcriptor = TranscriptorFalso()
    private val resumidor = ResumidorFalso()
    private val reuniones = Reuniones(RepositorioEnMemoria(), GrabadorFalso(), reloj, transcriptor, resumidor, ColaFalsa())

    private suspend fun grabada(): Reunion {
        val reunion = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(30))
        reuniones.terminar()
        return reunion
    }

    private suspend fun estadisticas(id: Long) = reuniones.estadisticas(id).first()

    private fun assertCosto(minutos: Double, dolares: Double, costo: CostoElevenLabs?) {
        assertEquals(minutos, costo!!.minutos, 1e-9)
        assertEquals(dolares, costo.dolares, 1e-9)
    }

    @Test
    fun elCostoDeElevenLabsSonLosMinutosEnviadosPorElPrecioPorHora() = runTest {
        val reunion = grabada()
        transcriptor.segundosAudio = 1800.0

        reuniones.procesar(reunion.id)

        // 30 minutos a US$ 0,20 la hora.
        assertCosto(minutos = 30.0, dolares = 0.10, estadisticas(reunion.id).elevenLabs)
    }

    @Test
    fun unReintentoSumaAlCosto() = runTest {
        // El primer intento falla después de que ElevenLabs cobró.
        val otra = grabada()
        transcriptor.segundosAudio = 1800.0
        transcriptor.falla = TipoFallo.SERVIDOR
        transcriptor.costoAlFallar = Costo(segundosAudio = 1800.0)
        reuniones.procesar(otra.id)
        transcriptor.falla = null

        reuniones.procesar(otra.id)

        // Un intento fallido de 30 minutos y uno bueno de 30 minutos: una hora, US$ 0,20.
        assertCosto(minutos = 60.0, dolares = 0.20, estadisticas(otra.id).elevenLabs)
    }

    @Test
    fun unIntentoFallidoSinUsoNoSuma() = runTest {
        val reunion = grabada()
        transcriptor.segundosAudio = 600.0
        transcriptor.falla = TipoFallo.SIN_CONEXION
        reuniones.procesar(reunion.id)

        assertEquals(null, estadisticas(reunion.id).elevenLabs)

        transcriptor.falla = null
        reuniones.procesar(reunion.id)

        assertEquals(10.0, estadisticas(reunion.id).elevenLabs!!.minutos, 0.0)
    }

    @Test
    fun elCostoSeVeMientrasSeResume() = runTest {
        val reunion = grabada()
        transcriptor.segundosAudio = 900.0
        var mientrasResume: Estadisticas? = null
        resumidor.durante = { mientrasResume = estadisticas(reunion.id) }

        reuniones.procesar(reunion.id)

        assertEquals(15.0, mientrasResume?.elevenLabs?.minutos ?: 0.0, 0.0)
    }

    @Test
    fun unaReunionViejaNoTieneDatos() = runTest {
        val vieja = Reunion(7, "Vieja", reloj.ahora(), Duration.ofMinutes(20), EstadoReunion.LISTA)
        val reuniones = Reuniones(RepositorioEnMemoria(listOf(vieja)), GrabadorFalso(), reloj, transcriptor, resumidor, ColaFalsa())

        assertEquals(Estadisticas(elevenLabs = null), reuniones.estadisticas(vieja.id).first())
    }

    @Test
    fun borrarLaGrabacionNoBorraElCosto() = runTest {
        val reunion = grabada()
        transcriptor.segundosAudio = 1800.0
        reuniones.procesar(reunion.id)

        reuniones.borrarGrabacion(reunion.id)

        assertEquals(null, reuniones.reunion(reunion.id).first()!!.rutaGrabacion)
        assertEquals(30.0, estadisticas(reunion.id).elevenLabs!!.minutos, 0.0)
    }

    @Test
    fun unaReunionCargadaTieneElMismoCosto() = runTest {
        val cargada = reuniones.cargar(AudioFalso("feria.mp3", duracion = Duration.ofMinutes(45)))
        transcriptor.segundosAudio = 2700.0

        reuniones.procesar(cargada.id)

        assertCosto(minutos = 45.0, dolares = 0.15, estadisticas(cargada.id).elevenLabs)
    }
}
