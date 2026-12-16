# ADR 0003: Arquitectura de microservicios desacoplados

- Estado: aceptada, modificada por [ADR 0007](0007-descarta-auditor-mqtt-y-ordenes-predictivas.md) (se descarta el servicio 6; quedan 5 microservicios)
- Fecha: 2026-12-15
- Reemplaza: [ADR 0001](0001-arquitectura-hexagonal.md) (en la topología de dos servicios; se mantiene la arquitectura hexagonal en cada microservicio)

## Contexto

Inicialmente ([ADR 0001](0001-arquitectura-hexagonal.md)) se planteó una arquitectura de dos servicios (`simap-core` y `simap-notifications`) donde el backend principal concentraba negocio, consumo MQTT e integración con IA. Durante la reunión de equipo del 15 de diciembre de 2026 se evaluó el acoplamiento entre dominios técnicos muy distintos (negocio transaccional, mensajería, notificaciones, inferencia de IA, auditoría de IA y telemetría IoT/MQTT) y se decidió desacoplar cada capacidad en su propio microservicio.

## Decisión

Adoptar una arquitectura de microservicios para todo el proyecto, compuesta por **6 microservicios desacoplados**, manteniendo internamente los principios de arquitectura hexagonal (`domain`, `application`, `infrastructure`) en cada servicio que contenga lógica de negocio:

1. **Backend core (`simap-core`)** — Java 21 + Spring Boot 3. Gestiona el dominio principal de SIMAP (usuarios, roles y permisos, máquinas y componentes, documentos técnicos, mantenimientos, reportes y QR, puntaje de salud).
2. **Servicio de notificaciones (`simap-notifications`)** — NestJS + TypeScript. Gestiona plantillas, envío de correos (Amazon SES) y reintentos ante fallos.
3. **Receptor de eventos con RabbitMQ** — Servicio dedicado a recibir, validar y enrutar/despachar eventos de dominio que transitan por RabbitMQ, desacoplando a los productores y consumidores (ver [ADR 0005](0005-eventos-rabbitmq-y-auditoria-mqtt.md)).
4. **Servicio de IA con QVAC** — Servicio dedicado a las capacidades de inteligencia artificial (transcripción/estructuración de reportes y asistente técnico sobre índices de manuales) ejecutadas con QVAC (ver [ADR 0004](0004-ia-qvac-y-auditoria-ia.md)).
5. **Servicio auditor de IA con Promptfoo y Langfuse** — Servicio dedicado a evaluar prompts, detectar regresiones/riesgos (Promptfoo) y registrar observabilidad, trazas, tokens y latencia en ejecución (Langfuse) (ver [ADR 0004](0004-ia-qvac-y-auditoria-ia.md)).
6. **Servicio auditor de señales MQTT** — Servicio dedicado a suscribirse al broker MQTT, validar, auditar y registrar la integridad de las señales enviadas por sensores ESP32 y simuladores (ver [ADR 0005](0005-eventos-rabbitmq-y-auditoria-mqtt.md)).

### Reglas transversales

- Cada microservicio tiene una responsabilidad única y despliega de forma independiente (contenedores Docker).
- La comunicación asíncrona entre servicios se canaliza a través de RabbitMQ (ver [`docs/eventos.md`](../eventos.md)); se evita el acoplamiento directo innecesario entre servicios.
- Las decisiones sobre base de datos ([ADR 0002](0002-solo-postgresql.md)) se mantienen vigentes con aislamiento lógico por esquema o tablas según corresponda a cada servicio.

## Consecuencias

- **Positivas:**
  - Desacoplamiento total por funcionalidad: los fallos o picos de carga en IA, notificaciones o telemetría MQTT no degradan el backend core.
  - Cada servicio puede usar el stack más adecuado a su responsabilidad (Java/Spring Boot, NestJS, QVAC, Promptfoo/Langfuse) y evolucionar o escalarse de forma independiente.
  - Mejor separación de trabajo entre los integrantes del equipo y responsabilidades claras por servicio.
- **Compromisos a gestionar:**
  - Mayor complejidad operativa en despliegue local y en AWS (orquestación de más contenedores en Docker Compose, redes internas, variables de entorno y healthchecks).
  - Contratos de eventos y APIs deben mantenerse estrictamente versionados y documentados en el repositorio.
  - Todo el equipo debe comprender el mapa general de comunicación entre los 6 microservicios para las sustentaciones.
