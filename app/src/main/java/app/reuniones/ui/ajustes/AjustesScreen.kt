package app.reuniones.ui.ajustes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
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
fun AjustesScreen(ajustes: Ajustes, onVolver: () -> Unit, onCambio: () -> Unit) {
    val colores = Pizarra.colores
    BackHandler(onBack = onVolver)
    Scaffold(
        containerColor = colores.fondo,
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
                onCambio = onCambio,
            )
            Spacer(Modifier.height(24.dp))
            CampoClave(
                titulo = stringResource(R.string.clave_anthropic),
                proveedor = Proveedor.ANTHROPIC,
                ajustes = ajustes,
                onCambio = onCambio,
            )
        }
    }
}

@Composable
private fun CampoClave(titulo: String, proveedor: Proveedor, ajustes: Ajustes, onCambio: () -> Unit) {
    var texto by remember { mutableStateOf("") }
    var guardada by remember { mutableStateOf(ajustes.vista(proveedor)) }
    Text(titulo, style = MaterialTheme.typography.titleMedium)
    Text(
        guardada?.let { stringResource(R.string.clave_guardada, it) } ?: stringResource(R.string.clave_falta),
        style = MaterialTheme.typography.bodyMedium,
        color = Pizarra.colores.tinta2,
        modifier = Modifier.padding(vertical = 4.dp),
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
    OutlinedButton(
        onClick = {
            ajustes.guardar(proveedor, texto)
            texto = ""
            guardada = ajustes.vista(proveedor)
            onCambio()
        },
        enabled = texto.isNotBlank(),
        modifier = Modifier.heightIn(min = 48.dp),
    ) { Text(stringResource(R.string.guardar)) }
}
