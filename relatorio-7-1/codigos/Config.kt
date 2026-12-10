package br.ufpi.esp32app

/** Configurações fixas do app. Nada aqui é segredo. */
object Config {
    /** Realtime Database do projeto (o mesmo da Tarefa 05). */
    const val DATABASE_URL = "https://esp32-sensores-a49bf-default-rtdb.firebaseio.com"

    /** Nó do banco usado por esta atividade. */
    const val RAIZ = "esp32_07"

    /** Sem batimento do ESP32 por mais que isso, ele aparece como offline. */
    const val LIMITE_OFFLINE_MS = 15_000L

    /** Janela dos gráficos de histórico (como no dashboard do Node-RED). */
    const val JANELA_HISTORICO_MS = 120_000L
}
