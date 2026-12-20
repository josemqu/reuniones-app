package app.reuniones.ui.ajustes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.reuniones.claves.ProbadorDeClaves
import app.reuniones.claves.PruebaDeClave
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.claves.Ajustes
import app.reuniones.claves.Proveedor
import app.reuniones.ui.theme.Pizarra

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AjustesScreen(
    ajustes: Ajustes,
    onVolver: () -> Unit,
    onCambio: () -> Unit,
    probador: ProbadorDeClaves = remember { ProbadorDeClaves() },
) {
    val colores = Pizarra.colores
    val snackbar = remember { SnackbarHostState() }
    BackHandler(onBack = onVolver)
    Scaffold(
        containerColor = colores.fondo,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ajustes), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onVolver) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.volver))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colores.fondo),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Text(
                stringResource(R.string.ajustes_claves_texto),
                style = MaterialTheme.typography.bodyLarge,
                color = colores.tinta2,
            )
            Spacer(Modifier.height(24.dp))
            CampoClave(
                titulo = stringResource(R.string.clave_elevenlabs),
                proveedor = Proveedor.ELEVENLABS,
                ajustes = ajustes,
                probador = probador,
                snackbar = snackbar,
                onCambio = onCambio,
            )
            Spacer(Modifier.height(24.dp))
            CampoClave(
                titulo = stringResource(R.string.clave_anthropic),
                proveedor = Proveedor.ANTHROPIC,
                ajustes = ajustes,
                probador = probador,
                snackbar = snackbar,
                onCambio = onCambio,
            )
        }
    }
}

/** Lo que se muestra debajo de los botones de una clave. */
private sealed interface Aviso {
    data object NoSeGuardo : Aviso
    data object Probando : Aviso
    data class Prueba(val resultado: PruebaDeClave) : Aviso
}

@Composable
private fun CampoClave(
    titulo: String,
    proveedor: Proveedor,
    ajustes: Ajustes,
    probador: ProbadorDeClaves,
    snackbar: SnackbarHostState,
    onCambio: () -> Unit,
) {
    val colores = Pizarra.colores
    val scope = rememberCoroutineScope()
    var texto by remember { mutableStateOf("") }
    var guardada by remember { mutableStateOf(ajustes.vista(proveedor)) }
    var aviso by remember { mutableStateOf<Aviso?>(null) }
    val textoGuardada = stringResource(R.string.clave_guardada_aviso)
    val textoBorrada = stringResource(R.string.clave_borrada_aviso)

    fun probar() {
        val clave = ajustes.clave(proveedor) ?: return
        aviso = Aviso.Probando
        scope.launch { aviso = Aviso.Prueba(probador.probar(proveedor, clave)) }
    }

    Text(titulo, style = MaterialTheme.typography.titleMedium)
    Linea(
        ok = guardada != null,
        texto = guardada?.let { stringResource(R.string.clave_guardada, it) } ?: stringResource(R.string.clave_falta),
        color = if (guardada != null) colores.tinta2 else colores.pendientes,
    )
    OutlinedTextField(
        value = texto,
        onValueChange = { texto = it },
        label = { Text(stringResource(R.string.clave_pegar)) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(
            onClick = {
                val borrar = texto.isBlank()
                if (ajustes.guardar(proveedor, texto)) {
                    texto = ""
                    guardada = ajustes.vista(proveedor)
                    onCambio()
                    scope.launch { snackbar.showSnackbar(if (borrar) textoBorrada else textoGuardada) }
                    // Recién guardada: se prueba sola, así se sabe enseguida si sirve.
                    if (guardada != null) probar() else aviso = null
                } else {
                    aviso = Aviso.NoSeGuardo
                }
            },
            enabled = texto.isNotBlank(),
            modifier = Modifier.heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.guardar)) }
        OutlinedButton(
            onClick = { probar() },
            enabled = guardada != null && aviso != Aviso.Probando,
            modifier = Modifier.heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.probar)) }
    }
    when (val a = aviso) {
        null -> Unit
        Aviso.Probando -> Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            CircularProgressIndicator(Modifier.size(18.dp), color = colores.tinta, strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.clave_probando), style = MaterialTheme.typography.bodyMedium, color = colores.tinta2)
        }
        Aviso.NoSeGuardo -> Linea(ok = false, texto = stringResource(R.string.clave_no_se_guardo), color = colores.pendientes)
        is Aviso.Prueba -> {
            val funciona = a.resultado == PruebaDeClave.FUNCIONA
            Linea(
                ok = funciona,
                texto = stringResource(
                    when (a.resultado) {
                        PruebaDeClave.FUNCIONA -> R.string.clave_funciona
                        PruebaDeClave.NO_ES_VALIDA -> R.string.clave_no_es_valida
                        PruebaDeClave.SIN_CONEXION -> R.string.clave_sin_conexion
                        PruebaDeClave.NO_RESPONDIO -> R.string.clave_no_respondio
                    },
                ),
                color = if (funciona) colores.tinta else colores.pendientes,
            )
        }
    }
}

/** Una línea de estado con ícono: tilde si está bien, advertencia (en rojo) si pide atención. */
@Composable
private fun Linea(ok: Boolean, texto: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 8.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Icon(
            if (ok) Icons.Filled.CheckCircle else Icons.Filled.Warning,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(texto, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}
