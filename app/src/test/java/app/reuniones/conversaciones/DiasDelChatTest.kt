package app.reuniones.conversaciones

import app.reuniones.reuniones.EstadoReunion
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Elegir qué días del chat se guardan: las cuentas de cada opción y el corte por días enteros. */
@OptIn(ExperimentalCoroutinesApi::class)
class DiasDelChatTest {
    private val repositorio = RepositorioDeConversacionesEnMemoria()
    private val archivos = ArchivosDeChatsEnMemoria()
    private val conversaciones = Conversaciones(repositorio, archivos)

    // Del 21 al 30 de diciembre. El audio C no vino en el ZIP. Duran 60 s (A), 90 s (B) y 150 s (D).
    private val chat = ChatInventado(
        """
        21/12/2026, 10:00 - Ana Inventada: Arrancamos
        25/12/2026, 11:00 - Beto Inventado: PTT-A.opus (archivo adjunto)
        27/12/2026, 12:00 - Ana Inventada: Feliz navidad
        28/12/2026, 09:00 - Carla Inventada: PTT-B.opus (archivo adjunto)
        28/12/2026, 09:30 - Ana Inventada: Escuché
        29/12/2026, 18:00 - Beto Inventado: PTT-C.opus (archivo adjunto)
        30/12/2026, 08:00 - Ana Inventada: Buen día
        30/12/2026, 08:05 - Carla Inventada: PTT-D.opus (archivo adjunto)
        """.trimIndent(),
        listOf("PTT-A.opus", "PTT-B.opus", "PTT-D.opus"),
    )

    private fun dia(d: Int) = LocalDate.of(2026, 12, d)

    private fun hoja() = conversaciones.enLaHoja.value as ChatEnLaHoja.Leido

    private suspend fun leer(chat: ChatInventado = this.chat) {
        archivos.duracionesPorNombre += mapOf(
            "PTT-A.opus" to Duration.ofSeconds(60),
            "PTT-B.opus" to Duration.ofSeconds(90),
            "PTT-D.opus" to Duration.ofSeconds(150),
        )
        conversaciones.recibir(chat)
    }

    @Test
    fun `cada opcion dice sus mensajes, audios y minutos`() = runTest {
        leer()

        assertEquals(OpcionDeDias.ULTIMO_DIA, hoja().opcion)
        assertEquals(
            mapOf(
                OpcionDeDias.ULTIMO_DIA to CuentaDeDias(mensajes = 2, audios = 1, minutos = 3),
                // 90 s + 150 s: 4 min. El audio C no vino.
                OpcionDeDias.ULTIMOS_3 to CuentaDeDias(mensajes = 5, audios = 3, minutos = 4, audiosQueNoLlegaron = 1),
                // Del 24 al 30: se suma el audio A (60 s) y un mensaje de texto.
                OpcionDeDias.ULTIMOS_7 to CuentaDeDias(mensajes = 7, audios = 4, minutos = 5, audiosQueNoLlegaron = 1),
                OpcionDeDias.TODO to CuentaDeDias(mensajes = 8, audios = 4, minutos = 5, audiosQueNoLlegaron = 1),
            ),
            hoja().opciones,
        )
        assertEquals(hoja().opciones.getValue(OpcionDeDias.ULTIMO_DIA), hoja().cuenta)
    }

    @Test
    fun `los ultimos dias son dias del calendario hasta el ultimo con mensajes`() = runTest {
        leer()

        conversaciones.elegirDias(OpcionDeDias.ULTIMOS_3)
        assertEquals(dia(28)..dia(30), hoja().dias)
        conversaciones.elegirDias(OpcionDeDias.ULTIMOS_7)
        assertEquals(dia(24)..dia(30), hoja().dias)
        conversaciones.elegirDias(OpcionDeDias.TODO)
        assertEquals(dia(21)..dia(30), hoja().dias)
        conversaciones.elegirDias(OpcionDeDias.ULTIMO_DIA)
        assertEquals(dia(30)..dia(30), hoja().dias)
    }

    @Test
    fun `un audio que dura poco cuenta un minuto y uno que no se pudo medir no cuenta`() = runTest {
        leer()
        archivos.duracionesPorNombre["PTT-D.opus"] = Duration.ofSeconds(5)
        conversaciones.recibir(chat)
        assertEquals(1, hoja().cuenta.minutos)

        archivos.duracionesPorNombre["PTT-D.opus"] = null
        conversaciones.recibir(chat)
        assertEquals(CuentaDeDias(mensajes = 2, audios = 1, minutos = 0), hoja().cuenta)
    }

    @Test
    fun `crear guarda solo los dias elegidos y sus audios`() = runTest {
        leer()
        conversaciones.elegirDias(OpcionDeDias.ULTIMOS_3)
        conversaciones.elegirForma(null)
        conversaciones.crear()

        val id = (conversaciones.enLaHoja.value as ChatEnLaHoja.Creada).id
        val creada = conversaciones.conversacion(id).first()!!
        assertEquals(LocalDateTime.of(2026, 12, 28, 9, 0), creada.primerMensaje)
        assertEquals(LocalDateTime.of(2026, 12, 30, 8, 5), creada.ultimoMensaje)
        assertEquals(5 to 3, creada.cantidadDeMensajes to creada.cantidadDeAudios)
        assertEquals(EstadoReunion.SIN_TRANSCRIBIR, creada.estado)
        assertEquals(listOf(1, 2, 3, 4, 5), conversaciones.mensajes(id).first().map { it.numero })
        assertEquals(EstadoDeAudio.NO_LLEGO, conversaciones.mensajes(id).first()[2].audio!!.estado)
        // Del ZIP solo se sacan los audios de esos días.
        assertEquals(mapOf(creada.carpeta to listOf("PTT-B.opus", "PTT-D.opus")), archivos.carpetas)
    }

    @Test
    fun `todo el chat guarda todos los dias`() = runTest {
        leer()
        conversaciones.elegirDias(OpcionDeDias.TODO)
        conversaciones.crear()

        val id = (conversaciones.enLaHoja.value as ChatEnLaHoja.Creada).id
        val creada = conversaciones.conversacion(id).first()!!
        assertEquals(8, creada.cantidadDeMensajes)
        assertEquals(LocalDateTime.of(2026, 12, 21, 10, 0), creada.primerMensaje)
        assertEquals(listOf("PTT-A.opus", "PTT-B.opus", "PTT-D.opus"), archivos.carpetas.getValue(creada.carpeta))
    }

    @Test
    fun `otros dias arranca en el ultimo dia y se mueve de a un dia sin salir del chat`() = runTest {
        leer()
        conversaciones.elegirDias(OpcionDeDias.OTROS)
        assertEquals(dia(30)..dia(30), hoja().dias)

        conversaciones.moverDesde(-1)
        assertEquals(OpcionDeDias.OTROS, hoja().opcion)
        assertEquals(dia(29)..dia(30), hoja().dias)
        assertEquals(CuentaDeDias(mensajes = 3, audios = 2, minutos = 3, audiosQueNoLlegaron = 1), hoja().cuenta)

        // «Hasta» no pasa del último día, ni «Desde» de «Hasta».
        conversaciones.moverHasta(1)
        assertEquals(dia(29)..dia(30), hoja().dias)
        conversaciones.moverDesde(5)
        assertEquals(dia(30)..dia(30), hoja().dias)
        // «Desde» no pasa del primer día.
        conversaciones.moverDesde(-30)
        assertEquals(dia(21)..dia(30), hoja().dias)
        // «Hasta» no pasa por «Desde».
        conversaciones.moverHasta(-30)
        assertEquals(dia(21)..dia(21), hoja().dias)
        assertEquals(1, hoja().cuenta.mensajes)
    }

    @Test
    fun `mover un dia desde otra opcion pasa a otros dias con esos dias`() = runTest {
        leer()
        conversaciones.elegirDias(OpcionDeDias.ULTIMOS_3)

        conversaciones.moverDesde(1)

        assertEquals(OpcionDeDias.OTROS, hoja().opcion)
        assertEquals(dia(29)..dia(30), hoja().dias)
    }

    @Test
    fun `otros dias guarda solo el rango y no deja crear uno sin mensajes`() = runTest {
        leer()
        conversaciones.elegirDias(OpcionDeDias.OTROS)
        conversaciones.moverDesde(-4)
        conversaciones.moverHasta(-4)
        // Solo el 26, y ese día nadie escribió.
        assertEquals(dia(26)..dia(26), hoja().dias)
        assertEquals(CuentaDeDias(0, 0, 0), hoja().cuenta)

        conversaciones.crear()
        assertEquals(hoja(), conversaciones.enLaHoja.value)
        assertEquals(emptyList<Conversacion>(), repositorio.observarTodas().first())

        conversaciones.moverHasta(1)
        conversaciones.crear()
        val id = (conversaciones.enLaHoja.value as ChatEnLaHoja.Creada).id
        assertEquals(listOf("Feliz navidad"), conversaciones.mensajes(id).first().map { it.texto })
        assertEquals(LocalDateTime.of(2026, 12, 27, 12, 0), conversaciones.conversacion(id).first()!!.ultimoMensaje)
    }

    @Test
    fun `mientras se crea ya no se cambian los dias`() = runTest {
        val seguir = CompletableDeferred<Unit>()
        archivos.alGuardar = { seguir.await() }
        leer()
        conversaciones.elegirDias(OpcionDeDias.ULTIMOS_3)
        launch { conversaciones.crear() }
        runCurrent()
        val creando = hoja()
        assertTrue(creando.creando)

        conversaciones.elegirDias(OpcionDeDias.TODO)
        conversaciones.moverDesde(-1)
        assertEquals(creando, conversaciones.enLaHoja.value)

        seguir.complete(Unit)
        runCurrent()
        val id = (conversaciones.enLaHoja.value as ChatEnLaHoja.Creada).id
        assertEquals(5, conversaciones.conversacion(id).first()!!.cantidadDeMensajes)
    }

    @Test
    fun `un chat sin audios avisa y uno con audios perdidos cuenta cuantos no llegaron`() = runTest {
        leer(ChatInventado("30/12/2026, 09:06 - Ana Inventada: Hola"))
        assertTrue(hoja().sinAudios)
        assertEquals(0, hoja().cuenta.audios)

        leer()
        assertFalse(hoja().sinAudios)
        conversaciones.elegirDias(OpcionDeDias.ULTIMOS_3)
        assertEquals(1, hoja().cuenta.audiosQueNoLlegaron)
        conversaciones.elegirDias(OpcionDeDias.ULTIMO_DIA)
        assertEquals(0, hoja().cuenta.audiosQueNoLlegaron)
    }

    @Test
    fun `sin hoja no se puede elegir nada`() = runTest {
        conversaciones.elegirDias(OpcionDeDias.TODO)
        conversaciones.moverDesde(-1)
        assertNull(conversaciones.enLaHoja.value)
    }
}