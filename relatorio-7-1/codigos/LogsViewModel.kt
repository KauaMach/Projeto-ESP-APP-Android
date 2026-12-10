package br.ufpi.esp32app

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.Query
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Um registro do painel de logs. */
data class LogItem(val tempo: Long, val origem: String, val evento: String, val valor: Int) {
    val eventoTexto: String
        get() = when (evento) {
            "botao" -> "Botão"
            "potenciometro" -> "Potenciômetro"
            "led" -> "LED"
            "brilho" -> "Brilho"
            "inicio" -> "ESP32"
            else -> evento
        }

    val valorTexto: String
        get() = when (evento) {
            "botao" -> if (valor == 1) "Pressionado" else "Solto"
            "led" -> if (valor == 1) "Ligado" else "Desligado"
            "inicio" -> "Ligou e conectou"
            else -> valor.toString()
        }
}

data class EstadoLogs(
    val inicio: Long,
    val fim: Long,
    val evento: String? = null, // null = todos os tipos
    val itens: List<LogItem> = emptyList(),
    val carregando: Boolean = true,
    val mensagem: String? = null,
)

/** Painel de logs: lê /esp32_07/logs filtrando por data (e por tipo na tela) e exporta CSV. */
class LogsViewModel : ViewModel() {

    private val logs = FirebaseDatabase.getInstance(Config.DATABASE_URL)
        .getReference(Config.RAIZ).child("logs")

    private val _estado = MutableStateFlow(
        EstadoLogs(inicio = inicioDoDia(System.currentTimeMillis()), fim = fimDoDia(System.currentTimeMillis())),
    )
    val estado: StateFlow<EstadoLogs> = _estado.asStateFlow()

    private var consulta: Query? = null
    private var escuta: ValueEventListener? = null

    init {
        recarregar()
    }

    /** Datas vêm do seletor em UTC à meia-noite; aqui viram o início/fim do dia no fuso local. */
    fun definirInicio(utcMillis: Long) {
        _estado.update { it.copy(inicio = inicioDoDia(deUtc(utcMillis))) }
        recarregar()
    }

    fun definirFim(utcMillis: Long) {
        _estado.update { it.copy(fim = fimDoDia(deUtc(utcMillis))) }
        recarregar()
    }

    fun definirPeriodo(inicio: Long, fim: Long) {
        _estado.update { it.copy(inicio = inicio, fim = fim) }
        recarregar()
    }

    fun definirEvento(evento: String?) = _estado.update { it.copy(evento = evento) }

    /** Itens depois do filtro de tipo, do mais recente para o mais antigo. */
    fun visiveis(e: EstadoLogs): List<LogItem> =
        e.itens.filter { e.evento == null || it.evento == e.evento }

    private fun recarregar() {
        escuta?.let { consulta?.removeEventListener(it) }
        val e = _estado.value
        _estado.update { it.copy(carregando = true, mensagem = null) }
        val nova = logs.orderByChild("tempo")
            .startAt(e.inicio.toDouble()).endAt(e.fim.toDouble()).limitToLast(LIMITE)
        val ouvinte = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val lista = snapshot.children.mapNotNull { c ->
                    val tempo = (c.child("tempo").value as? Number)?.toLong() ?: return@mapNotNull null
                    LogItem(
                        tempo = tempo,
                        origem = c.child("origem").getValue(String::class.java) ?: "?",
                        evento = c.child("evento").getValue(String::class.java) ?: "?",
                        valor = (c.child("valor").value as? Number)?.toInt() ?: 0,
                    )
                }.sortedByDescending { it.tempo }
                _estado.update { it.copy(itens = lista, carregando = false) }
            }

            override fun onCancelled(error: DatabaseError) {
                _estado.update { it.copy(carregando = false, mensagem = "Não foi possível ler os logs: ${error.message}") }
            }
        }
        nova.addValueEventListener(ouvinte)
        consulta = nova
        escuta = ouvinte
    }

    /** CSV com ';' (abre direto no Excel em português) e BOM para os acentos. */
    fun gerarCsv(itens: List<LogItem>): String {
        val formato = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault())
        val linhas = itens.map {
            "${formato.format(Date(it.tempo))};${it.origem};${it.eventoTexto};${it.valor};${it.valorTexto}"
        }
        return "\uFEFF" + (listOf("data_hora;origem;evento;valor;descricao") + linhas).joinToString("\r\n")
    }

    /** Grava o CSV dos logs visíveis no arquivo escolhido pelo usuário. */
    fun exportar(contexto: Context, uri: Uri) {
        val itens = visiveis(_estado.value)
        viewModelScope.launch {
            val texto = try {
                withContext(Dispatchers.IO) {
                    contexto.contentResolver.openOutputStream(uri)?.use { it.write(gerarCsv(itens).toByteArray()) }
                }
                "${itens.size} registros exportados."
            } catch (erro: Exception) {
                "Falha ao exportar: ${erro.message}"
            }
            _estado.update { it.copy(mensagem = texto) }
        }
    }

    override fun onCleared() {
        escuta?.let { consulta?.removeEventListener(it) }
    }

    companion object {
        private const val LIMITE = 1000

        /** Meia-noite UTC do seletor de datas -> mesma data no fuso local (meio-dia, para evitar saltos). */
        private fun deUtc(utcMillis: Long): Long {
            val u = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
            return Calendar.getInstance().apply {
                clear()
                set(u.get(Calendar.YEAR), u.get(Calendar.MONTH), u.get(Calendar.DAY_OF_MONTH), 12, 0, 0)
            }.timeInMillis
        }

        fun inicioDoDia(millis: Long): Long = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        fun fimDoDia(millis: Long): Long = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59); set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        /** Data local -> meia-noite UTC, que é o que o seletor de datas espera. */
        fun paraUtc(millis: Long): Long {
            val l = Calendar.getInstance().apply { timeInMillis = millis }
            return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                clear()
                set(l.get(Calendar.YEAR), l.get(Calendar.MONTH), l.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
            }.timeInMillis
        }
    }
}
