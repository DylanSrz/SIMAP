# ESP32 + DHT22 — Prueba de concepto MQTT (Issue #56)

Firmware de Arduino IDE para publicar lecturas de temperatura (°C) y humedad relativa (%) desde un **ESP32** con sensor **DHT22** hacia **Eclipse Mosquitto**, cumpliendo el contrato JSON de [`docs/eventos.md`](../../../docs/eventos.md#lecturas-de-sensores-mqtt).

## 1. Conexión física (GPIO 4)

| Pin del DHT22 | Pin del ESP32 | Nota |
| --- | --- | --- |
| `VCC` (`+`) | `3V3` | Usar 3.3 V para proteger el GPIO del ESP32 |
| `DATA` (`OUT`) | `GPIO 4` | Si usas el sensor DHT22 sin módulo PCB (4 pines), agrega una resistencia pull-up de `4.7 kΩ`–`10 kΩ` entre `DATA` y `3V3` |
| `GND` (`-`) | `GND` | Tierra común |

> Si usas un módulo DHT22 de 3 pines montado en placa, normalmente ya trae la resistencia pull-up integrada.

## 2. Preparar Arduino IDE

1. **Soporte de placa ESP32:** en *Boards Manager* instala **esp32** (by Espressif Systems) y selecciona tu placa (p. ej. *ESP32 Dev Module*) y el puerto COM correspondiente.
2. **Librerías necesarias** (*Sketch → Include Library → Manage Libraries...*):
   - **ArduinoMqttClient** (by Arduino) — se elige esta librería en lugar de `PubSubClient` porque soporta publicación real con **QoS 1** y **LWT**.
   - **DHT sensor library** (by Adafruit) — acepta instalar también su dependencia **Adafruit Unified Sensor**.

## 3. Configurar credenciales locales (`secrets.h`)

1. Copia `secrets.h.example` como `secrets.h` en esta misma carpeta (`hardware/esp32/simap_sensor_dht22/secrets.h`).
2. Edita `secrets.h`:
   - `WIFI_SSID` y `WIFI_PASSWORD`: tu red Wi-Fi de **2.4 GHz** (el ESP32 clásico no conecta a 5 GHz).
   - `MQTT_BROKER_HOST`: la IP IPv4 local de tu PC donde corre Docker/Mosquitto (en Windows ejecuta `ipconfig` y toma la `Dirección IPv4` de tu adaptador Wi-Fi, p. ej. `192.168.1.25`; **no** uses `localhost`, porque para el ESP32 `localhost` sería él mismo).
   - `MQTT_BROKER_PORT`: `1883`.
   - `MQTT_USERNAME` / `MQTT_PASSWORD`: déjalos vacíos en local (`allow_anonymous true`).
   - `SIMAP_DEVICE_ID`: p. ej. `esp32-mot-001`.
   - `SIMAP_CODIGO_MOTOR`: p. ej. `MOT-001`.

`secrets.h` está ignorado en `.gitignore` para no exponer contraseñas en Git.

## 4. Cargar y verificar

1. Abre `simap_sensor_dht22.ino` en Arduino IDE y presiona **Upload**.
2. Abre el **Serial Monitor** a **115200 baud**.
3. Deberías ver la conexión Wi-Fi, la conexión a Mosquitto y una línea cada 5 segundos como:

```text
Publicado [QoS 1] en simap/maquinas/MOT-001/lecturas -> {"deviceId":"esp32-mot-001","codigoMotor":"MOT-001","temperaturaC":28.40,"humedadRelativaPct":62.10,"timestamp":"2026-12-22T08:30:05Z","origen":"ESP32","extra":{"sensor":"DHT22","rssi":-55}}
```

## 5. Solución rápida de problemas

- **No conecta a Mosquitto (`código -2`):** verifica que el ESP32 y tu PC estén en la misma red Wi-Fi 2.4 GHz, que Docker/Mosquitto esté levantado y que el Firewall de Windows permita tráfico entrante TCP al puerto **1883** en tu red privada.
- **`fallo al leer el DHT22`:** revisa que el cable de datos esté en **GPIO 4**, `VCC` en `3V3`, y si tu sensor es de 4 pines sin placa, coloca la resistencia pull-up de `10 kΩ` entre `DATA` y `3V3`.
- **`"timestamp":null` en los primeros mensajes:** es normal mientras el ESP32 termina de sincronizar NTP; `simap-core` asigna automáticamente la hora del servidor (`recibidoEn`) según `docs/eventos.md`.
