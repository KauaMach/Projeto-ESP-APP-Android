package br.ufpi.esp32app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Um ponto do histórico: horário (do servidor) e valor. */
data class Ponto(val tempo: Long, val valor: Float)

/** Tudo o que a tela mostra. */
data class EstadoPainel(
    val mensagem: String = "Entrando no Firebase...",
    val firebaseConectado: Boolean = false,
    val led: Boolean = false,
    val brilho: Int = 128,
    val botao: Int? = null,
    val potenciometro: Int? = null,
    val ultimoContato: Long? = null,
    val agoraServidor: Long = System.currentTimeMillis(),
    val historicoPot: List<Ponto> = emptyList(),
    val historicoBotao: List<Ponto> = emptyList(),
) {
    /** Equivale ao testamento (LWT) do MQTT: sem batimento recente, está offline. */
    val espOnline: Boolean
        get() = ultimoContato != null && agoraServidor - ultimoContato < Config.LIMITE_OFFLINE_MS

    val segundosSemContato: Long?
        get() = ultimoContato?.let { ((agoraServidor - it) / 1000).coerceAtLeast(0) }
}

/**
 * Faz o papel que o Node-RED fazia: escuta o banco e atualiza a tela,
 * e grava no banco os comandos do switch e do slider.
 */
class PainelViewModel : ViewModel() {

    private val auth = FirebaseAuth.getInstance()
    private val banco = FirebaseDatabase.getInstance(Config.DATABASE_URL)
    private val raiz = banco.getReference(Config.RAIZ)

    private val _estado = MutableStateFlow(EstadoPainel())
    val estado: StateFlow<EstadoPainel> = _estado.asStateFlow()

    private var offsetServidor = 0L
    private val escutas = mutableListOf<Pair<DatabaseReference, ValueEventListener>>()

    init {
        // As regras do banco exigem usuário logado; o login anônimo basta.
        if (auth.currentUser != null) {
            conectarBanco()
        } else {
            auth.signInAnonymously()
                .addOnSuccessListener { conectarBanco() }
                .addOnFailureListener { erro ->
                    _estado.update { it.copy(mensagem = "Falha no login anônimo: ${erro.message}") }
                }
        }
        iniciarRelogio()
    }

    private fun escutar(ref: DatabaseReference, aoMudar: (DataSnapshot) -> Unit) {
        val escuta = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) = aoMudar(snapshot)
            override fun onCancelled(error: DatabaseError) {
                _estado.update { it.copy(mensagem = "Acesso negado ao banco: ${error.message}") }
            }
        }
        ref.addValueEventListener(escuta)
        escutas += ref to escuta
    }

    private fun conectarBanco() {
        _estado.update { it.copy(mensagem = "Conectando ao banco...") }

        escutar(banco.getReference(".info/connected")) { s ->
            val conectado = s.getValue(Boolean::class.java) == true
            _estado.update {
                it.copy(
                    firebaseConectado = conectado,
                    mensagem = if (conectado) "Conectado ao Firebase" else "Sem conexão com o Firebase",
                )
            }
        }

        // Diferença entre o relógio do celular e o do servidor.
        escutar(banco.getReference(".info/serverTimeOffset")) { s ->
            offsetServidor = (s.value as? Number)?.toLong() ?: 0L
        }

        // Último comando guardado no banco (como as mensagens retidas do MQTT):
        // o switch e o slider sempre mostram o estado real.
        escutar(raiz.child("comandos")) { s ->
            val led = s.child("led").numero()
            val brilho = s.child("brilho").numero()
            _estado.update { e ->
                e.copy(led = if (led != null) led == 1 else e.led, brilho = brilho ?: e.brilho)
            }
        }

        escutar(raiz.child("sensores")) { s ->
            val agora = agoraServidor()
            val botao = s.child("botao").numero()
            val pot = s.child("potenciometro").numero()
            _estado.update { e ->
                e.copy(
                    botao = botao ?: e.botao,
                    potenciometro = pot ?: e.potenciometro,
                    historicoPot = if (pot != null && pot != e.potenciometro) {
                        e.historicoPot + Ponto(agora, pot.toFloat())
                    } else {
                        e.historicoPot
                    },
                    historicoBotao = if (botao != null && botao != e.botao) {
                        e.historicoBotao + Ponto(agora, botao.toFloat())
                    } else {
                        e.historicoBotao
                    },
                )
            }
        }

        escutar(raiz.child("status").child("ultimoContato")) { s ->
            _estado.update { it.copy(ultimoContato = (s.value as? Number)?.toLong()) }
        }
    }

    /** A cada segundo: atualiza o "agora" (status online e gráficos) e apara o histórico. */
    private fun iniciarRelogio() {
        viewModelScope.launch {
            while (true) {
                val agora = agoraServidor()
                _estado.update { e ->
                    e.copy(
                        agoraServidor = agora,
                        historicoPot = aparar(e.historicoPot, agora),
                        historicoBotao = aparar(e.historicoBotao, agora),
                    )
                }
                delay(1000)
            }
        }
    }

    /**
     * Mantém só a janela de 2 minutos, mais o último ponto anterior a ela:
     * esse valor continua valendo, então o gráfico nunca fica vazio
     * (o mesmo efeito do nó "Repete o último estado" do Node-RED).
     */
    private fun aparar(pontos: List<Ponto>, agora: Long): List<Ponto> {
        val inicio = agora - Config.JANELA_HISTORICO_MS
        val primeiroDentro = pontos.indexOfFirst { it.tempo >= inicio }
        return when (primeiroDentro) {
            -1 -> pontos.takeLast(1)
            0 -> pontos
            else -> pontos.subList(primeiroDentro - 1, pontos.size).toList()
        }
    }

    private fun agoraServidor() = System.currentTimeMillis() + offsetServidor

    fun definirLed(ligado: Boolean) {
        _estado.update { it.copy(led = ligado) }
        raiz.child("comandos").child("led").setValue(if (ligado) 1 else 0)
            .addOnFailureListener { avisarFalha(it) }
        registrarLog("led", if (ligado) 1 else 0)
    }

    fun definirBrilho(valor: Int) {
        val brilho = valor.coerceIn(0, 255)
        _estado.update { it.copy(brilho = brilho) }
        raiz.child("comandos").child("brilho").setValue(brilho)
            .addOnFailureListener { avisarFalha(it) }
        registrarLog("brilho", brilho)
    }

    /** Registra o comando do usuário em /esp32_07/logs, com o horário do servidor. */
    private fun registrarLog(evento: String, valor: Int) {
        raiz.child("logs").push().setValue(
            mapOf(
                "tempo" to ServerValue.TIMESTAMP,
                "origem" to "app",
                "evento" to evento,
                "valor" to valor,
            ),
        )
    }

    private fun avisarFalha(erro: Exception) {
        _estado.update { it.copy(mensagem = "Falha ao enviar o comando: ${erro.message}") }
    }

    override fun onCleared() {
        escutas.forEach { (ref, escuta) -> ref.removeEventListener(escuta) }
    }
}

private fun DataSnapshot.numero(): Int? = (value as? Number)?.toInt()
