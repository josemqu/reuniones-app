package app.reuniones.conversaciones

import app.reuniones.reuniones.AlmacenDeFormaEnMemoria
import app.reuniones.reuniones.AlmacenDelModeloFalso
import app.reuniones.reuniones.ColaFalsa
import app.reuniones.reuniones.Configuracion
import app.reuniones.reuniones.DescargadorDelModelo
import app.reuniones.reuniones.EstadoDeClave
import app.reuniones.reuniones.EstadoDeLaDescarga
import app.reuniones.reuniones.EstadoDelModelo
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.FormaDeTranscripcion.EN_EL_TELEFONO
import app.reuniones.reuniones.FormaDeTranscripcion.EN_LA_NUBE
import app.reuniones.reuniones.PasoProcesamiento
import app.reuniones.reuniones.Precios
import app.reuniones.reuniones.RelojFalso
import app.reuniones.reuniones.ResultadoProcesamiento
import app.reuniones.reuniones.TipoFallo
import app.reuniones.reuniones.TranscriptorEnElTelefonoFalso
import app.reuniones.reuniones.TranscriptorFalso
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Crear una Conversación sin el Modelo o sin una clave: espera, avisa y sigue sola. Por la interfaz pública de [Conversaciones]. */
@OptIn(ExperimentalCoroutinesApi::class)
class ModeloEnConversacionesTest {
    private class DescargadorFalso : DescargadorDelModelo {
        override val estado = MutableStateFlow<EstadoDeLaDescarga>(EstadoDeLaDescarga.Inactiva)
        var pedidas = 0
        override fun pedir() {
            pedidas++
            estado.value = EstadoDeLaDescarga.EnCurso(0f)
        }
        override fun cancelar() { estado.value = EstadoDeLaDescarga.Inactiva }
    }

    private val repositorio = RepositorioDeConversacionesEnMemoria()
    private val cola = ColaFalsa()
    private val nube = TranscriptorFalso().apply { segundosAudio = 30.0 }
    private val telefono = TranscriptorEnElTelefonoFalso()
    private val modelo = AlmacenDelModeloFalso().apply { listo = false }
    private val descargador = DescargadorFalso()
    private val conversaciones = Conversaciones(
        repositorio, ArchivosDeChatsEnMemoria(), ResumidorDeConversacionFalso(), cola,
        reloj = RelojFalso(Instant.parse("2026-12-30T20:00:00Z")), transcriptor = nube, transcriptorEnElTelefono = telefono,
        almacenDelModelo = modelo, descargador = descargador, almacenDeForma = AlmacenDeFormaEnMemoria(),
    )

    private val chat = ChatInventado(
        """
        30/12/2026, 09:00 - Ana Inventada: Hola equipo
        30/12/2026, 09:01 - Beto Inventado: PTT-1.opus (archivo adjunto)
        30/12/2026, 09:02 - Ana Inventada: PTT-2.opus (archivo adjunto)
        """.trimIndent(),
        listOf("PTT-1.opus", "PTT-2.opus"),
    )

    private suspend fun conversacion(id: Long) = conversaciones.conversacion(id).first()!!

    @Test
    fun `la hoja dice que falta el Modelo y cuanto pesa, y deja crear igual`() = runTest {
        conversaciones.recibir(chat)
        conversaciones.elegirForma(EN_EL_TELEFONO)

        val permiso = (conversaciones.enLaHoja.value as ChatEnLaHoja.Leido).permiso!!
        assertFalse(permiso.modeloListo)
        assertEquals(modelo.peso, permiso.pesoDelModelo)
        conversaciones.crear()
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, conversacion((conversaciones.enLaHoja.value as ChatEnLaHoja.Creada).id).estado)
        assertEquals(1, descargador.pedidas)
    }

    @Test
    fun `espera la descarga, muestra su avance y sigue sola al terminar`() = runTest {
        val id = conversaciones.crearDe(chat, EN_EL_TELEFONO)
        assertEquals(ResultadoProcesamiento.REINTENTAR_MAS_TARDE, conversaciones.procesar(id, exigiaInternet = false))

        descargador.estado.value = EstadoDeLaDescarga.EnCurso(0.4f, esperandoWifi = true)
        assertEquals(EstadoDelModelo.Descargando(0.4f, esperandoWifi = true), conversaciones.descargaQueEspera(id).first())

        modelo.listo = true
        descargador.estado.value = EstadoDeLaDescarga.Inactiva
        conversaciones.alCambiarLaDescarga(EstadoDeLaDescarga.Inactiva)

        assertNull(conversaciones.descargaQueEspera(id).first())
        // Vuelve a la cola ya, sin internet porque lo que falta se transcribe en el teléfono.
        assertEquals(listOf(id), cola.reprogramadas)
        assertEquals(listOf(id, id), cola.sinInternet)
        conversaciones.procesar(id, exigiaInternet = false)
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
    }

    @Test
    fun `no despierta a las que no esperaban el Modelo ni mientras se baja`() = runTest {
        val enLaNube = conversaciones.crearDe(chat, EN_LA_NUBE)
        val sinPermiso = conversaciones.crearDe(chat, forma = null)
        val reprogramadasAntes = cola.reprogramadas.size

        conversaciones.alCambiarLaDescarga(EstadoDeLaDescarga.EnCurso(0.5f))
        modelo.listo = true
        conversaciones.alCambiarLaDescarga(EstadoDeLaDescarga.Inactiva)

        assertEquals(reprogramadasAntes, cola.reprogramadas.size)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, conversacion(enLaNube).estado)
        assertEquals(EstadoReunion.SIN_TRANSCRIBIR, conversacion(sinPermiso).estado)
    }

    @Test
    fun `una descarga que falla muestra el error y se puede reintentar o pasar a la nube`() = runTest {
        val id = conversaciones.crearDe(chat, EN_EL_TELEFONO)

        val falla = EstadoDeLaDescarga.Fallida("sin espacio")
        descargador.estado.value = falla
        conversaciones.alCambiarLaDescarga(falla)

        val error = conversacion(id).error!!
        assertEquals(EstadoReunion.CON_ERROR, conversacion(id).estado)
        assertEquals(TipoFallo.FALLO_LA_DESCARGA, error.tipo)
        assertEquals("sin espacio", error.detalle)
        assertEquals(listOf(id), cola.canceladas)

        conversaciones.transcribirEnLaNube(id)

        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, conversacion(id).estado)
        assertEquals(EN_LA_NUBE, conversacion(id).forma)
        assertEquals(listOf(id), cola.reprogramadas)
        // Se pidió una sola vez sin internet (al crear); la de la nube sí lo exige.
        assertEquals(listOf(id), cola.sinInternet)
        conversaciones.procesar(id)
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertEquals(2, nube.transcritas.size)
        assertTrue(telefono.transcritas.isEmpty())
    }

    @Test
    fun `pasar a la nube una que no termino de transcribir conserva lo hecho y avisa el Costo de lo que falta`() = runTest {
        modelo.listo = true
        // El Modelo se va después del primer audio y la descarga falla: el segundo queda sin hacer.
        telefono.durante = { modelo.listo = false }
        val id = conversaciones.crearDe(chat, EN_EL_TELEFONO)
        conversaciones.procesar(id, exigiaInternet = false)
        val falla = EstadoDeLaDescarga.Fallida("sin espacio")
        descargador.estado.value = falla
        conversaciones.alCambiarLaDescarga(falla)
        val primero = conversaciones.mensajes(id).first().firstNotNullOf { it.audio?.transcripcion }

        val aviso = conversaciones.avisoDeTranscribirEnLaNube(id)!!
        assertTrue(aviso.conservaLoTranscrito)
        val falta = conversaciones.mensajes(id).first().mapNotNull { it.audio }.filter { it.transcripcion == null }
        assertEquals(1, falta.size)
        assertEquals(Precios.dolaresDeTranscribir(falta.single().duracion!!), aviso.dolares, 1e-9)

        conversaciones.transcribirEnLaNube(id)
        conversaciones.procesar(id)

        assertEquals(1, nube.transcritas.size)
        assertEquals(primero, conversaciones.mensajes(id).first().firstNotNullOf { it.audio?.transcripcion })
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
    }

    @Test
    fun `pasar a la nube solo vale tras un fallo del telefono`() = runTest {
        val enNube = conversaciones.crearDe(chat, EN_LA_NUBE)
        conversaciones.transcribirEnLaNube(enNube)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, conversacion(enNube).estado)
        assertTrue(cola.reprogramadas.isEmpty())

        nube.falla = TipoFallo.FALTA_CLAVE
        conversaciones.procesar(enNube)
        conversaciones.transcribirEnLaNube(enNube)
        assertEquals(TipoFallo.FALTA_CLAVE, conversacion(enNube).error!!.tipo)
    }

    @Test
    fun `sin la clave la Conversacion muestra el error y sigue sola cuando esta`() = runTest {
        nube.falla = TipoFallo.FALTA_CLAVE
        val id = conversaciones.crearDe(chat, EN_LA_NUBE)
        conversaciones.procesar(id)
        assertEquals(TipoFallo.FALTA_CLAVE, conversacion(id).error!!.tipo)
        assertEquals(PasoProcesamiento.TRANSCRIBIR, conversacion(id).error!!.paso)

        nube.falla = null
        conversaciones.reintentarSiFaltabaLaClave(id, Configuracion(EstadoDeClave.GUARDADA, EstadoDeClave.GUARDADA, modeloListo = false))
        conversaciones.procesar(id)

        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
    }

    @Test
    fun `la hoja avisa que clave falta segun la forma elegida`() {
        val sinNada = Configuracion(EstadoDeClave.FALTA, EstadoDeClave.FALTA, modeloListo = false)
        assertEquals(listOf(PasoProcesamiento.TRANSCRIBIR, PasoProcesamiento.RESUMIR), pasosSinClave(sinNada, EN_LA_NUBE))
        // En el teléfono no hace falta la clave de ElevenLabs.
        assertEquals(listOf(PasoProcesamiento.RESUMIR), pasosSinClave(sinNada, EN_EL_TELEFONO))
        assertEquals(listOf(PasoProcesamiento.RESUMIR), pasosSinClave(sinNada, null))
        val completa = Configuracion(EstadoDeClave.GUARDADA, EstadoDeClave.GUARDADA, modeloListo = false)
        assertTrue(pasosSinClave(completa, EN_LA_NUBE).isEmpty())
        assertEquals(listOf(PasoProcesamiento.RESUMIR), pasosSinClave(completa.copy(anthropic = EstadoDeClave.INVALIDA), EN_LA_NUBE))
    }

    @Test
    fun `borrar el Modelo cuenta las que lo esperan o lo usan y las devuelve a Sin transcribir`() = runTest {
        val esperando = conversaciones.crearDe(chat, EN_EL_TELEFONO)
        val enLaNube = conversaciones.crearDe(chat, EN_LA_NUBE)
        val sinPermiso = conversaciones.crearDe(chat, forma = null)

        assertEquals(listOf(esperando), conversaciones.queUsanElModelo().map { it.id })
        assertEquals(1, conversaciones.devolverLasDelModelo())

        assertEquals(EstadoReunion.SIN_TRANSCRIBIR, conversacion(esperando).estado)
        assertNull(conversacion(esperando).forma)
        assertEquals(listOf(esperando), cola.canceladas)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, conversacion(enLaNube).estado)
        assertEquals(EstadoReunion.SIN_TRANSCRIBIR, conversacion(sinPermiso).estado)
        assertTrue(conversaciones.queUsanElModelo().isEmpty())
        // Ya devuelta, la cola no la procesa.
        assertEquals(ResultadoProcesamiento.TERMINADO, conversaciones.procesar(esperando, exigiaInternet = false))
        assertTrue(telefono.transcritas.isEmpty())
    }

    @Test
    fun `una Conversacion ya transcrita no cuenta como usuaria del Modelo`() = runTest {
        modelo.listo = true
        val id = conversaciones.crearDe(chat, EN_EL_TELEFONO)
        conversaciones.procesar(id, exigiaInternet = false)
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)

        assertTrue(conversaciones.queUsanElModelo().isEmpty())
        assertEquals(0, conversaciones.devolverLasDelModelo())
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
    }
}
