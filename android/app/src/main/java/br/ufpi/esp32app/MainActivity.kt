package br.ufpi.esp32app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import br.ufpi.esp32app.ui.PainelTela
import br.ufpi.esp32app.ui.TemaPainel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TemaPainel {
                PainelTela()
            }
        }
    }
}
