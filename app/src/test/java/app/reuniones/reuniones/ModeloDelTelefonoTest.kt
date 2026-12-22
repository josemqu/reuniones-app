package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Descargador que no baja nada: anota los pedidos y deja que el test cambie su estado. */
class DescargadorFalso : DescargadorDelModelo {
    override val estado = MutableStateFlow<EstadoDeLaDescarga>(EstadoDeLaDescarga.Inactiva)
    var pedidos = 0
    var cancelaciones = 0

    override fun pedir() {
        pedidos++
        estado.value = EstadoDeLaDescarga.EnCurso(0f)
    }

    override fun cancelar() {
        cancelaciones++
        estado.value = EstadoDeLaDescarga.Inactiva
    }
}

/** El modelo de la Transcripción en el teléfono: bajarlo, esperarlo y borrarlo. */
class ModeloDelTelefonoTest {

    private val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
    private val telefono = TranscriptorEnElTelefonoFalso()
    private val modelo = AlmacenDelModeloFalso()
    private val descargador = DescargadorFalso()
    private val cola = ColaFalsa()
    private val repositorio = RepositorioEnMemoria()
    private val reuniones = Reuniones(
        repositorio, GrabadorFalso(), reloj, TranscriptorFalso(), ResumidorFalso(), cola,
        transcriptorEnElTelefono = telefono, almacenDelModelo = modelo, descargador = descargador,
    )

    private suspend fun grabada(): Reunion {
        val reunion = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(60))
        reuniones.terminar()
        return reunion
    }

    private suspend fun reunion(id: Long) = reuniones.reunion(id).first()!!

    @Test
    fun descargarYTranscribirPideLaDescargaYLaReunionEspera() = runTest {
        val reunion = grabada()

        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_EL_TELEFONO)

        assertEquals(1, descargador.pedidos)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, reunion(reunion.id).estado)
    }

    @Test
    fun conElModeloListoNoSePideNingunaDescarga() = runTest {
        modelo.listo = true
        val reunion = grabada()

        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_EL_TELEFONO)

        assertEquals(0, descargador.pedidos)
    }

    @Test
    fun laNubeNoPideElModelo() = runTest {
        val reunion = grabada()

        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_LA_NUBE)

        assertEquals(0, descargador.pedidos)
    }

    @Test
    fun elEstadoDelModeloSigueLaDescarga() = runTest {
        assertEquals(EstadoDelModelo.Falta(modelo.peso), reuniones.estadoDelModelo().first())

        descargador.estado.value = EstadoDeLaDescarga.EnCurso(0.4f)
        assertEquals(EstadoDelModelo.Descargando(0.4f, esperandoWifi = false), reuniones.estadoDelModelo().first())

        descargador.estado.value = EstadoDeLaDescarga.EnCurso(0.4f, esperandoWifi = true)
        assertEquals(EstadoDelModelo.Descargando(0.4f, esperandoWifi = true), reuniones.estadoDelModelo().first())

        modelo.listo = true
        descargador.estado.value = EstadoDeLaDescarga.Inactiva
        assertEquals(EstadoDelModelo.Listo(modelo.peso), reuniones.estadoDelModelo().first())
    }

    @Test
    fun descargarDesdeAjustesPideLaDescargaUnaSolaVez() = runTest {
        reuniones.descargarModelo()
        reuniones.descargarModelo()

        assertEquals(1, descargador.pedidos)
    }

    @Test
    fun descargarConElModeloListoNoHaceNada() = runTest {
        modelo.listo = true

        reuniones.descargarModelo()

        assertEquals(0, descargador.pedidos)
    }

    @Test
    fun mientrasBajaElModeloLaReunionMuestraElAvanceDeLaDescarga() = runTest {
        val reunion = grabada()
        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_EL_TELEFONO)

        descargador.estado.value = EstadoDeLaDescarga.EnCurso(0.25f)

        assertEquals(EstadoDelModelo.Descargando(0.25f, false), reuniones.descargaQueEspera(reunion.id).first())
    }

    @Test
    fun unaReunionEnLaNubeNoMuestraLaDescarga() = runTest {
        val reunion = grabada()
        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_LA_NUBE)
        descargador.estado.value = EstadoDeLaDescarga.EnCurso(0.25f)

        assertNull(reuniones.descargaQueEspera(reunion.id).first())
    }

    @Test
    fun alTerminarLaDescargaLaReunionSeTranscribeSola() = runTest {
        val reunion = grabada()
        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_EL_TELEFONO)
        val programadasAntes = cola.programadas.size

        reuniones.alCambiarLaDescarga(EstadoDeLaDescarga.EnCurso(1f))
        assertEquals(programadasAntes, cola.programadas.size)

        modelo.listo = true
        reuniones.alCambiarLaDescarga(EstadoDeLaDescarga.Inactiva)

        // Se reprograma en lugar de conservar el trabajo en espera: el backoff de la cola podría tardar horas.
        assertEquals(programadasAntes, cola.programadas.size)
        assertEquals(reunion.id, cola.reprogramadas.last())
        reuniones.procesar(reunion.id)
        assertEquals(EstadoReunion.LISTA, reunion(reunion.id).estado)
    }

    @Test
    fun siLaDescargaFallaLaReunionMuestraElErrorConSuCausa() = runTest {
        val reunion = grabada()
        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_EL_TELEFONO)
        descargador.estado.value = EstadoDeLaDescarga.Fallida("Falta espacio: hacen falta 700 MB")

        reuniones.procesar(reunion.id)

        val actual = reunion(reunion.id)
        assertEquals(EstadoReunion.CON_ERROR, actual.estado)
        assertEquals(TipoFallo.FALLO_LA_DESCARGA, actual.error!!.tipo)
        assertEquals("Falta espacio: hacen falta 700 MB", actual.error!!.detalle)
        assertEquals(FormaDeTranscripcion.EN_EL_TELEFONO, actual.forma)
    }

    @Test
    fun unaReunionQueEncuentraLaDescargaFallidaNoBorraLaCausaDeAjustes() = runTest {
        val reunion = grabada()
        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_EL_TELEFONO)
        descargador.estado.value = EstadoDeLaDescarga.Fallida("Falta espacio")

        reuniones.procesar(reunion.id)

        assertEquals(EstadoDelModelo.Falta(modelo.peso, motivo = "Falta espacio"), reuniones.estadoDelModelo().first())
    }

    @Test
    fun reintentarTrasUnaDescargaFallidaPideLaDescargaDeNuevo() = runTest {
        val reunion = grabada()
        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_EL_TELEFONO)
        descargador.estado.value = EstadoDeLaDescarga.Fallida("sin espacio")
        reuniones.procesar(reunion.id)
        val pedidosAntes = descargador.pedidos

        reuniones.reintentar(reunion.id)
        reuniones.procesar(reunion.id)

        assertEquals(pedidosAntes + 1, descargador.pedidos)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, reunion(reunion.id).estado)
    }

    @Test
    fun avisaQueReunionesPierdenElModeloAlBorrarlo() = runTest {
        val esperando = grabada()
        reuniones.transcribir(esperando.id, FormaDeTranscripcion.EN_EL_TELEFONO)
        val enLaNube = grabada()
        reuniones.transcribir(enLaNube.id, FormaDeTranscripcion.EN_LA_NUBE)
        grabada()

        assertEquals(listOf(esperando.id), reuniones.reunionesQueUsanElModelo().map { it.id })
    }

    @Test
    fun borrarElModeloDevuelveLasReunionesQueLoUsabanASinTranscribir() = runTest {
        modelo.listo = true
        val esperando = grabada()
        reuniones.transcribir(esperando.id, FormaDeTranscripcion.EN_EL_TELEFONO)
        val enLaNube = grabada()
        reuniones.transcribir(enLaNube.id, FormaDeTranscripcion.EN_LA_NUBE)

        reuniones.borrarModelo()

        assertFalse(modelo.listo)
        assertEquals(EstadoReunion.SIN_TRANSCRIBIR, reunion(esperando.id).estado)
        assertNull(reunion(esperando.id).forma)
        assertTrue(esperando.id in cola.canceladas)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, reunion(enLaNube.id).estado)
        assertEquals(1, descargador.cancelaciones)
    }

    @Test
    fun borrarElModeloNoToqueUnaReunionYaTranscrita() = runTest {
        modelo.listo = true
        val reunion = grabada()
        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_EL_TELEFONO)
        reuniones.procesar(reunion.id)

        assertTrue(reuniones.reunionesQueUsanElModelo().isEmpty())
        reuniones.borrarModelo()

        assertEquals(EstadoReunion.LISTA, reunion(reunion.id).estado)
        assertEquals(telefono.segmentos, reuniones.transcripcion(reunion.id).first())
    }

    @Test
    fun noBorraElModeloSinQueSeLoPidan() = runTest {
        modelo.listo = true
        val reunion = grabada()
        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_EL_TELEFONO)
        reuniones.procesar(reunion.id)

        reuniones.borrar(reunion.id)

        assertTrue(modelo.listo)
    }

    @Test
    fun siLaDescargaFallaTodasLasReunionesQueEsperabanMuestranElErrorEnseguida() = runTest {
        val primera = grabada()
        val segunda = grabada()
        reuniones.transcribir(primera.id, FormaDeTranscripcion.EN_EL_TELEFONO)
        reuniones.transcribir(segunda.id, FormaDeTranscripcion.EN_EL_TELEFONO)

        reuniones.alCambiarLaDescarga(EstadoDeLaDescarga.Fallida("sin espacio"))

        for (id in listOf(primera.id, segunda.id)) {
            val actual = reunion(id)
            assertEquals(EstadoReunion.CON_ERROR, actual.estado)
            assertEquals(TipoFallo.FALLO_LA_DESCARGA, actual.error!!.tipo)
            assertEquals("sin espacio", actual.error!!.detalle)
            assertTrue(id in cola.canceladas)
        }
    }

    @Test
    fun reintentarDespuesDeQueFalloLaDescargaLaPideDeNuevoYNoVuelveAFallar() = runTest {
        val primera = grabada()
        val segunda = grabada()
        reuniones.transcribir(primera.id, FormaDeTranscripcion.EN_EL_TELEFONO)
        reuniones.transcribir(segunda.id, FormaDeTranscripcion.EN_EL_TELEFONO)
        descargador.estado.value = EstadoDeLaDescarga.Fallida("sin espacio")
        reuniones.alCambiarLaDescarga(descargador.estado.value)
        val pedidosAntes = descargador.pedidos

        reuniones.reintentar(segunda.id)
        reuniones.procesar(segunda.id)

        assertEquals(pedidosAntes + 1, descargador.pedidos)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, reunion(segunda.id).estado)
        assertNull(reunion(segunda.id).error)
    }

    @Test
    fun ajustesMuestraLaCausaDeUnaDescargaFallida() = runTest {
        descargador.estado.value = EstadoDeLaDescarga.Fallida("Falta espacio en el teléfono")

        val estado = reuniones.estadoDelModelo().first()

        assertEquals(EstadoDelModelo.Falta(modelo.peso, motivo = "Falta espacio en el teléfono"), estado)
    }

    @Test
    fun siSeBorraElModeloMientrasSeTranscribeLaReunionQuedaSinTranscribir() = runTest {
        val reunion = grabada()
        modelo.listo = true
        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_EL_TELEFONO)
        telefono.durante = { reuniones.borrarModelo() }

        reuniones.procesar(reunion.id)

        val actual = reunion(reunion.id)
        assertEquals(EstadoReunion.SIN_TRANSCRIBIR, actual.estado)
        assertNull(actual.forma)
        assertNull(reuniones.transcripcion(reunion.id).first())
    }

    @Test
    fun unaTranscripcionVaciaYaNoUsaElModeloAunqueFalteElResumen() = runTest {
        // Una lista vacía es una Transcripción hecha (el audio no tenía voz): el modelo ya cumplió y no hay nada que perder.
        val reunion = grabada()
        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_EL_TELEFONO)
        repositorio.guardarTranscripcion(reunion.id, emptyList())

        assertTrue(reuniones.reunionesQueUsanElModelo().isEmpty())
        reuniones.borrarModelo()

        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, reunion(reunion.id).estado)
        assertEquals(FormaDeTranscripcion.EN_EL_TELEFONO, reunion(reunion.id).forma)
        assertEquals(emptyList<Segmento>(), reuniones.transcripcion(reunion.id).first())
    }

    @Test
    fun transcribirEnElTelefonoNoSeDebeHacerSinServicioEnPrimerPlano() = runTest {
        // Sin servicio en primer plano Android corta el trabajo a los 10 minutos: una Reunión larga no termina nunca.
        val enElTelefono = grabada()
        val enLaNube = grabada()
        reuniones.transcribir(enElTelefono.id, FormaDeTranscripcion.EN_EL_TELEFONO)
        reuniones.transcribir(enLaNube.id, FormaDeTranscripcion.EN_LA_NUBE)

        assertFalse(reuniones.sePuedeProcesarSinPrimerPlano(enElTelefono.id))
        assertTrue(reuniones.sePuedeProcesarSinPrimerPlano(enLaNube.id))
        assertTrue(reuniones.sePuedeProcesarSinPrimerPlano(999))
    }

    @Test
    fun conLaTranscripcionHechaElResumenSiSePuedeHacerSinPrimerPlano() = runTest {
        val reunion = grabada()
        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_EL_TELEFONO)
        repositorio.guardarTranscripcion(reunion.id, telefono.segmentos)

        assertTrue(reuniones.sePuedeProcesarSinPrimerPlano(reunion.id))
    }
}
