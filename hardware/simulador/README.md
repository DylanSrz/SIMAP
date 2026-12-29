# Simulador de lecturas MQTT (Issue #58)

Simulador en Python para generar lecturas de **temperatura (°C)** y **humedad relativa (%)** y publicarlas en **Eclipse Mosquitto** con exactamente el mismo tópico y contrato JSON que el firmware del ESP32 ([`docs/eventos.md`](../../docs/eventos.md#lecturas-de-sensores-mqtt)), garantizando la demo de SIMAP sin depender del hardware físico.

- **Tópico de lecturas:** `simap/maquinas/<codigo_interno>/lecturas` (**QoS 1**, `retain=false`)
- **Tópico LWT (conectividad):** `simap/dispositivos/<deviceId>/estado` (`online` / `offline`, **QoS 1**, retenido)
- **Campo `origen`:** `"SIMULADOR"`
- **Compatibilidad con `simap-core`:** rangos físicos acotados (`[-40, 250]` °C y `[0, 100]` %), redondeo `HALF_UP` a 2 decimales, longitudes máximas (`deviceId <= 100`, `codigoMotor <= 50`) y marcas temporales UTC únicas por dispositivo.

> **Nota sobre `simap-core`:** para que las lecturas se persistan en `lectura_sensor`, el motor (`codigo_interno`) debe existir en PostgreSQL en estado `ACTIVA` o `EN_MANTENIMIENTO`, y cada motor simulado debe usar su propio `deviceId` único (por defecto `sim-<codigo_en_minusculas>`).

---

## 1. Escenarios incluidos

| Escenario | Comportamiento | Temperatura por defecto (°C) | Humedad por defecto (%) | Uso en la demo |
| --- | --- | --- | --- | --- |
| `normal` | Operación estable con ruido leve | Base `55.0`, pendiente `0.0`, ruido `±1.5` | Base `50.0`, pendiente `0.0`, ruido `±2.5` | Semáforo en **verde** |
| `degradacion` | Rampa progresiva hacia zona de alerta | Base `62.0`, pendiente `+2.2`/lectura, objetivo `88.0`, ruido `±0.8` | Base `58.0`, pendiente `+1.8`/lectura, objetivo `84.0`, ruido `±1.2` | Tendencia al umbral / semáforo a **amarillo** |
| `falla` | Valores críticos sostenidos o en escalada | Base `96.0`, pendiente `+1.5`/lectura, objetivo `115.0`, ruido `±2.0` | Base `88.0`, pendiente `+0.8`/lectura, objetivo `96.0`, ruido `±1.5` | Lecturas críticas fuera de rango / semáforo en **rojo** |

Todos los valores anteriores se pueden personalizar **por motor y por variable** mediante flags CLI o un archivo JSON (ver [`escenarios.example.json`](escenarios.example.json)).

---

## 2. Instalación (elige Python local o Docker)

### Opción A: Python 3.12+ en local

Desde la carpeta `hardware/simulador`:

```powershell
# PowerShell (Windows)
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
```

```bash
# Linux / macOS / Git Bash
python3 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
```

### Opción B: Docker (sin instalar Python en tu equipo)

Desde `hardware/simulador`:

```bash
docker build -t simap-simulador .
```

---

## 3. Ejecutar en entorno local (`infra/docker-compose.yml`)

### Paso 1: Levantar Mosquitto local

En una terminal, desde `infra/`:

```bash
docker compose up -d mosquitto
docker compose ps
```

En otra terminal (opcional) escucha lo que llega al broker:

```bash
docker compose exec mosquitto mosquitto_sub -q 1 -t 'simap/#' -v
```

### Paso 2: Correr el simulador en local

**Con Python local** (desde `hardware/simulador`):

```bash
# 1) Escenario normal para un motor (cada 5 s, hasta Ctrl+C)
python -m simulador --motor MOT-001 --escenario normal

# 2) Degradación solo en temperatura (humedad permanece normal) con parámetros propios
python -m simulador --motor MOT-002 --escenario degradacion --variable-afectada temperatura --temp-base 65 --temp-pendiente 3.0 --temp-objetivo 92 --intervalo 2

# 3) Escenario de falla con 10 lecturas y semilla fija (reproducible)
python -m simulador --motor MOT-003 --escenario falla --temp-base 98 --hum-base 90 --intervalo 2 --cantidad 10 --seed 42

# 4) Enviar solo una variable (temperaturaC, humedadRelativaPct = null)
python -m simulador --motor MOT-001 --escenario degradacion --solo-temperatura --cantidad 5 --intervalo 2

# 5) Simular varios motores en paralelo (normal, degradacion y falla) desde JSON
python -m simulador --config escenarios.example.json

# 6) Probar generación de payloads sin conectarse al broker
python -m simulador --config escenarios.example.json --dry-run --cantidad 2 --intervalo 0.5
```

> También puedes invocar `python simulador_lecturas.py ...` con exactamente los mismos argumentos.

**Con Docker contra el Mosquitto local:**

```bash
# Un motor en degradación
docker run --rm --add-host=host.docker.internal:host-gateway simap-simulador --host host.docker.internal --port 1883 --motor MOT-002 --escenario degradacion --intervalo 2 --cantidad 5

# Varios motores usando escenarios.example.json
docker run --rm --add-host=host.docker.internal:host-gateway simap-simulador --host host.docker.internal --port 1883 --config escenarios.example.json --intervalo 3
```

*(En Windows/macOS con Docker Desktop `host.docker.internal` funciona directo; `--add-host` asegura compatibilidad también en Linux).*

---

## 4. Ejecutar contra la EC2 (AWS)

En AWS, Mosquitto exige **usuario, contraseña y TLS** (ver [`infra/mosquitto/mosquitto.conf`](../../infra/mosquitto/mosquitto.conf) e [`infra/README.md`](../../infra/README.md)). Nunca guardes credenciales reales en Git.

### Método 1: Conexión directa con TLS y credenciales (`.env`)

1. Crea tu archivo `.env` local (ignorado por Git) a partir de [`.env.example`](.env.example):

```bash
cp .env.example .env
```

2. Completa en `hardware/simulador/.env` los datos del broker en la EC2:

```env
MQTT_HOST=<dominio-o-ip-ec2>
MQTT_PORT=8883
MQTT_USERNAME=<usuario-mqtt>
MQTT_PASSWORD=<clave-mqtt>
MQTT_TLS=true
MQTT_CA_CERT=/ruta/local/ca.crt
MQTT_TLS_INSECURE=false
MQTT_QOS=1
```

- Si el broker en EC2 usa un certificado emitido por una CA pública (por ejemplo, Let's Encrypt), deja `MQTT_CA_CERT` vacío para usar el almacén de confianza del sistema.
- Si usa una CA privada/autofirmada, indica la ruta local del certificado en `MQTT_CA_CERT` (y usa `MQTT_TLS_INSECURE=true` únicamente en pruebas si el certificado no coincide con el hostname).

3. Ejecuta el simulador leyendo el `.env`:

```bash
# Con Python local
python -m simulador --env-file .env --config escenarios.example.json

# Con Docker (sin CA personalizada)
docker run --rm --env-file .env simap-simulador --config escenarios.example.json

# Con Docker montando una CA personalizada
docker run --rm --env-file .env -v "/ruta/local/ca.crt:/certs/ca.crt:ro" simap-simulador --ca-cert /certs/ca.crt --config escenarios.example.json
```

### Método 2: Túnel SSH si Mosquitto en EC2 no está expuesto a Internet

Si el Security Group de la EC2 solo permite acceso SSH y Mosquitto escucha en `127.0.0.1:1883` dentro de la instancia:

1. Abre un túnel SSH en una terminal (dejándola abierta):

```bash
ssh -i <tu-llave.pem> -N -L 18830:127.0.0.1:1883 ubuntu@<IP_PUBLICA_EC2>
```

2. En otra terminal, apunta el simulador al puerto local reenviado (`18830`):

```powershell
# PowerShell: pasa la clave por variable de entorno (o en .env)
$env:MQTT_USERNAME = "<usuario-mqtt>"
$env:MQTT_PASSWORD = "<clave-mqtt>"
python -m simulador --host localhost --port 18830 --config escenarios.example.json
```

```bash
# Linux / macOS / Git Bash
MQTT_USERNAME="<usuario-mqtt>" MQTT_PASSWORD="<clave-mqtt>" \
  python -m simulador --host localhost --port 18830 --config escenarios.example.json
```

*(Si el broker en la EC2 usa TLS incluso detrás del túnel, agrega `--tls` y ajusta el puerto remoto a `8883`).*

---

## 5. Parámetros disponibles por motor y variable

### Flags principales (CLI)

| Grupo | Flags | Descripción |
| --- | --- | --- |
| Motor y escenario | `--config`, `--motor`, `--device-id`, `--escenario`, `--variable-afectada`, `--solo-temperatura`, `--solo-humedad` | Configura uno o varios motores y qué variables siguen el escenario o se omiten |
| Temperatura (°C) | `--temp-base`, `--temp-pendiente`, `--temp-objetivo`, `--temp-ruido`, `--temp-min`, `--temp-max` | Controla valor inicial, rampa por paso, límite objetivo, ruido `±` y cotas físicas (`-40` a `250`) |
| Humedad (%) | `--hum-base`, `--hum-pendiente`, `--hum-objetivo`, `--hum-ruido`, `--hum-min`, `--hum-max` | Controla valor inicial, rampa por paso, límite objetivo, ruido `±` y cotas físicas (`0` a `100`) |
| Ejecución | `--intervalo`, `--cantidad`, `--seed`, `--dry-run` | Ritmo de publicación, límite de lecturas, reproducibilidad y prueba sin broker |
| Conexión MQTT | `--env-file`, `--host`, `--port`, `--username`, `--password`, `--tls`, `--ca-cert`, `--tls-insecure`, `--qos`, `--topic-prefix`, `--sin-lwt` | Conexión a Mosquitto local o EC2 (CLI tiene prioridad sobre variables de entorno y `.env`) |

### Formato del archivo JSON multi-motor (`--config`)

Cada motor hereda los valores predeterminados de su `escenario` y sobrescribe únicamente los parámetros que necesites ajustar por variable:

```json
{
  "intervaloSegundos": 5,
  "motores": [
    {
      "codigoMotor": "MOT-002",
      "deviceId": "sim-mot-002",
      "escenario": "degradacion",
      "intervaloSegundos": 2,
      "variableAfectada": "temperatura",
      "temperatura": {
        "habilitada": true,
        "base": 62.0,
        "pendiente": 2.5,
        "objetivo": 88.0,
        "ruido": 0.8
      },
      "humedad": {
        "habilitada": true,
        "base": 50.0,
        "ruido": 1.5
      }
    }
  ]
}
```

---

## 6. Pruebas unitarias y verificación de estilo

Con Python local:

```bash
pip install -r requirements-dev.txt
ruff check .
pytest -v
```

Con Docker (sin instalar Python local):

```bash
docker run --rm -v "$(pwd):/app" -w /app python:3.12-slim sh -c "pip install --quiet -r requirements-dev.txt && ruff check . && pytest -v"
```
