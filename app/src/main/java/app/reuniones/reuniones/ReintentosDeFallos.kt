package app.reuniones.reuniones

/** Qué hacer con una Reunión o una Conversación después de que un paso falló: [reintentar] y con cuántos [fallosSeguidos]. */
internal data class DecisionTrasFallo(val reintentar: Boolean, val fallosSeguidos: Int)

/**
 * Sin internet (o sin el modelo) se espera sin límite y no cuenta como intento.
 * Un fallo pasajero del servicio cuenta; al llegar a [Reuniones.INTENTOS_AUTOMATICOS] se muestra el error.
 * Una falla del teléfono se intenta [Reuniones.INTENTOS_EN_EL_TELEFONO] veces en total.
 * Lo que no es reintentable muestra el error enseguida.
 */
internal fun decidirTrasFallo(tipo: TipoFallo, fallosSeguidos: Int): DecisionTrasFallo {
    val espera = tipo == TipoFallo.SIN_CONEXION || tipo == TipoFallo.FALTA_EL_MODELO
    val fallos = if (espera) fallosSeguidos else fallosSeguidos + 1
    val limite = if (tipo == TipoFallo.FALLO_EN_EL_TELEFONO) Reuniones.INTENTOS_EN_EL_TELEFONO else Reuniones.INTENTOS_AUTOMATICOS
    return DecisionTrasFallo(reintentar = tipo.reintentable && fallos < limite, fallosSeguidos = fallos)
}
