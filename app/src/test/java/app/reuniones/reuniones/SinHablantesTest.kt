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

/** Una Transcripción en el teléfono no tiene Hablantes: el Resumen no inventa responsables y el Costo no suma la Transcripción. */
class SinHablantesTest {

    private val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
    private val resumidor = ResumidorFalso()
    private val modelo = AlmacenDelModeloFalso().apply { listo = true }
    private val repositorio = RepositorioEnMemoria()
    private val reuniones = Reuniones(
        repositorio, GrabadorFalso(), reloj, TranscriptorFalso(), resumidor, ColaFalsa(),
        transcriptorEnElTelefono = TranscriptorEnElTelefonoFalso(), almacenDelModelo = modelo,
    )

    private suspend fun procesada(forma: FormaDeTranscripcion, duracion: Duration = Duration.ofMinutes(30)): Reunion {
        val reunion = reuniones.iniciar()
        reloj.avanzar(duracion)
        reuniones.terminar()
        reuniones.transcribir(reunion.id, forma)
        reuniones.procesar(reunion.id)
        return reuniones.reunion(reunion.id).first()!!
    }

    @Test
    fun elResumenDeUnaTranscripcionEnElTelefonoRecibeLaVarianteSinHablantes() = runTest {
        procesada(FormaDeTranscripcion.EN_EL_TELEFONO)

        assertEquals(listOf(false), resumidor.conHablantes)
        assertFalse(resumidor.resumidas.single().contains("Hablante"))
        assertTrue(resumidor.resumidas.single().contains("[0:00:00] Bueno, arranquemos."))
    }

    @Test
    fun elResumenDeUnaTranscripcionEnLaNubeRecibeLaVarianteConHablantes() = runTest {
        procesada(FormaDeTranscripcion.EN_LA_NUBE)

        assertEquals(listOf(true), resumidor.conHablantes)
        assertTrue(resumidor.resumidas.single().contains("Hablante 1:"))
    }

    @Test
    fun elCostoDeUnaReunionEnElTelefonoMuestraLosMinutosSinDolaresYSumaSoloElResumen() = runTest {
        val reunion = procesada(FormaDeTranscripcion.EN_EL_TELEFONO, Duration.ofMinutes(30))

        val estadisticas = reuniones.estadisticas(reunion.id).first()

        assertEquals(30.0, estadisticas.minutosEnElTelefono!!, 0.001)
        assertNull(estadisticas.elevenLabs)
        // 2.000 tokens de entrada y 500 de salida de Claude: US$ 0,004 + US$ 0,005, a centavos.
        assertEquals(0.01, estadisticas.totalDolares!!, 0.0001)
        assertEquals(estadisticas.claude!!.dolares, estadisticas.totalDolares!!, 0.01)
    }

    @Test
    fun laTranscripcionEnElTelefonoNoSumaSegundosDeAudioAlCosto() = runTest {
        val reunion = procesada(FormaDeTranscripcion.EN_EL_TELEFONO)

        assertNull(repositorio.costo(reunion.id)!!.segundosAudio)
    }

    @Test
    fun unaReunionEnElTelefonoNoMuestraTiempoPorHablante() = runTest {
        val reunion = procesada(FormaDeTranscripcion.EN_EL_TELEFONO)

        val estadisticas = reuniones.estadisticas(reunion.id).first()

        assertFalse(estadisticas.conHablantes)
        assertTrue(estadisticas.hablantes.isEmpty())
    }

    @Test
    fun unaReunionEnLaNubeSigueMostrandoElevenLabsYHablantes() = runTest {
        val reunion = procesada(FormaDeTranscripcion.EN_LA_NUBE)

        val estadisticas = reuniones.estadisticas(reunion.id).first()

        assertNull(estadisticas.minutosEnElTelefono)
        assertTrue(estadisticas.conHablantes)
        assertTrue(estadisticas.hablantes.isNotEmpty())
        assertTrue(estadisticas.elevenLabs != null)
    }

    @Test
    fun lasEstadisticasGlobalesNoCambianConUnaReunionEnElTelefono() = runTest {
        procesada(FormaDeTranscripcion.EN_EL_TELEFONO)

        val globales = reuniones.estadisticasGlobales().first()

        assertNull(globales.elevenLabs)
        assertEquals(0, globales.reunionesSinDatos)
    }
}
