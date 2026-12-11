# simap-core

Backend principal: Spring Boot 3 y Java 21, con arquitectura hexagonal por módulos.

Módulos: usuarios y roles, máquinas y componentes, documentos técnicos, mantenimientos, reportes y QR, lecturas y semáforo de salud, asistente IA.

Estructura de cada módulo:

```
<modulo>/
  domain/          entidades y reglas de negocio (sin Spring)
  application/     casos de uso y puertos (interfaces)
  infrastructure/  adaptadores: REST, JPA, MQTT, RabbitMQ, IA
```

Responsables: Mateo, Jesús Lucena y Valentina.
