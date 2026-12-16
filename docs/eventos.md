# Contrato de eventos (borrador)

Los microservicios de SIMAP se comunican de forma asíncrona a través de RabbitMQ (ver [ADR 0003](adr/0003-arquitectura-microservicios.md) y [ADR 0005](adr/0005-eventos-rabbitmq-y-auditoria-mqtt.md)). El **receptor de eventos** valida, enruta y gestiona la entrega hacia consumidores como `simap-notifications` y la auditoría de IA (la auditoría de señales MQTT queda **pospuesta**). Cualquier cambio a este contrato entra por Pull Request.

- Exchange: `simap.events` (tipo `topic`)
- Cola de notificaciones: `simap.notifications`, con cola de mensajes fallidos `simap.notifications.dlq`
- Formato: JSON con `eventId`, `type`, `occurredAt` (ISO 8601) y `data`

| Routing key | Cuándo se publica | Campos de `data` |
| --- | --- | --- |
| `usuario.creado` | El administrador crea un usuario | `userId`, `nombre`, `email`, `enlaceActivacion` |
| `anomalia.reportada` | Un operador envía un reporte | `reporteId`, `maquinaId`, `maquinaNombre`, `severidad`, `resumen` |
| `orden.asignada` | El supervisor asigna un técnico | `ordenId`, `maquinaNombre`, `tipo`, `tecnicoEmail`, `fechaProgramada` |
| `orden.estado_cambiado` | Una orden cambia de estado | `ordenId`, `estadoAnterior`, `estadoNuevo`, `destinatarios` |
| `mantenimiento.proximo` | Un preventivo vence en las próximas 48 horas | `ordenId`, `maquinaNombre`, `fechaProgramada`, `tecnicoEmail` |
| `alerta.salud` | Una máquina pasa a amarillo o rojo | `maquinaId`, `maquinaNombre`, `puntaje`, `color`, `factores` |

Ejemplo:

```json
{
  "eventId": "5b1c...",
  "type": "orden.asignada",
  "occurredAt": "2026-12-15T14:30:00Z",
  "data": {
    "ordenId": 42,
    "maquinaNombre": "Motor bomba 3",
    "tipo": "CORRECTIVA",
    "tecnicoEmail": "tecnico@planta.com",
    "fechaProgramada": "2026-12-16"
  }
}
```

## Pendiente de definir

- Formato del mensaje MQTT que publican el ESP32 y el simulador en `simap/maquinas/<codigo>/lecturas` (variables de la primera fase: temperatura y humedad).
- Eventos que publica el auditor de señales MQTT hacia RabbitMQ (por ejemplo, lectura validada, lectura anómala o sensor desconectado) y quién los consume.
- Contratos entre `simap-core` y el servicio de IA (petición y respuesta de la estructuración de voz y del asistente).
