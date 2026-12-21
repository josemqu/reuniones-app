package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pedirle a Claude un Resumen nuevo de una Reunión que ya tiene Transcripción. */
class RehacerResumenTest {

    private val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
    private val transcriptor = TranscriptorFalso()
    private val resumidor = ResumidorFalso()
    private val cola = ColaFalsa()
    private val repositorio = RepositorioEnMemoria()
    private val reuniones = Reuniones(repositorio, GrabadorFalso(), reloj, transcriptor, resumidor, cola)

    private val viejas = listOf(Tarea("Pedir mesas", null, null), Tarea("Comprar membrana", null, null))
    private val nuevas = listOf(Tarea("Pedir 20 mesas", "Hablante 1", "el viernes"))

    /** Una Reunión lista, con las [viejas] Tareas en su Resumen. */
    private suspend fun lista(): Reunion {
        resumidor.resumen = resumidor.resumen.copy(titulo = "Título de Claude", tareas = viejas)
        val reunion = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        reuniones.terminarYTranscribir()
        reuniones.procesar(reunion.id)
        // Lo próximo que devuelva Claude es el Resumen nuevo.
        resumidor.resumen = resumidor.resumen.copy(titulo = "Otro título de Claude", tareas = nuevas)
        return reuniones.reunion(reunion.id).first()!!
    }

    private suspend fun resumen(id: Long) = reuniones.resumen(id).first()
    private suspend fun reunion(id: Long) = reuniones.reunion(id).first()!!

    @Test
    fun elAvisoCuentaLasTareasQueElUsuarioMarcoComoHechas() = runTest {
        val reunion = lista()
        reuniones.marcarTarea(reunion.id, 0, viejas[0], hecha = true)

        assertEquals(1, reuniones.avisoDeRehacer(reunion.id)!!.tareasHechas)
    }

    @Test
    fun elAvisoSinTareasHechasNoPierdeNada() = runTest {
        val reunion = lista()

        assertEquals(0, reuniones.avisoDeRehacer(reunion.id)!!.tareasHechas)
    }

    @Test
    fun elAvisoEstimaElCostoConLoQueUsoClaudeAntes() = runTest {
        val reunion = lista()

        // 2.000 tokens de entrada a US$ 2 el millón y 500 de salida a US$ 10 el millón.
        assertEquals(0.009, reuniones.avisoDeRehacer(reunion.id)!!.dolares!!, 1e-9)
    }

    @Test
    fun elAvisoEstimaElCostoDelResumenAnteriorYNoDeTodosLosIntentos() = runTest {
        val reunion = lista()
        resumidor.tokensEntrada = 3_000
        resumidor.tokensSalida = 800
        reuniones.rehacerResumen(reunion.id)
        reuniones.procesar(reunion.id)

        // El último Resumen costó 3.000 de entrada y 800 de salida: 0,006 + 0,008. No los 5.000 y 1.300 de los dos intentos juntos.
        assertEquals(0.014, reuniones.avisoDeRehacer(reunion.id)!!.dolares!!, 1e-9)
    }

    @Test
    fun unIntentoFallidoNoCambiaLaEstimacionDelResumenAnterior() = runTest {
        val reunion = lista()
        resumidor.falla = TipoFallo.RECHAZADO
        resumidor.costoAlFallar = Costo(tokensEntrada = 300, tokensSalida = 0)
        reuniones.rehacerResumen(reunion.id)
        reuniones.procesar(reunion.id)

        assertEquals(0.009, reuniones.avisoDeRehacer(reunion.id)!!.dolares!!, 1e-9)
    }

    @Test
    fun conLaTranscripcionSePuedeRehacerAunqueElResumenHayaFallado() = runTest {
        resumidor.falla = TipoFallo.RECHAZADO
        val reunion = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        reuniones.terminarYTranscribir()
        reuniones.procesar(reunion.id)
        assertEquals(EstadoReunion.CON_ERROR, reunion(reunion.id).estado)
        assertNull(resumen(reunion.id))

        val aviso = reuniones.avisoDeRehacer(reunion.id)!!
        assertEquals(0, aviso.tareasHechas)
        assertNull(aviso.dolares)

        resumidor.falla = null
        reuniones.rehacerResumen(reunion.id)
        assertEquals(listOf(reunion.id), cola.reprogramadas)
        reuniones.procesar(reunion.id)

        assertEquals(EstadoReunion.LISTA, reunion(reunion.id).estado)
        assertNotNull(resumen(reunion.id))
    }

    @Test
    fun elAvisoNoEstimaSiNoHayDatosDeClaude() = runTest {
        resumidor.tokensEntrada = null
        resumidor.tokensSalida = null
        val reunion = lista()

        assertNull(reuniones.avisoDeRehacer(reunion.id)!!.dolares)
    }

    @Test
    fun noSeOfreceSinTranscripcionNiSinResumen() = runTest {
        val sinProcesar = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        reuniones.terminarYTranscribir()
        assertNull(reuniones.avisoDeRehacer(sinProcesar.id))

        reuniones.rehacerResumen(sinProcesar.id)

        assertTrue(cola.reprogramadas.isEmpty())
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, reunion(sinProcesar.id).estado)
    }

    @Test
    fun rehacerPideUnResumenNuevoConLaMismaTranscripcionSinLaGrabacion() = runTest {
        val reunion = lista()
        reuniones.borrarGrabacion(reunion.id)
        val transcripciones = transcriptor.transcritas.size

        reuniones.rehacerResumen(reunion.id)
        assertEquals(listOf(reunion.id), cola.reprogramadas)
        reuniones.procesar(reunion.id)

        assertEquals(2, resumidor.resumidas.size)
        assertEquals(resumidor.resumidas[0], resumidor.resumidas[1])
        assertEquals(transcripciones, transcriptor.transcritas.size)
        assertEquals(nuevas, resumen(reunion.id)!!.tareas)
        assertEquals(EstadoReunion.LISTA, reunion(reunion.id).estado)
    }

    @Test
    fun mientrasClaudeEscribeSeVeElResumenViejoYLasTareasAbiertasSiguenConLasViejas() = runTest {
        val reunion = lista()
        var durante: Triple<EstadoReunion, Boolean, List<String>>? = null
        resumidor.durante = {
            durante = Triple(
                reunion(reunion.id).estado,
                reunion(reunion.id).rehaceElResumen(resumen(reunion.id)),
                reuniones.tareasAbiertas().first().map { it.tarea.descripcion },
            )
        }

        reuniones.rehacerResumen(reunion.id)
        assertTrue(reunion(reunion.id).rehaceElResumen(resumen(reunion.id)))
        assertEquals(viejas, resumen(reunion.id)!!.tareas)
        reuniones.procesar(reunion.id)

        assertEquals(Triple(EstadoReunion.RESUMIENDO, true, listOf("Pedir mesas", "Comprar membrana")), durante)
        assertFalse(reunion(reunion.id).rehaceElResumen(resumen(reunion.id)))
    }

    @Test
    fun elResumenNuevoPierdeLasMarcasDeHecha() = runTest {
        val reunion = lista()
        reuniones.marcarTarea(reunion.id, 0, viejas[0], hecha = true)

        reuniones.rehacerResumen(reunion.id)
        reuniones.procesar(reunion.id)

        assertTrue(resumen(reunion.id)!!.tareas.none { it.hecha })
        assertEquals(listOf("Pedir 20 mesas"), reuniones.tareasAbiertas().first().map { it.tarea.descripcion })
    }

    @Test
    fun elTituloQueCambioElUsuarioSeConserva() = runTest {
        val reunion = lista()
        reuniones.cambiarTitulo(reunion.id, "Feria de libros")

        reuniones.rehacerResumen(reunion.id)
        reuniones.procesar(reunion.id)

        assertEquals("Feria de libros", reunion(reunion.id).titulo)
    }

    @Test
    fun elTituloQueSugirioClaudeSeCambiaPorElNuevo() = runTest {
        val reunion = lista()
        assertEquals("Título de Claude", reunion.titulo)

        reuniones.rehacerResumen(reunion.id)
        reuniones.procesar(reunion.id)

        assertEquals("Otro título de Claude", reunion(reunion.id).titulo)
    }

    @Test
    fun siClaudeFallaQuedaElResumenViejoConErrorYReintentarLoRehace() = runTest {
        val reunion = lista()
        reuniones.marcarTarea(reunion.id, 0, viejas[0], hecha = true)
        resumidor.falla = TipoFallo.RECHAZADO

        reuniones.rehacerResumen(reunion.id)
        assertEquals(ResultadoProcesamiento.TERMINADO, reuniones.procesar(reunion.id))

        assertEquals(EstadoReunion.CON_ERROR, reunion(reunion.id).estado)
        assertEquals(PasoProcesamiento.RESUMIR, reunion(reunion.id).error?.paso)
        assertEquals(listOf(true, false), resumen(reunion.id)!!.tareas.map { it.hecha })
        assertEquals(viejas.map { it.descripcion }, resumen(reunion.id)!!.tareas.map { it.descripcion })

        resumidor.falla = null
        reuniones.reintentar(reunion.id)
        reuniones.procesar(reunion.id)

        assertEquals(nuevas, resumen(reunion.id)!!.tareas)
        assertEquals(EstadoReunion.LISTA, reunion(reunion.id).estado)
    }

    @Test
    fun sinInternetEsperaYSeReintentaSolo() = runTest {
        val reunion = lista()
        resumidor.falla = TipoFallo.SIN_CONEXION

        reuniones.rehacerResumen(reunion.id)
        assertEquals(ResultadoProcesamiento.REINTENTAR_MAS_TARDE, reuniones.procesar(reunion.id))

        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, reunion(reunion.id).estado)
        assertEquals(viejas, resumen(reunion.id)!!.tareas)
        assertTrue(reunion(reunion.id).rehaceElResumen(resumen(reunion.id)))

        resumidor.falla = null
        assertEquals(ResultadoProcesamiento.TERMINADO, reuniones.procesar(reunion.id))
        assertEquals(nuevas, resumen(reunion.id)!!.tareas)
    }

    @Test
    fun elCostoSumaElIntentoNuevo() = runTest {
        val reunion = lista()

        reuniones.rehacerResumen(reunion.id)
        reuniones.procesar(reunion.id)

        val costo = repositorio.costo(reunion.id)!!
        assertEquals(4_000L, costo.tokensEntrada)
        assertEquals(1_000L, costo.tokensSalida)
        assertEquals(600.0, costo.segundosAudio!!, 0.0)
    }

    @Test
    fun unIntentoFallidoQueClaudeCobroTambienSuma() = runTest {
        val reunion = lista()
        resumidor.falla = TipoFallo.RECHAZADO
        resumidor.costoAlFallar = Costo(tokensEntrada = 300, tokensSalida = 0)

        reuniones.rehacerResumen(reunion.id)
        reuniones.procesar(reunion.id)

        assertEquals(2_300L, repositorio.costo(reunion.id)!!.tokensEntrada)
    }

    @Test
    fun pedirloDosVecesSeguidasNoLoRehaceDosVeces() = runTest {
        val reunion = lista()

        reuniones.rehacerResumen(reunion.id)
        reuniones.rehacerResumen(reunion.id)

        assertEquals(listOf(reunion.id), cola.reprogramadas)
        assertNotNull(resumen(reunion.id))
    }
}
