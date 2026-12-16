# ADR 0005: Receptor de eventos con RabbitMQ y servicio auditor de señales MQTT

- Estado: aceptada en parte (receptor de eventos RabbitMQ vigente; servicio auditor de señales MQTT **pospuesto**, fuera de scope)
- Fecha: 2026-12-15
- Relacionada con: [ADR 0003](0003-arquitectura-microservicios.md), [ADR 0002](0002-solo-postgresql.md)

## Contexto

En la arquitectura inicial, `simap-core` publicaba directamente eventos hacia `simap-notifications` y además consumía directamente las lecturas de sensores provenientes del broker MQTT. Al migrar a una arquitectura de microservicios ([ADR 0003](0003-arquitectura-microservicios.md)), mezclar la lógica de negocio transaccional con la recepción/orquestación de eventos de RabbitMQ y con la validación/auditoría de señales IoT por MQTT genera acoplamiento y dificulta rastrear fallos en tiempo real.

## Decisión

Introducir **dos microservicios dedicados** para la capa de mensajería y telemetría:

### 1. Receptor de eventos con RabbitMQ

- Microservicio dedicado a recibir, validar el esquema, registrar y distribuir/enrutar los eventos del bus de mensajería **RabbitMQ** (exchange `simap.events` de tipo `topic` y sus colas/DLQ asociadas).
- Desacopla a los productores (`simap-core`, servicios auditores, etc.) de los consumidores finales (`simap-notifications` y futuros consumidores), centralizando políticas de reintento, idempotencia por `eventId`, enrutamiento y manejo de mensajes fallidos (*dead-letter queues*).

### 2. Servicio auditor de señales MQTT *(pospuesto)*

> **Nota:** Esta capacidad queda **(pospuesta)** y no entrará en el scope actual del proyecto.

- Microservicio dedicado a suscribirse a los tópicos del broker **MQTT** (`simap/maquinas/<codigo>/lecturas` y tópicos de estado de dispositivos).
- Audita cada señal recibida (tanto del ESP32 físico como del simulador): valida estructura, marca de tiempo, rango esperado, frecuencia de envío, desconexiones o lecturas anómalas/corruptas antes de consolidar su trazabilidad y notificar eventos relevantes hacia el resto del sistema.
- Registra la evidencia de auditoría de señales para diagnóstico de fallas de sensores y respaldo del cálculo determinista del semáforo de salud y alertas predictivas.

## Consecuencias

- **Positivas:**
  - `simap-core` se concentra en el dominio de mantenimiento y evita bloquearse o contaminarse con ruido de red, reconexiones MQTT o reintentos de mensajería.
  - Las señales anómalas o malformadas de sensores se detectan y auditan en la frontera IoT antes de contaminar el historial de lecturas o disparar falsas alertas.
  - Se facilita el monitoreo de entregas, mensajes en DLQ y trazabilidad punta a punta de eventos en toda la plataforma.
- **Compromisos a gestionar:**
  - Aumenta el número de saltos asíncronos: es obligatorio mantener el contrato de eventos actualizado en [`docs/eventos.md`](../eventos.md) y definir claramente el formato de los mensajes MQTT.
  - Se debe garantizar idempotencia en los consumidores para evitar efectos duplicados ante reintentos.
