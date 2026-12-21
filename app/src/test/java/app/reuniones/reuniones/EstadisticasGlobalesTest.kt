package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Las estadísticas de todas las Reuniones juntas: lo que se gastó en cada servicio. */
class EstadisticasGlobalesTest {

    private val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
    private val transcriptor = TranscriptorFalso()
    private val resumidor = ResumidorFalso()
    private val reuniones = Reuniones(RepositorioEnMemoria(), GrabadorFalso(), reloj, transcriptor, resumidor, ColaFalsa())

    private suspend fun procesada(segundosAudio: Double?, tokensEntrada: Long?, tokensSalida: Long?): Reunion {
        val reunion = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(30))
        reuniones.terminarYTranscribir()
        transcriptor.segundosAudio = segundosAudio
        resumidor.tokensEntrada = tokensEntrada
        resumidor.tokensSalida = tokensSalida
        reuniones.procesar(reunion.id)
        return reunion
    }

    private suspend fun globales() = reuniones.estadisticasGlobales().first()

    @Test
    fun elTotalGlobalEsLaSumaDeLosServiciosRedondeadosACentavos() = runTest {
        procesada(segundosAudio = 6566.0, tokensEntrada = 22_450, tokensSalida = 8_000)

        assertEquals(0.48, globales().totalDolares!!, 1e-9)
    }

    @Test
    fun sumaElGastoDeCadaServicioEnTodasLasReuniones() = runTest {
        procesada(segundosAudio = 1800.0, tokensEntrada = 500_000, tokensSalida = 200_000)
        procesada(segundosAudio = 3600.0, tokensEntrada = 1_000_000, tokensSalida = 100_000)

        val globales = globales()

        // 90 minutos a US$ 0,20 la hora: US$ 0,30.
        assertEquals(90.0, globales.elevenLabs!!.minutos, 1e-9)
        assertEquals(0.30, globales.elevenLabs!!.dolares, 1e-9)
        // 1,5 millones de entrada a US$ 2 (US$ 3) y 0,3 millones de salida a US$ 10 (US$ 3).
        assertEquals(1_500_000L, globales.claude!!.tokensEntrada)
        assertEquals(300_000L, globales.claude!!.tokensSalida)
        assertEquals(6.0, globales.claude!!.dolares, 1e-9)
        assertEquals(6.30, globales.totalDolares!!, 1e-9)
        assertEquals(0, globales.reunionesSinDatos)
    }

    @Test
    fun lasReunionesViejasSinCostoNoSumanYSeCuentan() = runTest {
        val vieja = Reunion(7, "Vieja", reloj.ahora(), Duration.ofMinutes(20), EstadoReunion.LISTA)
        val reuniones = Reuniones(RepositorioEnMemoria(listOf(vieja)), GrabadorFalso(), reloj, transcriptor, resumidor, ColaFalsa())
        val nueva = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(30))
        reuniones.terminarYTranscribir()
        transcriptor.segundosAudio = 1800.0
        resumidor.tokensEntrada = null
        resumidor.tokensSalida = null
        reuniones.procesar(nueva.id)

        val globales = reuniones.estadisticasGlobales().first()

        assertEquals(0.10, globales.totalDolares!!, 1e-9)
        assertEquals(null, globales.claude)
        assertEquals(1, globales.reunionesSinDatos)
    }

    @Test
    fun unaReunionQueSeEstaGrabandoNoCuentaComoSinDatos() = runTest {
        reuniones.iniciar()

        assertEquals(EstadisticasGlobales(), globales())
        assertEquals(null, globales().totalDolares)
    }

    @Test
    fun sinReunionesNoHayDatos() = runTest {
        assertEquals(EstadisticasGlobales(elevenLabs = null, claude = null, reunionesSinDatos = 0), globales())
    }
}
