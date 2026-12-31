package app.reuniones.conversaciones

import java.time.Duration
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** El límite de 600.000 tokens estimados para un solo Resumen: 1 cada 2 caracteres de lo que se manda y 400 por minuto de audio. */
@OptIn(ExperimentalCoroutinesApi::class)
class LargoMaximoTest {
    private val repositorio = RepositorioDeConversacionesEnMemoria()
    private val archivos = ArchivosDeChatsEnMemoria()
    private val resumidor = ResumidorDeConversacionFalso()
    private val conversaciones = Conversaciones(repositorio, archivos, resumidor)

    private fun dia(d: Int) = LocalDate.of(2026, 12, d)

    private fun hoja() = conversaciones.enLaHoja.value as ChatEnLaHoja.Leido

    /** Un chat corto: la hoja lo lee y todo lo que lo hace largo son las instrucciones que se le suman. */
    private val corto = ChatInventado("30/12/2026, 10:00 - Ana Inventada: Hola\n30/12/2026, 10:05 - Beto Inventado: Dale")

    /** Hace que el pedido del último día mida justo [caracteres], con instrucciones de relleno. */
    private fun medir(caracteres: Int) {
        resumidor.instrucciones = ""
        conversaciones.elegirDias(OpcionDeDias.OTROS)
        val (mensajes, dias) = resumidor.medidos.last()
        val base = mensajes.length + 1 + dias.length
        resumidor.instrucciones = "x".repeat(caracteres - base)
        conversaciones.elegirDias(OpcionDeDias.OTROS)
    }

    @Test
    fun `justo en el limite entra`() = runTest {
        conversaciones.recibir(corto)

        medir(1_200_000)

        assertTrue(hoja().entra)
        assertNull(hoja().usarDesde)
    }

    @Test
    fun `justo debajo del limite entra`() = runTest {
        conversaciones.recibir(corto)

        medir(1_199_999)

        assertTrue(hoja().entra)
    }

    @Test
    fun `justo arriba del limite no entra y Crear no crea nada`() = runTest {
        conversaciones.recibir(corto)

        medir(1_200_001)
        conversaciones.crear()

        assertFalse(hoja().entra)
        assertFalse(hoja().creando)
        assertTrue(repositorio.observarTodas().first().isEmpty())
    }

    @Test
    fun `el pedido que se mide es el que se manda, con sus numeros y sus instrucciones`() = runTest {
        conversaciones.recibir(corto)

        val (mensajes, _) = resumidor.medidos.last()
        assertTrue(mensajes, mensajes.startsWith("[1] 30/12/2026 10:00 · Autor 1 (Ana Inventada): Hola\n[2] "))
        assertTrue(hoja().entra)

        resumidor.instrucciones = "x".repeat(1_200_000)
        conversaciones.elegirDias(OpcionDeDias.OTROS)
        assertFalse(hoja().entra)
    }

    @Test
    fun `cada minuto de audio suma 400 tokens y lo que no llego no suma`() = runTest {
        archivos.duracionesPorNombre += mapOf("PTT-A.opus" to Duration.ofMinutes(60), "PTT-B.opus" to Duration.ofSeconds(30))
        conversaciones.recibir(
            ChatInventado(
                "30/12/2026, 10:00 - Ana Inventada: PTT-A.opus (archivo adjunto)\n30/12/2026, 10:05 - Beto Inventado: PTT-B.opus (archivo adjunto)\n" +
                    "30/12/2026, 10:06 - Beto Inventado: PTT-C.opus (archivo adjunto)",
                listOf("PTT-A.opus", "PTT-B.opus"),
            ),
        )

        // 60 min y 30 s = 3.630 s: 24.200 tokens de audio. Con 1.151.600 caracteres son 600.000 justos.
        medir(2 * (600_000 - 24_200))
        assertTrue(hoja().entra)

        medir(2 * (600_000 - 24_200) + 1)
        assertFalse(hoja().entra)
    }

    // Diez días, del 21 al 30, con un mensaje de 300.000 caracteres cada uno: tres días entran y cuatro no.
    private fun chatLargo(ultimoDia: Int = 300_000): ChatInventado {
        val lineas = (21..30).joinToString("\n") { d ->
            "$d/12/2026, 10:00 - Ana Inventada: " + "a".repeat(if (d == 30) ultimoDia else 300_000)
        }
        return ChatInventado(lineas)
    }

    @Test
    fun `si no entra, ofrece los ultimos dias que entran`() = runTest {
        conversaciones.recibir(chatLargo())

        conversaciones.elegirDias(OpcionDeDias.TODO)

        assertFalse(hoja().entra)
        assertEquals(dia(28), hoja().usarDesde)
    }

    @Test
    fun `el boton elige esos dias, entra y se puede crear`() = runTest {
        conversaciones.recibir(chatLargo())
        conversaciones.elegirDias(OpcionDeDias.TODO)

        conversaciones.usarLosDiasQueEntran()

        assertEquals(dia(28)..dia(30), hoja().dias)
        assertEquals(OpcionDeDias.OTROS, hoja().opcion)
        assertTrue(hoja().entra)
        assertNull(hoja().usarDesde)
        assertEquals(3, hoja().cuenta.mensajes)

        conversaciones.crear()

        val creada = repositorio.observarTodas().first().single()
        assertEquals(3, creada.cantidadDeMensajes)
    }

    @Test
    fun `un dia mas ya no entra`() = runTest {
        conversaciones.recibir(chatLargo())

        conversaciones.elegirDias(OpcionDeDias.TODO)
        conversaciones.usarLosDiasQueEntran()
        conversaciones.moverDesde(-1)

        assertFalse(hoja().entra)
        assertEquals(dia(28), hoja().usarDesde)
    }

    @Test
    fun `si un solo dia no entra, no hay boton`() = runTest {
        conversaciones.recibir(chatLargo(ultimoDia = 1_300_000))

        assertEquals(OpcionDeDias.ULTIMO_DIA, hoja().opcion)
        assertFalse(hoja().entra)
        assertNull(hoja().usarDesde)

        val antes = hoja()
        conversaciones.usarLosDiasQueEntran()
        assertEquals(antes, hoja())
    }

    @Test
    fun `el boton parte de Hasta, no del ultimo dia del chat`() = runTest {
        conversaciones.recibir(chatLargo())
        conversaciones.elegirDias(OpcionDeDias.TODO)
        conversaciones.moverHasta(-2)

        // Del 21 al 28: tres días son del 26 al 28.
        assertEquals(dia(26), hoja().usarDesde)
        conversaciones.usarLosDiasQueEntran()
        assertEquals(dia(26)..dia(28), hoja().dias)
    }
}
