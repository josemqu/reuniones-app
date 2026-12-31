package app.reuniones.conversaciones

import app.reuniones.conversaciones.ChatEnLaHoja.Motivo
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cómo se lee el texto de un chat, visto desde los mensajes de la Conversación. */
class LeerChatTest {
    private val conversaciones = Conversaciones(RepositorioDeConversacionesEnMemoria(), ArchivosDeChatsEnMemoria())
    private val marca = Char(0x200E)

    private suspend fun mensajes(texto: String, vararg adjuntos: String): List<Mensaje> =
        conversaciones.mensajes(conversaciones.crearDe(ChatInventado(texto, adjuntos.toList()))).first()

    private suspend fun visibles(texto: String, vararg adjuntos: String) = mensajes(texto, *adjuntos).map { it.textoVisible() }

    private suspend fun alLeer(chat: ChatInventado): ChatEnLaHoja? {
        conversaciones.recibir(chat)
        return conversaciones.enLaHoja.value
    }

    @Test
    fun `cada mensaje tiene su numero su Autor su fecha y su texto`() = runTest {
        val leidos = mensajes(
            """
            30/12/2026, 09:06 - Ana Inventada: Hola equipo
            30/12/2026, 14:27 - Beto Inventado: Nos vemos: a las 10
            30/12/2026, 14:28 - Ana Inventada: Dale
            """.trimIndent(),
        )
        assertEquals(listOf(1, 2, 3), leidos.map { it.numero })
        assertEquals(listOf(1, 2, 1), leidos.map { it.autor })
        assertEquals(LocalDateTime.of(2026, 12, 30, 14, 27), leidos[1].fecha)
        assertEquals("Nos vemos: a las 10", leidos[1].texto)
    }

    @Test
    fun `una linea sin fecha sigue el mensaje anterior`() = runTest {
        val texto = "30/12/2026, 09:06 - Ana Inventada: Hola\nsegunda línea\n\n10/12 - cuarta\n30/12/2026, 09:07 - Beto Inventado: Chau\n"
        assertEquals(listOf("Hola\nsegunda línea\n\n10/12 - cuarta", "Chau"), visibles(texto))
    }

    @Test
    fun `los avisos de WhatsApp no se guardan ni sus otras lineas`() = runTest {
        val texto = """
            30/12/2026, 09:05 - Los mensajes y las llamadas están cifrados de extremo a extremo.
            30/12/2026, 09:06 - Ana Inventada: Hola
            30/12/2026, 09:07 - Ana Inventada cambió la descripción del grupo
            sigue el aviso
            30/12/2026, 09:08 - Beto Inventado: Chau
        """.trimIndent()
        assertEquals(listOf("Hola", "Chau"), visibles(texto))
    }

    @Test
    fun `un mensaje editado queda con su texto final y uno eliminado con su marca`() = runTest {
        val texto = """
            30/12/2026, 14:28 - Ana Inventada: Nos vemos a las 10 <Se editó este mensaje.>
            30/12/2026, 14:29 - Ana Inventada: Eliminaste este mensaje.
            30/12/2026, 14:30 - Beto Inventado: Se eliminó este mensaje.
        """.trimIndent()
        assertEquals(listOf("Nos vemos a las 10", "[mensaje eliminado]", "[mensaje eliminado]"), visibles(texto))
    }

    @Test
    fun `cada adjunto tiene su marca y conserva el texto que lo acompaña`() = runTest {
        val texto = """
            30/12/2026, 10:00 - Ana Inventada: ${marca}IMG-20261230-WA0001.jpg (archivo adjunto)
            mirá esto
            30/12/2026, 10:01 - Ana Inventada: ${marca}VID-20261230-WA0002.mp4 (archivo adjunto)
            30/12/2026, 10:02 - Ana Inventada: Presupuesto final.pdf (archivo adjunto)
            30/12/2026, 10:03 - Ana Inventada: Vecino Inventado.vcf (archivo adjunto)
            30/12/2026, 10:04 - Ana Inventada: <Multimedia omitido>
        """.trimIndent()
        assertEquals(
            listOf("[foto]\nmirá esto", "[video]", "[documento]", "[contacto]", "[archivo que no llegó]"),
            visibles(texto, "IMG-20261230-WA0001.jpg"),
        )
    }

    @Test
    fun `un audio se une a su mensaje por el nombre aunque tenga la marca invisible`() = runTest {
        val leidos = mensajes(
            "30/12/2026, 14:27 - Beto Inventado: ${marca}PTT-20261230-WA0001.opus (archivo adjunto)\n" +
                "30/12/2026, 14:28 - Beto Inventado: PTT-20261230-WA0002.opus (archivo adjunto)",
            "PTT-20261230-WA0001.opus",
        )
        assertEquals(listOf(EstadoDeAudio.PENDIENTE, EstadoDeAudio.NO_LLEGO), leidos.map { it.audio?.estado })
        assertTrue(leidos[0].audio!!.ruta!!.endsWith("PTT-20261230-WA0001.opus"))
        assertEquals(null, leidos[1].audio!!.ruta)
        assertEquals(listOf("[audio]", "[audio que no llegó]"), leidos.map { it.textoVisible() })
    }

    @Test
    fun `el dia y el mes pueden venir sin cero`() = runTest {
        assertEquals(LocalDateTime.of(2027, 1, 3, 9, 5), mensajes("3/1/2027, 9:05 - Ana Inventada: Hola").single().fecha)
    }

    @Test
    fun `en el mismo minuto el orden lo da el archivo`() = runTest {
        val texto = (1..5).joinToString("\n") { "30/12/2026, 14:27 - Autor ${it % 2}: mensaje $it" }
        assertEquals((1..5).map { "mensaje $it" }, visibles(texto))
    }

    @Test
    fun `si ninguna linea tiene el formato no se pudo leer`() = runTest {
        val desconocidos = listOf(
            ChatInventado("Hola\nesto no es un chat"),
            // Hora de 12 horas y otro idioma: no se leen.
            ChatInventado("12/30/26, 9:05 AM - Ana Inventada: Hello"),
            ChatInventado(""),
            // Solo un aviso: no hay ningún mensaje.
            ChatInventado("30/12/2026, 09:05 - Los mensajes y las llamadas están cifrados de extremo a extremo."),
            ChatInventado(texto = null, adjuntos = listOf("foto.jpg")),
        )
        for (chat in desconocidos) assertEquals(ChatEnLaHoja.NoSePudo(Motivo.FORMATO_DESCONOCIDO), alLeer(chat))
        assertEquals(emptyList<Any>(), conversaciones.filas().first())
    }

    @Test
    fun `el nombre del chat sale del archivo de texto o del ZIP`() = runTest {
        val hola = "30/12/2026, 09:06 - Ana Inventada: Hola"
        fun leido(nombre: String) = ChatEnLaHoja.Leido(nombre, LocalDate.of(2026, 12, 30), mensajes = 1, audios = 0)

        assertEquals(leido("Ana v. 2"), alLeer(ChatInventado(hola, nombre = "x.zip", archivoDeTexto = "Chat de WhatsApp con Ana v. 2.txt")))
        assertEquals(leido("Ana"), alLeer(ChatInventado(hola, nombre = "Chat de WhatsApp con Ana.zip", archivoDeTexto = "_chat.txt")))
        assertEquals(leido("Mi chat"), alLeer(ChatInventado(hola, nombre = "Mi chat.zip", archivoDeTexto = "_chat.txt")))
    }
}
