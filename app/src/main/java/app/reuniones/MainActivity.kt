package app.reuniones

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.reuniones.reuniones.RepositorioEnMemoria
import app.reuniones.reuniones.Reuniones
import app.reuniones.ui.lista.ListaScreen
import app.reuniones.ui.theme.ReunionesTheme

class MainActivity : ComponentActivity() {

    // Por ahora en memoria; Room llega con la primera Grabación.
    private val reuniones = Reuniones(RepositorioEnMemoria())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ReunionesTheme {
                ListaScreen(reuniones = reuniones.lista())
            }
        }
    }
}
