package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val RENUEVA = Instant.parse("2027-01-04T00:00:00Z")
private val AHORA = Instant.parse("2026-12-20T21:40:00Z")

private fun conCreditos(creditos: Long) = Saldo(creditos = creditos, tope = 10_000, renovacion = RENUEVA)

private class AlmacenDeLecturaEnMemoria(var guardada: LecturaDeSaldo? = null) : AlmacenDeLecturaDeSaldo {
    override fun leer() = guardada
    override fun guardar(lectura: LecturaDeSaldo) { guardada = lectura }
    override fun descartar() { guardada = null }
}

@OptIn(ExperimentalCoroutinesApi::class)
private class LectorQueAnota(private val scope: TestScope, var respuesta: Saldo) : LectorDeSaldo {
    val momentos = mutableListOf<Long>()
    override suspend fun leer(): Saldo { momentos += scope.currentTime; return respuesta }
}

/** El aviso de Saldo bajo: cuándo es bajo, cuándo se ve y cuándo la app lee el Saldo. */
@OptIn(ExperimentalCoroutinesApi::class)
class SaldoBajoTest {

    @Test
    fun menosDeMilCreditosEsBajo() {
        assertTrue(conCreditos(999).esBajo)
        assertEquals(false, conCreditos(1_000).esBajo)
        assertTrue(conCreditos(0).esBajo)
    }

    @Test
    fun sinNingunaLecturaNoHayAviso() = runTest {
        val reuniones = reuniones(LectorQueAnota(this, conCreditos(5_000)), AlmacenDeLecturaEnMemoria())
        assertNull(reuniones.saldoBajo().first())
    }

    @Test
    fun laUltimaLecturaGuardadaAvisaSinConexionNiLecturaNueva() = runTest {
        val almacen = AlmacenDeLecturaEnMemoria(LecturaDeSaldo(conCreditos(420), AHORA))
        val reuniones = reuniones(LectorQueAnota(this, conCreditos(5_000)), almacen)
        assertEquals(25L, reuniones.saldoBajo().first()?.minutosDeAudio)
    }

    @Test
    fun unaLecturaGuardadaConMilCreditosNoAvisa() = runTest {
        val almacen = AlmacenDeLecturaEnMemoria(LecturaDeSaldo(conCreditos(1_000), AHORA))
        assertNull(reuniones(LectorQueAnota(this, conCreditos(5_000)), almacen).saldoBajo().first())
    }

    @Test
    fun alTerminarDeProcesarUnaReunionLeeElSaldoUnosSegundosDespuesDeLaTranscripcion() = runTest {
        val lector = LectorQueAnota(this, conCreditos(420))
        val reuniones = reuniones(lector, AlmacenDeLecturaEnMemoria())
        val reunion = grabada(reuniones)
        val inicio = currentTime

        reuniones.procesar(reunion.id)

        assertEquals(1, lector.momentos.size)
        assertTrue(lector.momentos[0] - inicio >= 5_000)
        assertEquals(25L, reuniones.saldoBajo().first()?.minutosDeAudio)
    }

    @Test
    fun elAvisoSeVaCuandoUnaLecturaNuevaDaMilCreditosOMas() = runTest {
        val lector = LectorQueAnota(this, conCreditos(420))
        val almacen = AlmacenDeLecturaEnMemoria(LecturaDeSaldo(conCreditos(420), AHORA))
        val reuniones = reuniones(lector, almacen)
        lector.respuesta = conCreditos(1_000)

        reuniones.procesar(grabada(reuniones).id)

        assertNull(reuniones.saldoBajo().first())
    }

    @Test
    fun siLaTranscripcionYaEstabaHechaNoLeeElSaldo() = runTest {
        val lector = LectorQueAnota(this, conCreditos(420))
        val reuniones = reuniones(lector, AlmacenDeLecturaEnMemoria())
        val reunion = grabada(reuniones)
        reuniones.procesar(reunion.id)
        reuniones.rehacerResumen(reunion.id)
        lector.momentos.clear()

        reuniones.procesar(reunion.id)

        assertEquals(0, lector.momentos.size)
    }

    @Test
    fun elSaldoBajoNoBloqueaLaGrabacionNiLaTranscripcion() = runTest {
        val almacen = AlmacenDeLecturaEnMemoria(LecturaDeSaldo(conCreditos(0), AHORA))
        val reuniones = reuniones(LectorQueAnota(this, conCreditos(0)), almacen)

        val reunion = grabada(reuniones)
        reuniones.procesar(reunion.id)

        assertEquals(EstadoReunion.LISTA, reuniones.reunion(reunion.id).first()!!.estado)
    }

    private val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))

    private fun reuniones(lector: LectorDeSaldo, almacen: AlmacenDeLecturaDeSaldo) = Reuniones(
        RepositorioEnMemoria(), GrabadorFalso(), reloj, TranscriptorFalso(), ResumidorFalso(), ColaFalsa(),
        consultaDeSaldo = ConsultaDeSaldo(lector, almacen, reloj),
    )

    private suspend fun grabada(reuniones: Reuniones): Reunion {
        val reunion = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        reuniones.terminarYTranscribir()
        return reunion
    }
}
