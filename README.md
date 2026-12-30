# SIMAP

**Sistema Inteligente de Mantenimiento y Análisis Predictivo.** Aplicación web para que las plantas industriales pequeñas y medianas planifiquen, reporten y ejecuten el mantenimiento de su maquinaria eléctrica y detecten a tiempo qué equipos están en riesgo. La primera fase se enfoca en motores eléctricos.

Proyecto integrador de la Ruta Avanzada de [Riwi](https://riwi.io), Barranquilla, 2026.

## Qué hace

- Inventario de motores eléctricos con los datos de su placa, clasificados por áreas de la planta que define cada empresa.
- Mantenimientos preventivos y correctivos, con aprobación e historial por máquina.
- Reporte rápido de fallas: QR en cada máquina + nota de voz que la IA convierte en un reporte estructurado.
- Informe de cierre del técnico con repuestos, servicios externos y adjuntos.
- Asistente de IA que indica la página del manual donde puede estar la solución.
- Monitoreo de temperatura y humedad con ESP32 por MQTT, semáforo de salud por máquina (0 a 100) y alertas predictivas.
- Roles configurables sobre un catálogo fijo de permisos y notificaciones por correo.

## Arquitectura

SIMAP usa una **arquitectura de microservicios desacoplados** (5 microservicios), aplicando arquitectura hexagonal en los servicios de negocio:

| Componente / Microservicio | Tecnología | Carpeta |
| --- | --- | --- |
| 1. Backend core | Spring Boot 3, Java 21, arquitectura hexagonal por módulos | `apps/simap-core` |
| 2. Notificaciones | NestJS, TypeScript, arquitectura hexagonal | `apps/simap-notifications` |
| 3. Receptor de eventos | NestJS, TypeScript y RabbitMQ (recepción y enrutamiento de eventos) | `apps/simap-events` (propuesta) |
| 4. Servicio de IA | Python y QVAC, API compatible con OpenAI | `apps/simap-ai` (propuesta) |
| 5. Auditor de IA | Python, Promptfoo y Langfuse | `apps/simap-ai-audit` (propuesta) |
| Frontend | Angular, TypeScript y Tailwind CSS | `apps/web` |
| Mensajería | RabbitMQ (eventos de estado), MQTT (lecturas de sensores) | `infra` |
| Base de datos | PostgreSQL (JSONB para lecturas y auditoría) | `infra` |
| Sensores | ESP32 con sensores de temperatura y humedad, y simulador de lecturas | `hardware` |
| Nube | AWS: Amplify Hosting (frontend), EC2 con Docker Compose, RDS, S3, SES | `infra` |

Decisiones de arquitectura en [`docs/adr`](docs/adr) y contrato de eventos en [`docs/eventos.md`](docs/eventos.md).

Investigación de plataformas similares en [`docs/diseno/72-plataformas-similares.md`](docs/diseno/72-plataformas-similares.md).

## Estructura

```
apps/simap-core            Spring Boot, hexagonal por módulos
apps/simap-notifications   NestJS, hexagonal
apps/web                   frontend en Angular
hardware                   código del ESP32 y simulador de lecturas
infra                      docker-compose y configuración de AWS
docs                       ADRs, contrato de eventos, diseño, casos de prueba, uso de IA
.github                    plantillas, CODEOWNERS y workflows de CI
```

## Equipo

| Integrante | GitHub | Rol |
| --- | --- | --- |
| Dylan Suárez | [@DylanSrz](https://github.com/DylanSrz) | Scrum Master · infraestructura en AWS, CI/CD, `simap-notifications`, automatizaciones y documentación |
| Mateo | [@tsuhikuriislife-lab](https://github.com/tsuhikuriislife-lab) | Product Owner · mantenimientos, informe de cierre del técnico e implementación de IA |
| Valentina Atencio | [@Va-cod](https://github.com/Va-cod) | Modelo de datos, sensores con MQTT, semáforo de salud |
| Jesús Lucena | [@JesusLucena-png](https://github.com/JesusLucena-png) | Diseño, frontend, reporte rápido con QR y voz |
| Juan Pablo Cañas | [@JPCanas-dev](https://github.com/JPCanas-dev) | Usuarios, roles y permisos, banco de documentos |

## Cómo contribuir

Lee [`CONTRIBUTING.md`](CONTRIBUTING.md): GitFlow, nombres de ramas, commits y reglas de Pull Request. El uso de IA se registra en [`docs/AI_USAGE.md`](docs/AI_USAGE.md).

## Cómo ejecutarlo

Pendiente: se completa cuando esté el `docker-compose.yml` de `infra` (Sprint 1).
