# Simulador de lecturas MQTT (Issue #58)

Simulador en Python para generar lecturas de **temperatura (°C)** y **humedad relativa (%)** y publicarlas en **Eclipse Mosquitto** con exactamente el mismo tópico y contrato JSON que el firmware del ESP32 ([`docs/eventos.md`](../../docs/eventos.md#lecturas-de-sensores-mqtt)), garantizando la demo de SIMAP sin depender del hardware físico.

- **Tópico de lecturas:** `simap/maquinas/<codigo_interno>/lecturas` (**QoS 1**, `retain=false`)
- **Tópico LWT (conectividad):** `simap/dispositivos/<deviceId>/estado` (`online` / `offline`, **QoS 1**, retenido; se restaura a `online` automáticamente tras reconexiones)
- **Campo `origen`:** `"SIMULADOR"`
- **Compatibilidad con `simap-core`:** rangos físicos acotados (`[-40, 250]` °C y `[0, 100]` %), redondeo `HALF_UP` a 2 decimales, longitudes máximas (`deviceId <= 100`, `codigoMotor <= 50`) y marcas temporales UTC únicas por dispositivo.
- **Resiliencia en demo:** ante cortes breves del broker Mosquitto, el simulador registra una advertencia por las lecturas no confirmadas y continúa el ciclo mientras `paho-mqtt` reconecta automáticamente.

---

## 1. Escenarios incluidos

| Escenario | Comportamiento | Temperatura por defecto (°C) | Humedad por defecto (%) | Efecto en monitoreo y demo |
| --- | --- | --- | --- | --- |
| `normal` | Operación estable con ruido leve | Base `55.0`, pendiente `0.0`, ruido `±1.5` | Base `50.0`, pendiente `0.0`, ruido `±2.5` | Lecturas dentro de rango (`fueraDeRango = false`, sin penalización por sensores) |
| `degradacion` | Rampa progresiva hacia zona de alerta | Base `62.0`, pendiente `+2.2`/lectura, objetivo `88.0`, ruido `±0.8` | Base `58.0`, pendiente `+1.8`/lectura, objetivo `84.0`, ruido `±1.2` | Tendencia ascendente que cruza el umbral de alerta (`fueraDeRango = true`) y aporta penalización progresiva por sensores |
| `falla` | Valores críticos sostenidos o en escalada | Base `96.0`, pendiente `+1.5`/lectura, objetivo `115.0`, ruido `±2.0` | Base `88.0`, pendiente `+0.8`/lectura, objetivo `96.0`, ruido `±1.5` | Lecturas críticas sostenidas por encima del umbral crítico (`fueraDeRango = true`, penalización máxima por sensores) |

> **Importante sobre el semáforo de salud (Regla 11 en `CLAUDE.md`):** las lecturas fuera de rango o con tendencia al umbral restan como máximo **30 puntos** sobre 100 (`100 − 30 = 70`, que sigue siendo **verde**). Por sí solos, estos escenarios muestran alertas/lecturas fuera de rango pero no cambian el semáforo a **amarillo** (`40–69`) ni a **rojo** (`< 40`): para demostrar esos colores en la demo hay que combinarlos con anomalías abiertas (`−10` c/u, máx. `30`) y/o horas acumuladas frente al intervalo de mantenimiento (máx. `40`).

Todos los valores anteriores se pueden personalizar **por motor y por variable** mediante flags CLI o un archivo JSON (ver [`escenarios.example.json`](escenarios.example.json)).

---

## 2. Prerrequisitos en `simap-core` (motores y umbrales)

Para que `simap-core` persista las lecturas en `lectura_sensor` y marque `fueraDeRango = true` cuando los escenarios superan los límites:

1. **Cada motor debe existir en estado `ACTIVA` o `EN_MANTENIMIENTO`** (las migraciones Flyway `V1`/`V2` crean catálogos y roles, pero no siembran `MOT-001` a `MOT-003`), y cada motor simulado debe usar su propio `deviceId` único (por defecto `sim-<codigo_en_minusculas>`).
2. **Cada motor debe tener umbrales configurados** mediante `PUT /api/v1/maquinas/{codigoInterno}/umbrales`. Sin umbrales configurados, `simap-core` guarda las lecturas pero `fueraDeRango` siempre será `false`, incluso en el escenario `falla`.

Ejemplo rápido en desarrollo local (con `infra/docker-compose.yml` y `simap-core` corriendo en `localhost:8080`):

```bash
# 1) Crear área y motores de prueba MOT-001..MOT-003 en PostgreSQL (desde infra/)
docker compose exec -T postgres psql -U simap -d simap <<'SQL'
INSERT INTO area (codigo, nombre)
VALUES ('PLANTA-1', 'Planta Principal')
ON CONFLICT (codigo) DO NOTHING;

INSERT INTO maquina (area_id, tipo_maquina_id, codigo_interno, nombre, estado)
SELECT a.id, tm.id, m.codigo, m.nombre, 'ACTIVA'
FROM (VALUES
  ('MOT-001', 'Motor bomba principal'),
  ('MOT-002', 'Motor ventilador línea 2'),
  ('MOT-003', 'Motor compresor auxiliar')
) AS m(codigo, nombre)
JOIN area a ON a.codigo = 'PLANTA-1'
JOIN tipo_maquina tm ON tm.codigo = 'MOTOR_ELECTRICO'
ON CONFLICT (codigo_interno) DO NOTHING;
SQL

# 2) Configurar umbrales de alerta/crítica/humedad vía API REST de simap-core
for codigo in MOT-001 MOT-002 MOT-003; do
  curl -sS -X PUT "http://localhost:8080/api/v1/maquinas/${codigo}/umbrales" \
    -H "Content-Type: application/json" \
    -d '{"temperaturaAlertaC": 70.0, "temperaturaCriticaC": 85.0, "humedadMaximaPct": 75.0}'
  echo
done
```

---

## 3. Instalación (elige Python local o Docker)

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

## 4. Ejecutar en entorno local (`infra/docker-compose.yml`)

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

> El simulador **no** carga `.env` automáticamente: sin `--env-file` (y sin variables `MQTT_*` exportadas en tu shell), siempre apunta a `localhost:1883` sin TLS. Así puedes tener `.env` configurado para la EC2 sin riesgo de publicar por accidente en AWS al correr comandos locales.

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

## 5. Ejecutar contra la EC2 (AWS)

En AWS, Mosquitto exige **usuario, contraseña y TLS** (ver [`infra/mosquitto/mosquitto.conf`](../../infra/mosquitto/mosquitto.conf) e [`infra/README.md`](../../infra/README.md)). Nunca guardes credenciales reales en Git.

### Método 1: Conexión directa con TLS y credenciales (`--env-file .env`)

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

3. Ejecuta el simulador pasando `--env-file .env` de forma explícita:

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

2. En otra terminal, apunta el simulador al puerto local reenviado (`18830`). Si reutilizas un `.env` que tiene `MQTT_TLS=true`, agrega `--no-tls` para desactivar TLS en el túnel plano:

```powershell
# PowerShell: pasa las credenciales por variables de entorno (sin TLS sobre puerto 1883)
$env:MQTT_USERNAME = "<usuario-mqtt>"
$env:MQTT_PASSWORD = "<clave-mqtt>"
python -m simulador --host localhost --port 18830 --no-tls --config escenarios.example.json
```

```bash
# Linux / macOS / Git Bash (o reutilizando --env-file .env apagando TLS explícitamente)
python -m simulador --env-file .env --host localhost --port 18830 --no-tls --config escenarios.example.json
```

*(Si el broker en la EC2 usa TLS incluso detrás del túnel, reemplaza `--no-tls` por `--tls` y reenvía el puerto remoto `8883`).*

---

## 6. Parámetros disponibles por motor y variable

### Flags principales (CLI)

| Grupo | Flags | Descripción |
| --- | --- | --- |
| Motor y escenario | `--config`, `--motor`, `--device-id`, `--escenario`, `--variable-afectada`, `--solo-temperatura`, `--solo-humedad` | Configura uno o varios motores y qué variables siguen el escenario o se omiten |
| Temperatura (°C) | `--temp-base`, `--temp-pendiente`, `--temp-objetivo`, `--temp-ruido`, `--temp-min`, `--temp-max` | Controla valor inicial, rampa por paso, límite objetivo, ruido `±` y cotas físicas (`-40` a `250`) |
| Humedad (%) | `--hum-base`, `--hum-pendiente`, `--hum-objetivo`, `--hum-ruido`, `--hum-min`, `--hum-max` | Controla valor inicial, rampa por paso, límite objetivo, ruido `±` y cotas físicas (`0` a `100`) |
| Ejecución | `--intervalo`, `--cantidad`, `--seed`, `--dry-run` | Ritmo de publicación, límite de lecturas, reproducibilidad y prueba sin broker |
| Conexión MQTT | `--env-file`, `--host`, `--port`, `--username`, `--password`, `--tls` / `--no-tls`, `--ca-cert`, `--tls-insecure` / `--no-tls-insecure`, `--qos`, `--topic-prefix`, `--sin-lwt` | Conexión a Mosquitto local o EC2 (CLI tiene prioridad sobre entorno y `--env-file`) |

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

## 7. Pruebas unitarias y verificación de estilo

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
