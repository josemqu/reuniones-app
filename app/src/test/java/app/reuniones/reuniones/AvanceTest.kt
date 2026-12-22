package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** El avance estimado de Transcribir y Resumir que se ve en el círculo de cada paso. */
class AvanceTest {

    private val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
    private val grabador = GrabadorFalso()
    private val transcriptor = TranscriptorFalso()
    private val resumidor = ResumidorFalso()
    private val repositorio = RepositorioEnMemoria()
    private val reuniones = Reuniones(repositorio, grabador, reloj, transcriptor, resumidor, ColaFalsa())

    private suspend fun grabada(duracion: Duration = Duration.ofMinutes(10)): Reunion {
        val reunion = reuniones.iniciar()
        reloj.avanzar(duracion)
        reuniones.terminarYTranscribir()
        return reunion
    }

    private suspend fun avance(id: Long) = reuniones.avance(id).first()

    private fun fraccion(a: AvanceDePaso?) = a!!.fraccion.toDouble()

    @Test
    fun sinReunionesAnterioresTranscribirSigueElTiempoPorDefecto() = runTest {
        // 10 minutos de audio a 4 segundos por minuto: se esperan 40 segundos.
        val reunion = grabada()
        var visto: AvanceDePaso? = null
        transcriptor.durante = {
            reloj.avanzar(Duration.ofSeconds(20))
            visto = avance(reunion.id)
        }

        reuniones.procesar(reunion.id)

        assertEquals(PasoProcesamiento.TRANSCRIBIR, visto!!.paso)
        assertEquals(0.5, fraccion(visto), 0.001)
    }

    @Test
    fun laEstimacionSeFrenaAntesDeCompletarse() = runTest {
        val reunion = grabada()
        var visto: AvanceDePaso? = null
        transcriptor.durante = {
            reloj.avanzar(Duration.ofMinutes(10))
            visto = avance(reunion.id)
        }

        reuniones.procesar(reunion.id)

        assertEquals(0.95, fraccion(visto), 0.001)
    }

    @Test
    fun alTerminarNoQuedaAvanceYSeGuardaCuantoTardoCadaPaso() = runTest {
        val reunion = grabada()
        transcriptor.durante = { reloj.avanzar(Duration.ofSeconds(25)) }
        resumidor.durante = { reloj.avanzar(Duration.ofSeconds(12)) }

        reuniones.procesar(reunion.id)

        assertNull(avance(reunion.id))
        val lista = reuniones.reunion(reunion.id).first()!!
        assertEquals(Duration.ofSeconds(25), lista.tiempoTranscribir)
        assertEquals(Duration.ofSeconds(12), lista.tiempoResumir)
    }

    @Test
    fun laEstimacionUsaLoQueTardaronLasReunionesAnteriores() = runTest {
        // La anterior tardó 60 s en transcribir 10 minutos: 6 s por minuto.
        val anterior = grabada()
        transcriptor.durante = { reloj.avanzar(Duration.ofSeconds(60)) }
        reuniones.procesar(anterior.id)

        // 20 minutos a 6 s por minuto: se esperan 120 s. A los 60 s va por la mitad.
        val nueva = grabada(Duration.ofMinutes(20))
        var visto: AvanceDePaso? = null
        transcriptor.durante = {
            reloj.avanzar(Duration.ofSeconds(60))
            visto = avance(nueva.id)
        }

        reuniones.procesar(nueva.id)

        assertEquals(0.5, fraccion(visto), 0.001)
    }

    @Test
    fun resumirTieneSuPropiaEstimacion() = runTest {
        // Sin datos, Resumir espera 1,5 s por minuto, con un mínimo de 15 s: 10 minutos esperan 15 s.
        val reunion = grabada()
        var visto: AvanceDePaso? = null
        resumidor.durante = {
            reloj.avanzar(Duration.ofSeconds(6))
            visto = avance(reunion.id)
        }

        reuniones.procesar(reunion.id)

        assertEquals(PasoProcesamiento.RESUMIR, visto!!.paso)
        assertEquals(0.4, fraccion(visto), 0.001)
    }

    @Test
    fun mientrasSubeElAudioElPrimerTramoMuestraLaSubidaReal() = runTest {
        val reunion = grabada()
        var subiendo: AvanceDePaso? = null
        var transcribiendo: AvanceDePaso? = null
        transcriptor.durante = {
            reloj.avanzar(Duration.ofSeconds(5))
            transcriptor.subir(0.5f)
            subiendo = avance(reunion.id)
            reloj.avanzar(Duration.ofSeconds(5))
            transcriptor.subir(1f)
            // Se esperaban 40 s y la subida tardó 10: quedan 30 s para el 70 % que sigue.
            reloj.avanzar(Duration.ofSeconds(15))
            transcribiendo = avance(reunion.id)
        }

        reuniones.procesar(reunion.id)

        assertEquals(0.15, fraccion(subiendo), 0.001)
        assertEquals(0.65, fraccion(transcribiendo), 0.001)
    }

    @Test
    fun unReintentoEmpiezaElCirculoDeNuevo() = runTest {
        val reunion = grabada()
        transcriptor.falla = TipoFallo.SERVIDOR
        transcriptor.durante = { reloj.avanzar(Duration.ofSeconds(30)) }
        reuniones.procesar(reunion.id)
        assertNull(avance(reunion.id))

        transcriptor.falla = null
        var visto: AvanceDePaso? = null
        transcriptor.durante = { visto = avance(reunion.id) }
        reuniones.procesar(reunion.id)

        assertEquals(0.0, fraccion(visto), 0.001)
    }

    @Test
    fun enElTelefonoElCirculoMuestraLoQueAvisaElTranscriptor() = runTest {
        val telefono = TranscriptorEnElTelefonoFalso()
        val modelo = AlmacenDelModeloFalso().apply { listo = true }
        val local = Reuniones(repositorio, grabador, reloj, transcriptor, resumidor, ColaFalsa(), transcriptorEnElTelefono = telefono, almacenDelModelo = modelo)
        val reunion = local.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        local.terminar()
        local.transcribir(reunion.id, FormaDeTranscripcion.EN_EL_TELEFONO)
        var visto: AvanceDePaso? = null
        telefono.durante = {
            telefono.avanzar(0.6f)
            visto = local.avance(reunion.id).first()
        }

        local.procesar(reunion.id)

        assertEquals(PasoProcesamiento.TRANSCRIBIR, visto!!.paso)
        assertEquals(0.6, fraccion(visto), 0.001)
    }
}
