package app.reuniones.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.reuniones.R
import app.reuniones.reuniones.ErrorProcesamiento
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.PasoProcesamiento
import app.reuniones.reuniones.TipoFallo
import app.reuniones.ui.theme.Pizarra

/** Estados en los que la app está trabajando en la Reunión y se muestra una barra de progreso. */
fun EstadoReunion.procesando(): Boolean =
    this == EstadoReunion.ESPERANDO_PROCESAMIENTO ||
        this == EstadoReunion.TRANSCRIBIENDO ||
        this == EstadoReunion.RESUMIENDO

/** El servicio que hace cada paso. Sirve para los mensajes de error. */
fun PasoProcesamiento.servicio(): String = when (this) {
    PasoProcesamiento.UNIR_PEDAZOS -> "Reuniones"
    PasoProcesamiento.TRANSCRIBIR -> "ElevenLabs"
    PasoProcesamiento.RESUMIR -> "Anthropic"
}

/** El error se arregla con la clave: faltante, inválida, sin créditos o sin permiso. */
fun ErrorProcesamiento.esDeClave(): Boolean =
    tipo == TipoFallo.FALTA_CLAVE || tipo == TipoFallo.CLAVE_INVALIDA ||
        tipo == TipoFallo.SIN_CREDITOS || tipo == TipoFallo.SIN_PERMISO

/** Reintentar puede arreglarlo. Un audio demasiado grande va a fallar igual. */
fun ErrorProcesamiento.sePuedeReintentar(): Boolean = tipo != TipoFallo.AUDIO_MUY_GRANDE

/** "No se pudo transcribir" o "No se pudo resumir". */
@Composable
fun tituloError(error: ErrorProcesamiento): String = when (error.paso) {
    PasoProcesamiento.UNIR_PEDAZOS -> stringResource(R.string.error_unir_pedazos)
    PasoProcesamiento.TRANSCRIBIR -> stringResource(R.string.error_transcribir)
    PasoProcesamiento.RESUMIR -> stringResource(R.string.error_resumir)
}

/** "La clave de ElevenLabs no es válida." */
@Composable
fun detalleError(error: ErrorProcesamiento): String {
    val servicio = error.paso.servicio()
    return when (error.tipo) {
        TipoFallo.FALTA_CLAVE -> stringResource(R.string.error_falta_clave, servicio)
        TipoFallo.CLAVE_INVALIDA -> stringResource(R.string.error_clave_invalida, servicio)
        TipoFallo.SIN_CREDITOS -> stringResource(
            if (error.paso == PasoProcesamiento.TRANSCRIBIR) R.string.error_sin_creditos_elevenlabs else R.string.error_sin_creditos,
            servicio,
        )
        TipoFallo.SIN_PERMISO -> stringResource(
            if (error.paso == PasoProcesamiento.TRANSCRIBIR) R.string.error_sin_permiso_elevenlabs else R.string.error_sin_permiso,
            servicio,
        )
        TipoFallo.LIMITE_DE_USO -> stringResource(R.string.error_limite, servicio)
        TipoFallo.SERVIDOR -> stringResource(R.string.error_servidor, servicio)
        TipoFallo.SIN_CONEXION -> stringResource(R.string.error_sin_conexion, servicio)
        TipoFallo.RECHAZADO -> if (error.detalle != null) {
            stringResource(R.string.error_rechazado_con_detalle, servicio, error.detalle)
        } else if (error.paso == PasoProcesamiento.RESUMIR) {
            stringResource(R.string.error_rechazado_resumen, servicio)
        } else {
            stringResource(R.string.error_rechazado, servicio)
        }
        TipoFallo.SIN_GRABACION -> stringResource(R.string.error_sin_grabacion)
        TipoFallo.AUDIO_MUY_GRANDE -> stringResource(R.string.error_audio_muy_grande, servicio)
        TipoFallo.FALTA_EL_MODELO -> stringResource(R.string.error_falta_el_modelo)
        TipoFallo.FALLO_EN_EL_TELEFONO -> stringResource(R.string.error_fallo_en_el_telefono)
        TipoFallo.RESUMEN_CORTADO -> stringResource(R.string.error_resumen_cortado)
        TipoFallo.FALLO_LA_DESCARGA -> if (error.detalle != null) {
            stringResource(R.string.error_fallo_la_descarga_con_causa, error.detalle)
        } else {
            stringResource(R.string.error_fallo_la_descarga)
        }
    }
}

/** Chip de estado: 28 dp, radio 8, ícono de 16 dp. Con error: fondo error-container y texto rojo. Con [brillo], el texto brilla. [detalle] reemplaza el nombre del estado. */
@Composable
fun ChipEstado(estado: EstadoReunion, modifier: Modifier = Modifier, brillo: Boolean = false, detalle: String? = null) {
    val colores = Pizarra.colores
    val (icono, texto) = when (estado) {
        EstadoReunion.SIN_TRANSCRIBIR -> R.drawable.ic_mic to R.string.estado_sin_transcribir
        EstadoReunion.ESPERANDO_PROCESAMIENTO -> R.drawable.ic_cloud_off to R.string.estado_esperando_internet
        EstadoReunion.TRANSCRIBIENDO -> R.drawable.ic_graphic_eq to R.string.estado_transcribiendo
        EstadoReunion.RESUMIENDO -> R.drawable.ic_graphic_eq to R.string.estado_resumiendo
        EstadoReunion.CON_ERROR -> R.drawable.ic_error to R.string.estado_con_error
        else -> return
    }
    val conError = estado == EstadoReunion.CON_ERROR
    val fondo = if (conError) MaterialTheme.colorScheme.errorContainer else colores.chip
    val tinta = if (conError) colores.pendientes else colores.tinta
    Row(
        modifier
            .heightIn(min = 28.dp)
            .background(fondo, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(painterResource(icono), contentDescription = null, tint = tinta, modifier = Modifier.size(16.dp))
        Text(detalle ?: stringResource(texto), color = if (brillo) colores.tinta2 else tinta, modifier = Modifier.brillo(brillo), style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp))
    }
}
