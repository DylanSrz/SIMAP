# simap-core

Backend core: Spring Boot 3 y Java 21, con arquitectura hexagonal por módulos (parte de la arquitectura de microservicios definida en [ADR 0003](../../docs/adr/0003-arquitectura-microservicios.md)).

Módulos: usuarios y roles, máquinas y componentes, documentos técnicos, mantenimientos, reportes y QR, lecturas y semáforo de salud.

Las capacidades de notificaciones, recepción de eventos RabbitMQ, inferencia de IA (QVAC), auditoría de IA (Promptfoo y Langfuse) y auditoría de señales MQTT operan como microservicios independientes.

Estructura de cada módulo:

```
<modulo>/
  domain/          entidades y reglas de negocio (sin Spring)
  application/     casos de uso y puertos (interfaces)
  infrastructure/  adaptadores: REST, JPA, RabbitMQ, cliente de servicio IA, S3
```

Responsables: Mateo, Jesús Lucena y Valentina.
