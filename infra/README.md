# infra

Infraestructura de SIMAP: entorno local con Docker Compose y despliegue en AWS (ver [ADR 0003](../docs/adr/0003-arquitectura-microservicios.md) y [ADR 0006](../docs/adr/0006-frontend-angular-y-despliegue-aws.md)).

## Entorno local

Un solo comando levanta PostgreSQL, RabbitMQ, Mosquitto, `simap-ai` y `simap-notifications`, igual en todas las máquinas.

### Requisitos

- Docker Desktop con Docker Compose v2 (`docker compose version`).

### Primer uso

```bash
cd infra
cp .env.example .env   # ajusta las claves si quieres; .env no se sube al repo
docker compose up -d
docker compose ps      # espera a que todos digan (healthy)
```

### Servicios y puertos

| Servicio | Puerto en tu máquina | Desde otro contenedor | Para qué |
| --- | --- | --- | --- |
| PostgreSQL 16 | `localhost:5432` | `postgres:5432` | Base de datos |
| RabbitMQ (AMQP) | `localhost:5672` | `rabbitmq:5672` | Bus de eventos `simap.events` |
| RabbitMQ (consola) | http://localhost:15672 | — | Ver colas y mensajes |
| Mosquitto (MQTT) | `localhost:1883` | `mosquitto:1883` | Lecturas de sensores |
| Servicio de IA (`simap-ai`) | `localhost:8001` | `simap-ai:8001` | Inferencia IA sobre QVAC (`/health`, `/docs`) |
| Notificaciones (`simap-notifications`) | `localhost:3000` | `simap-notifications:3000` | Correos de eventos (`/health`) |

Los puertos de tu máquina se cambian en `.env` (`POSTGRES_PORT`, `RABBITMQ_PORT`, `RABBITMQ_MANAGEMENT_PORT`, `MQTT_PORT`, `SIMAP_AI_PORT`, `SIMAP_NOTIFICATIONS_PORT`). Los usuarios y claves también están en `.env`.

Dentro de la red de Compose cada servicio se llama por su nombre: un contenedor que use `localhost` se está buscando a sí mismo.

### Comandos frecuentes

Todos se ejecutan desde `infra/`.

| Qué | Comando |
| --- | --- |
| Levantar todo | `docker compose up -d` |
| Levantar solo uno | `docker compose up -d postgres` |
| Ver estado y salud | `docker compose ps` |
| Ver logs | `docker compose logs -f rabbitmq` |
| Detener (conserva los datos) | `docker compose down` |
| Borrar también los datos | `docker compose down -v` |
| Consola de PostgreSQL | `docker compose exec postgres psql -U simap -d simap` |
| Escuchar lecturas MQTT | `docker compose exec mosquitto mosquitto_sub -q 1 -t 'simap/maquinas/+/lecturas' -v` |
| Publicar una lectura de prueba | `docker compose exec mosquitto mosquitto_pub -q 1 -t 'simap/maquinas/MOT-001/lecturas' -m '{"deviceId":"simulador-01","codigoMotor":"MOT-001","temperaturaC":45.2,"humedadRelativaPct":60,"timestamp":"2026-12-18T15:30:00Z","origen":"SIMULADOR"}'` |

El formato de las lecturas lo define el contrato en [`docs/eventos.md`](../docs/eventos.md#lecturas-de-sensores-mqtt).

### Datos

Los datos viven en volúmenes de Docker (`simap_postgres-data`, `simap_rabbitmq-data`, `simap_mosquitto-data`) y sobreviven a `docker compose down`. Solo `docker compose down -v` los borra.

PostgreSQL y RabbitMQ crean el usuario con los valores de `.env` **solo la primera vez**, cuando el volumen está vacío. Si cambias una clave después, tienes que borrar los datos con `docker compose down -v` para que se aplique.

### Agregar un servicio de SIMAP

Usa como ejemplo el bloque `simap-notifications` de `docker-compose.yml`. Cuando tu servicio tenga `Dockerfile`:

1. Copia el bloque y ajusta nombre, ruta de `build`, variables y puerto.
2. Usa `depends_on` con `condition: service_healthy` para lo que necesite.
3. Agrega sus variables a `.env.example` en el mismo PR.

### Problemas comunes

- **`port is already allocated`**: otro programa usa ese puerto (por ejemplo, un PostgreSQL de Homebrew: `brew services stop postgresql`). O cambia el puerto en `.env`.
- **Un servicio queda `unhealthy`**: revisa `docker compose logs <servicio>`.
- **`Falta POSTGRES_... en infra/.env`**: no creaste el `.env` o le falta esa variable. Compáralo con `.env.example`.
- **La clave nueva no funciona**: ver la sección "Datos".

Mosquitto acepta conexiones sin usuario solo en local (`mosquitto/mosquitto.conf`). En AWS se exige usuario, clave y TLS.

## Despliegue en AWS

- AWS Amplify Hosting: frontend en Angular, desplegado desde `main`
- EC2 con Docker Compose: los 5 microservicios (`simap-core`, `simap-notifications`, receptor de eventos RabbitMQ, servicio de IA y auditor de IA con Promptfoo/Langfuse), RabbitMQ y el broker MQTT (Mosquitto)
- Una segunda EC2 solo para el servidor de QVAC (ver [QVAC en AWS](#qvac-en-aws))
- RDS PostgreSQL, S3 para PDF, facturas y notas de voz, SES para correo
- GitHub Actions despliega en cada merge a `main`

Puntos a resolver en el Sprint 1:

- La API debe responder por HTTPS (por ejemplo, Caddy con Let's Encrypt o un balanceador con ACM): el navegador bloquea llamadas HTTP desde la página de Amplify, que es HTTPS.
- Langfuse necesita más CPU y RAM que el resto; hay que medirlo antes de desplegarlo. QVAC ya está medido (ver [QVAC en AWS](#qvac-en-aws)).

### QVAC en AWS

Decisión del 29 de diciembre de 2026 (issue #50): QVAC corre en una instancia **`m7i-flex.large` propia** (2 vCPU, 8 GB, sin GPU), con **Whisper Small Q8** para la voz y **Qwen3 1.7B Q4** para generar el JSON.

Mediciones en esa instancia, sin otros servicios encendidos, con una nota real de 60 segundos en español:

| Modelos | RAM del proceso | Voz a texto | Texto a JSON | Total |
| --- | --- | --- | --- | --- |
| **Whisper Small + Qwen3 1.7B, campos cortos** | 2.3 GiB | 12 s | 19 s | **31 s** |
| Whisper Small + Qwen3 1.7B | 2.3 GiB | 12 s | 36 s | 48 s |
| Whisper Small + Qwen3 4B | 3.8 GiB | 12 s | 48 s | 60 s |

"Campos cortos" es el mismo esquema JSON con `maxLength` en los textos y menos elementos en la lista.

- **Por qué va aparte:** la RAM alcanza, pero QVAC ocupa las 2 vCPU al 100 % mientras procesa una nota y frenaría a los demás servicios.
- **Por qué no Qwen3 4B:** redacta mejor, pero tarda 48 s y `simap-ai` corta a los 30 s (`QVAC_TIMEOUT_SECONDS`).
- **Red:** `simap-ai` llama a QVAC por la IP privada con `QVAC_BASE_URL`. El puerto 11435 solo se abre al grupo de seguridad de la instancia principal, nunca a internet, y QVAC arranca con clave (`--api-key-file`), la misma de `QVAC_API_KEY`.
- **Costo:** 0.096 USD por hora, más disco e IP pública. Se enciende solo para pruebas y para la demo, con tiempo para cargar los modelos antes de usarla.
- **Si QVAC falla o está apagado:** el operador escribe el reporte (regla 10).

Modelos evaluados antes de medir en AWS. El WER es el porcentaje de palabras distintas frente al guion leído (menos es mejor), con una grabación real:

| Modelo | Uso | Resultado |
| --- | --- | --- |
| **Whisper Small Q8** | Voz | WER 3.1 %, acertó todas las cifras |
| Whisper Large v3 Turbo | Voz | WER 3.1 %, con casi el triple de RAM estimada |
| Whisper Base Q8 | Voz | WER 12.3 %, perdió una cifra de corriente |
| Parakeet TDT v3 Q8 | Voz | WER 22.8 %, mezcló inglés y omitió una frase |
| **Qwen3 1.7B Q4** | LLM | Severidad esperada en 4 de 4 notas; inventó un síntoma en una |
| Qwen3 4B Q4 | LLM | Severidad esperada en 4 de 4 notas; muy lento en AWS |
| Llama 3.2 1B Q4 | LLM | Severidad esperada en 1 de 4 notas |

Límites de la medición: una sola voz y cuatro notas de prueba. La severidad sugerida cambió entre ejecuciones, así que siempre la confirma una persona (regla 12).

### Cuenta de AWS

| Tema | Decisión |
| --- | --- |
| Tipo de cuenta | "Nueva experiencia de AWS", plan gratuito: 100 USD de créditos, vence en junio de 2027 |
| Correo | El correo del proyecto |
| Región | `us-east-2` (Ohio) para todos los recursos. El Agent Toolkit usa `us-east-1` solo porque su servicio existe únicamente ahí |
| Acceso del equipo | Cada integrante entra con su propia identidad, invitada por correo al proyecto, con MFA activo. En esta modalidad AWS bloquea los grupos IAM y el acceso a consola de usuarios IAM, por eso no hay permisos mínimos por persona (ajuste del criterio de #23 aprobado por el PO en la revisión del PR #101) |
| Presupuesto | `simap-creditos-mensual`: 50 USD al mes medidos sin restar créditos. Avisa al correo del proyecto al 50 % y al 80 % del gasto real, y al 100 % del pronóstico |
| Credenciales | Nunca en el repositorio ni en Slack. La CLI usa `aws login` (credenciales temporales), nunca claves de acceso fijas |

Acceso por CLI:

```bash
aws configure set region us-east-2 --profile simap
aws login --region us-east-2 --profile simap
aws sts get-caller-identity --profile simap
```

Responsable: Dylan.
