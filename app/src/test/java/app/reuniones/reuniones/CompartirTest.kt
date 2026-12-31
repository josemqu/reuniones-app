package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

/** El texto del Resumen que se comparte con otras apps. */
class CompartirTest {

    private val zona = ZoneId.of("America/Argentina/Buenos_Aires")

    private val textos = TextosParaCompartir(
        sinTitulo = "Reunión sin título",
        temas = "Temas",
        decisiones = "Decisiones",
        tareas = "Tareas",
        pendientes = "Pendientes",
        parteVacia = { parte -> "No hay $parte en esta Reunión." },
    )

    private fun reunion(titulo: String?) = Reunion(
        id = 1,
        titulo = titulo,
        inicio = Instant.parse("2026-12-18T13:05:00Z"),
        duracion = Duration.ofMinutes(47).plusSeconds(12),
        estado = EstadoReunion.LISTA,
    )

    @Test
    fun elTextoTieneTituloFechaYLasCuatroPartesEnElOrdenDeLaSpecConLosNombres() {
        val resumen = Resumen(
            titulo = "Obra con Hablante 1",
            temas = listOf("Lo que propuso Hablante 2"),
            decisiones = listOf(Punto("Hablante 1 contrata al plomero")),
            tareas = listOf(Tarea("Pedir presupuesto", "Hablante 2", "el viernes"), Tarea("Comprar membrana", null, null)),
            pendientes = listOf(Punto("¿Quién paga la membrana?")),
        )

        val texto = textoParaCompartir(reunion("Obra de Hablante 1"), resumen, textos, mapOf(1 to "Carlos", 2 to "Ana"), zona)

        assertEquals(
            """
            Obra de Carlos
            viernes 18 de diciembre de 2026 · 10:05 · 47:12

            TEMAS
            - Lo que propuso Ana

            DECISIONES
            - Carlos contrata al plomero

            TAREAS
            - Pedir presupuesto (Ana · el viernes)
            - Comprar membrana

            PENDIENTES
            - ¿Quién paga la membrana?
            """.trimIndent(),
            texto,
        )
    }

    @Test
    fun unaParteVaciaDiceQueNoHayNadaYSinTituloDiceReunionSinTitulo() {
        val resumen = Resumen(titulo = "", temas = listOf("La obra"), decisiones = emptyList(), tareas = emptyList(), pendientes = emptyList())

        val texto = textoParaCompartir(reunion(null), resumen, textos, zona = zona)

        assertEquals(
            """
            Reunión sin título
            viernes 18 de diciembre de 2026 · 10:05 · 47:12

            TEMAS
            - La obra

            DECISIONES
            No hay Decisiones en esta Reunión.

            TAREAS
            No hay Tareas en esta Reunión.

            PENDIENTES
            No hay Pendientes en esta Reunión.
            """.trimIndent(),
            texto,
        )
    }

    private val segmentos = listOf(
        Segmento(1, Duration.ofSeconds(3), Duration.ofSeconds(5), "Hola a todos"),
        Segmento(2, Duration.ofSeconds(3732), Duration.ofSeconds(3735), "Hola"),
    )

    @Test
    fun laTranscripcionLlevaElEncabezadoYCadaSegmentoConSuHoraYSuNombre() {
        val texto = transcripcionParaCompartir(reunion("Obra de Hablante 1"), segmentos, "Reunión sin título", mapOf(1 to "Carlos"), zona)

        assertEquals(
            """
            Obra de Carlos
            viernes 18 de diciembre de 2026 · 10:05 · 47:12

            [0:00:03] Carlos: Hola a todos
            [1:02:12] Hablante 2: Hola
            """.trimIndent(),
            texto,
        )
    }

    @Test
    fun laTranscripcionEnElTelefonoSaleSinHablantes() {
        val enElTelefono = reunion(null).copy(forma = FormaDeTranscripcion.EN_EL_TELEFONO)

        val texto = transcripcionParaCompartir(enElTelefono, segmentos.take(1), "Reunión sin título", zona = zona)

        assertEquals(
            """
            Reunión sin título
            viernes 18 de diciembre de 2026 · 10:05 · 47:12

            [0:00:03] Hola a todos
            """.trimIndent(),
            texto,
        )
    }
}
