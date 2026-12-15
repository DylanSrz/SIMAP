# ADR 0001: Arquitectura hexagonal con dos servicios

- Estado: reemplazada por [ADR 0003](0003-arquitectura-microservicios.md) (se mantiene la arquitectura hexagonal por servicio)
- Fecha: 2026-12-10

## Contexto

El enunciado exige Clean, Hexagonal o Layered Architecture. El equipo tiene 4 integrantes de la ruta Java/Spring Boot y 1 de Node.js/NestJS.

## Decisión

- `simap-core` (Spring Boot) concentra todo el negocio, con arquitectura hexagonal por módulos: `domain` (entidades y reglas, sin dependencias de framework), `application` (casos de uso y puertos) e `infrastructure` (adaptadores REST, JPA, MQTT, RabbitMQ, IA).
- `simap-notifications` (NestJS) es un microservicio que solo consume eventos de RabbitMQ y envía correos, también con arquitectura hexagonal.
- La comunicación del core hacia notificaciones es asíncrona por eventos; no hay llamadas síncronas entre servicios.

## Consecuencias

- Las reglas de negocio se prueban sin base de datos ni framework.
- El core no se bloquea esperando el envío de correos; los fallos se reintentan desde la cola.
- Todo el equipo debe entender ambos servicios para la sustentación individual.
