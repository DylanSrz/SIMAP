# SIMAP — contexto para asistentes de IA

Este archivo es la fuente de contexto para cualquier asistente de IA que trabaje en el repositorio (Claude Code lo lee automáticamente). Si una decisión cambia, se actualiza aquí en el mismo PR.

## Qué es SIMAP

Sistema Inteligente de Mantenimiento y Análisis Predictivo. Aplicación web responsive para que plantas industriales pequeñas y medianas planifiquen, reporten y ejecuten el mantenimiento preventivo y correctivo de su maquinaria eléctrica, apoyado en el monitoreo de su condición (análisis predictivo: semáforo de salud y alertas). En el MVP el alcance son los **motores eléctricos** (los generadores y transformadores quedan como funcionalidad futura; el modelo de datos ya los admite): inventario a partir de los datos de su placa, clasificación por área de la planta, historial de fallas e intervenciones y monitoreo de temperatura y humedad con ESP32 (ver la página "Definición inicial del proyecto" en Notion). Es el proyecto integrador de la Ruta Avanzada de Riwi (Barranquilla), hecho por 5 personas en 4 sprints de una semana.

Flujo que debe funcionar de punta a punta en la demo:

1. El operador escanea el QR de una máquina y graba una nota de voz describiendo la falla.
2. La IA transcribe y arma un reporte estructurado; el operador lo confirma.
3. El supervisor revisa el reporte, crea la orden correctiva y asigna un técnico.
4. El técnico escanea el mismo QR, ve historial, semáforo y manuales; el asistente le indica la página del manual.
5. El técnico cierra la orden con actividades, repuestos, servicios externos y adjuntos (puede dictarlo).
6. El supervisor aprueba; la máquina vuelve a verde; cada cambio de estado llega por correo.

## Estado actual

- Repositorio con estructura, documentación, plantillas y ADRs 0001 a 0006. Todavía no hay código de aplicación.
- Sprint 1 empezó el 14 de diciembre de 2026. Las épicas, historias e issues se cargan en el tablero el 16 de diciembre.
- Identidad visual lista (Figma, sección "Identidad visual y diseño de interfaz (UI)").
- CI en GitHub Actions (`.github/workflows/ci.yml`): verifica solo los servicios que cambian y exige el check `ci-ok` para fusionar. El repositorio usa hashes SHA-256, así que no se usa `actions/checkout`. Contrato por stack en `CONTRIBUTING.md`.

## Equipo

| Persona | GitHub | Rol | Responsabilidad |
| --- | --- | --- | --- |
| Dylan Suárez | @DylanSrz | Scrum Master y developer | Infraestructura en AWS, CI/CD, `simap-notifications`, automatizaciones y documentación |
| Mateo | @tsuhikuriislife-lab | Product Owner y developer | Mantenimientos, informe de cierre del técnico e implementación de IA |
| Valentina | @Va-cod | Developer | Modelo de datos, sensores con MQTT, semáforo de salud |
| Jesús Lucena | @JesusLucena-png | Developer | Diseño, frontend, reporte rápido con QR y voz |
| Juan Cañas | @JPCanas-dev | Developer | Usuarios, roles y permisos, banco de documentos |

Responsabilidades acordadas el 15 de diciembre (tabla de Notion). Los dueños de los microservicios nuevos están en la tabla de arquitectura (confirmados el 16 de diciembre).

## Arquitectura

Arquitectura de **microservicios desacoplados** (5 microservicios) manteniendo arquitectura hexagonal dentro de cada servicio (ver ADRs 0003, 0004 y 0005).

### Microservicios

| # | Microservicio | Tecnología | Responsabilidad | Carpeta | Dueño |
| --- | --- | --- | --- | --- | --- |
| 1 | Backend core | Spring Boot 3, Java 21 | Dominio principal de negocio (usuarios, áreas, máquinas, documentos, mantenimientos, reportes/QR, semáforo) | `apps/simap-core` | Mateo, Valentina, Juan |
| 2 | Notificaciones | NestJS, TypeScript | Plantillas, envío de correos (Amazon SES) y reintentos | `apps/simap-notifications` | Dylan |
| 3 | Receptor de eventos | NestJS + TypeScript sobre RabbitMQ | Recepción, validación, enrutamiento, idempotencia y manejo de DLQ sobre `simap.events` | `apps/simap-events` (propuesta) | Dylan |
| 4 | Servicio de IA | Python + QVAC (API compatible con OpenAI) | Transcripción/estructuración de voz y asistente técnico sobre índices de manuales | `apps/simap-ai` (propuesta) | Mateo |
| 5 | Auditor de IA | Python + Promptfoo + Langfuse | Evaluación/pruebas de prompts y red teaming (Promptfoo); trazabilidad, tokens, latencia y auditoría en ejecución (Langfuse) | `apps/simap-ai-audit` (propuesta) | Mateo |

El auditor de señales MQTT propuesto en el ADR 0005 se descartó el 16 de diciembre (ADR 0007): `simap-core` se suscribe a Mosquitto con Spring Integration MQTT y guarda las lecturas; las lecturas no pasan por RabbitMQ.

### Componentes de soporte e infraestructura

| Componente | Tecnología | Carpeta |
| --- | --- | --- |
| Frontend | Angular + TypeScript + Tailwind CSS, desplegado en AWS Amplify Hosting (ADR 0006) | `apps/web` |
| Bus de eventos | RabbitMQ, exchange `simap.events` (topic) | ver `docs/eventos.md` |
| Telemetría de sensores | ESP32 con sensores de temperatura y humedad; broker Mosquitto; tópico `simap/maquinas/<codigo>/lecturas` | `hardware` |
| Base de datos | PostgreSQL (JSONB para campos variables y auditoría) | `infra` |
| Archivos | S3 (PDF, facturas, notas de voz) | — |
| Correo | Amazon SES | — |
| Nube | AWS: Amplify Hosting (frontend), EC2 con Docker Compose (microservicios, RabbitMQ, Mosquitto), una segunda EC2 solo para QVAC, RDS, S3, SES | `infra` |

Decisiones registradas en `docs/adr/`:
- `0001`: hexagonal con dos servicios (reemplazada por `0003` en topología; se conserva hexagonal por servicio).
- `0002`: solo PostgreSQL.
- `0003`: arquitectura de microservicios desacoplados (6 servicios).
- `0004`: servicio de IA con QVAC y servicio auditor de IA con Promptfoo y Langfuse.
- `0005`: receptor de eventos con RabbitMQ y servicio auditor de señales MQTT (el auditor se descartó en la `0007`).
- `0006`: frontend en Angular y despliegue en AWS (Amplify Hosting para el frontend, EC2 para los servicios).
- `0007`: se descartan el auditor de señales MQTT y las órdenes predictivas.
- `0008`: BCrypt para el administrador semilla con `spring-security-crypto`. [ADR 0008](docs/adr/0008-bcrypt-administrador-semilla.md).
- `0009`: TypeORM para la persistencia de `simap-notifications`. [ADR 0009](docs/adr/0009-typeorm-simap-notifications.md).
- `0010`: emisión y validación de JWT HS256 en simap-core. [ADR 0010](docs/adr/0010-jwt-simap-core.md).
- `0011`: login y autorización HTTP por códigos de permiso con `spring-boot-starter-oauth2-resource-server`. [ADR 0011](docs/adr/0011-login-y-autorizacion-http.md).
- `0012`: vigencia del JWT en lecturas SSE y consumo mediante Bearer y `fetch`. [ADR 0012](docs/adr/0012-vigencia-jwt-sse.md).

### Reglas de arquitectura hexagonal (obligatorias)

Cada módulo de `simap-core` y los demás microservicios con lógica de dominio siguen esta estructura:

```
<modulo>/
  domain/          entidades, value objects y reglas de negocio. Sin Spring, sin JPA, sin NestJS
  application/     casos de uso y puertos (interfaces de entrada y salida)
  infrastructure/  adaptadores: controladores REST, repositorios JPA, MQTT, RabbitMQ, QVAC, S3
```

- Las dependencias apuntan hacia adentro: `infrastructure` → `application` → `domain`. El dominio nunca importa nada de afuera.
- En `simap-core`, la configuración técnica para varios módulos vive en `com.simap.core.infrastructure`. Las reglas y los puertos de cada módulo conservan su ubicación en `domain` y `application`.
- Las entidades JPA viven en `infrastructure` y se mapean a entidades de dominio.
- Todo servicio externo (QVAC, correo, S3, MQTT, RabbitMQ, Langfuse) se usa a través de un puerto.
- `simap-core` no llama a `simap-notifications` por HTTP: los eventos pasan por RabbitMQ y el receptor de eventos.
- Módulos de `simap-core`: usuarios y roles, máquinas y componentes, documentos técnicos, mantenimientos, reportes y QR, lecturas y semáforo. Las capacidades de IA, auditoría de IA y recepción de eventos RabbitMQ viven en sus propios microservicios.

### Inicialización del administrador semilla

Flyway prepara el esquema y siembra los catálogos, permisos y roles. Después de las migraciones, un `ApplicationRunner` ejecuta el caso de uso en todos los perfiles. Si hace falta crear un administrador, JDBC bloquea el rol `ADMINISTRADOR` por nombre, vuelve a comprobar su existencia dentro de la transacción y guarda el hash generado por el adaptador BCrypt. El bloqueo coordina las inicializaciones que usan el mismo protocolo. [Administrador semilla en el README](apps/simap-core/README.md#administrador-semilla).

## Alcance del MVP

| Prioridad | Funcionalidad |
| --- | --- |
| Must | Gestión de mantenimientos preventivos y correctivos (aprobación e historial). No hay órdenes predictivas: el monitoreo y el semáforo alertan y el supervisor decide |
| Must | Usuarios, roles configurables (catálogo fijo de permisos) y permisos |
| Must | Inventario de motores: áreas de la planta definidas por el administrador (plantas, bodegas, salones; sin mapa visual), motores con datos de placa y componentes |
| Must | Banco de documentos técnicos con índice (tema → página) |
| Must | Reporte de anomalías |
| Must | Notificaciones por correo |
| Should | Reporte rápido con QR y voz (el QR abre una pantalla distinta según el rol) |
| Should | Informe de cierre del técnico (repuestos, servicios externos, adjuntos; dictable) |
| Should | Asistente IA del técnico basado en el índice de los manuales |
| Should | Semáforo de salud y alertas predictivas |
| Should | Lecturas de temperatura y humedad por MQTT (ESP32 y simulador), con visualización en tiempo real |
| Could | Memoria de la planta, ESP32 en vivo, plan preventivo desde el manual, costo estimado de parada |
| Won't | App nativa, WhatsApp, modo sin conexión, Redis, Grafana, MongoDB, multiempresa, costos y presupuestos |

No agregues tecnologías de la lista Won't ni dependencias nuevas sin que el equipo lo apruebe en un ADR.

## Reglas de negocio

1. No hay registro público: el administrador se crea con datos semilla; él crea los usuarios, que activan su cuenta con un enlace de un solo uso enviado por correo. Nunca se envía la contraseña en texto plano.
2. Los permisos son un catálogo fijo. Quien tenga `ROL_GESTIONAR` puede crear roles. El rol de sistema Administrador es inmutable. Las plantillas de supervisor de mantenimiento, técnico de mantenimiento y operador se pueden editar cuando carecen de usuarios asociados. Los roles personalizados se pueden editar con usuarios asociados. Cualquier asociación impide el borrado del rol. Siempre debe quedar al menos un usuario activo asociado a un rol activo con `ROL_GESTIONAR`.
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

Modelo relacional en **3FN** sobre PostgreSQL (**39 tablas** en 3 esquemas). Documentación, diagramas ER, justificación de relaciones y DDL de referencia en `docs/datos/modelo-datos.md`, `docs/datos/schema.sql` (`simap-core`) y `docs/datos/schema-notifications.sql` (`simap-notifications`).

- **Esquema `public` (`simap-core`, 37 tablas):**
  - *Seguridad y configuración:* `rol`, `permiso`, `rol_permiso`, `usuario`, `token_activacion`, `parametro_sistema`.
  - *Catálogos de activos y clasificación del motor:* `area` (jerárquica), `tipo_maquina` (en el MVP solo `MOTOR_ELECTRICO`, extensible a generadores y transformadores), `clase_aislamiento` (IEC 60085 con `temp_max_devanado_c`), `principio_funcionamiento`, `construccion_rotor`, `sistema_control`.
  - *Inventario y documentos técnicos:* `maquina` (incluye `token_qr`, `area_id`, `tipo_maquina_id`, los 12 grupos de datos de placa, los 5 campos normalizados del motor —`tipo_alimentacion`, `fases`, `principio_funcionamiento_id`, `construccion_rotor_id`, `sistema_control_id`—, umbrales calibrables y `especificaciones_extra` JSONB), `componente`, `documento_tecnico`, `maquina_documento` (N:M), `documento_indice`.
  - *Catálogos operativos:* `tipo_falla`, `causa_falla`, `sintoma`, `catalogo_actividad`, `catalogo_repuesto` (sin costos ni stock).
  - *Control de IA:* `ai_cuota_usuario`, `ai_usage`.
  - *Mantenimiento, anomalías y memoria de planta:* `orden_mantenimiento` (solo `PREVENTIVA` y `CORRECTIVA`), `orden_actividad`, `orden_repuesto`, `orden_servicio_externo`, `orden_historial`, `reporte_anomalia` (borrador IA aislado hasta confirmación humana), `reporte_anomalia_sintoma` (N:M), `adjunto` (audio máx. 60 s), `leccion_aprendida`.
  - *Telemetría IoT, semáforo y alertas:* `dispositivo_iot` (identificado por `identificador_dispositivo` en payload MQTT; el tópico se deriva de `maquina.codigo_interno`), `lectura_sensor` (JSONB `extra`, idempotencia por `dispositivo_iot_id` + `registrado_en`), `puntaje_salud`, `alerta_predictiva`.
- **Esquema `auditoria` (`simap-core`, solo inserciones):** `auditoria.registro_auditoria` (detalle en JSONB, índice por entidad y fecha; ADR 0002).
- **Esquema `notificaciones` (`simap-notifications`, misma instancia PostgreSQL con esquema y migraciones propias):** `notificaciones.notificacion` (desacoplada vía RabbitMQ, idempotencia por `event_id` + `destinatario_email`).

**Criterio aplicado de Enums frente a Catálogos (ver detalle completo en `docs/datos/modelo-datos.md` §3):**
- **Enums (25, `enum` en dominio + `VARCHAR` con `CHECK` en PostgreSQL):** valores cortos y cerrados que gobiernan máquinas de estados, reglas de negocio o estándares cerrados (estados, prioridades, severidades, escalas IEC, colores del semáforo, tipos de orden).
- **Tablas de catálogo (12):** clasificaciones extensibles, administrables o con metadatos técnicos propios (`permiso`, `area`, `tipo_maquina`, `clase_aislamiento`, `principio_funcionamiento`, `construccion_rotor`, `sistema_control`, `tipo_falla`, `causa_falla`, `sintoma`, `catalogo_actividad`, `catalogo_repuesto`).

## IA en el producto

- La inferencia vive en el **microservicio de IA con QVAC** (ver ADR 0004), desacoplado de `simap-core`.
- Uso principal: convertir la nota de voz del operador en un reporte estructurado (JSON validado con esquema). El navegador captura con `noiseSuppression` activado.
- El informe de cierre del técnico reutiliza el mismo flujo de voz.
- El asistente del técnico envía al modelo solo la pregunta, datos de la máquina y los índices de sus manuales; responde con documento y página. Nunca se envía un PDF completo.
- El **servicio auditor de IA** valida calidad y regresiones con **Promptfoo** y registra trazas, tokens, modelo, latencia y usuario con **Langfuse** (complementando el registro de consumo en `ai_usage`). Timeout y respuesta de respaldo si la inferencia falla.
- El semáforo no usa IA: es un cálculo determinista.
- QVAC corre los modelos en la propia infraestructura y expone una API compatible con OpenAI; usa **Whisper Small Q8** (voz) y **Qwen3 1.7B Q4** (LLM) en una instancia `m7i-flex.large` propia. Mediciones y límites en `infra/README.md`, sección "QVAC en AWS".

## Convenciones de trabajo

- GitFlow: `main` (desplegado), `develop` (integración, rama por defecto), `feature/<issue>-<descripcion>`, `release/x.y`, `hotfix/...`. `main` y `develop` están protegidas.
- Commits: Conventional Commits con ámbito y número de issue, en español. Ejemplo: `feat(core): genera orden preventiva al cumplir intervalo #12`. Ámbitos: `core`, `notif`, `eventos`, `ia`, `web`, `hw`, `infra`, `docs`.
- Pull Requests: el autor pide revisión y fusiona cuando otra persona aprueba; nadie aprueba su propio PR.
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

- 11 de diciembre de 2026: propuesta del producto (enviada).
- Sprints semanales continuos, también en el receso: Sprint 1 del 14 al 20 de diciembre, Sprint 2 del 21 al 27, Sprint 3 del 28 de diciembre al 3 de enero y Sprint 4 del 4 al 10 de enero.
- Domingo 10 de enero de 2027: entrega del proyecto.
- 11 al 15 de enero de 2027: sustentaciones. Último commit al menos 2 horas antes del inicio.
- Entregables: documento técnico (español e inglés), mockups, pitch comercial (inglés, 10 min) y técnico (español, 20 min).

## Por decidir

- Acordar la duración definitiva del JWT y decidir si habrá renovación. El valor inicial es de 15 minutos por defecto, configurable de 1 a 15 minutos.
- Validar el consumo SSE con frontend.
- Coordinar con la HU #32 la propuesta de búsqueda indexada de correos, condicionada al saneamiento de colisiones y a la unicidad canónica. La HU #31 conserva el recorrido actual.
- Acordar CORS y la limitación de intentos de login en los issues [#111](https://github.com/DylanSrz/SIMAP/issues/111) y [#112](https://github.com/DylanSrz/SIMAP/issues/112).
- Carpeta definitiva de cada servicio nuevo en `apps/` (propuestas en la tabla de arquitectura).
- Idioma de los identificadores del código (el modelo de datos está en español).

## Registro de decisiones del equipo

| Fecha | Decisión | Dónde |
| --- | --- | --- |
| 9 dic | Nombre SIMAP, web responsive, NestJS para notificaciones con RabbitMQ | Acta en Notion |
| 10 dic | QR y voz como uso principal de la IA; roles configurables; costos fuera del sistema; solo PostgreSQL | Acta en Notion, ADR 0002 |
| 11 dic | Solo el rol Administrador es fijo; los demás los define el administrador (tipo IAM) | Hilo de Slack #todo-simap |
| 12 dic | Angular con TypeScript; AWS Amplify; sprints semanales hasta el 10 de enero; correo del proyecto para AWS; áreas como CRUD sin mapa; PR lo fusiona su autor tras la aprobación | Notas de IA de la reunión, ADR 0006 |
| 14 dic | Propuesta de enums frente a catálogos para el modelo de datos | Slack #todo-simap |
| 15 dic | Arquitectura de 6 microservicios; IA con QVAC; auditoría de IA con Promptfoo y Langfuse; receptor de eventos y auditor MQTT; nueva tabla de responsabilidades; identidad visual en Figma | ADRs 0003 a 0005, Notion, Slack |
| 16 dic | Se descarta el auditor de señales MQTT (quedan 5 microservicios); MQTT no publica eventos en RabbitMQ; solo órdenes preventivas y correctivas | Hilo de Slack #todo-simap, ADR 0007 |
| 16 dic | Alcance del MVP: solo motores eléctricos, con modelo de datos genérico (`maquina` + `tipo_maquina`) para sumar generadores y transformadores en el futuro. Confirmado por el PO | Hilo de Slack #todo-simap |
| 16 dic | Dueños: receptor de eventos, Dylan; servicio de IA y auditor de IA, Mateo. Lenguajes: receptor de eventos en NestJS; servicio de IA y auditor de IA en Python | Hilo de Slack #todo-simap |
| 17 dic | Modelo de datos relacional en 3FN (39 tablas en 3 esquemas: `public`, `auditoria` y `notificaciones`), criterio de 25 enums frente a 12 catálogos y DDL separado para `simap-core` y `simap-notifications` | `docs/datos/modelo-datos.md`, PR #91, Notion |
| 26 dic | Crear el administrador semilla durante el arranque de `simap-core`, después de Flyway. | [Decisión en la PR #99](https://github.com/DylanSrz/SIMAP/pull/99#issuecomment-8095432373) · [Issue #100](https://github.com/DylanSrz/SIMAP/issues/100) · [PR #103](https://github.com/DylanSrz/SIMAP/pull/103) |
| 29 dic | Aceptar para el MVP la política de contraseñas del administrador semilla. | [Revisión de la PR #103](https://github.com/DylanSrz/SIMAP/pull/103#pullrequestreview-6545335666) · [Reglas en el README](apps/simap-core/README.md#administrador-semilla) |
| 29 dic | QVAC corre en una segunda instancia `m7i-flex.large`, separada de los demás servicios, con Whisper Small Q8 y Qwen3 1.7B Q4. Si falla, el operador escribe el reporte (regla 10) | `infra/README.md`, issue #50, Notion |
| 31 dic | Archivos en S3 con URLs firmadas (tope de 10 minutos) y bucket de desarrollo en AWS en vez de MinIO | `infra/README.md`, issue #26 |
| 31 dic 2026 | Ratificar los ADR 0010, 0011 y 0012 de la HU #31, incluida la incorporación de `spring-boot-starter-oauth2-resource-server`. | [Revisión de Dylan en el PR #110](https://github.com/DylanSrz/SIMAP/pull/110#pullrequestreview-6577447344) |
