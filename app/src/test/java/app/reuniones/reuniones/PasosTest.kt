package app.reuniones.reuniones

import app.reuniones.reuniones.AccionDeError.IR_A_AJUSTES
import app.reuniones.reuniones.AccionDeError.REINTENTAR
import app.reuniones.reuniones.EstadoPaso.EN_CURSO
import app.reuniones.reuniones.EstadoPaso.FALLO
import app.reuniones.reuniones.EstadoPaso.HECHO
import app.reuniones.reuniones.EstadoPaso.PENDIENTE
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Los tres pasos que ve el usuario mientras se procesa una Reunión, y la acción útil si falla. */
class PasosTest {

    private fun estados(estado: EstadoReunion, error: ErrorProcesamiento? = null, transcrita: Boolean = false) =
        pasosDeProcesamiento(estado, error, transcrita).map { it.estado }

    @Test
    fun siempreHayTresPasosEnOrden() {
        assertEquals(
            listOf(PasoVisible.GRABACION, PasoVisible.TRANSCRIPCION, PasoVisible.RESUMEN),
            pasosDeProcesamiento(EstadoReunion.TRANSCRIBIENDO, null, false).map { it.paso },
        )
    }

    @Test
    fun transcribiendoMarcaLaTranscripcionEnCurso() {
        assertEquals(listOf(HECHO, EN_CURSO, PENDIENTE), estados(EstadoReunion.TRANSCRIBIENDO))
    }

    @Test
    fun resumiendoDejaLaTranscripcionHecha() {
        assertEquals(listOf(HECHO, HECHO, EN_CURSO), estados(EstadoReunion.RESUMIENDO, transcrita = true))
    }

    @Test
    fun esperandoInternetMuestraLosTresPasosSinNingunoEnCurso() {
        assertEquals(listOf(HECHO, PENDIENTE, PENDIENTE), estados(EstadoReunion.ESPERANDO_PROCESAMIENTO))
        assertEquals(listOf(HECHO, HECHO, PENDIENTE), estados(EstadoReunion.ESPERANDO_PROCESAMIENTO, transcrita = true))
    }

    @Test
    fun conErrorAlResumirLaTranscripcionQuedaHechaYElResumenFalla() {
        val error = ErrorProcesamiento(PasoProcesamiento.RESUMIR, TipoFallo.CLAVE_INVALIDA)
        assertEquals(listOf(HECHO, HECHO, FALLO), estados(EstadoReunion.CON_ERROR, error, transcrita = true))
    }

    @Test
    fun conErrorAlTranscribirElResumenQuedaPendiente() {
        val error = ErrorProcesamiento(PasoProcesamiento.TRANSCRIBIR, TipoFallo.SERVIDOR)
        assertEquals(listOf(HECHO, FALLO, PENDIENTE), estados(EstadoReunion.CON_ERROR, error))
    }

    @Test
    fun siNoSePudoArmarLaGrabacionFallaElPrimerPaso() {
        val error = ErrorProcesamiento(PasoProcesamiento.UNIR_PEDAZOS, TipoFallo.SIN_GRABACION)
        assertEquals(listOf(FALLO, PENDIENTE, PENDIENTE), estados(EstadoReunion.CON_ERROR, error))
    }

    @Test
    fun listaTieneTodosLosPasosHechos() {
        assertEquals(listOf(HECHO, HECHO, HECHO), estados(EstadoReunion.LISTA, transcrita = true))
    }

    @Test
    fun cuentaLosHablantesDistintosDeLaTranscripcion() {
        val segmentos = listOf(1, 2, 1, 4).map { Segmento(it, Duration.ZERO, Duration.ofSeconds(1), "x") }
        assertEquals(3, cantidadHablantes(segmentos))
        assertEquals(0, cantidadHablantes(emptyList()))
    }

    @Test
    fun sinClaveLaUnicaAccionEsIrAAjustes() {
        assertEquals(listOf(IR_A_AJUSTES), ErrorProcesamiento(PasoProcesamiento.RESUMIR, TipoFallo.FALTA_CLAVE).acciones())
    }

    @Test
    fun conClaveInvalidaSeOfreceIrAAjustesYReintentar() {
        assertEquals(
            listOf(IR_A_AJUSTES, REINTENTAR),
            ErrorProcesamiento(PasoProcesamiento.RESUMIR, TipoFallo.CLAVE_INVALIDA).acciones(),
        )
    }

    @Test
    fun sinCreditosOSinPermisoOfreceIrAAjustesYReintentar() {
        for (tipo in listOf(TipoFallo.SIN_CREDITOS, TipoFallo.SIN_PERMISO)) {
            assertEquals(
                listOf(IR_A_AJUSTES, REINTENTAR),
                ErrorProcesamiento(PasoProcesamiento.TRANSCRIBIR, tipo).acciones(),
            )
        }
    }

    @Test
    fun unFalloPasajeroSoloSeReintenta() {
        assertEquals(listOf(REINTENTAR), ErrorProcesamiento(PasoProcesamiento.TRANSCRIBIR, TipoFallo.SERVIDOR).acciones())
    }

    @Test
    fun unAudioDemasiadoGrandeNoOfreceNada() {
        assertEquals(emptyList<AccionDeError>(), ErrorProcesamiento(PasoProcesamiento.TRANSCRIBIR, TipoFallo.AUDIO_MUY_GRANDE).acciones())
    }

    @Test
    fun alVolverDeAjustesSeReintentaLaReunionQueFaltabaLaClave() = runTest {
        val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
        val transcriptor = TranscriptorFalso().apply { falla = TipoFallo.FALTA_CLAVE }
        val cola = ColaFalsa()
        val reuniones = Reuniones(RepositorioEnMemoria(), GrabadorFalso(), reloj, transcriptor, ResumidorFalso(), cola)
        val reunion = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        reuniones.terminarYTranscribir()
        reuniones.procesar(reunion.id)
        assertEquals(EstadoReunion.CON_ERROR, reuniones.reunion(reunion.id).first()?.estado)
        val reprogramadasAntes = cola.reprogramadas.size

        transcriptor.falla = null
        reuniones.reintentarSiFaltabaLaClave(reunion.id, SOLO_ELEVENLABS)

        assertEquals(reprogramadasAntes + 1, cola.reprogramadas.size)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, reuniones.reunion(reunion.id).first()?.estado)
    }

    @Test
    fun siFaltaLaClaveDelResumenAlcanzaConEsaClave() = runTest {
        val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
        val resumidor = ResumidorFalso().apply { falla = TipoFallo.FALTA_CLAVE }
        val reuniones = Reuniones(RepositorioEnMemoria(), GrabadorFalso(), reloj, TranscriptorFalso(), resumidor, ColaFalsa())
        val reunion = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        reuniones.terminarYTranscribir()
        reuniones.procesar(reunion.id)
        assertEquals(PasoProcesamiento.RESUMIR, reuniones.reunion(reunion.id).first()?.error?.paso)

        // Con la clave del otro servicio no sigue: el Resumen volvería a fallar.
        reuniones.reintentarSiFaltabaLaClave(reunion.id, SOLO_ELEVENLABS)
        assertEquals(EstadoReunion.CON_ERROR, reuniones.reunion(reunion.id).first()?.estado)

        // Sin la clave de ElevenLabs, como quien transcribe en el teléfono.
        reuniones.reintentarSiFaltabaLaClave(reunion.id, Configuracion(EstadoDeClave.FALTA, EstadoDeClave.GUARDADA, modeloListo = true))
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, reuniones.reunion(reunion.id).first()?.estado)
    }

    @Test
    fun otroErrorNoSeReintentaAlVolverDeAjustes() = runTest {
        val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
        val transcriptor = TranscriptorFalso().apply { falla = TipoFallo.CLAVE_INVALIDA }
        val cola = ColaFalsa()
        val reuniones = Reuniones(RepositorioEnMemoria(), GrabadorFalso(), reloj, transcriptor, ResumidorFalso(), cola)
        val reunion = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        reuniones.terminarYTranscribir()
        reuniones.procesar(reunion.id)

        reuniones.reintentarSiFaltabaLaClave(reunion.id, SOLO_ELEVENLABS)

        assertEquals(EstadoReunion.CON_ERROR, reuniones.reunion(reunion.id).first()?.estado)
    }
}

private val SOLO_ELEVENLABS = Configuracion(EstadoDeClave.GUARDADA, EstadoDeClave.FALTA, modeloListo = false)
