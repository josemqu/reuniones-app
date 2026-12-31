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
        reuniones.terminarYTranscribir()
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
            decisiones = listOf(Punto("Hablante 1 contrata al plomero")),
            tareas = listOf(Tarea("Pedir presupuesto", "Hablante 2", "el viernes"), Tarea("Comprar membrana", null, null)),
            pendientes = listOf(Punto("¿Hablante 12 viene el lunes?")),
        )

        val conNombres = resumen.conNombres(mapOf(1 to "Carlos", 2 to "Ana"))

        assertEquals(
            Resumen(
                titulo = "Carlos presenta la obra",
                temas = listOf("Lo que propuso Ana"),
                decisiones = listOf(Punto("Carlos contrata al plomero")),
                tareas = listOf(Tarea("Pedir presupuesto", "Ana", "el viernes"), Tarea("Comprar membrana", null, null)),
                pendientes = listOf(Punto("¿Hablante 12 viene el lunes?")),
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
        reuniones.terminarYTranscribir()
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

    private val tresVoces = listOf(
        Segmento(1, Duration.ZERO, Duration.ofSeconds(10), "Bueno, arranquemos."),
        Segmento(2, Duration.ofSeconds(10), Duration.ofSeconds(20), "¿Y la membrana?"),
        Segmento(3, Duration.ofSeconds(20), Duration.ofSeconds(50), "La paga el consorcio."),
    )

    @Test
    fun dosHablantesConElMismoNombreSonUnaSolaPersonaYGuardanSuNumero() = runTest {
        transcriptor.segmentos = tresVoces
        val reunion = lista()
        reuniones.nombrarHablante(reunion.id, 1, "Ana")

        reuniones.nombrarHablante(reunion.id, 3, "  ana ")

        val nombres = reuniones.nombresHablantes(reunion.id).first()
        assertEquals(mapOf(1 to "Ana", 3 to "Ana"), nombres)
        assertEquals(tresVoces, reuniones.transcripcion(reunion.id).first())
        assertEquals(listOf("Ana", "Hablante 2"), cabeceraTranscripcion(tresVoces, nombres)!!.hablantes)
        assertEquals(listOf(Persona(1, "Ana", listOf(1, 3)), Persona(2, "Hablante 2", listOf(2))), personasDe(tresVoces, nombres))
        val tiempos = reuniones.estadisticas(reunion.id).first().hablantes
        assertEquals(listOf("Ana", "Hablante 2"), tiempos.map { it.nombre })
        assertEquals(80.0, tiempos.first().porcentaje, 0.01)
        assertEquals(listOf(1, 2), reuniones.filas().first().single().hablantes.map { it.numero })
    }

    @Test
    fun cambiarElNombreEnTodasSusVocesCambiaLaPersonaEntera() = runTest {
        transcriptor.segmentos = tresVoces
        val reunion = lista()
        reuniones.nombrarHablante(reunion.id, 1, "Ana")
        reuniones.nombrarHablante(reunion.id, 3, "Ana")

        reuniones.nombrarHablante(reunion.id, 3, "Ana María", todasSusVoces = true)

        assertEquals(mapOf(1 to "Ana María", 3 to "Ana María"), reuniones.nombresHablantes(reunion.id).first())
    }

    @Test
    fun cambiarElNombreSoloEnUnaVozLaSeparaDeLaPersona() = runTest {
        transcriptor.segmentos = tresVoces
        val reunion = lista()
        reuniones.nombrarHablante(reunion.id, 1, "Ana")
        reuniones.nombrarHablante(reunion.id, 3, "Ana")

        reuniones.nombrarHablante(reunion.id, 3, "Beto")

        assertEquals(mapOf(1 to "Ana", 3 to "Beto"), reuniones.nombresHablantes(reunion.id).first())
    }

    @Test
    fun corregirMayusculasEnTodasSusVocesUsaLoQueSeEscribio() = runTest {
        transcriptor.segmentos = tresVoces
        val reunion = lista()
        reuniones.nombrarHablante(reunion.id, 1, "ana")
        reuniones.nombrarHablante(reunion.id, 3, "ana")

        reuniones.nombrarHablante(reunion.id, 1, "Ana", todasSusVoces = true)

        assertEquals(mapOf(1 to "Ana", 3 to "Ana"), reuniones.nombresHablantes(reunion.id).first())
    }

    @Test
    fun losNombresParaElegirTraenPrimeroLosDeEstaReunionSinRepetir() = runTest {
        transcriptor.segmentos = tresVoces
        val vieja = lista()
        val nueva = lista()
        reuniones.nombrarHablante(vieja.id, 1, "Carlos")
        reuniones.nombrarHablante(vieja.id, 2, "ana")
        reuniones.nombrarHablante(nueva.id, 2, "Beto")
        reuniones.nombrarHablante(nueva.id, 3, "Ana")

        assertEquals(listOf("Beto", "Ana", "Carlos"), reuniones.nombresParaElegir(nueva.id).first())
    }

    @Test
    fun losNombresParaElegirTraenAlFinalLosDeLasConversacionesSinRepetir() = runTest {
        val conConversaciones = Reuniones(
            RepositorioEnMemoria(), grabador, reloj, transcriptor, resumidor, cola,
            nombresDeConversaciones = kotlinx.coroutines.flow.flowOf(listOf("Dani", "ana")),
        )
        transcriptor.segmentos = tresVoces
        val reunion = conConversaciones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        conConversaciones.terminarYTranscribir()
        conConversaciones.procesar(reunion.id)
        conConversaciones.nombrarHablante(reunion.id, 1, "Ana")

        assertEquals(listOf("Ana", "Dani"), conConversaciones.nombresParaElegir(reunion.id).first())
        assertEquals(listOf("Ana"), conConversaciones.nombresUsados().first())
    }
}
