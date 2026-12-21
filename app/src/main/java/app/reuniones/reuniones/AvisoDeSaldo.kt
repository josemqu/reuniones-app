package app.reuniones.reuniones

/** Una línea de aviso arriba de la Lista de Reuniones. Nunca bloquea nada: tocarla abre Ajustes. */
sealed interface AvisoDeSaldo {
    /** El Saldo de ElevenLabs alcanza para menos de 1 hora de audio. */
    data class SaldoBajoElevenLabs(val saldo: Saldo) : AvisoDeSaldo
    /** ElevenLabs rechazó un pedido por falta de crédito. Reemplaza a [SaldoBajoElevenLabs]. */
    data object SinSaldoElevenLabs : AvisoDeSaldo
    /** Anthropic rechazó un pedido por falta de crédito. */
    data object SinSaldoAnthropic : AvisoDeSaldo
}
