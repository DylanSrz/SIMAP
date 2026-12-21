# Registro de uso de IA

El enunciado del proyecto exige usar IA en el desarrollo de forma responsable y documentada. Cada uso relevante se registra aquí (también se marca en la plantilla de PR).

| Fecha | Integrante | Herramienta | Para qué | Qué se verificó a mano | PR o issue |
| --- | --- | --- | --- | --- | --- |
| 2026-12-10 | Dylan | Claude | Plan del proyecto, propuesta del producto y estructura inicial del repositorio | Revisión del equipo en las reuniones del 9 y 10 de diciembre | — |
| 2026-12-15 | Mateo | Antigravity | Redacción de ADRs `0003`–`0005` sobre arquitectura de 6 microservicios, actualización de documentación del repo y ampliación del borrador en Notion | Revisión de microservicios y tecnologías acordadas en reunión de equipo del 15 de diciembre | — |
| 2026-12-16 | Dylan | Claude | Revisión de Slack, notas de IA de la reunión del 12 de diciembre, Notion y repo; sincronización de `CLAUDE.md`, `README.md`, `CODEOWNERS`, READMEs y ADR 0006 | Pendiente de revisión del equipo en el PR | — |
| 2026-12-16 | Dylan | Claude | ADR 0007 y ajustes por el descarte del auditor MQTT y de las órdenes predictivas | Respuestas de Valentina en Slack; pendiente de revisión del equipo | — |
| 2026-12-17 | Juan Cañas | Codex | Implementación del esqueleto Maven de `simap-core` y del módulo hexagonal de referencia, configuración de perfiles y pruebas de arquitectura, documentación de dependencias y corrección de las observaciones del PR | Se verificó manualmente el arranque de Spring Boot, el estado de salud en Actuator, el acceso a Swagger en `dev` y la consulta del requisito de manual. Se revisó la separación de capas y se ejecutó `clean verify` con 19 pruebas satisfactorias | [PR #92](https://github.com/DylanSrz/SIMAP/pull/92) |
| 2026-12-18 | Dylan | Claude (Claude Code) | Guía paso a paso del entorno local: `docker-compose.yml` con healthchecks y volúmenes, configuración de Mosquitto, `.env.example` y `infra/README.md`. El código lo escribí yo | Arranque desde cero con `down -v` y `up --wait`, persistencia de datos, publicar/suscribir en MQTT, consola de RabbitMQ y fallo controlado sin `.env` | #21 |
| 2026-12-21 | Mateo | Antigravity | Implementación del esqueleto hexagonal de `apps/simap-ai` (Python, FastAPI, adaptador QVAC compatible con OpenAI, `Dockerfile`, pruebas `pytest` + verificación de capas con AST) e integración en `infra/docker-compose.yml` | Se verificó localmente `ruff check .`, `pytest` (29 pruebas en verde), construcción y arranque `healthy` del contenedor `simap-ai` en Docker Compose y respuesta de `/health` y `/docs` | #49 |
