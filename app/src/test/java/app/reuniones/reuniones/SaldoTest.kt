package app.reuniones.reuniones

import java.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private val RENUEVA = Instant.parse("2027-01-04T00:00:00Z")

private class LectorDeSaldoFalso(private val respuesta: () -> Saldo) : LectorDeSaldo {
    var lecturas = 0
    override suspend fun leer(): Saldo { lecturas++; return respuesta() }
}

class SaldoTest {

    @Test
    fun elSaldoEsElTopeMenosLoGastado() {
        val saldo = Saldo.de(tope = 10_000, gastados = 3_660, renovacion = RENUEVA)
        assertEquals(6_340L, saldo.creditos)
        assertEquals(10_000L, saldo.tope)
    }

    @Test
    fun milCreditosSonUnaHoraDeAudio() {
        assertEquals(60L, Saldo.de(10_000, 9_000, RENUEVA).minutosDeAudio)
        assertEquals(380L, Saldo.de(10_000, 3_660, RENUEVA).minutosDeAudio) // 6 h 20 min
        assertEquals(59L, Saldo.de(10_000, 9_010, RENUEVA).minutosDeAudio)
    }

    @Test
    fun siSeGastoMasDelTopeElSaldoEsCero() {
        val saldo = Saldo.de(tope = 10_000, gastados = 10_500, renovacion = RENUEVA)
        assertEquals(0L, saldo.creditos)
        assertEquals(0f, saldo.fraccionDelTope, 0f)
    }

    @Test
    fun laBarraMuestraLoQueQuedaDelTope() {
        assertEquals(0.634f, Saldo.de(10_000, 3_660, RENUEVA).fraccionDelTope, 0.0001f)
        assertEquals(0f, Saldo.de(0, 0, RENUEVA).fraccionDelTope, 0f)
    }

    @Test
    fun consultarDevuelveElSaldoLeido() = runTest {
        val saldo = Saldo.de(10_000, 3_660, RENUEVA)
        assertEquals(EstadoDeSaldo.Disponible(saldo), ConsultaDeSaldo(LectorDeSaldoFalso { saldo }).consultar())
    }

    @Test
    fun consultarSinPermisoLoDice() = runTest {
        val lector = LectorDeSaldoFalso { throw FalloDeServicio(TipoFallo.SIN_PERMISO, "sin permiso") }
        assertEquals(EstadoDeSaldo.SinPermiso, ConsultaDeSaldo(lector).consultar())
    }

    @Test
    fun consultarSinConexionLoDice() = runTest {
        val lector = LectorDeSaldoFalso { throw FalloDeServicio(TipoFallo.SIN_CONEXION, "sin red") }
        assertEquals(EstadoDeSaldo.SinConexion, ConsultaDeSaldo(lector).consultar())
    }

    @Test
    fun otroFalloQuedaComoNoDisponible() = runTest {
        val lector = LectorDeSaldoFalso { throw FalloDeServicio(TipoFallo.SERVIDOR, "500") }
        assertEquals(EstadoDeSaldo.NoDisponible, ConsultaDeSaldo(lector).consultar())
    }
}
