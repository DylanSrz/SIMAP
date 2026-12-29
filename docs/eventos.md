# Contrato de eventos (borrador)

Los microservicios de SIMAP se comunican de forma asíncrona a través de RabbitMQ (ver [ADR 0003](adr/0003-arquitectura-microservicios.md) y [ADR 0005](adr/0005-eventos-rabbitmq-y-auditoria-mqtt.md)). El **receptor de eventos** valida, enruta y gestiona la entrega hacia consumidores como `simap-notifications` y los servicios de auditoría. Cualquier cambio a este contrato entra por Pull Request.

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

## Lecturas de sensores (MQTT)

Las lecturas llegan por MQTT (broker Eclipse Mosquitto) directamente a `simap-core` con Spring Integration MQTT, que las valida y persiste en `lectura_sensor`; **no generan eventos en RabbitMQ** ([ADR 0007](adr/0007-descarta-auditor-mqtt-y-ordenes-predictivas.md)). El ESP32 y el simulador publican con exactamente el mismo formato JSON.

- **Tópico de publicación:** `simap/maquinas/<codigo_interno>/lecturas` (suscripción de `simap-core`: `simap/maquinas/+/lecturas`, **QoS 1**).
- **Tópico LWT opcional (conectividad):** `simap/dispositivos/<deviceId>/estado` (payload `"online"` o `"offline"`, mensaje retenido) para actualizar `dispositivo_iot.estado` y `ultima_conexion_en`.
- **Idempotencia:** `simap-core` controla reentregas de QoS 1 por el par `(deviceId, timestamp)` (`UNIQUE (dispositivo_iot_id, registrado_en)`).
- **Marca de tiempo:** formato ISO-8601 en UTC (`timestamp`). Si el ESP32 no cuenta con sincronización NTP al enviar, `simap-core` utiliza la marca temporal de recepción del servidor (`recibido_en`).
- **Estados de máquina admitidos:** solo se persisten lecturas de máquinas en estado `ACTIVA` o `EN_MANTENIMIENTO`. Las lecturas de máquinas desconocidas, `PENDIENTE_ACTIVACION` o `FUERA_DE_SERVICIO` se descartan y quedan registradas en log (`WARN`).
- **Política de alta de dispositivos (`dispositivo_iot`):** en el MVP, al llegar la primera lectura válida de un `deviceId` no registrado para una máquina operativa conocida, `simap-core` registra automáticamente el dispositivo en `dispositivo_iot` vinculado a esa máquina y deja traza `INFO` en el log. Una vez asociado, si ese mismo `deviceId` intenta publicar para otra máquina o pasa a estado `INACTIVO`, sus lecturas se descartan con `WARN` (una reasignación física o corrección de firmware mal configurado requiere actualizar `dispositivo_iot`).
- **Precisión numérica y límites de esquema:** `deviceId` admite máximo 100 caracteres y `codigoMotor` máximo 50. `temperaturaC` y `humedadRelativaPct` se normalizan a 2 decimales (`HALF_UP`) antes de evaluar umbrales y persistir en `lectura_sensor`, manteniendo consistencia exacta entre el valor almacenado y `fuera_de_rango`.
- **Errores de ingesta vs. persistencia:** mensajes inválidos, tópicos inconsistentes o violaciones de integridad se descartan con log; los fallos temporales de conexión o transacción con PostgreSQL se registran con `deviceId` y `registradoEn` y se propagan en lugar de confirmarse silenciosamente.

### Formato del payload JSON (lecturas)

| Campo | Tipo | Obligatorio | Descripción |
| --- | --- | --- | --- |
| `deviceId` | `string` | Sí | Identificador único del ESP32 o simulador (`dispositivo_iot.identificador_dispositivo`) |
| `codigoMotor` | `string` | Sí | Código interno de la máquina (`maquina.codigo_interno`), consistente con `<codigo_interno>` del tópico |
| `temperaturaC` | `number \| null` | Sí* | Temperatura medida en °C |
| `humedadRelativaPct` | `number \| null` | Sí* | Humedad relativa en % (0 a 100) |
| `timestamp` | `string` (ISO-8601 UTC) | Sí | Instante de captura en el dispositivo (`lectura_sensor.registrado_en`) |
| `origen` | `"ESP32" \| "SIMULADOR"` | Sí | Origen de la lectura (`lectura_sensor.origen`) |
| `extra` | `object` | No | Variables futuras o metadatos adicionales almacenados en `lectura_sensor.extra` (`JSONB`) |

*\*Al menos una variable medida (`temperaturaC` o `humedadRelativaPct`) debe venir presente y dentro de rango físico válido.*

Ejemplo:

```json
{
  "deviceId": "esp32-mot-001",
  "codigoMotor": "MOT-001",
  "temperaturaC": 68.4,
  "humedadRelativaPct": 54.2,
  "timestamp": "2026-12-16T15:30:00Z",
  "origen": "ESP32",
  "extra": {}
}
```

## Pendiente de definir

- Contratos entre `simap-core` y el servicio de IA (petición y respuesta de la estructuración de voz y del asistente).
