# SIMAP

**Sistema Inteligente de Mantenimiento y Análisis Predictivo.** Aplicación web para que las plantas industriales pequeñas y medianas planifiquen, reporten y ejecuten el mantenimiento de su maquinaria y detecten a tiempo qué máquinas están en riesgo.

Proyecto integrador de la Ruta Avanzada de [Riwi](https://riwi.io), Barranquilla, 2026.

## Qué hace

- Mantenimientos preventivos, correctivos y predictivos, con aprobación e historial por máquina.
- Reporte rápido de fallas: QR en cada máquina + nota de voz que la IA convierte en un reporte estructurado.
- Informe de cierre del técnico con repuestos, servicios externos y adjuntos.
- Asistente de IA que indica la página del manual donde puede estar la solución.
- Semáforo de salud por máquina (0 a 100) y alertas predictivas con lecturas por MQTT.
- Roles configurables sobre un catálogo fijo de permisos y notificaciones por correo.

## Arquitectura

SIMAP usa una **arquitectura de microservicios desacoplados** (6 microservicios), aplicando arquitectura hexagonal en los servicios de negocio:

| Componente / Microservicio | Tecnología | Carpeta |
| --- | --- | --- |
| 1. Backend core | Spring Boot 3, Java 21, arquitectura hexagonal por módulos | `apps/simap-core` |
| 2. Notificaciones | NestJS, TypeScript, arquitectura hexagonal | `apps/simap-notifications` |
| 3. Receptor de eventos | RabbitMQ (servicio dedicado de recepción y enrutamiento) | `apps/` (por crear) |
| 4. Servicio de IA | QVAC | `apps/` (por crear) |
| 5. Auditor de IA | Promptfoo + Langfuse | `apps/` (por crear) |
| 6. Auditor de señales MQTT | Servicio dedicado sobre broker MQTT | `apps/` (por crear) |
| Frontend | SPA responsive | `apps/web` |
| Mensajería | RabbitMQ (eventos de estado), MQTT (lecturas de sensores) | `infra` |
| Base de datos | PostgreSQL (JSONB para lecturas y auditoría) | `infra` |
| Sensores | ESP32 y simulador de lecturas | `hardware` |
| Nube | AWS: EC2, RDS, S3, SES | `infra` |

Decisiones de arquitectura en [`docs/adr`](docs/adr) y contrato de eventos en [`docs/eventos.md`](docs/eventos.md).

## Estructura

```
apps/simap-core            Spring Boot, hexagonal por módulos
apps/simap-notifications   NestJS, hexagonal
apps/web                   frontend responsive
hardware                   código del ESP32 y simulador de lecturas
infra                      docker-compose y configuración de AWS
docs                       ADRs, contrato de eventos, casos de prueba, uso de IA
.github                    plantillas, CODEOWNERS y workflows de CI
```

## Equipo

| Integrante | GitHub | Rol |
| --- | --- | --- |
| Dylan Suárez | [@DylanSrz](https://github.com/DylanSrz) | Scrum Master · infraestructura, CI/CD, `simap-notifications` |
| Mateo | [@tsuhikuriislife-lab](https://github.com/tsuhikuriislife-lab) | Product Owner · mantenimientos e informe de cierre |
| Valentina | [@Va-cod](https://github.com/Va-cod) | Sensores, semáforo de salud, alertas predictivas, asistente IA |
| Juan | [@JPCanas-dev](https://github.com/JPCanas-dev) | Diseño, frontend, reporte rápido con QR y voz |
| Jesús Lucena | [@JesusLucena-png](https://github.com/JesusLucena-png) | Modelo de datos, usuarios, roles y permisos, banco de documentos |

## Cómo contribuir

Lee [`CONTRIBUTING.md`](CONTRIBUTING.md): GitFlow, nombres de ramas, commits y reglas de Pull Request. El uso de IA se registra en [`docs/AI_USAGE.md`](docs/AI_USAGE.md).

## Cómo ejecutarlo

Pendiente: se completa cuando esté el `docker-compose.yml` de `infra` (semana 1).
