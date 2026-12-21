package app.reuniones.reuniones

import app.reuniones.servicios.puntosAJson
import app.reuniones.servicios.puntosDesdeJson
import app.reuniones.servicios.tareasAJson
import app.reuniones.servicios.tareasDesdeJson
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** La Mención de una Tarea, una Decisión o un Pendiente: de la hora que marca Claude al lugar de la Grabación. */
class MencionTest {

    private fun segmento(desdeMs: Long, hablante: Int = 1) =
        Segmento(hablante, Duration.ofMillis(desdeMs), Duration.ofMillis(desdeMs + 2_000), "texto")

    private val segmentos = listOf(segmento(0), segmento(65_400, 2), segmento(65_900, 1), segmento(3_725_000))

    private fun resumen(hora: String?) = Resumen(
        titulo = "T",
        temas = emptyList(),
        decisiones = listOf(Punto("d", Mencion.desdeHora(hora))),
        tareas = listOf(Tarea("t", null, null, mencion = Mencion.desdeHora(hora))),
        pendientes = listOf(Punto("p", Mencion.desdeHora(hora))),
    )

    @Test
    fun laHoraDeUnaLineaDeLaTranscripcionEsUnaMencion() {
        assertEquals(Mencion(Duration.ofSeconds(725)), Mencion.desdeHora("[0:12:05]"))
        assertEquals(Mencion(Duration.ofSeconds(3_725)), Mencion.desdeHora("1:02:05"))
    }

    @Test
    fun algoQueNoEsUnaHoraNoEsUnaMencion() {
        assertNull(Mencion.desdeHora(null))
        assertNull(Mencion.desdeHora("al principio"))
        assertNull(Mencion.desdeHora(""))
    }

    @Test
    fun laMencionVaALSegmentoQueEmpiezaEnEseSegundo() {
        val con = resumen("[0:00:00]").conMencionesEn(segmentos)

        assertEquals(Mencion(Duration.ZERO), con.decisiones.single().mencion)
        assertEquals(Mencion(Duration.ZERO), con.tareas.single().mencion)
        assertEquals(Mencion(Duration.ZERO), con.pendientes.single().mencion)
    }

    @Test
    fun conVariosSegmentosEnElMismoSegundoGanaElPrimero() {
        val con = resumen("[0:01:05]").conMencionesEn(segmentos)

        assertEquals(Mencion(Duration.ofMillis(65_400)), con.decisiones.single().mencion)
    }

    @Test
    fun unaHoraQueNoEmpiezaNingunSegmentoDejaLaParteSinMencion() {
        val con = resumen("[0:07:00]").conMencionesEn(segmentos)

        assertNull(con.decisiones.single().mencion)
        assertNull(con.tareas.single().mencion)
        assertNull(con.pendientes.single().mencion)
        assertEquals("d", con.decisiones.single().texto)
    }

    @Test
    fun sinHoraLaParteQuedaSinMencion() {
        val con = resumen(null).conMencionesEn(segmentos)

        assertNull(con.decisiones.single().mencion)
    }

    @Test
    fun elAudioEmpiezaTresSegundosAntesDelSegmento() {
        assertEquals(Duration.ofSeconds(62), Mencion(Duration.ofSeconds(65)).inicioAudio)
    }

    @Test
    fun elAudioNuncaEmpiezaAntesDeCero() {
        assertEquals(Duration.ZERO, Mencion(Duration.ofSeconds(2)).inicioAudio)
        assertEquals(Duration.ZERO, Mencion(Duration.ZERO).inicioAudio)
    }

    @Test
    fun unResumenViejoSeLeeSinMenciones() {
        val decisiones = puntosDesdeJson(Json.parseToJsonElement("""["Se compra la membrana"]"""))
        val tareas = tareasDesdeJson(
            Json.parseToJsonElement("""[{"descripcion":"Pedir mesas","responsable":"Hablante 1","fecha":null}]"""),
        )

        assertEquals(listOf(Punto("Se compra la membrana", null)), decisiones)
        assertEquals(listOf(Tarea("Pedir mesas", "Hablante 1", null, mencion = null)), tareas)
    }

    @Test
    fun lasMencionesGuardadasSeLeenIgual() {
        val puntos = listOf(Punto("a", Mencion(Duration.ofMillis(65_400))), Punto("b", null))
        val tareas = listOf(Tarea("t", "Hablante 2", "el lunes", mencion = Mencion(Duration.ofSeconds(9))))

        assertEquals(puntos, puntosDesdeJson(puntosAJson(puntos)))
        assertEquals(tareas, tareasDesdeJson(tareasAJson(tareas)))
    }

    @Test
    fun alProcesarElResumenGuardaLasMencionesDeLosSegmentosQueExisten() = runTest {
        val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
        val transcriptor = TranscriptorFalso()
        val resumidor = ResumidorFalso()
        val reuniones = Reuniones(RepositorioEnMemoria(), GrabadorFalso(), reloj, transcriptor, resumidor, ColaFalsa())
        val reunion = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        reuniones.terminarYTranscribir()
        transcriptor.segmentos = listOf(segmento(0), segmento(65_400, 2))
        resumidor.resumen = resumen(null).copy(
            decisiones = listOf(Punto("d", Mencion.desdeHora("[0:01:05]")), Punto("e", Mencion.desdeHora("[0:09:00]"))),
        )

        reuniones.procesar(reunion.id)

        val guardado = reuniones.resumen(reunion.id).first()!!
        assertEquals(listOf(Mencion(Duration.ofMillis(65_400)), null), guardado.decisiones.map { it.mencion })
    }
}
