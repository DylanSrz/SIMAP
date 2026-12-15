# infra

Despliegue local con Docker Compose y despliegue en AWS (ver [ADR 0003](../docs/adr/0003-arquitectura-microservicios.md)):

- EC2 con Docker Compose: los 6 microservicios (`simap-core`, `simap-notifications`, receptor de eventos RabbitMQ, servicio de IA con QVAC, auditor de IA con Promptfoo/Langfuse y auditor de señales MQTT), junto con RabbitMQ y el broker MQTT
- RDS PostgreSQL, S3 para PDF, facturas y notas de voz, SES para correo
- GitHub Actions despliega en cada merge a `main`

Responsable: Dylan.
