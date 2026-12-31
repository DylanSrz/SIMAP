# hardware

Código del ESP32 y simulador de lecturas. Ambos publican en el mismo tópico MQTT, así el resto del sistema no cambia si las lecturas son reales o simuladas.

- Sensores de la primera fase: temperatura y humedad (ver "Definición inicial del proyecto" en Notion).
- Broker: Eclipse Mosquitto.
- Tópico de lecturas: `simap/maquinas/<codigo_interno>/lecturas` (QoS 1)
- Tópico LWT opcional (conectividad): `simap/dispositivos/<deviceId>/estado` (`online` / `offline`, retenido)
- `simap-core` recibe las lecturas con Spring Integration MQTT y las guarda; el auditor de señales MQTT se descartó ([ADR 0007](../docs/adr/0007-descarta-auditor-mqtt-y-ordenes-predictivas.md)).
- Formato del mensaje: JSON definido en [`docs/eventos.md`](../docs/eventos.md#lecturas-de-sensores-mqtt) (`deviceId`, `codigoMotor`, `temperaturaC`, `humedadRelativaPct`, `timestamp`, `origen` y `extra` opcional).
- Firmware ESP32 + DHT22 (Arduino IDE): [`esp32/simap_sensor_dht22`](esp32/simap_sensor_dht22/README.md).
- Simulador de lecturas MQTT (Python / Docker): [`simulador`](simulador/README.md).

Responsable: Valentina.
