# ADR 0006: Frontend en Angular y despliegue en AWS

- Estado: aceptada
- Fecha: 2026-12-12
- Relacionada con: [ADR 0003](0003-arquitectura-microservicios.md)

## Contexto

Quedaban dos decisiones abiertas desde el plan inicial: el framework del frontend y cómo desplegar en AWS sin costo. En la reunión del 12 de diciembre se compararon React (más demanda en el mercado) y Angular, y se revisó qué ofrece AWS Amplify en el plan gratuito.

## Decisión

- **Frontend en Angular con TypeScript**, por su afinidad con el backend en Spring Boot que maneja la mayoría del equipo. Tailwind CSS para los estilos, con los colores del manual de identidad visual.
- **AWS Amplify Hosting** para publicar el frontend con despliegue desde Git.
- Los microservicios, RabbitMQ y el broker MQTT corren en **EC2 con Docker Compose**: Amplify Hosting sirve aplicaciones web y no ejecuta servicios de larga duración como Spring Boot o NestJS.
- RDS PostgreSQL, S3 y SES como en el plan original.
- La cuenta de AWS se crea con el correo del proyecto, no con uno personal.

## Consecuencias

- Las pantallas siguen el mismo lenguaje (TypeScript) que el servicio de notificaciones.
- La API debe exponerse por HTTPS para que el frontend en Amplify pueda llamarla.
- Hay dos lugares de despliegue (Amplify y EC2) que el pipeline de GitHub Actions debe cubrir.
