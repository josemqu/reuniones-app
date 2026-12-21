package app.reuniones.reuniones

import java.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private val RENUEVA = Instant.parse("2027-01-04T00:00:00Z")

private class AlmacenDeLecturaFalso(var guardada: LecturaDeSaldo? = null) : AlmacenDeLecturaDeSaldo {
    override fun leer() = guardada
    override fun guardar(lectura: LecturaDeSaldo) { guardada = lectura }
    override fun descartar() { guardada = null }
}

private val AHORA = Instant.parse("2026-12-20T21:40:00Z")

private fun consulta(lector: LectorDeSaldo, almacen: AlmacenDeLecturaDeSaldo = AlmacenDeLecturaFalso()) =
    ConsultaDeSaldo(lector, almacen, RelojFalso(AHORA))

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
        assertEquals(EstadoDeSaldo.Disponible(saldo), consulta(LectorDeSaldoFalso { saldo }).consultar())
    }

    @Test
    fun consultarSinPermisoLoDice() = runTest {
        val lector = LectorDeSaldoFalso { throw FalloDeServicio(TipoFallo.SIN_PERMISO, "sin permiso") }
        assertEquals(EstadoDeSaldo.SinPermiso, consulta(lector).consultar())
    }

    @Test
    fun consultarSinConexionLoDice() = runTest {
        val lector = LectorDeSaldoFalso { throw FalloDeServicio(TipoFallo.SIN_CONEXION, "sin red") }
        assertEquals(EstadoDeSaldo.SinConexion(null), consulta(lector).consultar())
    }

    @Test
    fun otroFalloQuedaComoNoDisponible() = runTest {
        val lector = LectorDeSaldoFalso { throw FalloDeServicio(TipoFallo.SERVIDOR, "500") }
        assertEquals(EstadoDeSaldo.NoDisponible, consulta(lector).consultar())
    }

    @Test
    fun cadaLecturaCorrectaSeGuardaConSuHora() = runTest {
        val saldo = Saldo.de(10_000, 3_660, RENUEVA)
        val almacen = AlmacenDeLecturaFalso()
        consulta(LectorDeSaldoFalso { saldo }, almacen).consultar()
        assertEquals(LecturaDeSaldo(saldo, AHORA), almacen.guardada)
    }

    @Test
    fun sinConexionYConLecturaGuardadaMuestraElDatoViejo() = runTest {
        val vieja = LecturaDeSaldo(Saldo.de(10_000, 3_660, RENUEVA), Instant.parse("2026-12-19T21:40:00Z"))
        val lector = LectorDeSaldoFalso { throw FalloDeServicio(TipoFallo.SIN_CONEXION, "sin red") }
        assertEquals(EstadoDeSaldo.SinConexion(vieja), consulta(lector, AlmacenDeLecturaFalso(vieja)).consultar())
    }

    @Test
    fun sinPermisoNoMuestraElDatoViejo() = runTest {
        val vieja = LecturaDeSaldo(Saldo.de(10_000, 3_660, RENUEVA), AHORA)
        val lector = LectorDeSaldoFalso { throw FalloDeServicio(TipoFallo.SIN_PERMISO, "sin permiso") }
        assertEquals(EstadoDeSaldo.SinPermiso, consulta(lector, AlmacenDeLecturaFalso(vieja)).consultar())
    }

    @Test
    fun alCambiarLaClaveSeDescartaLaLecturaGuardada() = runTest {
        val vieja = LecturaDeSaldo(Saldo.de(10_000, 3_660, RENUEVA), AHORA)
        val almacen = AlmacenDeLecturaFalso(vieja)
        val consulta = consulta(LectorDeSaldoFalso { throw FalloDeServicio(TipoFallo.SIN_CONEXION, "sin red") }, almacen)
        consulta.descartar()
        assertEquals(EstadoDeSaldo.SinConexion(null), consulta.consultar())
    }
}
