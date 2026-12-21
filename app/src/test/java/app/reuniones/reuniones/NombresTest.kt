package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cambiar el título de una Reunión y ponerle nombre a sus Hablantes. */
class NombresTest {

    private val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
    private val grabador = GrabadorFalso()
    private val transcriptor = TranscriptorFalso()
    private val resumidor = ResumidorFalso()
    private val cola = ColaFalsa()
    private val reuniones = Reuniones(RepositorioEnMemoria(), grabador, reloj, transcriptor, resumidor, cola)

    private suspend fun lista(): Reunion {
        val reunion = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        reuniones.terminar()
        reuniones.procesar(reunion.id)
        return reunion
    }

    @Test
    fun cambiarElTituloReemplazaElQueSugirioElResumen() = runTest {
        val reunion = lista()

        reuniones.cambiarTitulo(reunion.id, "  Obra de la calle Paz  ")

        assertEquals("Obra de la calle Paz", reuniones.reunion(reunion.id).first()!!.titulo)
    }

    @Test
    fun unTituloEnBlancoDejaLaReunionSinTitulo() = runTest {
        val reunion = lista()

        reuniones.cambiarTitulo(reunion.id, "   ")

        assertNull(reuniones.reunion(reunion.id).first()!!.titulo)
    }

    @Test
    fun ponerleNombreAUnHablanteNoReescribeLaTranscripcion() = runTest {
        transcriptor.segmentos = listOf(
            Segmento(1, Duration.ZERO, Duration.ofSeconds(4), "Bueno, arranquemos."),
            Segmento(2, Duration.ofSeconds(4), Duration.ofSeconds(9), "¿Y la membrana quién la paga?"),
        )
        val reunion = lista()

        reuniones.nombrarHablante(reunion.id, 2, " Carlos ")

        assertEquals(mapOf(2 to "Carlos"), reuniones.nombresHablantes(reunion.id).first())
        assertEquals(transcriptor.segmentos, reuniones.transcripcion(reunion.id).first())
    }

    @Test
    fun cambiarleElNombreAUnHablanteReemplazaElAnterior() = runTest {
        val reunion = lista()
        reuniones.nombrarHablante(reunion.id, 1, "Carlos")

        reuniones.nombrarHablante(reunion.id, 1, "Carla")

        assertEquals(mapOf(1 to "Carla"), reuniones.nombresHablantes(reunion.id).first())
    }

    @Test
    fun unNombreEnBlancoVuelveAHablanteConNumero() = runTest {
        val reunion = lista()
        reuniones.nombrarHablante(reunion.id, 1, "Carlos")

        reuniones.nombrarHablante(reunion.id, 1, "  ")

        assertEquals(emptyMap<Int, String>(), reuniones.nombresHablantes(reunion.id).first())
    }

    @Test
    fun borrarLaReunionBorraLosNombresDeSusHablantes() = runTest {
        val reunion = lista()
        reuniones.nombrarHablante(reunion.id, 1, "Carlos")

        reuniones.borrar(reunion.id)

        assertTrue(reuniones.nombresHablantes(reunion.id).first().isEmpty())
    }

    @Test
    fun losNombresSeAplicanAlTextoSinConfundirHablante1ConHablante10() {
        val nombres = mapOf(1 to "Carlos", 10 to "Ana")

        val texto = conNombres("Hablante 1 le pasa el plano a Hablante 10. Hablante 2 no opina.", nombres)

        assertEquals("Carlos le pasa el plano a Ana. Hablante 2 no opina.", texto)
    }

    @Test
    fun unHablanteSinNombreSigueComoHablanteConNumero() {
        assertEquals("Hablante 10 y Carlos", conNombres("Hablante 10 y Hablante 1", mapOf(1 to "Carlos")))
    }

    @Test
    fun losNombresSeVenEnElResumenYEnElResponsableDeLasTareas() {
        val resumen = Resumen(
            titulo = "Hablante 1 presenta la obra",
            temas = listOf("Lo que propuso Hablante 2"),
            decisiones = listOf("Hablante 1 contrata al plomero"),
            tareas = listOf(Tarea("Pedir presupuesto", "Hablante 2", "el viernes"), Tarea("Comprar membrana", null, null)),
            pendientes = listOf("¿Hablante 12 viene el lunes?"),
        )

        val conNombres = resumen.conNombres(mapOf(1 to "Carlos", 2 to "Ana"))

        assertEquals(
            Resumen(
                titulo = "Carlos presenta la obra",
                temas = listOf("Lo que propuso Ana"),
                decisiones = listOf("Carlos contrata al plomero"),
                tareas = listOf(Tarea("Pedir presupuesto", "Ana", "el viernes"), Tarea("Comprar membrana", null, null)),
                pendientes = listOf("¿Hablante 12 viene el lunes?"),
            ),
            conNombres,
        )
    }

    @Test
    fun laTranscripcionComoTextoUsaLosNombres() {
        val segmentos = listOf(
            Segmento(1, Duration.ZERO, Duration.ofSeconds(4), "Bueno, arranquemos."),
            Segmento(2, Duration.ofSeconds(65), Duration.ofSeconds(70), "Dale."),
        )

        val texto = textoTranscripcion(segmentos, mapOf(2 to "Ana"))

        assertEquals("[0:00:00] Hablante 1: Bueno, arranquemos.\n[0:01:05] Ana: Dale.", texto)
    }

    @Test
    fun alResumidorLeLlegaLaTranscripcionSinNombres() = runTest {
        val reunion = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        reuniones.terminar()
        reuniones.nombrarHablante(reunion.id, 1, "Carlos")

        reuniones.procesar(reunion.id)

        assertEquals(listOf("[0:00:00] Hablante 1: Bueno, arranquemos."), resumidor.resumidas)
    }

    @Test
    fun renombrarUnHablanteConNombreCambiaElNombreEnTodaLaReunion() = runTest {
        resumidor.resumen = resumidor.resumen.copy(tareas = listOf(Tarea("Pedir presupuesto", "Hablante 1", null)))
        val reunion = lista()
        reuniones.nombrarHablante(reunion.id, 1, "Carlos")

        reuniones.nombrarHablante(reunion.id, 1, "Carlos Pérez")

        assertEquals(mapOf(1 to "Carlos Pérez"), reuniones.nombresHablantes(reunion.id).first())
        assertEquals(listOf("Carlos Pérez"), reuniones.filas().first().single().hablantes.map { it.nombre })
        assertEquals("Carlos Pérez", reuniones.tareasAbiertas().first().single().conNombres.responsable)
        assertEquals(listOf("Carlos Pérez"), reuniones.estadisticas(reunion.id).first().hablantes.map { it.nombre })
    }

    @Test
    fun borrarElNombreDeUnHablanteLoVuelveAHablanteConNumeroEnTodaLaReunion() = runTest {
        resumidor.resumen = resumidor.resumen.copy(tareas = listOf(Tarea("Pedir presupuesto", "Hablante 1", null)))
        val reunion = lista()
        reuniones.nombrarHablante(reunion.id, 1, "Carlos")

        reuniones.nombrarHablante(reunion.id, 1, "")

        assertEquals(listOf("Hablante 1"), reuniones.filas().first().single().hablantes.map { it.nombre })
        assertEquals("Hablante 1", reuniones.tareasAbiertas().first().single().conNombres.responsable)
        assertEquals(listOf("Hablante 1"), reuniones.estadisticas(reunion.id).first().hablantes.map { it.nombre })
    }

    @Test
    fun losNombresSonDeCadaReunion() = runTest {
        val primera = lista()
        val segunda = lista()

        reuniones.nombrarHablante(primera.id, 1, "Carlos")

        assertEquals(emptyMap<Int, String>(), reuniones.nombresHablantes(segunda.id).first())
    }
}
