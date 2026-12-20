package app.reuniones.reuniones

/** Cómo está un permiso del sistema. */
enum class EstadoPermiso {
    CONCEDIDO,
    /** Se puede pedir con el diálogo del sistema. */
    PENDIENTE,
    /** Negado para siempre: el sistema ya no muestra el diálogo. Solo se cambia en los ajustes del teléfono. */
    BLOQUEADO,
}

/** Qué hace el botón de una fila de «Antes de grabar». */
enum class AccionDePermiso { PEDIR, ABRIR_AJUSTES_DEL_SISTEMA, NINGUNA }

/**
 * Traduce lo que dice Android a un [EstadoPermiso].
 * Android no avisa si el permiso está bloqueado: se deduce de que se pidió antes y ya no se puede pedir.
 */
fun estadoDelPermiso(concedido: Boolean, pedidoAntes: Boolean, sePuedePedirOtraVez: Boolean): EstadoPermiso = when {
    concedido -> EstadoPermiso.CONCEDIDO
    pedidoAntes && !sePuedePedirOtraVez -> EstadoPermiso.BLOQUEADO
    else -> EstadoPermiso.PENDIENTE
}

/** La pantalla «Antes de grabar»: Micrófono y Notificaciones. Las claves pueden faltar. */
data class AntesDeGrabar(val microfono: EstadoPermiso, val notificaciones: EstadoPermiso) {
    val hayQueMostrarla: Boolean
        get() = microfono != EstadoPermiso.CONCEDIDO || notificaciones != EstadoPermiso.CONCEDIDO

    val accionMicrofono get() = accion(microfono)
    val accionNotificaciones get() = accion(notificaciones)

    private fun accion(estado: EstadoPermiso) = when (estado) {
        EstadoPermiso.CONCEDIDO -> AccionDePermiso.NINGUNA
        EstadoPermiso.PENDIENTE -> AccionDePermiso.PEDIR
        EstadoPermiso.BLOQUEADO -> AccionDePermiso.ABRIR_AJUSTES_DEL_SISTEMA
    }
}
