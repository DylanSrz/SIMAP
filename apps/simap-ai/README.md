# simap-ai

Microservicio de inferencia de IA de SIMAP en Python con arquitectura hexagonal y **QVAC** como proveedor local compatible con OpenAI (ver [ADR 0004](../../docs/adr/0004-ia-qvac-y-auditoria-ia.md) y [CLAUDE.md](../../CLAUDE.md)).

## Arquitectura hexagonal

```text
src/simap_ai/
  domain/          Modelos inmutables, invariantes y excepciones en Python puro
  application/     Puerto de inferencia (PuertoInferencia) y casos de uso
  infrastructure/  Configuración por entorno, adaptador QVAC (OpenAI-compatible) y API FastAPI
```

Las dependencias apuntan siempre hacia adentro (`infrastructure` → `application` → `domain`). La prueba `tests/test_arquitectura.py` verifica automáticamente con AST que ni `domain` ni `application` importen capas externas ni frameworks (`fastapi`, `pydantic`, `httpx`, `uvicorn`, `openai`).

## Ejecutar en local (sin Docker)

Requisitos: Python 3.12 o superior (compatible con `pip` y `uv`).

```powershell
Set-Location apps/simap-ai
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -e ".[dev]"
Copy-Item .env.example .env
ruff check .
pytest
uvicorn simap_ai.infrastructure.main:app --reload --port 8001 --env-file .env
```

Con `uv`:

```powershell
Set-Location apps/simap-ai
uv venv
uv pip install -e ".[dev]"
Copy-Item .env.example .env
uv run ruff check .
uv run pytest
uv run uvicorn simap_ai.infrastructure.main:app --reload --port 8001 --env-file .env
```

> Nota: `--env-file .env` es necesario para que `uvicorn` cargue el archivo `.env` local.

## Levantar QVAC en local

`simap-ai` consume la API compatible con OpenAI expuesta por **QVAC** (`/v1/models` y `/v1/chat/completions`).

1. Configura tu `qvac.config.json` declarando el alias del modelo dentro de `serve.models` (ese alias debe coincidir exactamente con `QVAC_LLM_MODEL`):

```json
{
  "plugins": ["@qvac/sdk/llamacpp-completion/plugin"],
  "loggerConsoleOutput": true,
  "loggerLevel": "info",
  "serve": {
    "models": {
      "llama-3.2-1b-instruct": {
        "model": "LLAMA_3_2_1B_INST_Q4_0",
        "default": true,
        "preload": true,
        "config": {
          "ctxSize": 1024
        }
      }
    }
  }
}
```

2. Arranca el servidor HTTP compatible con OpenAI de QVAC con `@qvac/sdk-tools` (el CLI actual escucha por defecto en el puerto **`11435`**; el subcomando antiguo `qvac serve openai` está deprecado):

```powershell
qvac-sdk serve --openai --no-default --config qvac.config.json
# Si necesitas cambiar el puerto (por ejemplo a 11434), añade --port 11434
```

3. Verifica que el modelo responde y que `QVAC_BASE_URL` apunta al puerto activo:

```powershell
Invoke-RestMethod http://localhost:11435/v1/models
```

## Variables de entorno

Usa [`.env.example`](.env.example) como referencia. Ningún secreto se versiona en Git.

| Variable | Valor por defecto | Descripción |
| --- | --- | --- |
| `SIMAP_AI_ENV` | `dev` | Valores permitidos: `dev` o `prod` (otros fallan al arrancar). `dev` habilita `/docs`, `/openapi.json` y `/api/v1/ia/prueba`; `prod` los desactiva. |
| `SIMAP_AI_PORT` | `8001` | Puerto HTTP expuesto por el servicio (en Docker Compose). |
| `QVAC_BASE_URL` | `http://localhost:11435/v1` | URL base del servidor QVAC compatible con OpenAI. |
| `QVAC_API_KEY` | `local-qvac` | Clave opcional enviada en `Authorization: Bearer ...`. |
| `QVAC_LLM_MODEL` | `qwen2.5-3b-instruct` | Alias del modelo LLM declarado en `serve.models` de `qvac.config.json`. |
| `QVAC_TIMEOUT_SECONDS` | `30` | Timeout en segundos para peticiones de inferencia. |
| `QVAC_HEALTH_TIMEOUT_SECONDS` | `1.5` | Timeout en segundos para comprobar `/models` en `/health`. |

## Rutas disponibles

| Método y ruta | Uso |
| --- | --- |
| `GET /live` | Verificación ligera de vida del proceso (usada por el `HEALTHCHECK` de Docker, sin consultar QVAC). |
| `GET /health` | Salud del servicio, proveedor configurado, modelo activo y conectividad con QVAC (`qvac_reachable`). |
| `POST /api/v1/ia/prueba` | Ruta de prueba que consulta el modelo cargado en QVAC (acepta `{"prompt": "..."}` opcional). **Solo disponible cuando `SIMAP_AI_ENV=dev`.** |
| `GET /docs` | Swagger UI (solo cuando `SIMAP_AI_ENV=dev`). |

Ejemplo de prueba rápida:

```powershell
Invoke-RestMethod http://localhost:8001/live
Invoke-RestMethod http://localhost:8001/health
Invoke-RestMethod -Method Post -Uri http://localhost:8001/api/v1/ia/prueba -ContentType "application/json" -Body '{"prompt":"Confirma con OK"}'
```

## Ejecutar con Docker Compose

Desde la carpeta `infra/` (asegúrate de tener tu `infra/.env` actualizado con [`infra/.env.example`](../../infra/.env.example)):

```powershell
Set-Location infra
docker compose up -d --build simap-ai
docker compose ps
```

Dentro de Docker, `QVAC_BASE_URL` apunta por defecto a `http://host.docker.internal:11435/v1` para conectarse al servidor QVAC que corre en tu máquina host.

Responsable: Mateo (`@tsuhikuriislife-lab`).
