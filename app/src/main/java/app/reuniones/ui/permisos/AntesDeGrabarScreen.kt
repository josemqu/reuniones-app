package app.reuniones.ui.permisos

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Settings
import app.reuniones.R
import app.reuniones.reuniones.AccionDePermiso
import app.reuniones.reuniones.AntesDeGrabar
import app.reuniones.reuniones.EstadoPermiso
import app.reuniones.ui.Trazo
import app.reuniones.reuniones.Configuracion
import app.reuniones.reuniones.PasoDeAjustes
import app.reuniones.reuniones.TituloDeAjustes
import app.reuniones.ui.theme.Pizarra

/**
 * Primer uso: Micrófono, Notificaciones y «Transcribir y resumir», cada una con su botón.
 * Se muestra hasta que los permisos estén dados; la configuración de Ajustes puede faltar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AntesDeGrabarScreen(
    estado: AntesDeGrabar,
    onMicrofono: (AccionDePermiso) -> Unit,
    onNotificaciones: (AccionDePermiso) -> Unit,
    configuracion: Configuracion,
    onAjustes: () -> Unit,
    onGrabar: () -> Unit,
    onVolver: (() -> Unit)?,
) {
    val colores = Pizarra.colores
    Scaffold(
        containerColor = colores.fondo,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.lista_titulo), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    if (onVolver != null) {
                        IconButton(onClick = onVolver) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.volver))
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onAjustes) {
                        Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.ajustes))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colores.fondo),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onGrabar,
                icon = { Box(Modifier.size(16.dp).background(colores.grabando, CircleShape)) },
                text = { Text(stringResource(R.string.grabar), style = MaterialTheme.typography.labelLarge) },
                containerColor = colores.tinta,
                contentColor = colores.fondo,
                shape = MaterialTheme.shapes.medium,
                elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                modifier = Modifier.padding(bottom = 12.dp),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Trazo(colores.tinta)
            Text(
                stringResource(R.string.permisos_titulo),
                style = MaterialTheme.typography.headlineMedium,
                color = colores.tinta,
                modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
            )
            val microfonoBloqueado = estado.microfono == EstadoPermiso.BLOQUEADO
            FilaPermiso(
                icono = R.drawable.ic_mic,
                nombre = R.string.permiso_microfono,
                para = stringResource(if (microfonoBloqueado) R.string.permiso_microfono_bloqueado else R.string.permiso_microfono_para),
                boton = if (microfonoBloqueado) R.string.abrir_ajustes_del_telefono else R.string.permitir,
                concedido = estado.microfono == EstadoPermiso.CONCEDIDO,
                principal = true,
                onClick = { onMicrofono(estado.accionMicrofono) },
            )
            HorizontalDivider(color = colores.divisor)
            FilaPermiso(
                icono = R.drawable.ic_notificaciones,
                nombre = R.string.permiso_notificaciones,
                para = stringResource(
                    if (estado.notificaciones == EstadoPermiso.BLOQUEADO) R.string.permiso_notificaciones_bloqueado
                    else R.string.permiso_notificaciones_para,
                ),
                boton = if (estado.notificaciones == EstadoPermiso.BLOQUEADO) R.string.abrir_ajustes_del_telefono else R.string.permitir,
                concedido = estado.notificaciones == EstadoPermiso.CONCEDIDO,
                principal = false,
                onClick = { onNotificaciones(estado.accionNotificaciones) },
            )
            HorizontalDivider(color = colores.divisor)
            FilaPermiso(
                icono = R.drawable.ic_key,
                nombre = R.string.permiso_configuracion,
                para = textoDeConfiguracion(configuracion),
                boton = R.string.ajustes,
                concedido = configuracion.lista,
                principal = false,
                onClick = onAjustes,
            )
        }
    }
}

/** Qué falta en Ajustes para transcribir y resumir. Dice lo mismo que el título de Ajustes. */
@Composable
private fun textoDeConfiguracion(configuracion: Configuracion): String = when (configuracion.titulo) {
    TituloDeAjustes.LISTA -> stringResource(R.string.configuracion_lista)
    TituloDeAjustes.ARREGLAR_UNA_CLAVE -> stringResource(
        R.string.configuracion_clave_invalida,
        if (configuracion.conClaveInvalida(PasoDeAjustes.TRANSCRIPCION)) "ElevenLabs" else "Anthropic",
    )
    TituloDeAjustes.FALTAN_DOS -> stringResource(R.string.configuracion_faltan_dos)
    TituloDeAjustes.FALTA_UNO -> stringResource(
        if (configuracion.transcribe) R.string.configuracion_falta_resumir else R.string.configuracion_falta_transcribir,
    )
}

@Composable
private fun FilaPermiso(
    icono: Int,
    nombre: Int,
    para: String,
    boton: Int,
    concedido: Boolean,
    principal: Boolean,
    onClick: () -> Unit,
) {
    val colores = Pizarra.colores
    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icono), contentDescription = null, tint = colores.tinta)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(nombre), style = MaterialTheme.typography.titleMedium, color = colores.tinta)
            Text(para, style = MaterialTheme.typography.bodyMedium, color = colores.tinta2)
        }
        Spacer(Modifier.width(12.dp))
        if (concedido) {
            Icon(painterResource(R.drawable.ic_check), contentDescription = stringResource(R.string.permiso_dado), tint = colores.decisiones, modifier = Modifier.size(24.dp))
        } else if (principal) {
            Button(
                onClick = onClick,
                modifier = Modifier.heightIn(min = 48.dp),
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(containerColor = colores.tinta, contentColor = colores.fondo),
            ) { Text(stringResource(boton), style = MaterialTheme.typography.labelLarge) }
        } else {
            FilledTonalButton(
                onClick = onClick,
                modifier = Modifier.heightIn(min = 48.dp),
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = colores.chip, contentColor = colores.tinta),
            ) { Text(stringResource(boton), style = MaterialTheme.typography.labelLarge) }
        }
    }
}
