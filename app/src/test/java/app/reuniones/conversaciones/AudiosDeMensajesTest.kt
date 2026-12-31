package app.reuniones.conversaciones

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class AudioFalso(val ruta: String, override val duracionMs: Int, val alTerminar: () -> Unit) : AudioAbierto {
    override var posicionMs = 0
    var suena = false
    var soltado = false
    override fun empezar() { suena = true }
    override fun pausar() { suena = false }
    override fun irA(ms: Int) { posicionMs = ms }
    override fun soltar() { suena = false; soltado = true }
    fun terminar() { suena = false; posicionMs = duracionMs; alTerminar() }
}

private class AbridorFalso : AbridorDeAudios {
    val abiertos = mutableListOf<AudioFalso>()
    var sinArchivo = false
    override fun abrir(ruta: String, alTerminar: () -> Unit): AudioAbierto? {
        if (sinArchivo) return null
        return AudioFalso(ruta, duracionMs = 10_000, alTerminar).also { abiertos += it }
    }
}

class AudiosDeMensajesTest {
    private val abridor = AbridorFalso()
    private val audios = AudiosDeMensajes(abridor)

    @Test
    fun reproducirUnAudioLoHaceSonar() {
        audios.alternar(3, "/a/3.opus")
        assertEquals(EstadoDeAudios(numero = 3, sonando = true, totalMs = 10_000), audios.estado.value)
        assertTrue(abridor.abiertos.single().suena)
    }

    @Test
    fun alternarDeNuevoLoPausaSinCerrarlo() {
        audios.alternar(3, "/a/3.opus")
        abridor.abiertos[0].posicionMs = 4_000
        audios.alternar(3, "/a/3.opus")
        assertEquals(false, audios.estado.value.sonando)
        assertEquals(4_000, audios.estado.value.posicionMs)
        assertEquals(1, abridor.abiertos.size)
        audios.alternar(3, "/a/3.opus")
        assertTrue(abridor.abiertos[0].suena)
        assertEquals(4_000, abridor.abiertos[0].posicionMs)
    }

    @Test
    fun suenaUnSoloAudioPorVez() {
        audios.alternar(3, "/a/3.opus")
        audios.alternar(5, "/a/5.opus")
        assertTrue(abridor.abiertos[0].soltado)
        assertTrue(abridor.abiertos[1].suena)
        assertEquals(5, audios.estado.value.numero)
        assertEquals(1, abridor.abiertos.count { it.suena })
    }

    @Test
    fun alTerminarNoSigueConElProximo() {
        audios.alternar(3, "/a/3.opus")
        abridor.abiertos[0].terminar()
        assertEquals(false, audios.estado.value.sonando)
        assertEquals(10_000, audios.estado.value.posicionMs)
        assertEquals(1, abridor.abiertos.size)
    }

    @Test
    fun unAudioTerminadoVuelveAEmpezarAlReproducir() {
        audios.alternar(3, "/a/3.opus")
        abridor.abiertos[0].terminar()
        audios.alternar(3, "/a/3.opus")
        assertTrue(abridor.abiertos[0].suena)
        assertEquals(0, abridor.abiertos[0].posicionMs)
        assertEquals(true, audios.estado.value.sonando)
    }

    @Test
    fun elFinalDeUnAudioCerradoNoTocaAlQueSuenaAhora() {
        audios.alternar(3, "/a/3.opus")
        val primero = abridor.abiertos[0]
        audios.alternar(5, "/a/5.opus")
        primero.alTerminar()
        assertEquals(true, audios.estado.value.sonando)
        assertEquals(5, audios.estado.value.numero)
    }

    @Test
    fun sonarDesdeElPrincipioArrancaUnAudioNuevo() {
        audios.sonarDesdeElPrincipio(7, "/a/7.opus")
        assertTrue(abridor.abiertos.single().suena)
        assertEquals(7, audios.estado.value.numero)
    }

    @Test
    fun sonarDesdeElPrincipioReiniciaElQueYaSuena() {
        audios.alternar(7, "/a/7.opus")
        abridor.abiertos[0].posicionMs = 6_000
        audios.sonarDesdeElPrincipio(7, "/a/7.opus")
        assertEquals(0, abridor.abiertos[0].posicionMs)
        assertTrue(abridor.abiertos[0].suena)
        assertEquals(1, abridor.abiertos.size)
    }

    @Test
    fun sonarDesdeElPrincipioCortaAlQueSuenaYReiniciaUnoEnPausa() {
        audios.alternar(3, "/a/3.opus")
        audios.sonarDesdeElPrincipio(5, "/a/5.opus")
        assertTrue(abridor.abiertos[0].soltado)
        assertTrue(abridor.abiertos[1].suena)
    }

    @Test
    fun irLlevaElAudioSinHacerloSonar() {
        audios.ir(3, "/a/3.opus", 2_500)
        assertEquals(2_500, audios.estado.value.posicionMs)
        assertEquals(false, audios.estado.value.sonando)
        assertEquals(false, abridor.abiertos.single().suena)
        audios.ir(3, "/a/3.opus", 99_999)
        assertEquals(10_000, audios.estado.value.posicionMs)
    }

    @Test
    fun laPosicionSeLeeMientrasSuena() {
        audios.alternar(3, "/a/3.opus")
        abridor.abiertos[0].posicionMs = 1_250
        audios.actualizarPosicion()
        assertEquals(1_250, audios.estado.value.posicionMs)
    }

    @Test
    fun siNoSePuedeAbrirNoSuenaNadaYSeAvisaDeCual() {
        audios.alternar(3, "/a/3.opus")
        abridor.sinArchivo = true
        audios.alternar(5, "/a/5.opus")
        assertTrue(abridor.abiertos[0].soltado)
        assertEquals(EstadoDeAudios(noSePudo = 5), audios.estado.value)
        assertNull(audios.estado.value.numero)
    }

    @Test
    fun soltarCortaElAudioYLoOlvida() {
        audios.alternar(3, "/a/3.opus")
        audios.soltar()
        assertTrue(abridor.abiertos[0].soltado)
        assertEquals(EstadoDeAudios(), audios.estado.value)
    }
}
