package app.reuniones.conversaciones

import app.reuniones.reuniones.AlmacenDeFormaEnMemoria
import app.reuniones.reuniones.AlmacenDelModeloFalso
import app.reuniones.reuniones.ColaFalsa
import app.reuniones.reuniones.DescargadorDelModelo
import app.reuniones.reuniones.EstadoDeLaDescarga
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.FormaDeTranscripcion.EN_EL_TELEFONO
import app.reuniones.reuniones.FormaDeTranscripcion.EN_LA_NUBE
import app.reuniones.reuniones.RelojFalso
import app.reuniones.reuniones.ResultadoProcesamiento
import app.reuniones.reuniones.Resumen
import app.reuniones.reuniones.Segmento
import app.reuniones.reuniones.Tarea
import app.reuniones.reuniones.TipoFallo
import app.reuniones.reuniones.TranscriptorEnElTelefonoFalso
import app.reuniones.reuniones.TranscriptorFalso
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Las dos salidas de una Conversación Sin transcribir: «Resumir solo los textos» y «Transcribir los audios», por la interfaz pública. */
class DespuesDeAhoraNoTest {
    private class DescargadorFalso : DescargadorDelModelo {
        override val estado = MutableStateFlow<EstadoDeLaDescarga>(EstadoDeLaDescarga.Inactiva)
        var pedidas = 0
        override fun pedir() { pedidas++ }
        override fun cancelar() { estado.value = EstadoDeLaDescarga.Inactiva }
    }

    private val repositorio = RepositorioDeConversacionesEnMemoria()
    private val resumidor = ResumidorDeConversacionFalso()
    private val cola = ColaFalsa()
    private val reloj = RelojFalso(Instant.parse("2026-12-30T20:00:00Z"))
    private val nube = TranscriptorFalso().apply { segundosAudio = 30.0 }
    private val telefono = TranscriptorEnElTelefonoFalso()
    private val modelo = AlmacenDelModeloFalso().apply { listo = true }
    private val descargador = DescargadorFalso()
    private val formas = AlmacenDeFormaEnMemoria()
    private val conversaciones = Conversaciones(
        repositorio, ArchivosDeChatsEnMemoria(), resumidor, cola, reloj = reloj, transcriptor = nube, transcriptorEnElTelefono = telefono,
        almacenDelModelo = modelo, descargador = descargador, almacenDeForma = formas,
    )

    private val chat = ChatInventado(
        """
        30/12/2026, 09:00 - Ana Inventada: Hola equipo
        30/12/2026, 09:01 - Beto Inventado: PTT-1.opus (archivo adjunto)
        30/12/2026, 09:02 - Ana Inventada: PTT-2.opus (archivo adjunto)
        30/12/2026, 09:03 - Beto Inventado: Nos vemos a las 10
        """.trimIndent(),
        listOf("PTT-1.opus", "PTT-2.opus"),
    )
    private val soloAudios = ChatInventado(
        """
        30/12/2026, 09:01 - Beto Inventado: PTT-1.opus (archivo adjunto)
        30/12/2026, 09:02 - Ana Inventada: PTT-2.opus (archivo adjunto)
        """.trimIndent(),
        listOf("PTT-1.opus", "PTT-2.opus"),
    )

    private suspend fun conversacion(id: Long) = conversaciones.conversacion(id).first()!!
    private suspend fun audios(id: Long) = conversaciones.mensajes(id).first().mapNotNull { it.audio }
    private fun dice(texto: String) = listOf(Segmento(1, Duration.ZERO, Duration.ofSeconds(4), texto))

    private fun cadaUnoDiceLoSuyo() {
        nube.durante = { nube.segmentos = dice("Digo " + nube.transcritas.last().substringAfterLast('/')) }
    }

    @Test
    fun `resumir solo los textos escribe el Resumen y sigue Sin transcribir`() = runTest {
        val id = conversaciones.crearDe(chat, forma = null)

        conversaciones.resumirSoloLosTextos(id)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, conversacion(id).estado)
        assertEquals(listOf(id), cola.reprogramadas)
        assertEquals(emptyList<Long>(), cola.sinInternet)

        assertEquals(ResultadoProcesamiento.TERMINADO, conversaciones.procesar(id))

        val c = conversacion(id)
        assertEquals(EstadoReunion.SIN_TRANSCRIBIR, c.estado)
        assertNull(c.forma)
        assertEquals(resumidor.resumen.temas, conversaciones.resumen(id).first()!!.temas)
        assertEquals(emptyList<String>(), nube.transcritas + telefono.transcritas)
        assertEquals(List(2) { EstadoDeAudio.PENDIENTE }, audios(id).map { it.estado })
        // Claude vio los textos y las marcas de los audios, no sus palabras.
        assertEquals(
            """
            [1] 30/12/2026 09:00 · Autor 1 (Ana Inventada): Hola equipo
            [2] 30/12/2026 09:01 · Autor 2 (Beto Inventado): [audio]
            [3] 30/12/2026 09:02 · Autor 1 (Ana Inventada): [audio]
            [4] 30/12/2026 09:03 · Autor 2 (Beto Inventado): Nos vemos a las 10
            """.trimIndent(),
            resumidor.pedidos.single().first,
        )
        assertEquals(2_000L, conversaciones.costo(id).first()!!.tokensEntrada)
        assertNull(conversaciones.costo(id).first()!!.segundosAudio)
    }

    @Test
    fun `con un Resumen de solo textos todavia se puede transcribir y se escribe otro`() = runTest {
        cadaUnoDiceLoSuyo()
        val id = conversaciones.crearDe(chat, forma = null)
        conversaciones.resumirSoloLosTextos(id)
        conversaciones.procesar(id)
        conversaciones.marcarTarea(id, 0, hecha = true, esperada = resumidor.resumen.tareas[0])
        assertTrue(conversaciones.resumen(id).first().tareasQueSePierden().size == 1)
        assertTrue(conversacion(id).tieneResumenDeSoloTextos(conversaciones.resumen(id).first()))

        conversaciones.transcribirLosAudios(id, EN_LA_NUBE)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, conversacion(id).estado)
        assertEquals(EN_LA_NUBE, conversacion(id).forma)
        assertEquals(EN_LA_NUBE, formas.ultima())
        resumidor.resumen = resumidor.resumen.copy(temas = listOf("El Resumen nuevo"))
        conversaciones.procesar(id)

        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertEquals(listOf("PTT-1.opus", "PTT-2.opus"), nube.transcritas.map { it.substringAfterLast('/') })
        assertEquals(2, resumidor.pedidos.size)
        assertTrue(resumidor.pedidos.last().first.contains("Digo PTT-1.opus"))
        // Es otro Resumen: la Tarea que estaba hecha vuelve abierta.
        val nuevo = conversaciones.resumen(id).first()!!
        assertEquals(listOf("El Resumen nuevo"), nuevo.temas)
        assertEquals(emptyList<Tarea>(), nuevo.tareasQueSePierden())
        assertFalse(conversacion(id).tieneResumenDeSoloTextos(nuevo))
        assertEquals(60.0, conversaciones.costo(id).first()!!.segundosAudio!!, 0.0)
    }

    @Test
    fun `sin Resumen previo transcribir los audios escribe el primero`() = runTest {
        cadaUnoDiceLoSuyo()
        val id = conversaciones.crearDe(chat, forma = null)

        conversaciones.transcribirLosAudios(id, EN_LA_NUBE)
        conversaciones.procesar(id)

        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertEquals(1, resumidor.pedidos.size)
        assertEquals(listOf(id), cola.reprogramadas)
    }

    @Test
    fun `en el telefono sin el Modelo pide la descarga y no pide internet para transcribir`() = runTest {
        modelo.listo = false
        val id = conversaciones.crearDe(chat, forma = null)

        conversaciones.transcribirLosAudios(id, EN_EL_TELEFONO)

        assertEquals(1, descargador.pedidas)
        assertEquals(listOf(id), cola.sinInternet)
        assertEquals(EN_EL_TELEFONO, conversacion(id).forma)
    }

    @Test
    fun `el permiso cuenta los audios que faltan y viene marcada la ultima forma`() = runTest {
        val id = conversaciones.crearDe(chat, forma = null)

        val permiso = conversaciones.permisoDeAudios(id).first()!!
        assertEquals(2, permiso.audios)
        assertEquals(EN_LA_NUBE, permiso.forma)
        assertEquals(Duration.ofSeconds(60), permiso.duracion)
        assertTrue(permiso.modeloListo)

        formas.guardar(EN_EL_TELEFONO)
        assertEquals(EN_EL_TELEFONO, conversaciones.permisoDeAudios(id).first()!!.forma)

        // Ya transcritos, no queda nada que preguntar.
        conversaciones.transcribirLosAudios(id, EN_LA_NUBE)
        conversaciones.procesar(id)
        assertNull(conversaciones.permisoDeAudios(id).first())
    }

    @Test
    fun `sin audios por transcribir no hace nada`() = runTest {
        val id = conversaciones.crearDe(chat, forma = null)
        conversaciones.transcribirLosAudios(id, EN_LA_NUBE)
        conversaciones.procesar(id)
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        val pedidas = cola.reprogramadas.size

        conversaciones.transcribirLosAudios(id, EN_EL_TELEFONO)
        conversaciones.resumirSoloLosTextos(id)

        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertEquals(EN_LA_NUBE, conversacion(id).forma)
        assertEquals(pedidas, cola.reprogramadas.size)
    }

    @Test
    fun `con solo audios no hay nada para resumir sin transcribir`() = runTest {
        val id = conversaciones.crearDe(soloAudios, forma = null)

        conversaciones.resumirSoloLosTextos(id)

        assertEquals(EstadoReunion.SIN_TRANSCRIBIR, conversacion(id).estado)
        assertEquals(emptyList<Long>(), cola.reprogramadas)
        assertTrue(resumidor.pedidos.isEmpty())
    }

    @Test
    fun `si falla el Resumen de solo textos, Reintentar sigue con la misma salida`() = runTest {
        val id = conversaciones.crearDe(chat, forma = null)
        resumidor.falla = TipoFallo.RECHAZADO
        conversaciones.resumirSoloLosTextos(id)
        conversaciones.procesar(id)
        assertEquals(EstadoReunion.CON_ERROR, conversacion(id).estado)

        resumidor.falla = null
        conversaciones.reintentar(id)
        conversaciones.procesar(id)

        assertEquals(EstadoReunion.SIN_TRANSCRIBIR, conversacion(id).estado)
        assertEquals(emptyList<String>(), nube.transcritas)
    }

    @Test
    fun `solo cuentan las Tareas hechas que se pierden`() {
        val hecha = Tarea("Llevar las sillas", "Autor 1", null, hecha = true)
        val abierta = Tarea("Traer el hielo", "Autor 2", null)
        val resumen = Resumen("", emptyList(), emptyList(), listOf(hecha, abierta), emptyList())

        assertEquals(listOf(hecha), resumen.tareasQueSePierden())
        assertEquals(emptyList<Tarea>(), (null as Resumen?).tareasQueSePierden())
    }
}
