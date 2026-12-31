package app.reuniones.conversaciones

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull

class AbrirWhatsAppTest {
    @Test
    fun `sin WhatsApp instalado no hay a qué app abrir`() {
        assertNull(appDeWhatsAppInstalada { false })
    }

    @Test
    fun `abre WhatsApp si está instalado`() {
        assertEquals("com.whatsapp", appDeWhatsAppInstalada { it == "com.whatsapp" })
    }

    @Test
    fun `si solo está WhatsApp Business, abre esa`() {
        assertEquals("com.whatsapp.w4b", appDeWhatsAppInstalada { it == "com.whatsapp.w4b" })
    }

    @Test
    fun `si están las dos, prefiere WhatsApp`() {
        assertEquals("com.whatsapp", appDeWhatsAppInstalada { true })
    }
}
