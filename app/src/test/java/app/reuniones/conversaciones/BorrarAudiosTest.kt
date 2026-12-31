package app.reuniones.conversaciones

import app.reuniones.reuniones.AlmacenDeFormaEnMemoria
import app.reuniones.reuniones.AlmacenDelModeloFalso
import app.reuniones.reuniones.ColaFalsa
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.FormaDeTranscripcion.EN_EL_TELEFONO
import app.reuniones.reuniones.FormaDeTranscripcion.EN_LA_NUBE
import app.reuniones.reuniones.RelojFalso
import app.reuniones.reuniones.TipoFallo
import app.reuniones.reuniones.TranscriptorEnElTelefonoFalso
import app.reuniones.reuniones.TranscriptorFalso
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Borrar solo los audios de una Conversación, por la interfaz pública de [Conversaciones]. Los chats son inventados. */
class BorrarAudiosTest {
    private val repositorio = RepositorioDeConversacionesEnMemoria()
    private val archivos = ArchivosDeChatsEnMemoria()
    private val resumidor = ResumidorDeConversacionFalso()
    private val cola = ColaFalsa()
    private val nube = TranscriptorFalso().apply { segundosAudio = 30.0 }
    private val telefono = TranscriptorEnElTelefonoFalso()
    private val conversaciones = Conversaciones(
        repositorio, archivos, resumidor, cola, reloj = RelojFalso(Instant.parse("2026-12-30T20:00:00Z")),
        transcriptor = nube, transcriptorEnElTelefono = telefono, almacenDelModelo = AlmacenDelModeloFalso().apply { listo = true },
        almacenDeForma = AlmacenDeFormaEnMemoria(),
    )

    /** Tres audios que llegan y uno que no. */
    private val chat = ChatInventado(
        """
        30/12/2026, 09:00 - Ana Inventada: Hola equipo
        30/12/2026, 09:01 - Beto Inventado: PTT-1.opus (archivo adjunto)
        30/12/2026, 09:02 - Ana Inventada: PTT-2.opus (archivo adjunto)
        30/12/2026, 09:03 - Beto Inventado: PTT-3.opus (archivo adjunto)
        30/12/2026, 09:04 - Beto Inventado: PTT-4.opus (archivo adjunto)
        """.trimIndent(),
        listOf("PTT-1.opus", "PTT-2.opus", "PTT-3.opus"),
    )

    private suspend fun conversacion(id: Long) = conversaciones.conversacion(id).first()!!
    private suspend fun mensajes(id: Long) = conversaciones.mensajes(id).first()
    private suspend fun audios(id: Long) = mensajes(id).mapNotNull { it.audio }
    private suspend fun aviso(id: Long) = conversaciones.avisoDeBorrarAudios(id).first()

    /** Crea la Conversación, la transcribe y la deja Lista. */
    private suspend fun lista(forma: app.reuniones.reuniones.FormaDeTranscripcion = EN_LA_NUBE): Long {
        val id = conversaciones.crearDe(chat, forma)
        // Una falla del teléfono se reintenta sola una vez.
        repeat(2) { if (conversacion(id).estado != EstadoReunion.LISTA) conversaciones.procesar(id) }
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        return id
    }

    @Test
    fun `solo se ofrece cuando la transcripcion termino`() = runTest {
        // Sin transcribir: los audios esperan permiso.
        assertNull(aviso(conversaciones.crearDe(chat, forma = null)))
        // Pedida pero todavía no hecha.
        val enCamino = conversaciones.crearDe(chat, EN_LA_NUBE)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, conversacion(enCamino).estado)
        assertNull(aviso(enCamino))
        conversaciones.borrarLosAudios(enCamino)
        assertEquals(3, audios(enCamino).count { it.ruta != null })

        conversaciones.procesar(enCamino)
        assertEquals(AvisoDeBorrarAudios(audios = 3, sinTranscribir = 0), aviso(enCamino))
    }

    @Test
    fun `no se ofrece en una Conversacion sin audios`() = runTest {
        val id = conversaciones.crearDe(ChatInventado("30/12/2026, 09:00 - Ana Inventada: Hola equipo", emptyList()), EN_LA_NUBE)
        conversaciones.procesar(id)

        assertNull(aviso(id))
    }

    @Test
    fun `mientras un audio se reintenta no se ofrece ni se borra`() = runTest {
        nube.durante = { nube.falla = TipoFallo.RECHAZADO.takeIf { nube.transcritas.last().endsWith("PTT-2.opus") } }
        val id = lista()
        nube.durante = {}
        nube.falla = null
        conversaciones.reintentarAudio(id, numero = 3)
        assertEquals(EstadoDeAudio.PENDIENTE, audios(id)[1].estado)

        assertNull(aviso(id))
        conversaciones.borrarLosAudios(id)
        assertEquals(3, audios(id).count { it.ruta != null })
        assertTrue(archivos.carpetas.containsKey(conversacion(id).carpeta))
    }

    @Test
    fun `borra los archivos y conserva mensajes, Transcripciones, Resumen y Costo`() = runTest {
        val id = lista()
        val carpeta = conversacion(id).carpeta
        val antes = mensajes(id)
        val resumen = conversaciones.resumen(id).first()
        val costo = conversaciones.costo(id).first()
        assertTrue(archivos.carpetas.containsKey(carpeta))

        conversaciones.borrarLosAudios(id)

        assertTrue(archivos.carpetas.isEmpty())
        val despues = mensajes(id)
        assertEquals(antes.size, despues.size)
        despues.zip(antes).forEach { (ahora, antes) ->
            assertEquals(antes.copy(audio = antes.audio?.copy(ruta = null)), ahora)
        }
        assertTrue(audios(id).all { it.ruta == null })
        assertEquals(listOf(EstadoDeAudio.TRANSCRITO, EstadoDeAudio.TRANSCRITO, EstadoDeAudio.TRANSCRITO, EstadoDeAudio.NO_LLEGO), audios(id).map { it.estado })
        assertTrue(audios(id).take(3).all { it.transcripcion != null && it.duracion != null })
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertEquals(resumen, conversaciones.resumen(id).first())
        assertEquals(costo, conversaciones.costo(id).first())
        // Ya no hay nada que borrar.
        assertNull(aviso(id))
    }

    @Test
    fun `avisa cuantos audios no se pudieron transcribir, que ya no se van a poder reintentar`() = runTest {
        nube.durante = { nube.falla = TipoFallo.RECHAZADO.takeIf { nube.transcritas.last().endsWith("PTT-2.opus") } }
        val id = lista()

        assertEquals(AvisoDeBorrarAudios(audios = 3, sinTranscribir = 1), aviso(id))
    }

    @Test
    fun `despues de borrar no se puede reintentar un audio que fallo`() = runTest {
        nube.durante = { nube.falla = TipoFallo.RECHAZADO.takeIf { nube.transcritas.last().endsWith("PTT-2.opus") } }
        val id = lista()
        conversaciones.borrarLosAudios(id)
        val encoladas = cola.reprogramadas.size

        conversaciones.reintentarAudio(id, numero = 3)

        assertEquals(EstadoDeAudio.FALLO, audios(id)[1].estado)
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertEquals(encoladas, cola.reprogramadas.size)
        assertEquals("[audio sin transcribir]", mensajes(id)[2].textoVisible())
    }

    @Test
    fun `despues de borrar no se ofrece transcribir ni pasar a la nube, pero si rehacer el Resumen`() = runTest {
        telefono.durante = { telefono.falla = TipoFallo.FALLO_EN_EL_TELEFONO.takeIf { telefono.transcritas.last().endsWith("PTT-2.opus") } }
        val id = lista(EN_EL_TELEFONO)
        assertNotNull(conversaciones.avisoDeTranscribirEnLaNube(id))
        conversaciones.borrarLosAudios(id)

        assertNull(conversaciones.avisoDeTranscribirEnLaNube(id))
        conversaciones.transcribirEnLaNube(id)
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertNull(conversaciones.permisoDeAudios(id).first())
        assertNotNull(conversaciones.avisoDeRehacer(id))

        // Rehacer el Resumen no necesita los audios: no transcribe nada.
        val transcritos = telefono.transcritas.size + nube.transcritas.size
        conversaciones.rehacerResumen(id)
        conversaciones.procesar(id)
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertEquals(transcritos, telefono.transcritas.size + nube.transcritas.size)
        assertEquals(2, resumidor.pedidos.size)
    }

    @Test
    fun `Reintentar tras un error del Resumen no vuelve a poner en cola un audio borrado`() = runTest {
        nube.durante = { nube.falla = TipoFallo.RECHAZADO.takeIf { nube.transcritas.last().endsWith("PTT-2.opus") } }
        val id = lista()
        conversaciones.borrarLosAudios(id)
        resumidor.falla = TipoFallo.RECHAZADO
        conversaciones.rehacerResumen(id)
        conversaciones.procesar(id)
        assertEquals(EstadoReunion.CON_ERROR, conversacion(id).estado)

        resumidor.falla = null
        conversaciones.reintentar(id)
        conversaciones.procesar(id)

        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertEquals(EstadoDeAudio.FALLO, audios(id)[1].estado)
        // Los tres audios y el segundo intento del que se rechazó: después de borrar, ninguno más.
        assertEquals(4, nube.transcritas.size)
    }

    @Test
    fun `la Conversacion se puede borrar entera despues de borrar los audios`() = runTest {
        val id = lista()
        conversaciones.borrarLosAudios(id)

        conversaciones.borrar(id)

        assertNull(repositorio.buscar(id))
        assertTrue(archivos.carpetas.isEmpty())
    }

    @Test
    fun `borrar los audios de una Conversacion no toca los de otra`() = runTest {
        val una = lista()
        val otra = lista()

        conversaciones.borrarLosAudios(una)

        assertTrue(audios(una).all { it.ruta == null })
        assertEquals(3, audios(otra).count { it.ruta != null })
        assertEquals(setOf(conversacion(otra).carpeta), archivos.carpetas.keys)
        assertEquals(Duration.ofSeconds(30), audios(una).first().duracion)
    }
}
