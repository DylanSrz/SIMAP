# infra

Despliegue local con Docker Compose y despliegue en AWS (ver [ADR 0003](../docs/adr/0003-arquitectura-microservicios.md) y [ADR 0006](../docs/adr/0006-frontend-angular-y-despliegue-aws.md)):

- AWS Amplify Hosting: frontend en Angular, desplegado desde `main`
- EC2 con Docker Compose: los microservicios (`simap-core`, `simap-notifications`, receptor de eventos RabbitMQ, servicio de IA con QVAC, auditor de IA con Promptfoo/Langfuse; el auditor de señales MQTT queda **(pospuesto)** fuera de scope), RabbitMQ y el broker MQTT (Mosquitto)
- RDS PostgreSQL, S3 para PDF, facturas y notas de voz, SES para correo
- GitHub Actions despliega en cada merge a `main`

Puntos a resolver en el Sprint 1:

- La API debe responder por HTTPS (por ejemplo, Caddy con Let's Encrypt o un balanceador con ACM): el navegador bloquea llamadas HTTP desde la página de Amplify, que es HTTPS.
- QVAC y Langfuse necesitan más CPU y RAM que el resto; hay que medirlos y elegir el tamaño de la instancia antes de desplegarlos.
- La cuenta de AWS usa el correo del proyecto. Las credenciales nunca van en el repositorio ni en Slack.

Responsable: Dylan.
