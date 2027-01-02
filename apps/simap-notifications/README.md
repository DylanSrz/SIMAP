# simap-notifications

Microservicio en NestJS que registra las notificaciones de SIMAP y las envía por correo, con arquitectura hexagonal (ver [ADR 0003](../../docs/adr/0003-arquitectura-microservicios.md) y [ADR 0009](../../docs/adr/0009-typeorm-simap-notifications.md)).

Responsable: Dylan.

## Estado

| Listo | Pendiente |
| --- | --- |
| Registro sin duplicados por evento y destinatario | Consumidor de la cola `simap.notifications` ([eventos](../../docs/eventos.md)) |
| Envío con resultado e intentos guardados | Adaptador de Amazon SES |
| Adaptador de correo por consola (desarrollo) | Plantillas HTML (`TemplateRendererPort`) |
| Migraciones propias y `/health` | Política de reintentos y paso a DLQ |

## Arquitectura hexagonal

```text
src/
  domain/          Notificacion, sus estados y reglas, en TypeScript puro
  application/     Casos de uso (RegistrarNotificacion, EnviarNotificacion) y puertos
  infrastructure/  Adaptadores: TypeORM, correo y HTTP
```

Las dependencias apuntan hacia adentro (`infrastructure` → `application` → `domain`). ESLint falla si `domain` o `application` importan una librería o una capa externa.

| Puerto | Adaptador |
| --- | --- |
| `NotificacionRepositoryPort` | `TypeOrmNotificacionRepository` |
| `EmailSenderPort` | `ConsoleEmailSender`, solo para desarrollo |

Estados: `PENDIENTE` → `ENVIADA` o `FALLIDA`. Una `FALLIDA` puede reintentarse o pasar a `DLQ`. `ENVIADA` y `DLQ` son finales.

## Ejecutar en local

Requisitos: Node 24 y el PostgreSQL de [`infra`](../../infra/README.md) encendido.

```bash
cd apps/simap-notifications
nvm use
npm ci
cp .env.example .env   # pon la clave de infra/.env en DATABASE_URL
npm run start:dev
curl localhost:3000/health
```

Con Docker, desde `infra/`: `docker compose up -d --build --wait simap-notifications`.

## Variables de entorno

| Variable | Para qué |
| --- | --- |
| `DATABASE_URL` | Conexión a PostgreSQL. Obligatoria |
| `PORT` | Puerto HTTP. Por defecto, 3000 |
| `NODE_ENV` | Con `production` el servicio no arranca hasta tener el adaptador de Amazon SES: el de consola escribe datos personales en los logs |

## Base de datos

El servicio es dueño del esquema `notificaciones`. Al arrancar lo crea si falta y aplica las migraciones pendientes. Para cambiar la tabla:

1. Crea una migración en `src/infrastructure/persistencia/migraciones/` y regístrala en `base-de-datos.ts`.
2. Actualiza `NotificacionOrmEntity` y [`schema-notifications.sql`](../../docs/datos/schema-notifications.sql).

No edites una migración que ya está en `develop`: agrega otra.

## Verificar

```bash
npm run lint
npm test        # necesita Docker: crea un PostgreSQL temporal
npm run build
```
