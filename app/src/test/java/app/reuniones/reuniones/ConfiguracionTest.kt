package app.reuniones.reuniones

import app.reuniones.reuniones.EstadoDeClave.FALTA
import app.reuniones.reuniones.EstadoDeClave.GUARDADA
import app.reuniones.reuniones.EstadoDeClave.INVALIDA
import app.reuniones.reuniones.PasoDeAjustes.RESUMEN
import app.reuniones.reuniones.PasoDeAjustes.TRANSCRIPCION
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfiguracionTest {

    @Test
    fun sinNadaFaltanLosDosPasosYSeAbreElPrimero() {
        val c = Configuracion(FALTA, FALTA, modeloListo = false)
        assertEquals(TituloDeAjustes.FALTAN_DOS, c.titulo)
        assertEquals(TRANSCRIPCION, c.pasoQueSeAbre())
    }

    @Test
    fun conSoloElevenLabsFaltaElResumen() {
        val c = Configuracion(GUARDADA, FALTA, modeloListo = false)
        assertEquals(TituloDeAjustes.FALTA_UNO, c.titulo)
        assertEquals(RESUMEN, c.pasoQueSeAbre())
    }

    @Test
    fun conSoloElModeloYaTranscribe() {
        val c = Configuracion(FALTA, FALTA, modeloListo = true)
        assertTrue(c.transcribe)
        assertEquals(RESUMEN, c.pasoQueSeAbre())
    }

    @Test
    fun conSoloAnthropicFaltaTranscribir() {
        val c = Configuracion(FALTA, GUARDADA, modeloListo = false)
        assertEquals(TituloDeAjustes.FALTA_UNO, c.titulo)
        assertEquals(TRANSCRIPCION, c.pasoQueSeAbre())
    }

    @Test
    fun conElModeloYAnthropicEstaListaSinElevenLabs() {
        val c = Configuracion(FALTA, GUARDADA, modeloListo = true)
        assertEquals(TituloDeAjustes.LISTA, c.titulo)
        assertNull(c.pasoQueSeAbre())
    }

    @Test
    fun unaClaveInvalidaQueDejaUnPasoSinHacerSeAnunciaEnElTitulo() {
        val c = Configuracion(GUARDADA, INVALIDA, modeloListo = false)
        assertEquals(TituloDeAjustes.ARREGLAR_UNA_CLAVE, c.titulo)
        assertTrue(c.conClaveInvalida(RESUMEN))
        assertEquals(RESUMEN, c.pasoQueSeAbre())
    }

    @Test
    fun conElModeloLaClaveInvalidaDeElevenLabsNoDeshaceElPaso() {
        val c = Configuracion(INVALIDA, GUARDADA, modeloListo = true)
        assertEquals(TituloDeAjustes.LISTA, c.titulo)
        assertFalse(c.conClaveInvalida(TRANSCRIPCION))
    }

    @Test
    fun conTodoHechoSeAbreElPasoQuePideAtencion() {
        val c = Configuracion(GUARDADA, GUARDADA, modeloListo = false)
        assertEquals(TRANSCRIPCION, c.pasoQueSeAbre(conAviso = setOf(TRANSCRIPCION)))
    }

    @Test
    fun unPasoSinHacerSeAbreAntesQueUnAviso() {
        val c = Configuracion(GUARDADA, FALTA, modeloListo = false)
        assertEquals(RESUMEN, c.pasoQueSeAbre(conAviso = setOf(TRANSCRIPCION)))
    }
}
