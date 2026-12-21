package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Las líneas de aviso de arriba de la Lista: qué líneas tocan con cada combinación de marcas «Sin Saldo» y lecturas. */
class AvisosDeSaldoTest {

    private val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
    private val transcriptor = TranscriptorFalso()
    private val resumidor = ResumidorFalso()
    private val renueva = Instant.parse("2027-01-04T00:00:00Z")

    private fun conCreditos(creditos: Long) = Saldo(creditos = creditos, tope = 10_000, renovacion = renueva)

    private class Lector(var respuesta: Saldo) : LectorDeSaldo {
        override suspend fun leer() = respuesta
    }

    private class Almacen(var guardada: LecturaDeSaldo? = null) : AlmacenDeLecturaDeSaldo {
        override fun leer() = guardada
        override fun guardar(lectura: LecturaDeSaldo) { guardada = lectura }
        override fun descartar() { guardada = null }
    }

    private fun marca(puesta: Boolean) = AlmacenDeSinSaldoEnMemoria().apply { guardar(puesta) }

    private fun consulta(
        lector: Lector = Lector(conCreditos(5_000)),
        lectura: LecturaDeSaldo? = null,
        sinSaldoElevenLabs: Boolean = false,
    ) = ConsultaDeSaldo(lector, Almacen(lectura), reloj, sinSaldo = marca(sinSaldoElevenLabs))

    private fun reuniones(consulta: ConsultaDeSaldo, sinSaldoAnthropic: Boolean = false) = Reuniones(
        RepositorioEnMemoria(), GrabadorFalso(), reloj, transcriptor, resumidor, ColaFalsa(),
        sinSaldo = marca(sinSaldoAnthropic),
        consultaDeSaldo = consulta,
        esperaAntesDeLeerElSaldo = Duration.ZERO,
    )

    private suspend fun grabada(reuniones: Reuniones): Reunion {
        val reunion = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        reuniones.terminarYTranscribir()
        return reunion
    }

    @Test
    fun sinMarcasNiLecturasNoHayLineas() = runTest {
        assertEquals(emptyList<AvisoDeSaldo>(), reuniones(consulta()).avisosDeSaldo().first())
    }

    @Test
    fun unRechazoDeElevenLabsPorFaltaDeCreditoPoneLaLineaSinSaldoEnElevenLabs() = runTest {
        val reuniones = reuniones(consulta())
        val reunion = grabada(reuniones)
        transcriptor.falla = TipoFallo.SIN_CREDITOS

        reuniones.procesar(reunion.id)

        assertEquals(listOf(AvisoDeSaldo.SinSaldoElevenLabs), reuniones.avisosDeSaldo().first())
    }

    @Test
    fun laMarcaDeElevenLabsSobreviveAlCierreDeLaApp() = runTest {
        val almacenDeMarca = marca(false)
        val lector = Lector(conCreditos(5_000))
        val consulta = ConsultaDeSaldo(lector, Almacen(), reloj, sinSaldo = almacenDeMarca)
        val reuniones = reuniones(consulta)
        val reunion = grabada(reuniones)
        transcriptor.falla = TipoFallo.SIN_CREDITOS
        reuniones.procesar(reunion.id)

        val despues = reuniones(ConsultaDeSaldo(lector, Almacen(), reloj, sinSaldo = almacenDeMarca))

        assertEquals(listOf(AvisoDeSaldo.SinSaldoElevenLabs), despues.avisosDeSaldo().first())
    }

    @Test
    fun unRechazoDeAnthropicPoneLaLineaSinSaldoEnAnthropic() = runTest {
        val reuniones = reuniones(consulta())
        val reunion = grabada(reuniones)
        resumidor.falla = TipoFallo.SIN_CREDITOS

        reuniones.procesar(reunion.id)

        assertEquals(listOf(AvisoDeSaldo.SinSaldoAnthropic), reuniones.avisosDeSaldo().first())
    }

    @Test
    fun conDosServiciosSinSaldoSeVenDosLineas() = runTest {
        val reuniones = reuniones(consulta(sinSaldoElevenLabs = true), sinSaldoAnthropic = true)

        assertEquals(
            listOf(AvisoDeSaldo.SinSaldoElevenLabs, AvisoDeSaldo.SinSaldoAnthropic),
            reuniones.avisosDeSaldo().first(),
        )
    }

    @Test
    fun conSaldoBajoYSinSaldoEnAnthropicSeVenDosLineas() = runTest {
        val bajo = conCreditos(420)
        val reuniones = reuniones(consulta(lectura = LecturaDeSaldo(bajo, reloj.ahora())), sinSaldoAnthropic = true)

        assertEquals(
            listOf(AvisoDeSaldo.SaldoBajoElevenLabs(bajo), AvisoDeSaldo.SinSaldoAnthropic),
            reuniones.avisosDeSaldo().first(),
        )
    }

    @Test
    fun sinSaldoEnElevenLabsReemplazaAlSaldoBajo() = runTest {
        val bajo = conCreditos(420)
        val reuniones = reuniones(consulta(lectura = LecturaDeSaldo(bajo, reloj.ahora()), sinSaldoElevenLabs = true))

        assertEquals(listOf(AvisoDeSaldo.SinSaldoElevenLabs), reuniones.avisosDeSaldo().first())
    }

    @Test
    fun unaTranscripcionQueSaleBienBorraLaLineaDeElevenLabs() = runTest {
        val reuniones = reuniones(consulta(sinSaldoElevenLabs = true))

        reuniones.procesar(grabada(reuniones).id)

        assertEquals(emptyList<AvisoDeSaldo>(), reuniones.avisosDeSaldo().first())
    }

    @Test
    fun unResumenQueSaleBienBorraLaLineaDeAnthropic() = runTest {
        val reuniones = reuniones(consulta(), sinSaldoAnthropic = true)

        reuniones.procesar(grabada(reuniones).id)

        assertEquals(emptyList<AvisoDeSaldo>(), reuniones.avisosDeSaldo().first())
    }

    @Test
    fun unaLecturaNuevaConSaldoBorraLaLineaDeElevenLabs() = runTest {
        val consulta = consulta(lector = Lector(conCreditos(5_000)), sinSaldoElevenLabs = true)
        val reuniones = reuniones(consulta)

        consulta.consultar()

        assertEquals(emptyList<AvisoDeSaldo>(), reuniones.avisosDeSaldo().first())
    }

    @Test
    fun unaLecturaNuevaConPocoSaldoCambiaSinSaldoPorSaldoBajo() = runTest {
        val bajo = conCreditos(420)
        val consulta = consulta(lector = Lector(bajo), sinSaldoElevenLabs = true)
        val reuniones = reuniones(consulta)

        consulta.consultar()

        assertEquals(listOf(AvisoDeSaldo.SaldoBajoElevenLabs(bajo)), reuniones.avisosDeSaldo().first())
    }

    @Test
    fun unaLecturaConCeroCreditosNoBorraLaLineaDeElevenLabs() = runTest {
        val consulta = consulta(lector = Lector(conCreditos(0)), sinSaldoElevenLabs = true)
        val reuniones = reuniones(consulta)

        consulta.consultar()

        assertEquals(listOf(AvisoDeSaldo.SinSaldoElevenLabs), reuniones.avisosDeSaldo().first())
    }
}
