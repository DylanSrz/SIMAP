# hardware

Código del ESP32 y simulador de lecturas. Ambos publican en el mismo tópico MQTT, así el resto del sistema no cambia si las lecturas son reales o simuladas.

- Sensores de la primera fase: temperatura y humedad (ver "Definición inicial del proyecto" en Notion).
- Broker: Eclipse Mosquitto.
- Tópico: `simap/maquinas/<codigo-maquina>/lecturas`
- Las señales pasan por el auditor de señales MQTT ([ADR 0005](../docs/adr/0005-eventos-rabbitmq-y-auditoria-mqtt.md)) antes de alimentar el semáforo de salud.
- Formato del mensaje: por definir en `docs/eventos.md` junto con el auditor MQTT.

Responsable: Valentina.
