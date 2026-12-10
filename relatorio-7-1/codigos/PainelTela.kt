package br.ufpi.esp32app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import br.ufpi.esp32app.EstadoPainel
import br.ufpi.esp32app.PainelViewModel
import kotlin.math.roundToInt

/** Tela única do app: os mesmos grupos do dashboard do Node-RED, em visual minimalista. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PainelTela(viewModel: PainelViewModel = viewModel()) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    var aba by remember { mutableStateOf(0) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(
                Modifier
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(top = 16.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Painel ESP32", style = MaterialTheme.typography.titleLarge)
                    StatusEsp(estado)
                }
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf("Painel", "Logs").forEachIndexed { i, rotulo ->
                        SegmentedButton(
                            selected = aba == i,
                            onClick = { aba = i },
                            shape = SegmentedButtonDefaults.itemShape(i, 2),
                            icon = {},
                        ) { Text(rotulo) }
                    }
                }
            }
        },
    ) { padding ->
        if (aba == 1) {
            LogsTela(modifier = Modifier.padding(padding))
        } else {
            Column(
                Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CartaoControle(estado, viewModel::definirLed, viewModel::definirBrilho)
                CartaoSensores(estado)
                CartaoHistorico(estado)
                Text(
                    estado.mensagem,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
            }
        }
    }
}

/** Cartão plano: fundo branco, borda fina e título discreto em maiúsculas. */
@Composable
private fun Cartao(titulo: String, conteudo: @Composable ColumnScope.() -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                titulo.uppercase(),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            conteudo()
        }
    }
}

@Composable
private fun CartaoControle(
    estado: EstadoPainel,
    aoMudarLed: (Boolean) -> Unit,
    aoSoltarBrilho: (Int) -> Unit,
) {
    Cartao("Controle do LED") {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (estado.led) "Ligado" else "Desligado", style = MaterialTheme.typography.bodyLarge)
            Switch(checked = estado.led, onCheckedChange = aoMudarLed)
        }
        // Como no Node-RED, o brilho só é enviado ao soltar o slider.
        var arrastando by remember { mutableStateOf<Float?>(null) }
        val valor = arrastando ?: estado.brilho.toFloat()
        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Brilho", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(valor.roundToInt().toString(), fontWeight = FontWeight.SemiBold)
            }
            Slider(
                value = valor,
                onValueChange = { arrastando = it },
                onValueChangeFinished = {
                    arrastando?.let { aoSoltarBrilho(it.roundToInt()) }
                    arrastando = null
                },
                valueRange = 0f..255f,
            )
        }
    }
}

/** Indicador de status no topo: ponto colorido e texto (verde = online, vermelho = offline). */
@Composable
private fun StatusEsp(estado: EstadoPainel) {
    val texto: String
    val cor: Color
    when {
        estado.ultimoContato == null -> {
            texto = "Aguardando"
            cor = MaterialTheme.colorScheme.outline
        }
        estado.espOnline -> {
            texto = "Online"
            cor = MaterialTheme.colorScheme.tertiary
        }
        else -> {
            texto = "Offline"
            cor = MaterialTheme.colorScheme.error
        }
    }
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(cor))
        Text(texto, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun CartaoSensores(estado: EstadoPainel) {
    Cartao("Sensores") {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Botão", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val pressionado = estado.botao == 1
                    Box(
                        Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(
                                if (pressionado) MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.surfaceVariant,
                            ),
                    )
                    Text(
                        when (estado.botao) {
                            1 -> "Pressionado"
                            0 -> "Solto"
                            else -> "Sem dados"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            Medidor(estado.potenciometro, Modifier.size(width = 170.dp, height = 100.dp))
        }
    }
}

@Composable
private fun CartaoHistorico(estado: EstadoPainel) {
    Cartao("Histórico · últimos 2 minutos") {
        GraficoHistorico(
            titulo = "Potenciômetro",
            pontos = estado.historicoPot,
            agora = estado.agoraServidor,
            maximo = 255f,
            degraus = false,
        )
        GraficoHistorico(
            titulo = "Botão (1 = pressionado)",
            pontos = estado.historicoBotao,
            agora = estado.agoraServidor,
            maximo = 1f,
            degraus = true,
        )
    }
}
