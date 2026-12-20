package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lo que muestra la Lista: filas con cuentas, Hablantes y Costo; búsqueda; grupos por fecha. */
class ListaTest {

    private val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
    private val transcriptor = TranscriptorFalso()
    private val resumidor = ResumidorFalso()
    private val reuniones = Reuniones(RepositorioEnMemoria(), GrabadorFalso(), reloj, transcriptor, resumidor, ColaFalsa())

    private fun resumenNeutro() {
        resumidor.resumen = Resumen("Titulo", listOf("tema"), listOf("decision"), emptyList(), emptyList())
    }

    private suspend fun procesada(titulo: String? = null): Reunion {
        val reunion = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        reuniones.terminar()
        reuniones.procesar(reunion.id)
        titulo?.let { reuniones.cambiarTitulo(reunion.id, it) }
        return reuniones.reunion(reunion.id).first()!!
    }

    @Test
    fun laFilaCuentaLasPartesDelResumenYMuestraLosHablantesYElCosto() = runTest {
        resumidor.resumen = resumidor.resumen.copy(
            temas = listOf("a", "b"),
            decisiones = listOf("c"),
            tareas = listOf(Tarea("d", null, null), Tarea("e", null, null), Tarea("f", null, null)),
            pendientes = emptyList(),
        )
        transcriptor.segmentos = listOf(
            Segmento(2, Duration.ZERO, Duration.ofSeconds(5), "hola"),
            Segmento(1, Duration.ofSeconds(5), Duration.ofSeconds(9), "chau"),
        )
        val reunion = procesada()
        reuniones.nombrarHablante(reunion.id, 1, "Marta")

        val fila = reuniones.filas().first().single()

        assertEquals(reunion, fila.reunion)
        assertEquals(CuentasDelResumen(temas = 2, decisiones = 1, tareas = 3, pendientes = 0), fila.cuentas)
        assertEquals(listOf(HablanteDeFila(1, "Marta"), HablanteDeFila(2, "Hablante 2")), fila.hablantes)
        assertEquals(reuniones.estadisticas(reunion.id).first().totalDolares, fila.costoDolares)
        assertFalse(fila.sinVoz)
    }

    @Test
    fun unaReunionSinCostoNoTieneCosto() = runTest {
        transcriptor.segundosAudio = null
        resumidor.tokensEntrada = null
        resumidor.tokensSalida = null
        procesada()

        assertNull(reuniones.filas().first().single().costoDolares)
    }

    @Test
    fun conSoloLosDatosDeElevenLabsLaFilaTieneCostoDeElevenLabs() = runTest {
        transcriptor.segundosAudio = 3600.0
        resumidor.tokensEntrada = null
        resumidor.tokensSalida = null
        procesada()

        assertEquals(0.20, reuniones.filas().first().single().costoDolares!!, 1e-9)
    }

    @Test
    fun conSoloLosDatosDeClaudeLaFilaTieneCostoDeClaude() = runTest {
        transcriptor.segundosAudio = null
        resumidor.tokensEntrada = 1_000_000
        resumidor.tokensSalida = 100_000
        procesada()

        assertEquals(3.0, reuniones.filas().first().single().costoDolares!!, 1e-9)
    }

    @Test
    fun elCostoDeLaFilaSumaElevenLabsYClaude() = runTest {
        transcriptor.segundosAudio = 3600.0
        resumidor.tokensEntrada = 1_000_000
        resumidor.tokensSalida = 100_000
        procesada()

        assertEquals(3.20, reuniones.filas().first().single().costoDolares!!, 1e-9)
    }

    @Test
    fun unaReunionListaSinResumenEsSinVoz() = runTest {
        transcriptor.segmentos = emptyList()
        procesada()

        val fila = reuniones.filas().first().single()

        assertTrue(fila.sinVoz)
        assertNull(fila.cuentas)
        assertEquals(emptyList<HablanteDeFila>(), fila.hablantes)
    }

    @Test
    fun lasFilasVanDeLaMasNuevaALaMasVieja() = runTest {
        val vieja = procesada("Vieja")
        reloj.avanzar(Duration.ofDays(1))
        val nueva = procesada("Nueva")

        assertEquals(listOf(nueva.id, vieja.id), reuniones.filas().first().map { it.reunion.id })
    }

    @Test
    fun buscarPorTituloSinMirarMayusculasNiTildes() = runTest {
        resumenNeutro()
        procesada("Presupuesto de la obra")
        procesada("Feria de libros")

        val encontradas = reuniones.filas().first().buscar("OBRA")

        assertEquals(listOf("Presupuesto de la obra"), encontradas.map { it.reunion.titulo })
        assertEquals(1, reuniones.filas().first().buscar("presupuesto").size)
    }

    @Test
    fun buscarPorElTextoDelResumen() = runTest {
        resumenNeutro()
        resumidor.resumen = resumidor.resumen.copy(decisiones = listOf("Se hace el sábado en el salón"))
        procesada("Una")
        resumidor.resumen = resumidor.resumen.copy(decisiones = listOf("Se pospone"), pendientes = listOf("¿Cobramos entrada?"))
        procesada("Otra")

        val filas = reuniones.filas().first()

        assertEquals(listOf("Una"), filas.buscar("salon").map { it.reunion.titulo })
        assertEquals(listOf("Otra"), filas.buscar("entrada").map { it.reunion.titulo })
    }

    @Test
    fun buscarEnBlancoDevuelveTodas() = runTest {
        procesada("Una")
        procesada("Otra")

        assertEquals(2, reuniones.filas().first().buscar("  ").size)
    }

    @Test
    fun buscarConLosNombresDeLosHablantes() = runTest {
        resumidor.resumen = resumidor.resumen.copy(tareas = listOf(Tarea("Pedir mesas", "Hablante 1", null)))
        val reunion = procesada("Una")
        reuniones.nombrarHablante(reunion.id, 1, "Marta")

        assertEquals(1, reuniones.filas().first().buscar("marta").size)
    }

    @Test
    fun agrupaEnHoyEstaSemanaYAntes() = runTest {
        val ahora = Instant.parse("2026-12-18T20:00:00Z")
        val hoy = procesada("Hoy")
        val filas = reuniones.filas().first()

        val grupos = filas.agruparPorFecha(ahora, ZoneOffset.UTC)

        assertEquals(listOf(GrupoDeFecha.HOY), grupos.map { it.grupo })
        assertEquals(listOf(hoy.id), grupos.single().filas.map { it.reunion.id })
    }

    @Test
    fun separaLasReunionesPorDiaEnTresGrupos() = runTest {
        val antes = procesada("Antes") // 18 dic
        reloj.avanzar(Duration.ofDays(8))
        val semana = procesada("Semana") // 26 dic
        reloj.avanzar(Duration.ofDays(3))
        val hoy = procesada("Hoy") // 29 dic
        val ahora = Instant.parse("2026-12-29T23:30:00Z")

        val grupos = reuniones.filas().first().agruparPorFecha(ahora, ZoneOffset.UTC)

        assertEquals(listOf(GrupoDeFecha.HOY, GrupoDeFecha.ESTA_SEMANA, GrupoDeFecha.ANTES), grupos.map { it.grupo })
        assertEquals(listOf(listOf(hoy.id), listOf(semana.id), listOf(antes.id)), grupos.map { g -> g.filas.map { it.reunion.id } })
    }
}
