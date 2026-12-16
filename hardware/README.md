# hardware

Código del ESP32 y simulador de lecturas. Ambos publican en el mismo tópico MQTT, así el resto del sistema no cambia si las lecturas son reales o simuladas.

- Sensores de la primera fase: temperatura y humedad (ver "Definición inicial del proyecto" en Notion).
- Broker: Eclipse Mosquitto.
- Tópico: `simap/maquinas/<codigo-maquina>/lecturas`
- `simap-core` recibe las lecturas con Spring Integration MQTT y las guarda; el auditor de señales MQTT se descartó ([ADR 0007](../docs/adr/0007-descarta-auditor-mqtt-y-ordenes-predictivas.md)).
- Formato del mensaje: por definir en `docs/eventos.md`.

Responsable: Valentina.
