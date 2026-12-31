package app.reuniones.reuniones

import app.reuniones.conversaciones.Audio
import app.reuniones.conversaciones.Autor
import app.reuniones.conversaciones.Conversacion
import app.reuniones.conversaciones.EstadoDeAudio
import app.reuniones.conversaciones.Mensaje
import app.reuniones.conversaciones.TipoDeMensaje
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** El texto del Resumen de una Conversación que se comparte con otras apps. */
class CompartirConversacionTest {

    private val textos = TextosParaCompartir(
        sinTitulo = "Reunión sin título",
        temas = "Temas",
        decisiones = "Decisiones",
        tareas = "Tareas",
        pendientes = "Pendientes",
        parteVacia = { parte -> "No hay $parte en esta Conversación." },
    )

    private fun conversacion(
        primero: LocalDateTime = LocalDateTime.parse("2026-12-27T10:00:00"),
        ultimo: LocalDateTime = LocalDateTime.parse("2026-12-28T18:30:00"),
        mensajes: Int = 14,
        audios: Int = 4,
        tituloPuesto: String? = null,
    ) = Conversacion(
        id = 1,
        nombreDelChat = "Club Inventado",
        tituloPuesto = tituloPuesto,
        autores = listOf(Autor(1, "Ana Inventada"), Autor(2, "Beto Inventado", nombrePuesto = "Beto")),
        primerMensaje = primero,
        ultimoMensaje = ultimo,
        cantidadDeMensajes = mensajes,
        cantidadDeAudios = audios,
        carpeta = "carpeta",
        estado = EstadoReunion.LISTA,
    )

    private val resumen = Resumen(
        titulo = "",
        temas = listOf("Lo que propuso Autor 2"),
        decisiones = listOf(Punto("Autor 1 lleva las sillas")),
        tareas = listOf(Tarea("Llevar las sillas", "Autor 1", "el sábado"), Tarea("Traer hielo", null, null)),
        pendientes = emptyList(),
    )

    @Test
    fun `los mensajes salen por dia, con hora, Autor y la Transcripcion de los audios`() {
        val mensajes = listOf(
            Mensaje(1, 1, LocalDateTime.parse("2026-12-27T10:00:00"), TipoDeMensaje.TEXTO, "¿Quién lleva las sillas?"),
            Mensaje(2, 2, LocalDateTime.parse("2026-12-28T09:05:00"), TipoDeMensaje.AUDIO, "", Audio(EstadoDeAudio.TRANSCRITO, transcripcion = "Las llevo yo")),
            Mensaje(3, 1, LocalDateTime.parse("2026-12-28T18:30:00"), TipoDeMensaje.FOTO, ""),
        )

        assertEquals(
            """
            Club Inventado
            27–28 de diciembre · 3 mensajes · 1 audio

            domingo 27 de diciembre
            [10:00] Ana Inventada: ¿Quién lleva las sillas?

            lunes 28 de diciembre
            [09:05] Beto: [audio] Las llevo yo
            [18:30] Ana Inventada: [foto]
            """.trimIndent(),
            mensajesParaCompartir(conversacion(), mensajes),
        )
    }

    @Test
    fun `manda solo el Resumen con el titulo y los dias, mensajes y audios`() {
        val texto = textoParaCompartir(conversacion(), resumen, textos)

        assertEquals(
            """
            Club Inventado
            27–28 de diciembre · 14 mensajes · 4 audios

            TEMAS
            - Lo que propuso Beto

            DECISIONES
            - Ana Inventada lleva las sillas

            TAREAS
            - Llevar las sillas (Ana Inventada · el sábado)
            - Traer hielo

            PENDIENTES
            No hay Pendientes en esta Conversación.
            """.trimIndent(),
            texto,
        )
    }

    @Test
    fun `lleva el titulo que puso el usuario`() {
        val texto = textoParaCompartir(conversacion(tituloPuesto = "Excursión del club"), resumen, textos)

        assertEquals("Excursión del club\n27–28 de diciembre · 14 mensajes · 4 audios", texto.lines().take(2).joinToString("\n"))
        assertFalse("Club Inventado" in texto)
    }

    @Test
    fun `un solo dia, un mensaje y un audio van en singular`() {
        val dia = LocalDateTime.parse("2026-12-28T09:00:00")
        val texto = textoParaCompartir(conversacion(primero = dia, ultimo = dia, mensajes = 1, audios = 1), resumen, textos)

        assertEquals("28 de diciembre · 1 mensaje · 1 audio", texto.lines()[1])
    }

    @Test
    fun `las cuentas grandes llevan punto de miles`() {
        val texto = textoParaCompartir(conversacion(mensajes = 13_331, audios = 1_200), resumen, textos)

        assertEquals("27–28 de diciembre · 13.331 mensajes · 1.200 audios", texto.lines()[1])
    }

    @Test
    fun `sin audios no dice nada de audios`() {
        val texto = textoParaCompartir(conversacion(audios = 0), resumen, textos)

        assertEquals("27–28 de diciembre · 14 mensajes", texto.lines()[1])
    }

    @Test
    fun `dias de dos meses o de dos años se dicen enteros`() {
        val mesesDistintos = textoParaCompartir(
            conversacion(LocalDateTime.parse("2026-11-30T10:00:00"), LocalDateTime.parse("2026-12-02T10:00:00")), resumen, textos,
        )
        val anosDistintos = textoParaCompartir(
            conversacion(LocalDateTime.parse("2026-12-31T23:00:00"), LocalDateTime.parse("2027-01-01T00:10:00")), resumen, textos,
        )

        assertEquals("30 de noviembre – 2 de diciembre · 14 mensajes · 4 audios", mesesDistintos.lines()[1])
        assertEquals("31 de diciembre de 2026 – 1 de enero de 2027 · 14 mensajes · 4 audios", anosDistintos.lines()[1])
    }
}
