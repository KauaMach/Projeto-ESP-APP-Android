# esp32_07_app: ESP32 controlado por app Android via Firebase

Mesma lógica do `esp32_06_nodered_hiveMQ`, trocando o broker MQTT pelo **Firebase Realtime Database** e o dashboard do Node-RED por um **app Android nativo** (Kotlin + Jetpack Compose). Funciona de qualquer rede com internet.

## Arquitetura

```
ESP32  <--HTTPS (stream + gravações)-->  Firebase Realtime Database  <--SDK do Firebase-->  App Android
```

O ESP32 e o app nunca falam direto: os dois leem e gravam no mesmo banco.

| No projeto MQTT (Node-RED) | Neste projeto (Firebase) |
|---|---|
| Broker HiveMQ | Realtime Database |
| Tópicos `topicos-19ba44/esp32/...` | Caminhos `/esp32_07/...` |
| ESP32 assina os comandos | ESP32 abre um *stream* em `/esp32_07/comandos` |
| Mensagem retida (retain) | O banco guarda o último comando; o ESP32 recebe o estado atual ao ligar |
| Testamento (LWT) | Batimento: o ESP32 grava `status/ultimoContato` a cada 5 s; sem batimento por 15 s, o app mostra "offline" |
| Dashboard 2.0 | App Android: switch, slider, indicador do botão, medidor e históricos de 2 minutos |

## Banco de dados

| Caminho | Quem grava | Conteúdo |
|---|---|---|
| `/esp32_07/comandos/led` | App | 1 liga, 0 desliga |
| `/esp32_07/comandos/brilho` | App | 0 a 255 (enviado ao soltar o slider) |
| `/esp32_07/sensores/botao` | ESP32 | 1 pressionado, 0 solto |
| `/esp32_07/sensores/potenciometro` | ESP32 | 0 a 255 (só quando varia 2 ou mais) |
| `/esp32_07/status/ultimoContato` | ESP32 | Horário do servidor (ms), a cada 5 s |
| `/esp32_07/logs/<id>` | ESP32 e app | `{tempo, origem, evento, valor}`: botão, potenciômetro (no máx. 1 a cada 2 s), início do ESP32 e comandos do app |

Usa o mesmo projeto do Firebase da Tarefa 05 (`esp32-sensores-a49bf`), num caminho separado.

## Painel de logs (aba Logs do app)

- Lista os registros de `/esp32_07/logs` do mais recente para o mais antigo (até 1000 por consulta).
- **Filtro por data:** botões *De* e *Até* (seletor de calendário) e atalhos Hoje, 7 dias e 30 dias. O horário é o do servidor.
- **Filtro por tipo:** Todos, Botão, Potenciômetro, LED e Brilho.
- **Exportar CSV:** grava os registros que estão na tela (separador `;`, abre no Excel). O Android pergunta onde salvar.
- **Atenção:** republique as regras (`firebase/regras_database.json`), que agora têm o índice `tempo` e permitem ao app criar logs.

## Arquivos

| Arquivo | Conteúdo |
|---|---|
| `esp32_07_app.ino` | Firmware do ESP32 (biblioteca Firebase ESP32 Client, a mesma da Tarefa 05) |
| `android/` | Projeto do app para abrir no Android Studio |
| `firebase/regras_database.json` | Regras de segurança do banco |

## Passo a passo

### 1. Firebase (console.firebase.google.com, projeto da Tarefa 05)

1. **Authentication** → Começar → aba **Método de login** → ative **Anônimo**. O app entra sem pedir conta.
2. **Realtime Database** → aba **Regras** → cole o conteúdo de `firebase/regras_database.json` → **Publicar**. Só usuários logados (o app) leem `/esp32_07` e gravam os comandos; o resto do banco fica fechado. O ESP32 e os scripts da Tarefa 05 usam o *Database secret*, que não passa pelas regras.
3. **Configurações do projeto** (engrenagem) → **Adicionar app** → Android → nome do pacote `br.ufpi.esp32app` → **Registrar app** → baixe o **`google-services.json`** e coloque em `android/app/`. Os passos seguintes do assistente (Gradle) já estão feitos no projeto.

O `google-services.json` está no `.gitignore` e não vai para o repositório.

### 2. ESP32

1. Biblioteca **Firebase ESP32 Client** (Mobizt), já instalada na Tarefa 05.
2. Em `esp32_07_app.ino`, preencha `WIFI_SSID`, `WIFI_SENHA` e `FIREBASE_SEGREDO` (o *Database secret* da Tarefa 05, no seu arquivo de chaves).
3. Placa **ESP32 Dev Module** → Carregar. No Serial Monitor (115200): `Firebase conectado! Escutando os comandos do app.`
4. Antes de qualquer commit, deixe Wi-Fi e segredo em branco.

O sketch usa 93% da flash. Se um dia não couber, em Ferramentas → Partition Scheme escolha **Huge APP**.

### 3. App Android

1. Instale o **Android Studio** (no Fedora: `flatpak install flathub com.google.AndroidStudio`, ou o `.tar.gz` do site oficial).
2. **Open** → pasta `android` → espere a sincronização do Gradle. Na primeira vez ele baixa o SDK e pede para aceitar as licenças do Android.
3. No celular: Configurações → Sobre o telefone → toque 7 vezes em **Número da versão** → em **Opções do desenvolvedor**, ative **Depuração USB** → conecte no PC.
4. Escolha o celular na barra superior e clique em **Run** (▶). O app **Painel ESP32** abre no celular.
   Sem cabo: **Build → Build App Bundle(s) / APK(s) → Build APK(s)** e copie `app/build/outputs/apk/debug/app-debug.apk` para o celular.

## Testes

| # | Ação | Esperado |
|---|---|---|
| T1 | Ligar o ESP32 e abrir o app | Serial mostra "Firebase conectado!"; app mostra ESP32 "online" |
| T2 | Switch do LED | LED liga e desliga; Serial mostra `Comando recebido: led = 1, ...` |
| T3 | Soltar o slider | O brilho do LED muda |
| T4 | Apertar o botão | Indicador "Pressionado"/"Solto" e degrau no histórico |
| T5 | Girar o potenciômetro | Medidor e gráfico acompanham |
| T6 | Mudar o LED e apertar EN | ESP32 reinicia e volta ao último estado |
| T7 | Tirar o cabo USB | Em até ~15 s o app mostra "offline" |
| T8 | Fechar e reabrir o app | Switch e slider voltam ao último comando |
| T9 | ESP32 e celular em redes diferentes (ex.: celular no 4G) | Tudo continua funcionando |
| T10 | Console do Firebase, aba Dados | Valores de `/esp32_07` mudando em tempo real |

## Problemas comuns

| Sintoma | Solução |
|---|---|
| App mostra "Falha no login anônimo" | Ative o método **Anônimo** em Authentication |
| App mostra "Acesso negado ao banco" | Publique as regras de `firebase/regras_database.json` |
| Gradle: `File google-services.json is missing` | Baixe o arquivo do console e coloque em `android/app/` |
| Serial: falha ao gravar ou stream não inicia | Confira `FIREBASE_SEGREDO` e a URL do banco |
| App sempre "aguardando" | O ESP32 ainda não gravou o batimento: confira o Serial |
| LED demora um pouco para responder | Normal: cada gravação é uma requisição HTTPS (algumas centenas de ms) |
