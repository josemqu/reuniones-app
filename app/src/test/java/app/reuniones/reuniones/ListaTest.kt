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
        resumidor.resumen = Resumen("Titulo", listOf("tema"), listOf(Punto("decision")), emptyList(), emptyList())
    }

    private suspend fun procesada(titulo: String? = null): Reunion {
        val reunion = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        reuniones.terminarYTranscribir()
        reuniones.procesar(reunion.id)
        titulo?.let { reuniones.cambiarTitulo(reunion.id, it) }
        return reuniones.reunion(reunion.id).first()!!
    }

    @Test
    fun laFilaCuentaLasPartesDelResumenYMuestraLosHablantesYElCosto() = runTest {
        resumidor.resumen = resumidor.resumen.copy(
            temas = listOf("a", "b"),
            decisiones = listOf(Punto("c")),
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
        resumidor.resumen = resumidor.resumen.copy(decisiones = listOf(Punto("Se hace el sábado en el salón")))
        procesada("Una")
        resumidor.resumen = resumidor.resumen.copy(decisiones = listOf(Punto("Se pospone")), pendientes = listOf(Punto("¿Cobramos entrada?")))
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
    fun conSoloReunionesDeHoyHayUnSoloGrupo() = runTest {
        val hoy = procesada("Hoy")
        val ahora = Instant.parse("2026-12-18T20:00:00Z")

        val grupos = reuniones.filas().first().agruparPorFecha(ahora, ZoneOffset.UTC)

        assertEquals(listOf(GrupoDeFecha.Hoy), grupos.map { it.grupo })
        assertEquals(listOf(hoy.id), grupos.single().filas.map { it.reunion.id })
    }

    private fun filaDel(dia: String, id: Long): FilaDeLista = FilaDeLista(
        reunion = Reunion(id, null, Instant.parse("${dia}T12:00:00Z"), Duration.ofMinutes(10), EstadoReunion.LISTA),
        cuentas = null,
        hablantes = emptyList(),
        costoDolares = null,
        sinVoz = false,
        textoBuscable = "",
    )

    private fun nombres(grupos: List<GrupoDeFilas>) = grupos.map { it.grupo.nombre }
    private fun ids(grupos: List<GrupoDeFilas>) = grupos.map { g -> g.filas.map { it.reunion.id } }

    @Test
    fun separaEnHoyEstaSemanaEsteMesYUnGrupoPorMes() {
        // Hoy es domingo 20 de diciembre de 2026.
        val ahora = Instant.parse("2026-12-20T15:00:00Z")
        val filas = listOf(
            filaDel("2026-12-20", 1),
            filaDel("2026-12-14", 2), // hace 6 días: todavía es esta semana
            filaDel("2026-12-13", 3), // hace 7 días: este mes
            filaDel("2026-12-01", 4),
            filaDel("2026-11-30", 5),
            filaDel("2026-11-02", 6),
            filaDel("2026-10-15", 7),
            filaDel("2026-01-01", 8),
            filaDel("2025-12-31", 9),
        )

        val grupos = filas.agruparPorFecha(ahora, ZoneOffset.UTC)

        assertEquals(
            listOf("Hoy", "Esta semana", "Este mes", "Noviembre", "Octubre", "Enero", "Diciembre 2025"),
            nombres(grupos),
        )
        assertEquals(listOf(listOf(1L), listOf(2L), listOf(3L, 4L), listOf(5L, 6L), listOf(7L), listOf(8L), listOf(9L)), ids(grupos))
    }

    @Test
    fun alEmpezarElAnoLaSemanaTomaDiasDelAnoAnteriorYLosMesesViejosLlevanAno() {
        // Hoy es 3 de enero de 2027: la semana llega al 28 de diciembre y no queda nada para «Este mes».
        val ahora = Instant.parse("2027-01-03T09:00:00Z")
        val filas = listOf(
            filaDel("2027-01-02", 1),
            filaDel("2026-12-28", 2),
            filaDel("2026-12-27", 3),
            filaDel("2026-11-10", 4),
        )

        val grupos = filas.agruparPorFecha(ahora, ZoneOffset.UTC)

        assertEquals(listOf("Esta semana", "Diciembre 2026", "Noviembre 2026"), nombres(grupos))
        assertEquals(listOf(listOf(1L, 2L), listOf(3L), listOf(4L)), ids(grupos))
    }

    @Test
    fun cadaGrupoTieneUnaClaveDistintaQueNoCambiaEntreAnos() {
        val ahora = Instant.parse("2026-12-20T15:00:00Z")
        val filas = listOf(filaDel("2026-12-20", 1), filaDel("2026-12-18", 2), filaDel("2026-12-02", 3), filaDel("2026-11-02", 4), filaDel("2025-11-02", 5))

        val claves = filas.agruparPorFecha(ahora, ZoneOffset.UTC).map { it.grupo.clave }

        assertEquals(listOf("hoy", "semana", "mes", "2026-11", "2025-11"), claves)
    }
}
