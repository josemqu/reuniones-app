package app.reuniones

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.reuniones.claves.Ajustes
import app.reuniones.claves.ClavesCifradas
import app.reuniones.reuniones.RepositorioEnMemoria
import app.reuniones.reuniones.Reuniones
import app.reuniones.ui.ajustes.AjustesScreen
import app.reuniones.ui.lista.ListaScreen
import app.reuniones.ui.theme.ReunionesTheme

class MainActivity : ComponentActivity() {

    // Por ahora en memoria; Room llega con la primera Grabación.
    private val reuniones = Reuniones(RepositorioEnMemoria())

    private val ajustes by lazy { Ajustes(ClavesCifradas(applicationContext)) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ReunionesTheme {
                var enAjustes by rememberSaveable { mutableStateOf(false) }
                var faltantes by remember { mutableStateOf(ajustes.faltantes()) }
                if (enAjustes) {
                    AjustesScreen(
                        ajustes = ajustes,
                        onVolver = { enAjustes = false },
                        onCambio = { faltantes = ajustes.faltantes() },
                    )
                } else {
                    ListaScreen(
                        reuniones = reuniones.lista(),
                        clavesFaltantes = faltantes,
                        onAjustes = { enAjustes = true },
                    )
                }
            }
        }
    }
}
