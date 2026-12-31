package app.reuniones.conversaciones

import app.reuniones.reuniones.AlmacenDeFormaEnMemoria
import app.reuniones.reuniones.AlmacenDelModeloFalso
import app.reuniones.reuniones.ColaFalsa
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.Estadisticas
import app.reuniones.reuniones.FormaDeTranscripcion.EN_EL_TELEFONO
import app.reuniones.reuniones.FormaDeTranscripcion.EN_LA_NUBE
import app.reuniones.reuniones.GrabadorFalso
import app.reuniones.reuniones.Precios
import app.reuniones.reuniones.RelojFalso
import app.reuniones.reuniones.RepositorioEnMemoria
import app.reuniones.reuniones.ResultadoProcesamiento
import app.reuniones.reuniones.ResumidorFalso
import app.reuniones.reuniones.Reuniones
import app.reuniones.reuniones.Segmento
import app.reuniones.reuniones.TipoFallo
import app.reuniones.reuniones.terminarYTranscribir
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

/**
 * Las Estadísticas de una Conversación, «Rehacer Resumen» y «Transcribir en la nube», por la interfaz pública de [Conversaciones].
 * Los chats son inventados: tres audios que llegaron (30 s cada uno) y uno que no.
 */
class EstadisticasYRehacerTest {
    private val repositorio = RepositorioDeConversacionesEnMemoria()
    private val resumidor = ResumidorDeConversacionFalso()
    private val cola = ColaFalsa()
    private val reloj = RelojFalso(Instant.parse("2026-12-30T20:00:00Z"))
    private val nube = TranscriptorFalso().apply { segundosAudio = 30.0 }
    private val telefono = TranscriptorEnElTelefonoFalso()
    private val modelo = AlmacenDelModeloFalso().apply { listo = true }
    private val formas = AlmacenDeFormaEnMemoria()
    private val conversaciones = Conversaciones(
        repositorio, ArchivosDeChatsEnMemoria(), resumidor, cola, reloj = reloj, transcriptor = nube,
        transcriptorEnElTelefono = telefono, almacenDelModelo = modelo, almacenDeForma = formas,
    )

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

    private val soloFotos = ChatInventado(
        """
        30/12/2026, 09:00 - Ana Inventada: IMG-1.jpg (archivo adjunto)
        30/12/2026, 09:01 - Beto Inventado: IMG-2.jpg (archivo adjunto)
        """.trimIndent(),
        listOf("IMG-1.jpg", "IMG-2.jpg"),
    )

    private suspend fun conversacion(id: Long) = conversaciones.conversacion(id).first()!!
    private suspend fun audios(id: Long) = conversaciones.mensajes(id).first().mapNotNull { it.audio }
    private fun dice(texto: String) = listOf(Segmento(1, Duration.ZERO, Duration.ofSeconds(4), texto))

    /** Una Conversación ya procesada, con la forma pedida. */
    private suspend fun lista(forma: app.reuniones.reuniones.FormaDeTranscripcion?, de: ChatInventado = chat): Long {
        telefono.segmentos = dice("Lo dijo el teléfono")
        nube.segmentos = dice("Lo dijo la nube")
        val id = conversaciones.crearDe(de, forma)
        assertEquals(ResultadoProcesamiento.TERMINADO, conversaciones.procesar(id))
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        return id
    }

    // — Estadísticas —

    @Test
    fun `las Estadisticas muestran un solo Costo y lo que mando cada Autor`() = runTest {
        val id = lista(EN_LA_NUBE)

        val e = conversaciones.estadisticas(id).first()

        assertEquals(1.5, e.costo.elevenLabs!!.minutos, 1e-9)
        assertEquals(2_000L, e.costo.claude!!.tokensEntrada)
        assertEquals(500L, e.costo.claude!!.tokensSalida)
        assertEquals(Estadisticas.de(conversaciones.costo(id).first()).totalDolares, e.costo.totalDolares)
        // Primero quien más mandó. Los audios que no llegaron cuentan: son mensajes de audio.
        assertEquals(listOf(ActividadDeAutor("Beto Inventado", 3, 3), ActividadDeAutor("Ana Inventada", 2, 1)), e.autores)
    }

    @Test
    fun `dos Autores con el mismo nombre son una sola persona, y el nombre puesto se ve`() = runTest {
        val id = lista(EN_LA_NUBE)

        conversaciones.nombrarAutor(id, 2, "Ana Inventada", todasSusVoces = false)
        assertEquals(listOf(ActividadDeAutor("Ana Inventada", 5, 4)), conversaciones.estadisticas(id).first().autores)

        conversaciones.nombrarAutor(id, 2, "Beto Inventado", todasSusVoces = false)
        assertEquals(listOf("Beto Inventado", "Ana Inventada"), conversaciones.estadisticas(id).first().autores.map { it.nombre })
    }

    @Test
    fun `en el telefono el audio no cuesta, se ve gratis y el total es solo el Resumen`() = runTest {
        val id = lista(EN_EL_TELEFONO)

        val costo = conversaciones.estadisticas(id).first().costo

        assertNull(costo.elevenLabs)
        assertEquals(1.5, costo.minutosEnElTelefono!!, 1e-9)
        assertEquals(Estadisticas.de(conversaciones.costo(id).first()).claude!!.dolares, costo.claude!!.dolares, 1e-9)
        assertEquals(0.01, costo.totalDolares!!, 1e-9)
    }

    @Test
    fun `sin audios que cobrar ni Resumen no hay datos`() = runTest {
        val id = lista(forma = null, de = soloFotos)

        val e = conversaciones.estadisticas(id).first()

        assertNull(e.costo.totalDolares)
        assertEquals(listOf(ActividadDeAutor("Ana Inventada", 1, 0), ActividadDeAutor("Beto Inventado", 1, 0)), e.autores)
    }

    @Test
    fun `el Costo de las Conversaciones entra en el total de Ajustes junto al de las Reuniones`() = runTest {
        lista(EN_LA_NUBE)
        lista(EN_EL_TELEFONO)
        val relojDeReunion = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
        val transcriptor = TranscriptorFalso().apply { segundosAudio = 3600.0 }
        val resumidorDeReunion = ResumidorFalso().apply { tokensEntrada = 1_000_000; tokensSalida = 100_000 }
        val reuniones = Reuniones(RepositorioEnMemoria(), GrabadorFalso(), relojDeReunion, transcriptor, resumidorDeReunion, ColaFalsa())
        val reunion = reuniones.iniciar()
        relojDeReunion.avanzar(Duration.ofMinutes(30))
        reuniones.terminarYTranscribir()
        reuniones.procesar(reunion.id)

        val deConversaciones = conversaciones.estadisticasGlobales().first()
        val total = reuniones.estadisticasGlobales().first().mas(deConversaciones)

        // Solo la primera Conversación gastó en ElevenLabs: 90 s. Las dos gastaron en Claude.
        assertEquals(1.5, deConversaciones.elevenLabs!!.minutos, 1e-9)
        assertEquals(4_000L, deConversaciones.claude!!.tokensEntrada)
        assertEquals(61.5, total.elevenLabs!!.minutos, 1e-9)
        assertEquals(1_004_000L, total.claude!!.tokensEntrada)
        assertEquals(101_000L, total.claude!!.tokensSalida)
        assertEquals(0, total.reunionesSinDatos)
    }

    @Test
    fun `sin Conversaciones el total global esta vacio y sumarlo no cambia el de las Reuniones`() = runTest {
        val vacio = conversaciones.estadisticasGlobales().first()

        assertNull(vacio.totalDolares)
        assertEquals(vacio, vacio.mas(vacio))
    }

    // — Rehacer Resumen —

    @Test
    fun `Rehacer Resumen avisa el precio del ultimo Resumen y las Tareas hechas que se pierden`() = runTest {
        val id = lista(EN_LA_NUBE)
        assertEquals(0, conversaciones.avisoDeRehacer(id)!!.tareasHechas)

        conversaciones.marcarTarea(id, 0, hecha = true, esperada = resumidor.resumen.tareas[0])
        val aviso = conversaciones.avisoDeRehacer(id)!!

        assertEquals(1, aviso.tareasHechas)
        // 2.000 tokens de entrada a US$ 2 el millón y 500 de salida a US$ 10: lo que costó el Resumen, no la Transcripción.
        assertEquals(0.009, aviso.dolares!!, 1e-9)
    }

    @Test
    fun `Rehacer Resumen no se ofrece sin texto, sin transcribir, ni mientras se procesa`() = runTest {
        assertNull(conversaciones.avisoDeRehacer(lista(forma = null, de = soloFotos)))

        val sinTranscribir = conversaciones.crearDe(chat, forma = null)
        assertEquals(EstadoReunion.SIN_TRANSCRIBIR, conversacion(sinTranscribir).estado)
        assertNull(conversaciones.avisoDeRehacer(sinTranscribir))

        val esperando = conversaciones.crearDe(chat, EN_LA_NUBE)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, conversacion(esperando).estado)
        assertNull(conversaciones.avisoDeRehacer(esperando))
        conversaciones.rehacerResumen(esperando)
        assertEquals(emptyList<Long>(), cola.reprogramadas)
    }

    @Test
    fun `rehacer escribe otro Resumen, suma el Costo y mantiene el viejo hasta que llega el nuevo`() = runTest {
        val id = lista(EN_LA_NUBE)
        conversaciones.marcarTarea(id, 0, hecha = true, esperada = resumidor.resumen.tareas[0])
        val viejo = conversaciones.resumen(id).first()!!
        resumidor.falla = TipoFallo.SIN_CONEXION

        conversaciones.rehacerResumen(id)

        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, conversacion(id).estado)
        assertEquals(listOf(id), cola.reprogramadas)
        assertTrue(conversacion(id).rehaceElResumen(conversaciones.resumen(id).first()))
        assertEquals(ResultadoProcesamiento.REINTENTAR_MAS_TARDE, conversaciones.procesar(id))
        assertEquals(viejo, conversaciones.resumen(id).first())

        resumidor.falla = null
        conversaciones.procesar(id)

        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        // Uno el que se cortó, y el que salió.
        assertEquals(3, resumidor.pedidos.size)
        // La Tarea nueva no está hecha: es la pérdida que avisó la ventana.
        assertEquals(0, conversaciones.avisoDeRehacer(id)!!.tareasHechas)
        // Los audios no se tocan ni se vuelven a cobrar; el Claude de los dos Resúmenes suma, y el último se cuenta aparte.
        assertEquals(3, nube.transcritas.size)
        val costo = conversaciones.costo(id).first()!!
        assertEquals(90.0, costo.segundosAudio!!, 0.0)
        assertEquals(4_000L, costo.tokensEntrada)
        assertEquals(2_000L, costo.tokensEntradaUltimoResumen)
    }

    // — Transcribir en la nube —

    @Test
    fun `Transcribir en la nube solo aparece si se transcribio en el telefono y los audios siguen`() = runTest {
        assertNull(conversaciones.avisoDeTranscribirEnLaNube(lista(EN_LA_NUBE)))
        assertNull(conversaciones.avisoDeTranscribirEnLaNube(lista(forma = null, de = soloFotos)))
        assertNull(conversaciones.avisoDeTranscribirEnLaNube(conversaciones.crearDe(chat, forma = null)))
        // Todavía no terminó: no se pide a mitad de camino.
        assertNull(conversaciones.avisoDeTranscribirEnLaNube(conversaciones.crearDe(chat, EN_EL_TELEFONO)))

        val id = lista(EN_EL_TELEFONO)
        assertNotNull(conversaciones.avisoDeTranscribirEnLaNube(id))

        // Sin sus audios (se borraron) no hay con qué.
        conversaciones.mensajes(id).first().filter { it.audio?.ruta != null }.forEach {
            repositorio.guardarAudio(id, it.numero, it.audio!!.copy(ruta = null))
        }
        assertNull(conversaciones.avisoDeTranscribirEnLaNube(id))
    }

    @Test
    fun `Transcribir en la nube avisa el Costo de los audios mas el Resumen y las Tareas hechas que se pierden`() = runTest {
        val id = lista(EN_EL_TELEFONO)
        conversaciones.marcarTarea(id, 0, hecha = true, esperada = resumidor.resumen.tareas[0])

        val aviso = conversaciones.avisoDeTranscribirEnLaNube(id)!!

        assertEquals(1, aviso.tareasHechas)
        assertEquals(Precios.dolaresDeTranscribir(Duration.ofSeconds(90)) + 0.009, aviso.dolares, 1e-9)
    }

    @Test
    fun `Transcribir en la nube reemplaza las Transcripciones y el Resumen y suma al Costo de antes`() = runTest {
        val id = lista(EN_EL_TELEFONO)
        assertEquals(emptyList<String>(), nube.transcritas)
        assertEquals(listOf("Lo dijo el teléfono"), audios(id).mapNotNull { it.transcripcion }.distinct())
        val tardoEnElTelefono = conversacion(id).tiempoTranscribir
        assertNotNull(tardoEnElTelefono)
        conversaciones.marcarTarea(id, 0, hecha = true, esperada = resumidor.resumen.tareas[0])

        conversaciones.transcribirEnLaNube(id)

        val pendiente = conversacion(id)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, pendiente.estado)
        assertEquals(EN_LA_NUBE, pendiente.forma)
        assertNull(pendiente.tiempoTranscribir)
        assertEquals(listOf(id), cola.reprogramadas)
        // La única vez que no exigió internet fue al crearla en el teléfono: la nube sí lo exige.
        assertEquals(listOf(id), cola.sinInternet)
        assertEquals(3, audios(id).count { it.estado == EstadoDeAudio.PENDIENTE })
        assertNull(audios(id).firstNotNullOfOrNull { it.transcripcion })
        // El Resumen viejo se queda hasta que llega el nuevo, y la preferencia de «Ahora» no cambia.
        assertNotNull(conversaciones.resumen(id).first())
        assertEquals(EN_EL_TELEFONO, formas.ultima())

        conversaciones.procesar(id)

        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertEquals(3, nube.transcritas.size)
        assertEquals(listOf("Lo dijo la nube"), audios(id).mapNotNull { it.transcripcion }.distinct())
        assertEquals(0, conversaciones.avisoDeRehacer(id)!!.tareasHechas)
        val costo = conversaciones.costo(id).first()!!
        assertEquals(90.0, costo.segundosAudio!!, 0.0)
        // El Resumen de antes (en el teléfono) y el nuevo suman.
        assertEquals(4_000L, costo.tokensEntrada)
        assertEquals(1_000L, costo.tokensSalida)
        assertNull(conversaciones.avisoDeTranscribirEnLaNube(id))
    }

    @Test
    fun `si la nueva Transcripcion falla a mitad, la Conversacion espera como una Reunion y sigue por lo que faltaba`() = runTest {
        val id = lista(EN_EL_TELEFONO)
        val viejo = conversaciones.resumen(id).first()
        nube.falla = TipoFallo.SIN_CONEXION

        conversaciones.transcribirEnLaNube(id)
        assertEquals(ResultadoProcesamiento.REINTENTAR_MAS_TARDE, conversaciones.procesar(id))

        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, conversacion(id).estado)
        assertEquals(EN_LA_NUBE, conversacion(id).forma)
        assertEquals(viejo, conversaciones.resumen(id).first())
        assertEquals(3, audios(id).count { it.estado == EstadoDeAudio.PENDIENTE })

        nube.falla = null
        conversaciones.procesar(id)

        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertEquals(90.0, conversaciones.costo(id).first()!!.segundosAudio!!, 0.0)
    }

    @Test
    fun `Transcribir en la nube desde un error del telefono sigue por la nube sin pasar al telefono`() = runTest {
        telefono.falla = TipoFallo.FALLO_EN_EL_TELEFONO
        val id = conversaciones.crearDe(chat, EN_EL_TELEFONO)
        // Cada audio se reintenta solo y, si fallan todos, la Conversación muestra el error.
        while (conversaciones.procesar(id, exigiaInternet = false) == ResultadoProcesamiento.REINTENTAR_MAS_TARDE) Unit
        assertEquals(EstadoReunion.CON_ERROR, conversacion(id).estado)
        // Sin pedirlo, la nube no se usó.
        assertEquals(emptyList<String>(), nube.transcritas)

        conversaciones.transcribirEnLaNube(id)
        conversaciones.procesar(id)

        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertEquals(3, nube.transcritas.size)
    }
}
