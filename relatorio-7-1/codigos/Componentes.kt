package br.ufpi.esp32app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.ufpi.esp32app.Config
import br.ufpi.esp32app.Ponto

/** Medidor em meia-lua (equivalente ao ui-gauge do Node-RED), de 0 a 255. */
@Composable
fun Medidor(valor: Int?, modifier: Modifier = Modifier) {
    val corTrilho = MaterialTheme.colorScheme.surfaceVariant
    val corValor = MaterialTheme.colorScheme.primary
    Box(modifier, contentAlignment = Alignment.BottomCenter) {
        Canvas(Modifier.fillMaxSize()) {
            val espessura = 14.dp.toPx()
            val diametro = minOf(size.width, size.height * 2) - espessura
            val topoEsquerda = Offset((size.width - diametro) / 2, espessura / 2)
            val tamanho = Size(diametro, diametro)
            val traco = Stroke(width = espessura, cap = StrokeCap.Round)
            drawArc(corTrilho, 180f, 180f, false, topoEsquerda, tamanho, style = traco)
            if (valor != null) {
                drawArc(corValor, 180f, 180f * valor / 255f, false, topoEsquerda, tamanho, style = traco)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                valor?.toString() ?: "-",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Text("Potenciômetro", style = MaterialTheme.typography.bodySmall)
        }
    }
}

/**
 * Gráfico dos últimos 2 minutos (equivalente ao ui-chart do Node-RED).
 * Com [degraus], desenha em degraus, como o histórico do botão.
 */
@Composable
fun GraficoHistorico(
    titulo: String,
    pontos: List<Ponto>,
    agora: Long,
    maximo: Float,
    degraus: Boolean,
    modifier: Modifier = Modifier,
) {
    val corLinha = MaterialTheme.colorScheme.primary
    val corGrade = MaterialTheme.colorScheme.outlineVariant
    val estiloEixo = MaterialTheme.typography.labelSmall
    Column(modifier.fillMaxWidth()) {
        Text(titulo, style = MaterialTheme.typography.labelLarge)
        Row {
            Column(
                Modifier.width(32.dp).height(120.dp).padding(end = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                Text(maximo.toInt().toString(), style = estiloEixo)
                Text("0", style = estiloEixo)
            }
            Canvas(Modifier.weight(1f).height(120.dp)) {
                for (i in 0..4) {
                    val y = size.height * i / 4
                    drawLine(corGrade, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                }
                if (pontos.isEmpty()) return@Canvas

                val inicio = agora - Config.JANELA_HISTORICO_MS
                fun x(tempo: Long) =
                    ((tempo - inicio).toFloat() / Config.JANELA_HISTORICO_MS * size.width).coerceIn(0f, size.width)
                fun y(valor: Float) = size.height - (valor / maximo).coerceIn(0f, 1f) * size.height

                val caminho = Path()
                pontos.forEachIndexed { i, p ->
                    if (i == 0) {
                        caminho.moveTo(x(p.tempo), y(p.valor))
                    } else {
                        if (degraus) caminho.lineTo(x(p.tempo), y(pontos[i - 1].valor))
                        caminho.lineTo(x(p.tempo), y(p.valor))
                    }
                }
                // O último valor continua valendo até agora.
                caminho.lineTo(size.width, y(pontos.last().valor))
                drawPath(caminho, corLinha, style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round))
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 32.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("-2 min", style = estiloEixo)
            Text("agora", style = estiloEixo)
        }
    }
}
