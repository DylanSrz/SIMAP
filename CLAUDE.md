# SIMAP — contexto para asistentes de IA

Este archivo es la fuente de contexto para cualquier asistente de IA que trabaje en el repositorio (Claude Code lo lee automáticamente). Si una decisión cambia, se actualiza aquí en el mismo PR.

## Qué es SIMAP

Sistema Inteligente de Mantenimiento y Análisis Predictivo. Aplicación web responsive para que plantas industriales pequeñas y medianas planifiquen, reporten y ejecuten el mantenimiento preventivo, correctivo y predictivo de su maquinaria. Es el proyecto integrador de la Ruta Avanzada de Riwi (Barranquilla), hecho por 5 personas en 3 sprints de una semana.

Flujo que debe funcionar de punta a punta en la demo:

1. El operador escanea el QR de una máquina y graba una nota de voz describiendo la falla.
2. La IA transcribe y arma un reporte estructurado; el operador lo confirma.
3. El supervisor revisa el reporte, crea la orden correctiva y asigna un técnico.
4. El técnico escanea el mismo QR, ve historial, semáforo y manuales; el asistente le indica la página del manual.
5. El técnico cierra la orden con actividades, repuestos, servicios externos y adjuntos (puede dictarlo).
6. El supervisor aprueba; la máquina vuelve a verde; cada cambio de estado llega por correo.

## Estado actual

- Repositorio con estructura, documentación y plantillas. Todavía no hay código de aplicación.
- Sprint 1 empieza el 14 de diciembre de 2026 (fechas por confirmar con Riwi).

## Equipo

| Persona | GitHub | Rol | Responsabilidad |
| --- | --- | --- | --- |
| Dylan | @DylanSrz | Scrum Master y developer | AWS, CI/CD, `simap-notifications`, automatizaciones |
| Mateo | @tsuhikuriislife-lab | Product Owner y developer | Mantenimientos e informe de cierre |
| Valentina | @Va-cod | Developer | Sensores, semáforo, alertas predictivas, asistente IA |
| Juan | @JPCanas-dev | Developer | Diseño, frontend, reporte con QR y voz |
| Jesús Lucena | @JesusLucena-png | Developer | Modelo de datos, usuarios, roles y permisos, documentos |

## Arquitectura

Arquitectura de **microservicios desacoplados** (6 microservicios) manteniendo arquitectura hexagonal dentro de cada servicio (ver ADRs 0003, 0004 y 0005).

### Microservicios

| # | Microservicio | Tecnología | Responsabilidad | Carpeta |
| --- | --- | --- | --- | --- |
| 1 | Backend core | Spring Boot 3, Java 21 | Dominio principal de negocio (usuarios, máquinas, documentos, mantenimientos, reportes/QR, semáforo) | `apps/simap-core` |
| 2 | Notificaciones | NestJS, TypeScript | Plantillas, envío de correos (Amazon SES) y reintentos | `apps/simap-notifications` |
| 3 | Receptor de eventos | RabbitMQ (consumidor/despachador dedicado) | Recepción, validación, enrutamiento, idempotencia y manejo de DLQ sobre `simap.events` | `apps/` (por crear) |
| 4 | Servicio de IA | QVAC | Transcripción/estructuración de voz y asistente técnico sobre índices de manuales | `apps/` (por crear) |
| 5 | Auditor de IA | Promptfoo + Langfuse | Evaluación/pruebas de prompts y red teaming (Promptfoo); trazabilidad, tokens, latencia y auditoría en ejecución (Langfuse) | `apps/` (por crear) |
| 6 | Auditor de señales MQTT | Servicio dedicado sobre broker MQTT | Suscripción, validación, detección de anomalías y auditoría de señales IoT (ESP32 y simulador) | `apps/` (por crear) |

### Componentes de soporte e infraestructura

| Componente | Tecnología | Carpeta |
| --- | --- | --- |
| Frontend | SPA responsive (framework por decidir) | `apps/web` |
| Bus de eventos | RabbitMQ, exchange `simap.events` (topic) | ver `docs/eventos.md` |
| Telemetría de sensores | MQTT, tópico `simap/maquinas/<codigo>/lecturas` | `hardware` |
| Base de datos | PostgreSQL (JSONB para campos variables y auditoría) | `infra` |
| Archivos | S3 (PDF, facturas, notas de voz) | — |
| Correo | Amazon SES | — |
| Nube | AWS: EC2 con Docker Compose, RDS, S3, SES | `infra` |

Decisiones registradas en `docs/adr/`:
- `0001`: hexagonal con dos servicios (reemplazada por `0003` en topología; se conserva hexagonal por servicio).
- `0002`: solo PostgreSQL.
- `0003`: arquitectura de microservicios desacoplados (6 servicios).
- `0004`: servicio de IA con QVAC y servicio auditor de IA con Promptfoo y Langfuse.
- `0005`: receptor de eventos con RabbitMQ y servicio auditor de señales MQTT.

### Reglas de arquitectura hexagonal (obligatorias)

Cada módulo de `simap-core` y los demás microservicios con lógica de dominio siguen esta estructura:

```
<modulo>/
  domain/          entidades, value objects y reglas de negocio. Sin Spring, sin JPA, sin NestJS
  application/     casos de uso y puertos (interfaces de entrada y salida)
  infrastructure/  adaptadores: controladores REST, repositorios JPA, MQTT, RabbitMQ, QVAC, S3
```

- Las dependencias apuntan hacia adentro: `infrastructure` → `application` → `domain`. El dominio nunca importa nada de afuera.
- Las entidades JPA viven en `infrastructure` y se mapean a entidades de dominio.
- Todo servicio externo (QVAC, correo, S3, MQTT, RabbitMQ, Langfuse) se usa a través de un puerto.
- `simap-core` no llama a `simap-notifications` por HTTP: los eventos pasan por RabbitMQ y el receptor de eventos.
- Módulos de `simap-core`: usuarios y roles, máquinas y componentes, documentos técnicos, mantenimientos, reportes y QR, lecturas y semáforo. Las capacidades de IA, auditoría de IA, recepción de eventos RabbitMQ y auditoría de señales MQTT viven en sus propios microservicios.

## Alcance del MVP

| Prioridad | Funcionalidad |
| --- | --- |
| Must | Gestión de mantenimientos (preventivo, correctivo, predictivo; aprobación; historial) |
| Must | Usuarios, roles configurables (catálogo fijo de permisos) y permisos |
| Must | Banco de documentos técnicos con índice (tema → página) |
| Must | Reporte de anomalías |
| Must | Notificaciones por correo |
| Should | Reporte rápido con QR y voz (el QR abre una pantalla distinta según el rol) |
| Should | Informe de cierre del técnico (repuestos, servicios externos, adjuntos; dictable) |
| Should | Asistente IA del técnico basado en el índice de los manuales |
| Should | Semáforo de salud y alertas predictivas |
| Should | Lecturas por MQTT con simulador |
| Could | Memoria de la planta, ESP32 en vivo, plan preventivo desde el manual, costo estimado de parada |
| Won't | App nativa, WhatsApp, modo sin conexión, Redis, Grafana, MongoDB, multiempresa, costos y presupuestos |

No agregues tecnologías de la lista Won't ni dependencias nuevas sin que el equipo lo apruebe en un ADR.

## Reglas de negocio

1. No hay registro público: el administrador se crea con datos semilla; él crea los usuarios, que activan su cuenta con un enlace de un solo uso enviado por correo. Nunca se envía la contraseña en texto plano.
2. Los permisos son un catálogo fijo; los roles los crea el administrador. Vienen 4 por defecto: administrador, supervisor de mantenimiento, técnico de mantenimiento, operador. Siempre debe quedar al menos un usuario activo con permiso para administrar roles.
3. Una máquina no queda activa sin al menos un manual técnico.
4. Una máquina tiene componentes; cada componente tiene su intervalo preventivo en días o en horas de uso.
5. Al cumplirse el intervalo se genera la orden preventiva. Programar y asignar es del supervisor: la IA nunca programa mantenimientos.
6. Estados de la orden: Programada → Asignada → En ejecución → Finalizada → Aprobada, o Rechazada (vuelve a En ejecución con motivo obligatorio).
7. No se finaliza una orden sin actividades completas, tiempo real y repuestos y servicios externos registrados (o "ninguno"); una correctiva exige la causa de la falla. Los adjuntos son opcionales.
8. Con una correctiva en ejecución, la máquina queda "En mantenimiento".
9. Cada usuario tiene un límite de consultas y de tokens hacia la IA por ventana de tiempo.
10. El QR identifica la máquina y exige sesión iniciada. Operador: reportar. Técnico y supervisor: ficha de la máquina. Nota de voz de máximo 60 s; el reporte de la IA es borrador hasta que el operador lo confirma; también puede escribir.
11. Semáforo: 100 − hasta 40 por horas desde el último mantenimiento frente al intervalo − 10 por anomalía abierta en 30 días (máx. 30) − hasta 30 por lecturas fuera de rango o con tendencia al umbral. Verde 70–100, amarillo 40–69, rojo < 40. Pesos iniciales, calibrables.
12. Nada de lo que propone la IA tiene efecto hasta que una persona lo confirma o aprueba.

Cada regla debe tener pruebas unitarias del dominio (JUnit 5 + Mockito en Java, Jest en NestJS), sin base de datos.

## Modelo de datos (resumen)

Tablas del core: `usuario`, `rol`, `permiso`, `rol_permiso`, `area`, `maquina` (incluye `token_qr`), `componente`, `documento_tecnico`, `documento_indice`, `orden_mantenimiento`, `orden_actividad`, `orden_repuesto`, `orden_servicio_externo`, `adjunto`, `orden_historial`, `reporte_anomalia`, `lectura_sensor` (JSONB `extra`), `alerta_predictiva`, `puntaje_salud`, `leccion_aprendida`, `ai_usage`, `auditoria` (esquema propio, solo inserciones). En `simap-notifications`: `notificacion`. Modelo en 3FN.

## IA en el producto

- La inferencia vive en el **microservicio de IA con QVAC** (ver ADR 0004), desacoplado de `simap-core`.
- Uso principal: convertir la nota de voz del operador en un reporte estructurado (JSON validado con esquema). El navegador captura con `noiseSuppression` activado.
- El informe de cierre del técnico reutiliza el mismo flujo de voz.
- El asistente del técnico envía al modelo solo la pregunta, datos de la máquina y los índices de sus manuales; responde con documento y página. Nunca se envía un PDF completo.
- El **servicio auditor de IA** valida calidad y regresiones con **Promptfoo** y registra trazas, tokens, modelo, latencia y usuario con **Langfuse** (complementando el registro de consumo en `ai_usage`). Timeout y respuesta de respaldo si la inferencia falla.
- El semáforo no usa IA: es un cálculo determinista.

## Convenciones de trabajo

- GitFlow: `main` (desplegado), `develop` (integración, rama por defecto), `feature/<issue>-<descripcion>`, `release/x.y`, `hotfix/...`. `main` y `develop` están protegidas.
- Commits: Conventional Commits con ámbito y número de issue, en español. Ejemplo: `feat(core): genera orden preventiva al cumplir intervalo #12`. Ámbitos: `core`, `notif`, `web`, `hw`, `infra`, `docs`.
- Un PR por historia o tarea, con `Closes #<issue>` y la plantilla completa (incluida la sección de uso de IA).
- Definición de hecho en `CONTRIBUTING.md`.
- Cada integrante hace sus propios commits: la evaluación revisa la contribución individual.
- Ningún secreto en el repositorio. Variables de entorno en `.env` (ignorado) y `.env.example` con valores de ejemplo.

## Cómo debe trabajar un asistente de IA en este repo

- Responde y documenta en español.
- Antes de programar, lee el issue y sus criterios de aceptación. Si no hay issue, propón uno.
- Trabaja en una rama `feature/...` desde `develop`. Nunca hagas push a `main` ni a `develop`.
- Cambios pequeños y revisables; empieza por el dominio y sus pruebas, luego casos de uso y al final adaptadores.
- Respeta las reglas de arquitectura hexagonal de arriba.
- No agregues dependencias ni servicios fuera de lo acordado sin preguntar.
- Si cambias el contrato de eventos o de la API, actualiza `docs/eventos.md` o la especificación OpenAPI en el mismo PR.
- Registra el uso relevante de IA en `docs/AI_USAGE.md`.
- La persona que hace el commit debe poder explicar cada línea: explica lo que generes.

## Fechas clave

- 11 de diciembre de 2026: propuesta del producto.
- Semana 1: planeación, mockups, esqueleto desplegado en AWS.
- Semana 2: MVP de punta a punta desplegado.
- Semana 3: documento técnico (español e inglés), pitch comercial (inglés, 10 min) y técnico (español, 20 min). Último commit al menos 2 horas antes de las sustentaciones.

## Por decidir

- Framework del frontend.
- Idioma de los identificadores del código (el modelo de datos está en español).
- Fechas exactas de los sprints.
- Cuenta de AWS del equipo.
