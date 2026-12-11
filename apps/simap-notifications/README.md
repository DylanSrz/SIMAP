# simap-notifications

Microservicio en NestJS que consume los eventos de RabbitMQ descritos en [`docs/eventos.md`](../../docs/eventos.md) y envía los correos (Amazon SES), con reintentos y cola de mensajes fallidos.

Arquitectura hexagonal: el consumidor de RabbitMQ es el adaptador de entrada; `EmailSenderPort` y `TemplateRendererPort` son puertos de salida.

Responsable: Dylan.
