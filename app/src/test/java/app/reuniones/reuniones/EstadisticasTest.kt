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
        reuniones.terminarYTranscribir()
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
    fun elCostoDeClaudeSonLosTokensPorElPrecioDeCadaMillon() = runTest {
        val reunion = grabada()
        resumidor.tokensEntrada = 500_000
        resumidor.tokensSalida = 200_000

        reuniones.procesar(reunion.id)

        // 0,5 millones de tokens de entrada a US$ 2 y 0,2 millones de salida a US$ 10.
        val claude = estadisticas(reunion.id).claude!!
        assertEquals(500_000L, claude.tokensEntrada)
        assertEquals(200_000L, claude.tokensSalida)
        assertEquals(3.0, claude.dolares, 1e-9)
    }

    @Test
    fun elTotalSumaElevenLabsYClaude() = runTest {
        val reunion = grabada()
        transcriptor.segundosAudio = 1800.0
        resumidor.tokensEntrada = 500_000
        resumidor.tokensSalida = 200_000

        reuniones.procesar(reunion.id)

        // US$ 0,10 de ElevenLabs y US$ 3,00 de Claude.
        assertEquals(3.10, estadisticas(reunion.id).totalDolares!!, 1e-9)
    }

    @Test
    fun unReintentoDelResumenSumaLosTokensDelIntentoFallidoQueSeCobro() = runTest {
        val reunion = grabada()
        resumidor.falla = TipoFallo.SERVIDOR
        resumidor.costoAlFallar = Costo(tokensEntrada = 1000, tokensSalida = 300)
        reuniones.procesar(reunion.id)
        resumidor.falla = null
        resumidor.tokensEntrada = 1000
        resumidor.tokensSalida = 400

        reuniones.procesar(reunion.id)

        val claude = estadisticas(reunion.id).claude!!
        assertEquals(2000L, claude.tokensEntrada)
        assertEquals(700L, claude.tokensSalida)
    }

    @Test
    fun unIntentoFallidoSinUsoNoSumaTokens() = runTest {
        val reunion = grabada()
        resumidor.falla = TipoFallo.SIN_CONEXION

        reuniones.procesar(reunion.id)

        assertEquals(null, estadisticas(reunion.id).claude)
    }

    @Test
    fun sinVozNoHayCostoDeClaudeYElTotalEsElDeElevenLabs() = runTest {
        val reunion = grabada()
        transcriptor.segmentos = emptyList()
        transcriptor.segundosAudio = 1800.0

        reuniones.procesar(reunion.id)

        val estadisticas = estadisticas(reunion.id)
        assertEquals(null, estadisticas.claude)
        assertEquals(0.10, estadisticas.totalDolares!!, 1e-9)
    }

    @Test
    fun elCostoDeClaudeSeVeMientrasSeProcesa() = runTest {
        val reunion = grabada()
        var antesDeResumir: Estadisticas? = null
        resumidor.durante = { antesDeResumir = estadisticas(reunion.id) }

        reuniones.procesar(reunion.id)

        // Mientras resume todavía no se contó el uso de Claude; al terminar sí.
        assertEquals(null, antesDeResumir?.claude)
        assertEquals(2000L, estadisticas(reunion.id).claude!!.tokensEntrada)
    }

    @Test
    fun siElServicioNoInformoElUsoNoSeInventanCeros() = runTest {
        val reunion = grabada()
        transcriptor.segundosAudio = null
        resumidor.tokensEntrada = null
        resumidor.tokensSalida = null

        reuniones.procesar(reunion.id)

        val estadisticas = estadisticas(reunion.id)
        assertEquals(null, estadisticas.elevenLabs)
        assertEquals(null, estadisticas.claude)
        assertEquals(null, estadisticas.totalDolares)
    }

    @Test
    fun siFaltaUnDatoDeClaudeElCostoDeClaudeQuedaSinDatos() {
        assertEquals(null, Estadisticas.de(Costo(tokensEntrada = 1000)).claude)
        assertEquals(null, Estadisticas.de(Costo(tokensSalida = 300)).claude)
    }

    @Test
    fun unaReunionViejaNoTieneDatos() = runTest {
        val vieja = Reunion(7, "Vieja", reloj.ahora(), Duration.ofMinutes(20), EstadoReunion.LISTA)
        val reuniones = Reuniones(RepositorioEnMemoria(listOf(vieja)), GrabadorFalso(), reloj, transcriptor, resumidor, ColaFalsa())

        val estadisticas = reuniones.estadisticas(vieja.id).first()
        assertEquals(Estadisticas(elevenLabs = null, claude = null), estadisticas)
        assertEquals(null, estadisticas.totalDolares)
    }

    @Test
    fun borrarLaGrabacionNoBorraElCosto() = runTest {
        val reunion = grabada()
        transcriptor.segundosAudio = 1800.0
        reuniones.procesar(reunion.id)

        reuniones.borrarGrabacion(reunion.id)

        assertEquals(null, reuniones.reunion(reunion.id).first()!!.rutaGrabacion)
        assertEquals(30.0, estadisticas(reunion.id).elevenLabs!!.minutos, 0.0)
        assertEquals(2000L, estadisticas(reunion.id).claude!!.tokensEntrada)
    }

    @Test
    fun elTotalEsLaSumaDeLosServiciosRedondeadosACentavos() {
        // ElevenLabs: US$ 0,3648 (se muestra 0,36). Claude: US$ 0,1249 (se muestra 0,12). Sumados sin redondear darían 0,49.
        val estadisticas = Estadisticas.de(Costo(segundosAudio = 6566.0, tokensEntrada = 22_450, tokensSalida = 8_000))

        assertEquals(0.48, estadisticas.totalDolares!!, 1e-9)
    }

    @Test
    fun unaReunionCargadaTieneElMismoCosto() = runTest {
        val cargada = reuniones.cargarYTranscribir(AudioFalso("feria.mp3", duracion = Duration.ofMinutes(45)))
        transcriptor.segundosAudio = 2700.0

        reuniones.procesar(cargada.id)

        assertCosto(minutos = 45.0, dolares = 0.15, estadisticas(cargada.id).elevenLabs)
    }
}
