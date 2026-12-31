package app.reuniones.conversaciones

import app.reuniones.reuniones.ColaDeProcesamiento
import app.reuniones.reuniones.Configuracion
import app.reuniones.reuniones.Costo
import app.reuniones.reuniones.ErrorProcesamiento
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.FalloDeServicio
import app.reuniones.reuniones.PasoProcesamiento
import app.reuniones.reuniones.Reloj
import app.reuniones.reuniones.ResultadoProcesamiento
import app.reuniones.reuniones.SinSaldoDeAnthropic
import app.reuniones.reuniones.Tarea
import app.reuniones.reuniones.TipoFallo
import app.reuniones.reuniones.conMencionesAMensajes
import app.reuniones.reuniones.decidirTrasFallo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Procesa una Conversación en segundo plano: por ahora, solo el Resumen de sus textos.
 * Cada fallo y cada espera se manejan con las mismas reglas que una Reunión ([decidirTrasFallo]).
 */
internal class ProcesadorDeConversaciones(
    private val repositorio: RepositorioDeConversaciones,
    private val resumidor: ResumidorDeConversacion,
    private val cola: ColaDeProcesamiento,
    private val marcaDeAnthropic: SinSaldoDeAnthropic,
    private val reloj: Reloj,
) {
    /** Cuida que leer, cambiar y guardar una Conversación pase sin que otro cambio se meta en el medio. */
    private val mutex = Mutex()

    /**
     * Hace lo que falta de la Conversación. Un fallo pasajero la deja esperando y pide reintentar más tarde.
     * Sin ningún texto que resumir no llama a Claude: la Conversación queda lista, sin Resumen.
     */
    suspend fun procesar(id: Long): ResultadoProcesamiento {
        val conversacion = repositorio.buscar(id) ?: return ResultadoProcesamiento.TERMINADO
        if (conversacion.estado !in PROCESABLES) return ResultadoProcesamiento.TERMINADO
        val mensajes = repositorio.mensajes(id)
        val pedido = pedidoDeResumen(conversacion.autores, mensajes)
        if (!pedido.hayTexto) {
            actualizar(id) { copy(estado = EstadoReunion.LISTA, error = null, fallosSeguidos = 0) }
            return ResultadoProcesamiento.TERMINADO
        }
        actualizar(id) { copy(estado = EstadoReunion.RESUMIENDO, error = null) }
        val inicio = reloj.marca()
        val fallo = try {
            val resumida = resumidor.resumirConversacion(pedido.mensajes, pedido.dias)
            marcaDeAnthropic.marcar(false)
            // El título de Claude se ignora y una Mención a un mensaje que no existe queda sin Mención.
            val resumen = resumida.resumen.copy(titulo = "").conMencionesAMensajes(mensajes.map { it.numero }.toSet())
            val tardo = reloj.marca() - inicio
            mutex.withLock {
                // Si la borraron mientras se resumía, no queda un Resumen suelto.
                val actual = repositorio.buscar(id) ?: return ResultadoProcesamiento.TERMINADO
                sumarCosto(
                    id,
                    Costo(
                        tokensEntrada = resumida.tokensEntrada,
                        tokensSalida = resumida.tokensSalida,
                        tokensEntradaUltimoResumen = resumida.tokensEntrada,
                        tokensSalidaUltimoResumen = resumida.tokensSalida,
                    ),
                )
                repositorio.guardarResumen(id, resumen)
                // Con el Resumen guardado ya está lista: si se corta acá, no se vuelve a pedir.
                repositorio.guardar(actual.copy(estado = EstadoReunion.LISTA, error = null, fallosSeguidos = 0, tiempoResumir = tardo))
            }
            return ResultadoProcesamiento.TERMINADO
        } catch (e: CancellationException) {
            // Android cortó el trabajo o se borró la Conversación: no queda «resumiendo», vuelve a esperar.
            withContext(NonCancellable) {
                actualizar(id) { if (estado == EstadoReunion.RESUMIENDO) copy(estado = EstadoReunion.ESPERANDO_PROCESAMIENTO) else this }
            }
            throw e
        } catch (e: FalloDeServicio) {
            // Un intento fallido que el servicio igual cobró suma al Costo.
            e.costo?.let { costo -> mutex.withLock { sumarCosto(id, costo) } }
            if (e.tipo == TipoFallo.SIN_CREDITOS) marcaDeAnthropic.marcar(true)
            e
        } catch (e: Exception) {
            // Un error que el adaptador no esperaba: se trata como un fallo pasajero del servicio.
            FalloDeServicio(TipoFallo.SERVIDOR, "Error inesperado al resumir", e)
        }
        return trasFallo(id, fallo.tipo, fallo.detalle)
    }

    private suspend fun trasFallo(id: Long, tipo: TipoFallo, detalle: String?): ResultadoProcesamiento {
        var resultado = ResultadoProcesamiento.TERMINADO
        actualizar(id) {
            val decision = decidirTrasFallo(tipo, fallosSeguidos)
            if (decision.reintentar) {
                resultado = ResultadoProcesamiento.REINTENTAR_MAS_TARDE
                copy(estado = EstadoReunion.ESPERANDO_PROCESAMIENTO, fallosSeguidos = decision.fallosSeguidos)
            } else {
                copy(
                    estado = EstadoReunion.CON_ERROR,
                    error = ErrorProcesamiento(PasoProcesamiento.RESUMIR, tipo, detalle),
                    fallosSeguidos = 0,
                )
            }
        }
        return resultado
    }

    /** El botón Reintentar: borra el error y vuelve a pedir el Resumen. */
    suspend fun reintentar(id: Long): Unit = mutex.withLock {
        val conversacion = repositorio.buscar(id) ?: return
        if (conversacion.estado != EstadoReunion.CON_ERROR) return
        repositorio.guardar(conversacion.copy(estado = EstadoReunion.ESPERANDO_PROCESAMIENTO, error = null, fallosSeguidos = 0))
        cola.programar(id, deNuevo = true)
    }

    /** Al volver de Ajustes: si falló por falta de clave y esa clave ya está, vuelve a procesar. */
    suspend fun reintentarSiFaltabaLaClave(id: Long, configuracion: Configuracion) {
        val error = repositorio.buscar(id)?.error ?: return
        if (error.tipo == TipoFallo.FALTA_CLAVE && configuracion.hayClavePara(error.paso)) reintentar(id)
    }

    /** Marca o desmarca una Tarea del Resumen. No hace nada si ya no existe. */
    suspend fun marcarTarea(id: Long, indice: Int, hecha: Boolean, esperada: Tarea? = null): Unit = mutex.withLock {
        val resumen = repositorio.resumen(id) ?: return
        if (indice !in resumen.tareas.indices) return
        // Si en ese lugar ahora hay otra Tarea (se rehízo el Resumen), no se marca una que el usuario no eligió.
        if (esperada != null && resumen.tareas[indice].copy(hecha = false) != esperada.copy(hecha = false)) return
        repositorio.guardarResumen(
            id,
            resumen.copy(tareas = resumen.tareas.mapIndexed { i, tarea: Tarea -> if (i == indice) tarea.copy(hecha = hecha) else tarea }),
        )
    }

    /** Cambia el título. En blanco, o igual al nombre del chat, no queda título puesto: vale el nombre del chat. */
    suspend fun cambiarTitulo(id: Long, titulo: String) {
        actualizar(id) { copy(tituloPuesto = titulo.trim().takeIf { it.isNotEmpty() && it != nombreDelChat }) }
    }

    /** Cambia una Conversación solo si todavía existe (pudo borrarse mientras se procesaba). */
    private suspend fun actualizar(id: Long, cambio: Conversacion.() -> Conversacion): Unit = mutex.withLock {
        val conversacion = repositorio.buscar(id) ?: return
        repositorio.guardar(conversacion.cambio())
    }

    /** Suma [costo] al de la Conversación, si todavía existe. Hay que llamarla con [mutex] tomado. */
    private suspend fun sumarCosto(id: Long, costo: Costo) {
        if (repositorio.buscar(id) == null) return
        repositorio.guardarCosto(id, repositorio.costo(id)?.plus(costo) ?: costo)
    }

    private companion object {
        /** Estados desde los que se puede procesar. Resumiendo: la app se cerró a mitad. */
        val PROCESABLES = setOf(EstadoReunion.ESPERANDO_PROCESAMIENTO, EstadoReunion.RESUMIENDO)
    }
}
