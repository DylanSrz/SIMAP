# infra

Despliegue local con Docker Compose y despliegue en AWS:

- EC2 con Docker Compose: `simap-core`, `simap-notifications`, RabbitMQ y el broker MQTT
- RDS PostgreSQL, S3 para PDF, facturas y notas de voz, SES para correo
- GitHub Actions despliega en cada merge a `main`

Responsable: Dylan.
