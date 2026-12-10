package br.ufpi.esp32app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import br.ufpi.esp32app.LogItem
import br.ufpi.esp32app.LogsViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val TIPOS = listOf(
    null to "Todos",
    "botao" to "Botão",
    "potenciometro" to "Potenciômetro",
    "led" to "LED",
    "brilho" to "Brilho",
)

/** Painel de logs: filtro por data e por tipo, lista e exportação em CSV. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogsTela(viewModel: LogsViewModel = viewModel(), modifier: Modifier = Modifier) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    val itens = viewModel.visiveis(estado)
    val contexto = LocalContext.current
    val dia = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }
    val nomeArquivo = "logs_esp32_" + SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date()) + ".csv"

    // Escolher onde salvar o arquivo dispensa permissões e funciona em qualquer Android.
    val salvar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) viewModel.exportar(contexto, uri)
    }

    var escolhendo by remember { mutableStateOf<String?>(null) } // "inicio" ou "fim"

    escolhendo?.let { qual ->
        val base = if (qual == "inicio") estado.inicio else estado.fim
        val seletor = rememberDatePickerState(initialSelectedDateMillis = LogsViewModel.paraUtc(base))
        DatePickerDialog(
            onDismissRequest = { escolhendo = null },
            confirmButton = {
                TextButton(onClick = {
                    seletor.selectedDateMillis?.let {
                        if (qual == "inicio") viewModel.definirInicio(it) else viewModel.definirFim(it)
                    }
                    escolhendo = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { escolhendo = null }) { Text("Cancelar") } },
        ) { DatePicker(state = seletor) }
    }

    Column(modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("PERÍODO", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { escolhendo = "inicio" }, modifier = Modifier.weight(1f)) {
                Text("De ${dia.format(Date(estado.inicio))}")
            }
            OutlinedButton(onClick = { escolhendo = "fim" }, modifier = Modifier.weight(1f)) {
                Text("Até ${dia.format(Date(estado.fim))}")
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val agora = System.currentTimeMillis()
            AtalhoPeriodo("Hoje") {
                viewModel.definirPeriodo(LogsViewModel.inicioDoDia(agora), LogsViewModel.fimDoDia(agora))
            }
            AtalhoPeriodo("7 dias") {
                viewModel.definirPeriodo(LogsViewModel.inicioDoDia(agora - 6 * DIA_MS), LogsViewModel.fimDoDia(agora))
            }
            AtalhoPeriodo("30 dias") {
                viewModel.definirPeriodo(LogsViewModel.inicioDoDia(agora - 29 * DIA_MS), LogsViewModel.fimDoDia(agora))
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TIPOS.forEach { (chave, rotulo) ->
                FilterChip(
                    selected = estado.evento == chave,
                    onClick = { viewModel.definirEvento(chave) },
                    label = { Text(rotulo, maxLines = 1) },
                )
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                when {
                    estado.carregando -> "Carregando..."
                    else -> "${itens.size} registros"
                },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 10.dp),
            )
            Button(onClick = { salvar.launch(nomeArquivo) }, enabled = itens.isNotEmpty()) {
                Text("Exportar CSV")
            }
        }
        estado.mensagem?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (!estado.carregando && itens.isEmpty()) {
            Text("Nenhum registro neste período.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(Modifier.weight(1f)) {
            items(itens) { LinhaLog(it) }
        }
    }
}

private const val DIA_MS = 24L * 60 * 60 * 1000

@Composable
private fun androidx.compose.foundation.layout.RowScope.AtalhoPeriodo(texto: String, aoClicar: () -> Unit) {
    OutlinedButton(onClick = aoClicar, modifier = Modifier.weight(1f)) { Text(texto) }
}

@Composable
private fun LinhaLog(item: LogItem) {
    val formato = remember { SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()) }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${item.eventoTexto}: ${item.valorTexto}", fontWeight = FontWeight.Medium)
            Text(formato.format(Date(item.tempo)), style = MaterialTheme.typography.bodySmall)
        }
        Text(
            if (item.origem == "app") "enviado pelo aplicativo" else "registrado pelo ESP32",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider(Modifier.padding(top = 6.dp))
    }
}
