# ADR 0007: Se descartan el auditor de señales MQTT y las órdenes predictivas

- Estado: aceptada
- Fecha: 2026-12-16
- Modifica: [ADR 0003](0003-arquitectura-microservicios.md) y [ADR 0005](0005-eventos-rabbitmq-y-auditoria-mqtt.md)

## Contexto

El ADR 0005 propuso un microservicio auditor de señales MQTT, pero su función frente a `simap-core` nunca se definió: quién guarda las lecturas, qué valida y qué eventos publica. Además, la definición inicial del proyecto limita la gestión de mantenimiento a órdenes preventivas y correctivas. Valentina, responsable de sensores, lo confirmó en Slack el 16 de diciembre.

## Decisión

- No se implementa el auditor de señales MQTT. SIMAP queda con 5 microservicios: backend core, notificaciones, receptor de eventos, servicio de IA y auditor de IA.
- `simap-core` se suscribe al broker Mosquitto con Spring Integration MQTT y guarda las lecturas de temperatura y humedad.
- Las lecturas MQTT no publican eventos en RabbitMQ.
- El sistema solo maneja órdenes preventivas y correctivas. El monitoreo de condición (lecturas, semáforo de salud y alertas) informa al supervisor, que decide si crea una orden.

## Consecuencias

- Un servicio menos que construir, desplegar y explicar en la sustentación.
- La validación básica de las lecturas (formato, rango, máquina conocida) queda en el adaptador MQTT de `simap-core`.
- El análisis predictivo del nombre del producto se apoya en el semáforo y las alertas, no en un tipo de orden aparte.
