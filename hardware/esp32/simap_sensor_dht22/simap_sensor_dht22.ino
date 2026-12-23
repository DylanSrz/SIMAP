/*
 * SIMAP - Firmware PoC para ESP32 + DHT22 (Issue #56)
 *
 * Lee temperatura (°C) y humedad relativa (%) desde un DHT22 en GPIO 4 y publica
 * lecturas JSON por MQTT (QoS 1) en:
 *   simap/maquinas/<SIMAP_CODIGO_MOTOR>/lecturas
 *
 * También publica estado de conectividad (LWT retenido) en:
 *   simap/dispositivos/<SIMAP_DEVICE_ID>/estado
 *
 * Contrato completo en docs/eventos.md (sección "Lecturas de sensores (MQTT)").
 *
 * Librerías necesarias en Arduino IDE (Library Manager):
 *   1. ArduinoMqttClient (by Arduino)
 *   2. DHT sensor library (by Adafruit) + Adafruit Unified Sensor
 */

#include <ArduinoMqttClient.h>
#include <DHT.h>
#include <WiFi.h>
#include <time.h>

#include "secrets.h"

// Configuración de hardware
constexpr uint8_t PIN_DHT = 4;        // GPIO 4 conectado al pin DATA del DHT22
constexpr uint8_t TIPO_DHT = DHT22;   // Sensor DHT22 (AM2302)

// Parámetros de telemetría y red
constexpr uint8_t MQTT_QOS = 1;
constexpr unsigned long INTERVALO_PUBLICACION_MS = 5000;  // >= 2000 ms requeridos por el DHT22
constexpr unsigned long INTERVALO_RECONEXION_MS = 5000;
constexpr unsigned long MQTT_KEEP_ALIVE_MS = 30000;

// Servidores NTP en UTC (offset 0, sin horario de verano)
constexpr const char* NTP_SERVIDOR_1 = "pool.ntp.org";
constexpr const char* NTP_SERVIDOR_2 = "time.nist.gov";

DHT dht(PIN_DHT, TIPO_DHT);
WiFiClient wifiClient;
MqttClient mqttClient(wifiClient);

char topicoLecturas[128];
char topicoEstado[128];

unsigned long ultimaPublicacionMs = 0;
unsigned long ultimoIntentoMqttMs = 0;

void asegurarWifi() {
  if (WiFi.status() == WL_CONNECTED) {
    return;
  }

  Serial.print("Conectando a Wi-Fi [");
  Serial.print(WIFI_SSID);
  Serial.print("]");

  WiFi.mode(WIFI_STA);
  WiFi.begin(WIFI_SSID, WIFI_PASSWORD);

  unsigned long inicio = millis();
  while (WiFi.status() != WL_CONNECTED && millis() - inicio < 20000) {
    delay(500);
    Serial.print(".");
  }
  Serial.println();

  if (WiFi.status() == WL_CONNECTED) {
    Serial.print("Wi-Fi conectado. IP del ESP32: ");
    Serial.println(WiFi.localIP());
    // Sincroniza reloj interno en UTC para generar timestamps ISO-8601
    configTime(0, 0, NTP_SERVIDOR_1, NTP_SERVIDOR_2);
  } else {
    Serial.println("No se pudo conectar al Wi-Fi. Se reintentará en el siguiente ciclo.");
  }
}

bool asegurarMqtt() {
  if (mqttClient.connected()) {
    return true;
  }

  unsigned long ahora = millis();
  if (ultimoIntentoMqttMs != 0 && ahora - ultimoIntentoMqttMs < INTERVALO_RECONEXION_MS) {
    return false;
  }
  ultimoIntentoMqttMs = ahora;

  mqttClient.setId(SIMAP_DEVICE_ID);
  mqttClient.setKeepAliveInterval(MQTT_KEEP_ALIVE_MS);

  if (strlen(MQTT_USERNAME) > 0) {
    mqttClient.setUsernamePassword(MQTT_USERNAME, MQTT_PASSWORD);
  }

  // Last Will and Testament (LWT): si el ESP32 pierde conexión abruptamente,
  // Mosquitto publica "offline" retenido en simap/dispositivos/<deviceId>/estado.
  const char* payloadOffline = "offline";
  mqttClient.beginWill(topicoEstado, static_cast<unsigned short>(strlen(payloadOffline)), true, MQTT_QOS);
  mqttClient.print(payloadOffline);
  mqttClient.endWill();

  Serial.print("Conectando a Mosquitto ");
  Serial.print(MQTT_BROKER_HOST);
  Serial.print(":");
  Serial.print(MQTT_BROKER_PORT);
  Serial.println("...");

  if (!mqttClient.connect(MQTT_BROKER_HOST, MQTT_BROKER_PORT)) {
    Serial.print("Error conectando a MQTT (código ");
    Serial.print(mqttClient.connectError());
    Serial.println("). Reintentando en 5 s...");
    return false;
  }

  Serial.println("Conectado a Mosquitto.");

  // Publica estado inicial "online" retenido
  const char* payloadOnline = "online";
  mqttClient.beginMessage(topicoEstado, static_cast<unsigned long>(strlen(payloadOnline)), true, MQTT_QOS);
  mqttClient.print(payloadOnline);
  mqttClient.endMessage();

  return true;
}

void formatearTimestampJson(char* destino, size_t tamano) {
  struct tm tiempoUtc;
  // Espera máxima corta (100 ms) para no bloquear el loop MQTT si NTP aún no respondió
  if (getLocalTime(&tiempoUtc, 100) && (tiempoUtc.tm_year + 1900) >= 2024) {
    strftime(destino, tamano, "\"%Y-%m-%dT%H:%M:%SZ\"", &tiempoUtc);
  } else {
    // Según docs/eventos.md, si no hay NTP, simap-core usa recibido_en del servidor
    snprintf(destino, tamano, "null");
  }
}

void leerYPublicarLectura() {
  float temperatura = dht.readTemperature();
  float humedad = dht.readHumidity();

  bool tempValida = !isnan(temperatura);
  bool humValida = !isnan(humedad);

  if (!tempValida && !humValida) {
    Serial.println("ADVERTENCIA: fallo al leer el DHT22 (revisa GPIO 4, alimentación 3.3V y resistencia pull-up).");
    return;
  }

  char tempJson[16];
  char humJson[16];
  char timestampJson[32];

  if (tempValida) {
    snprintf(tempJson, sizeof(tempJson), "%.2f", temperatura);
  } else {
    snprintf(tempJson, sizeof(tempJson), "null");
  }

  if (humValida) {
    snprintf(humJson, sizeof(humJson), "%.2f", humedad);
  } else {
    snprintf(humJson, sizeof(humJson), "null");
  }

  formatearTimestampJson(timestampJson, sizeof(timestampJson));

  char payload[320];
  int longitud = snprintf(
      payload,
      sizeof(payload),
      "{\"deviceId\":\"%s\",\"codigoMotor\":\"%s\",\"temperaturaC\":%s,"
      "\"humedadRelativaPct\":%s,\"timestamp\":%s,\"origen\":\"ESP32\","
      "\"extra\":{\"sensor\":\"DHT22\",\"rssi\":%d}}",
      SIMAP_DEVICE_ID,
      SIMAP_CODIGO_MOTOR,
      tempJson,
      humJson,
      timestampJson,
      static_cast<int>(WiFi.RSSI()));

  if (longitud <= 0 || longitud >= static_cast<int>(sizeof(payload))) {
    Serial.println("ERROR: el payload JSON excedió el búfer configurado.");
    return;
  }

  mqttClient.beginMessage(topicoLecturas, static_cast<unsigned long>(longitud), false, MQTT_QOS);
  mqttClient.print(payload);
  int resultado = mqttClient.endMessage();

  if (resultado == 1) {
    Serial.print("Publicado [QoS 1] en ");
    Serial.print(topicoLecturas);
    Serial.print(" -> ");
    Serial.println(payload);
  } else {
    Serial.println("ERROR: no se pudo publicar la lectura en Mosquitto.");
  }
}

void setup() {
  Serial.begin(115200);
  delay(1000);

  Serial.println();
  Serial.println("=== SIMAP ESP32 Sensor DHT22 (MQTT QoS 1) ===");

  snprintf(topicoLecturas, sizeof(topicoLecturas), "simap/maquinas/%s/lecturas", SIMAP_CODIGO_MOTOR);
  snprintf(topicoEstado, sizeof(topicoEstado), "simap/dispositivos/%s/estado", SIMAP_DEVICE_ID);

  dht.begin();
  asegurarWifi();
}

void loop() {
  asegurarWifi();
  if (WiFi.status() != WL_CONNECTED) {
    delay(1000);
    return;
  }

  if (!asegurarMqtt()) {
    delay(200);
    return;
  }

  // Mantiene vivo el canal MQTT y procesa confirmaciones PUBACK de QoS 1
  mqttClient.poll();

  unsigned long ahora = millis();
  if (ultimaPublicacionMs == 0 || ahora - ultimaPublicacionMs >= INTERVALO_PUBLICACION_MS) {
    ultimaPublicacionMs = ahora;
    leerYPublicarLectura();
  }
}
