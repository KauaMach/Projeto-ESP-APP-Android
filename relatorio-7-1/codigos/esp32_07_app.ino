/*
  ESP32 + Firebase Realtime Database + aplicativo Android.
  Mesma lógica do esp32_06_nodered_hiveMQ, trocando o broker MQTT pelo
  banco de dados do Firebase e o dashboard do Node-RED pelo app Android.
  ---------------------------------------------------------------
  Ligação (mesma da Tarefa 04):
    LED:      GPIO5 (PWM) -> resistor 220 ohm -> anodo; catodo -> GND
    Botão:    GPIO4 -> perna 1; perna 2 -> GND (pull-up interno)
    Trimmer:  pino 1 -> 3V3 | pino 2 (wiper) -> A0 (GPIO36) | pino 3 -> GND
              (A0 = GPIO36 é ADC1 - obrigatório com Wi-Fi ligado)

  Banco (Realtime Database), tudo dentro de /esp32_07:
    comandos/led              <- app: 1 liga, 0 desliga
    comandos/brilho           <- app: 0 a 255
    sensores/botao            -> ESP32: 1 pressionado, 0 solto
    sensores/potenciometro    -> ESP32: 0 a 255
    status/ultimoContato      -> ESP32: horário do servidor, a cada 5 s
    logs/<id>                 -> ESP32 e app: {tempo, origem, evento, valor}
                                 (o app mostra, filtra por data e exporta)
                                 (o app mostra "offline" se ficar velho)

  Equivalências com o projeto MQTT:
  - assinar os comandos   -> "stream" do Firebase em /esp32_07/comandos
  - mensagem retida       -> o banco guarda o último comando; ao ligar,
                             o stream já entrega o estado atual do LED
  - testamento (LWT)      -> batimento em status/ultimoContato

  Como usar:
  1. Instale a biblioteca "Firebase ESP32 Client" (Mobizt), a mesma da
     Tarefa 05.
  2. Preencha WIFI_SSID, WIFI_SENHA e FIREBASE_SEGREDO (Database secret
     do projeto, o mesmo da Tarefa 05).
  3. Grave e abra o Serial Monitor (115200 baud).
  4. Antes de qualquer commit, deixe Wi-Fi e segredo em branco.
*/

#include <WiFi.h>
#include <FirebaseESP32.h>

// ==================== CONFIGURAÇÃO ====================
const char *WIFI_SSID = "";
const char *WIFI_SENHA = "";
#define FIREBASE_URL "esp32-sensores-a49bf-default-rtdb.firebaseio.com"
#define FIREBASE_SEGREDO "" // Database secret (legacy token), igual à Tarefa 05

// ==================== CAMINHOS NO BANCO ====================
const char *CAMINHO_COMANDOS = "/esp32_07/comandos";
const char *CAMINHO_BOTAO = "/esp32_07/sensores/botao";
const char *CAMINHO_POT = "/esp32_07/sensores/potenciometro";
const char *CAMINHO_CONTATO = "/esp32_07/status/ultimoContato";
const char *CAMINHO_LOGS = "/esp32_07/logs";

// ==================== PINOS ====================
const int PINO_LED = 5;    // GPIO5 - saída PWM
const int PINO_BOTAO = 4;  // GPIO4 - entrada digital (pull-up interno)
const int PINO_POT = A0;   // A0 = GPIO36 - entrada analógica (ADC1_CH0)

const int LIMIAR_POT = 2;                    // variação mínima (0-255) para gravar
const unsigned long INTERVALO_CONTATO = 5000; // batimento a cada 5 s

// ==================== FIREBASE ====================
FirebaseData fbStream;  // conexão que fica escutando os comandos
FirebaseData fbEscrita; // conexão usada para gravar sensores e batimento
FirebaseAuth fbAuth;
FirebaseConfig fbConfig;

// ==================== ESTADO ====================
bool ledLigado = false;
int brilho = 128;

// O stream roda em outra tarefa: ele só anota o comando, e o loop aplica.
volatile bool comandoNovo = false;
volatile int comandoLed = -1;
volatile int comandoBrilho = -1;

int ultimoEstadoBotao = HIGH;
unsigned long ultimoDebounceBotao = 0;
bool botaoPendente = true; // publica o estado do botão assim que puder

int ultimoPotEnviado = -1;
unsigned long ultimaAmostragemPot = 0;

unsigned long ultimoContato = 0;
unsigned long ultimoLogPot = 0; // no máximo 1 log do potenciômetro a cada 2 s

// ---------------------------------------------------------------
void aplicarLed()
{
  analogWrite(PINO_LED, ledLigado ? brilho : 0);
}

// Chamada pela biblioteca quando algo muda em /esp32_07/comandos.
// Na primeira vez chega o nó inteiro ({"led":1,"brilho":200});
// depois, só o campo que mudou ("/led" ou "/brilho").
void aoMudarComandos(StreamData dados)
{
  String caminho = dados.dataPath();
  if (dados.dataType() == "json")
  {
    FirebaseJson *json = dados.jsonObjectPtr();
    FirebaseJsonData item;
    if (json->get(item, "led") && item.success)
      comandoLed = item.intValue;
    if (json->get(item, "brilho") && item.success)
      comandoBrilho = item.intValue;
  }
  else if (dados.dataType() == "int")
  {
    if (caminho == "/led")
      comandoLed = dados.intData();
    else if (caminho == "/brilho")
      comandoBrilho = dados.intData();
  }
  comandoNovo = true;
}

void aoExpirarStream(bool expirou)
{
  if (expirou)
    Serial.println("Stream sem atividade, reconectando...");
}

void aplicarComandos()
{
  if (!comandoNovo)
    return;
  comandoNovo = false;
  if (comandoLed >= 0)
    ledLigado = comandoLed == 1;
  if (comandoBrilho >= 0)
    brilho = constrain((int)comandoBrilho, 0, 255);
  aplicarLed();
  Serial.printf("Comando recebido: led = %d, brilho = %d\n", ledLigado ? 1 : 0, brilho);
}

// Registra um evento em /esp32_07/logs com o horário do servidor.
void registrarLog(const char *evento, int valor)
{
  if (!Firebase.ready())
    return;
  FirebaseJson json;
  json.set("tempo/.sv", "timestamp"); // o servidor preenche o horário
  json.set("origem", "esp32");
  json.set("evento", evento);
  json.set("valor", valor);
  Firebase.pushJSON(fbEscrita, CAMINHO_LOGS, json);
}

// Média de 8 leituras para reduzir ruído do ADC.
int lerPotenciometro()
{
  long soma = 0;
  for (int i = 0; i < 8; i++)
    soma += analogRead(PINO_POT);
  return map(soma / 8, 0, 4095, 0, 255);
}

// ---------------------------------------------------------------
// Sensores: só gravam quando mudam (como o ESP32 publicava no MQTT)
// ---------------------------------------------------------------
void lerBotaoFisico()
{
  int leitura = digitalRead(PINO_BOTAO); // pull-up: LOW = pressionado
  if (leitura != ultimoEstadoBotao && millis() - ultimoDebounceBotao > 50)
  {
    ultimoDebounceBotao = millis();
    ultimoEstadoBotao = leitura;
    botaoPendente = true;
  }
  if (botaoPendente && Firebase.ready())
  {
    int valor = ultimoEstadoBotao == LOW ? 1 : 0;
    if (Firebase.setInt(fbEscrita, CAMINHO_BOTAO, valor))
    {
      botaoPendente = false;
      registrarLog("botao", valor);
    }
    else
      Serial.printf("Falha ao gravar botão: %s\n", fbEscrita.errorReason().c_str());
  }
}

void lerPotenciometroFisico()
{
  if (millis() - ultimaAmostragemPot < 100)
    return; // amostra a ~10 Hz
  ultimaAmostragemPot = millis();

  int valor = lerPotenciometro();
  if (abs(valor - ultimoPotEnviado) >= LIMIAR_POT && Firebase.ready())
  {
    if (Firebase.setInt(fbEscrita, CAMINHO_POT, valor))
    {
      ultimoPotEnviado = valor;
      if (millis() - ultimoLogPot > 2000)
      {
        ultimoLogPot = millis();
        registrarLog("potenciometro", valor);
      }
    }
    else
      Serial.printf("Falha ao gravar potenciômetro: %s\n", fbEscrita.errorReason().c_str());
  }
}

// Batimento: o app compara este horário com o horário do servidor.
void enviarBatimento()
{
  if (millis() - ultimoContato < INTERVALO_CONTATO || !Firebase.ready())
    return;
  ultimoContato = millis();
  if (!Firebase.setTimestamp(fbEscrita, CAMINHO_CONTATO))
    Serial.printf("Falha no batimento: %s\n", fbEscrita.errorReason().c_str());
}

// ---------------------------------------------------------------
void setup()
{
  Serial.begin(115200);
  pinMode(PINO_LED, OUTPUT);
  pinMode(PINO_BOTAO, INPUT_PULLUP);
  aplicarLed(); // LED começa desligado

  WiFi.mode(WIFI_STA);
  WiFi.begin(WIFI_SSID, WIFI_SENHA);
  Serial.print("Conectando ao Wi-Fi");
  while (WiFi.status() != WL_CONNECTED)
  {
    delay(400);
    Serial.print(".");
  }
  Serial.println();
  Serial.print("Conectado! IP: ");
  Serial.println(WiFi.localIP());

  fbConfig.database_url = FIREBASE_URL;
  fbConfig.signer.tokens.legacy_token = FIREBASE_SEGREDO;
  Firebase.reconnectWiFi(true);
  Firebase.begin(&fbConfig, &fbAuth);

  fbStream.keepAlive(5, 5, 1); // detecta queda da conexão do stream
  if (Firebase.beginStream(fbStream, CAMINHO_COMANDOS))
  {
    Serial.println("Firebase conectado! Escutando os comandos do app.");
    registrarLog("inicio", 1);
  }
  else
    Serial.printf("Erro ao iniciar o stream: %s\n", fbStream.errorReason().c_str());
  Firebase.setStreamCallback(fbStream, aoMudarComandos, aoExpirarStream);
}

void loop()
{
  aplicarComandos();
  lerBotaoFisico();
  lerPotenciometroFisico();
  enviarBatimento();
}
