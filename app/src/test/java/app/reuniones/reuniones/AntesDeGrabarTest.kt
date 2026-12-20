package app.reuniones.reuniones

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AntesDeGrabarTest {

    @Test
    fun concedidoEsConcedidoAunqueSePidioAntes() {
        assertEquals(EstadoPermiso.CONCEDIDO, estadoDelPermiso(concedido = true, pedidoAntes = true, sePuedePedirOtraVez = false))
    }

    @Test
    fun sinPedirNuncaEsPendiente() {
        assertEquals(EstadoPermiso.PENDIENTE, estadoDelPermiso(concedido = false, pedidoAntes = false, sePuedePedirOtraVez = false))
    }

    @Test
    fun negadoUnaVezSePuedePedirOtraVez() {
        assertEquals(EstadoPermiso.PENDIENTE, estadoDelPermiso(concedido = false, pedidoAntes = true, sePuedePedirOtraVez = true))
    }

    @Test
    fun negadoParaSiempreSoloSeCambiaEnLosAjustesDelSistema() {
        assertEquals(EstadoPermiso.BLOQUEADO, estadoDelPermiso(concedido = false, pedidoAntes = true, sePuedePedirOtraVez = false))
    }

    @Test
    fun seMuestraMientrasFalteUnPermiso() {
        assertTrue(AntesDeGrabar(EstadoPermiso.PENDIENTE, EstadoPermiso.CONCEDIDO).hayQueMostrarla)
        assertTrue(AntesDeGrabar(EstadoPermiso.CONCEDIDO, EstadoPermiso.BLOQUEADO).hayQueMostrarla)
    }

    @Test
    fun conLosPermisosDadosNoSeMuestraAunqueFaltenClaves() {
        assertFalse(AntesDeGrabar(EstadoPermiso.CONCEDIDO, EstadoPermiso.CONCEDIDO).hayQueMostrarla)
    }

    @Test
    fun micrófonoBloqueadoAbreLosAjustesDelSistema() {
        val pantalla = AntesDeGrabar(EstadoPermiso.BLOQUEADO, EstadoPermiso.PENDIENTE)
        assertEquals(AccionDePermiso.ABRIR_AJUSTES_DEL_SISTEMA, pantalla.accionMicrofono)
        assertEquals(AccionDePermiso.PEDIR, pantalla.accionNotificaciones)
    }

    @Test
    fun micrófonoPendienteSePide() {
        assertEquals(AccionDePermiso.PEDIR, AntesDeGrabar(EstadoPermiso.PENDIENTE, EstadoPermiso.PENDIENTE).accionMicrofono)
    }

    @Test
    fun permisoConcedidoNoTieneAccion() {
        assertEquals(AccionDePermiso.NINGUNA, AntesDeGrabar(EstadoPermiso.CONCEDIDO, EstadoPermiso.PENDIENTE).accionMicrofono)
    }
}
