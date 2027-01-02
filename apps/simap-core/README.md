# simap-core

Backend de SIMAP con Java 21 y Spring Boot 3.5.16. Un único proyecto Maven contiene los módulos de negocio organizados por paquetes. Cada módulo sigue la arquitectura hexagonal de [CLAUDE.md](../../CLAUDE.md) y los [ADR](../../docs/adr/).

## Ejecutar desde la raíz del repositorio

Instala un **JDK 21** y apunta `JAVA_HOME` a su directorio. La primera ejecución necesita acceso a Maven Central. El Wrapper 3.3.4 descarga Maven 3.9.16 y comprueba el SHA-256 de la distribución. Para ejecutar las pruebas de integración (`verify`) se requiere **Docker** activo (Testcontainers levanta `postgres:16-alpine`). Antes de arrancar el servicio localmente, prepara PostgreSQL y las [variables de entorno](#perfiles-y-entorno), incluido el [secreto JWT](#configurar-el-secreto-jwt).

En PowerShell ejecuta estos comandos.

```powershell
Set-Location apps/simap-core
.\mvnw.cmd -v
.\mvnw.cmd clean verify
.\mvnw.cmd "-Dspring-boot.run.profiles=dev" spring-boot:run
```

En Linux, macOS o Git Bash usa el script de shell.

```sh
cd apps/simap-core
./mvnw -v
./mvnw clean verify
./mvnw -Dspring-boot.run.profiles=dev spring-boot:run
```

Comprueba que la salida de `-v` indique Java 21. El ejecutable `java` del PATH puede pertenecer a otro JDK. Detén el servidor con Ctrl+C.

## Perfiles y entorno

| Variable | Valor predeterminado | Uso |
| --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | `prod` | Usa `dev` para habilitar Swagger y el ejemplo, y `prod` en despliegues. |
| `SERVER_PORT` | `8080` | Puerto HTTP del servidor embebido. |
| `SIMAP_DB_URL` | *(obligatoria)* | URL JDBC de PostgreSQL. En Docker Compose desde el host: `jdbc:postgresql://localhost:5432/simap`; en RDS: `jdbc:postgresql://<endpoint>:5432/simap?sslmode=require`. |
| `SIMAP_DB_USERNAME` | *(obligatoria)* | Usuario de PostgreSQL. |
| `SIMAP_DB_PASSWORD` | *(obligatoria)* | Contraseña de PostgreSQL (sin valor de respaldo en YAML). |
| `SIMAP_JWT_SECRET` | *(obligatoria)* | Secreto de firma HS256 de al menos 32 bytes aleatorios, codificados en Base64. |
| `SIMAP_JWT_TTL` | `15m` | Vigencia de los JWT en segundos enteros, de `1m` a `15m` inclusive. |
| `SIMAP_MQTT_ENABLED` | `false` | Activa la suscripción MQTT con Spring Integration (`true` al conectar con Mosquitto). |
| `SIMAP_MQTT_BROKER_URL` | `tcp://localhost:1883` | URL del broker Eclipse Mosquitto. |
| `SIMAP_MQTT_CLIENT_ID` | `simap-core-mqtt` | Identificador del cliente MQTT (sesión persistente para QoS 1). |
| `SIMAP_MQTT_TOPIC_LECTURAS` | `simap/maquinas/+/lecturas` | Tópico de suscripción de lecturas de sensores. |
| `SIMAP_MQTT_QOS` | `1` | Nivel QoS de la suscripción MQTT. |
| `SIMAP_MQTT_USERNAME` / `SIMAP_MQTT_PASSWORD` | *(vacío)* | Credenciales opcionales para brokers con autenticación (AWS). |
| `SIMAP_LECTURAS_SSE_TIMEOUT_MS` | `300000` | Timeout SSE en milisegundos. Se limita a la vigencia restante del JWT. Con `0` solo aplica el vencimiento del JWT. |
| `SIMAP_LECTURAS_SSE_MAX_SUSCRIPTORES` | `50` | Máximo de suscriptores SSE simultáneos por motor (`503` si se supera). |
| `SIMAP_LECTURAS_SSE_HEARTBEAT_MS` | `25000` | Intervalo (ms) del comentario `keep-alive` para mantener viva la conexión SSE tras proxies/ALB (`0` desactivado). |

`application.yml` contiene los valores comunes. Usa [`.env.example`](.env.example) como referencia para configurar las variables del proceso. Si creas un `.env` local, mantenlo ignorado por Git y exporta su contenido al proceso antes de arrancar. Spring Boot lee las variables del entorno. Cuando una integración requiera secretos, referencia la variable en YAML con `${NOMBRE_VARIABLE}` sin valor de respaldo.

## Configurar el secreto JWT

Para un arranque local desde Git Bash, genera un secreto y expórtalo en la misma terminal que iniciará el proceso.

```bash
export SIMAP_JWT_SECRET="$(openssl rand -base64 32)"
```

Para conservar los tokens entre reinicios locales, guarda la clave en un almacén de secretos o en un `.env` ignorado por Git. El Compose versionado prepara PostgreSQL y otros servicios de apoyo. Suministra `SIMAP_JWT_SECRET` directamente al proceso que arranca `simap-core`. Una clave ausente o inválida impide arrancar en cualquier perfil. Las pruebas locales y el CI usan sus propias claves efímeras.

En cada destino de despliegue, confirma que el mecanismo de secretos entrega una clave distinta por ambiente y la misma clave a las réplicas del ambiente. Publica el login y las rutas Bearer detrás de HTTPS. Cambiar la clave invalida los tokens que usaban la anterior.

El valor inicial del JWT es de 15 minutos por defecto. Su duración definitiva y una posible renovación están pendientes de acuerdo. Consulta el [ADR 0010 sobre emisión y validación de JWT](../../docs/adr/0010-jwt-simap-core.md).

## Base de datos y migraciones Flyway

Las migraciones viven en `src/main/resources/db/migration/` y se ejecutan automáticamente al iniciar `simap-core` (tabla de historial `public.flyway_schema_history`, aislada del esquema `notificaciones` que administra `simap-notifications`):

- **`V1__esquema_inicial.sql`:** habilita `pgcrypto` (extensión *trusted* en PostgreSQL 16, compatible con Docker Compose y Amazon RDS sin `SUPERUSER`), crea las 37 tablas del esquema `public` con llaves foráneas, restricciones e índices, y crea el esquema separado `auditoria` con `auditoria.registro_auditoria` protegida como **solo inserciones** (trigger `BEFORE UPDATE OR DELETE OR TRUNCATE` y `REVOKE ... FROM PUBLIC`).
- **`V2__catalogos_y_roles.sql`:** siembra el rol fijo `ADMINISTRADOR`, las 3 plantillas editables (`SUPERVISOR_MANTENIMIENTO`, `TECNICO_MANTENIMIENTO`, `OPERADOR`), el catálogo fijo de 14 permisos, `rol_permiso`, `tipo_maquina = MOTOR_ELECTRICO`, catálogos del motor y parámetros iniciales del sistema (el usuario administrador semilla se crea al iniciar `simap-core`, no en la migración SQL).

- **`V3__unicidad_nombre_area.sql`:** normaliza nombres y códigos de áreas según el [modelo de datos](../../docs/datos/modelo-datos.md#area) y garantiza la unicidad global del nombre, incluidas las áreas inactivas. Si detecta valores vacíos o colisiones tras normalizar, cancela la migración sin aplicar cambios.

PostgreSQL debe ofrecer la colación ICU raíz `pg_catalog."und-x-icu"` para aplicar V3. En Docker Compose (`infra/docker-compose.yml`) se usa PostgreSQL 16. Antes de aplicar la migración en Amazon RDS, comprueba que la instancia tenga disponible esa colación y configura `SIMAP_DB_URL` con `?sslmode=require` y las credenciales correspondientes.

En PowerShell puedes probar el JAR generado por `verify` en el puerto 8081.

```powershell
$env:SPRING_PROFILES_ACTIVE = "prod"
$env:SERVER_PORT = "8081"
& "$env:JAVA_HOME\bin\java.exe" -jar target/simap-core-0.0.1-SNAPSHOT.jar
```

Tras detenerlo, abre una terminal nueva o ejecuta `Remove-Item Env:SPRING_PROFILES_ACTIVE, Env:SERVER_PORT` para volver a los valores predeterminados. En una terminal POSIX puedes limitar las variables al comando.

```sh
SPRING_PROFILES_ACTIVE=prod SERVER_PORT=8081 "$JAVA_HOME/bin/java" -jar target/simap-core-0.0.1-SNAPSHOT.jar
```

| Ruta | `dev` | `prod` |
| --- | --- | --- |
| [Salud](http://localhost:8080/actuator/health) | 200 con `{"status":"UP"}` si está sano | Igual |
| `GET / PUT /api/v1/maquinas/{codigoInterno}/umbrales` | 200 (o 400/404) para consultar o configurar umbrales de temperatura y humedad del motor | Igual |
| `GET /api/v1/maquinas/{codigoInterno}/lecturas` | 200 (o 400/404) serie histórica paginada por rango (`desde`, `hasta`, `pagina`, `tamano`, `orden`) | Igual |
| `GET /api/v1/maquinas/{codigoInterno}/lecturas/actual` | 200 (o 400/404) última lectura registrada y umbrales actuales del motor | Igual |
| `GET /api/v1/maquinas/{codigoInterno}/lecturas/stream` | 200 `text/event-stream` (o 400/404/503) flujo SSE en tiempo real (`conectado` y `lectura`) | Igual |
| [Swagger UI](http://localhost:8080/swagger-ui) | 302 a `/swagger-ui/index.html`, luego 200 | 404 |
| [OpenAPI](http://localhost:8080/v3/api-docs) | 200 con el contrato generado | 404 |
| [Consulta de ejemplo](http://localhost:8080/api/v1/referencia/maquinas/MOT-01/requisito-manual) | 200 o 404 según el código | 404 |
| [Lecturas MQTT recientes (demo)](http://localhost:8080/api/v1/lecturas/recientes) | 200 con las últimas lecturas persistidas en `lectura_sensor` | 404 |

Los enlaces usan el puerto predeterminado. Actuator solo publica `health` y en `prod` omite los detalles internos. Swagger, OpenAPI y el ejemplo se habilitan con `dev` y quedan desactivados si también se activa `prod`. En desarrollo, springdoc sirve los recursos de la interfaz bajo `/swagger-ui/**`.

## Login y autorización HTTP

Envía `POST /api/auth/login` con `Content-Type: application/json` y un objeto de hasta 4096 bytes con `correo` y `contrasena` como cadenas. El límite se aplica al leer el cuerpo, con independencia de `Content-Length`. Se normaliza el correo y se verifica la contraseña tal como se recibió. La respuesta `200` contiene `token`, `tipoToken` con valor `Bearer` y `expiraEn` como instante ISO-8601. El login incluye `Cache-Control: no-store`.

| Resultado del login | Respuesta |
| --- | --- |
| JSON malformado o campos ausentes o de tipo incorrecto | `400` con un campo `mensaje` |
| Credenciales rechazadas | `401` con `{"mensaje":"Correo o contraseña incorrectos"}` |
| Cuerpo superior a 4096 bytes | `413` con `{"mensaje":"El cuerpo de la solicitud supera el tamaño permitido"}` |
| Tipo de contenido distinto de JSON | `415` |
| Fallo operativo | `500` con `{"mensaje":"No se pudo iniciar sesión"}` |

Para las rutas protegidas, envía `Authorization: Bearer <token>`. En Swagger UI de desarrollo puedes proporcionar el token mediante **Authorize**.

| Método y ruta | Acceso |
| --- | --- |
| `POST /api/auth/login`, `GET /actuator/health` | Públicos |
| `GET /swagger-ui`, `/swagger-ui/**`, `/v3/api-docs`, `/v3/api-docs/**`, `/v3/api-docs.yaml` | Públicos en `dev & !prod`, 404 fuera de ese perfil |
| `GET /api/v1/maquinas/{codigoInterno}/lecturas`, `/lecturas/actual`, `/lecturas/stream`, `/umbrales` | `MAQUINA_VER` |
| `PUT /api/v1/maquinas/{codigoInterno}/umbrales` | `MAQUINA_GESTIONAR` |
| `GET` y `POST /api/v1/roles`, `GET`, `PUT` y `DELETE /api/v1/roles/{id}`, `GET /api/v1/permisos` | `ROL_GESTIONAR` |
| `GET` y `POST /api/v1/areas`, `GET` y `PATCH /api/v1/areas/{id}`, `PATCH /api/v1/areas/{id}/desactivar` | `AREA_GESTIONAR` |
| `GET /api/v1/referencia/maquinas/{codigo}/requisito-manual`, `GET /api/v1/lecturas/recientes` | `MAQUINA_VER` en `dev & !prod`, 404 fuera de ese perfil |
| Otras solicitudes | Denegadas por defecto |

Las rutas protegidas devuelven `400` para errores clasificados por Spring Security como `invalid_request`, `401` si falta el Bearer o si se clasifica como `invalid_token`, incluido un token vencido, y `403` si el token válido carece del permiso. Estas respuestas llevan `WWW-Authenticate: Bearer`. Los fallos operativos del login o de la validación Bearer responden `500` con un mensaje genérico y se registran como eventos sanitizados. Consulta el [ADR 0011](../../docs/adr/0011-login-y-autorizacion-http.md).

### Incorporar una ruta protegida

En `SeguridadHttpConfiguracion`, aplica `hasAuthority` al método y la ruta exactos antes de `anyRequest().denyAll()`. La cadena devuelve `403` si el JWT carece del permiso, antes de que Spring MVC lea el cuerpo o convierta los parámetros. En el controlador, aplica también `@PreAuthorize` con el mismo código del catálogo. Verifica `401` sin autenticación válida, `403` sin el permiso, `400` con el permiso y una entrada inválida, y acceso con una solicitud autorizada y válida.

### Límites operativos del login

La configuración de CORS se trata en el [issue #111](https://github.com/DylanSrz/SIMAP/issues/111) y la limitación de intentos en el [issue #112](https://github.com/DylanSrz/SIMAP/issues/112).

- La consulta normaliza en Java con `Locale.ROOT` y lee ID y correo por lotes. Puede recorrer toda la tabla de usuarios por intento. El tamaño de lote acota el trabajo en memoria del cliente JDBC por lectura, mientras que el coste total crece con el número de cuentas. El diseño prioriza reconocer la misma equivalencia de Unicode que el administrador semilla, aun cuando `LOWER` de PostgreSQL difiera.
- Antes de habilitar el login sobre datos preexistentes, revisa con la HU #32 las colisiones mediante la misma normalización Java, incluyendo cuentas inactivas. Usa un inventario autorizado de solo lectura y reporta conteos sin divulgar correos. El login rechaza cuentas ambiguas. Testcontainers demostró que esas colisiones son posibles, y la existencia de casos reales queda por comprobar. La HU #31 conserva el recorrido actual. Se propone incorporar la búsqueda indexada en #32 después de sanear las colisiones y garantizar la unicidad canónica en la base y en las escrituras.
- El límite de 4096 bytes acota el cuerpo por solicitud. La comparación ficticia BCrypt de coste 12 evita omitir el trabajo BCrypt en los rechazos sin hash utilizable, aunque el coste del hash almacenado y la consulta pueden producir diferencias de tiempo. La aplicación carece de limitación de intentos. Para exponer el login a Internet, confirma los controles de abuso y la capacidad del entorno.
- Los JWT autocontenidos conservan los permisos emitidos hasta `exp`. Cambios de permisos o desactivaciones posteriores surten efecto en el siguiente login, mientras que el token vigente puede seguir autorizando solicitudes. Consulta el [ADR 0010](../../docs/adr/0010-jwt-simap-core.md).

## Consumo del stream de lecturas en tiempo real (SSE)

El endpoint `GET /api/v1/maquinas/{codigoInterno}/lecturas/stream` expone un flujo **Server-Sent Events (`text/event-stream`)** con cabeceras `Cache-Control: no-cache` y `X-Accel-Buffering: no`. Al apagarse el servicio, `BrokerLecturasSse` inicia el cierre de streams antes de que el servidor web espere a las solicitudes activas.

### Eventos emitidos

| Evento | Cuándo se envía | Campos del payload JSON (`data`) |
| --- | --- | --- |
| `conectado` | Inmediatamente al abrir o reabrir el stream (incluye `retry: 3000`) | `codigoInterno`, `estadoMaquina`, `umbrales` (`temperaturaAlertaC`, `temperaturaCriticaC`, `humedadMaximaPct`) y `lectura` (última lectura registrada o `null`) |
| `lectura` | Cada vez que se confirma en PostgreSQL (`afterCommit`) una lectura MQTT nueva del motor (incluye `id: <deviceId>:<epochMs>`) | `deviceId`, `codigoMotor`, `temperaturaC`, `humedadRelativaPct`, `registradoEn`, `recibidoEn`, `origen`, `fueraDeRango`, `extra` |
| `:keep-alive` | Comentario SSE cada 25 s (`SIMAP_LECTURAS_SSE_HEARTBEAT_MS`) | Sin payload; mantiene viva la conexión tras proxies/ALB |

### Consumo con Bearer y recuperación de huecos

La apertura requiere `MAQUINA_VER` y un Bearer vigente. Usa `fetch` en modo streaming porque `EventSource` nativo no permite añadir el encabezado `Authorization`.

Queda pendiente la validación del contrato con frontend.

```javascript
const respuesta = await fetch(
  `/api/v1/maquinas/${encodeURIComponent(codigoInterno)}/lecturas/stream`,
  { headers: { Authorization: `Bearer ${token}`, Accept: "text/event-stream" }, signal }
);
```

- Si recibe `401`, el cliente debe obtener un token vigente mediante el login antes de volver a suscribirse. Ante `403`, informa que falta `MAQUINA_VER` y detiene los reintentos con esos permisos.
- Con `200`, lee `respuesta.body` de forma incremental. Decodifica UTF-8 conservando líneas entre fragmentos, separa los eventos por líneas en blanco e ignora comentarios como `:keep-alive`. Procesa `conectado` y `lectura` y aplica `retry: 3000` en el bucle de reconexión ante un fin de flujo o un corte recuperable, siempre con un JWT vigente.
- El timeout del emisor es el menor entre el timeout SSE, de **5 minutos** por defecto, y la vigencia restante del JWT. Antes de cada envío se comprueba `exp`. Al vencer, el broker libera la plaza sin esperar otras escrituras y conserva el `200` previo. Una escritura admitida puede seguir en curso o en tránsito y demorar el cierre de su conexión. Si la cola de cierres se satura, el timeout del contenedor termina la respuesta. El límite por motor cuenta suscripciones registradas y una conexión retirada puede seguir pendiente de cierre.
- Tras reconectar, consulta el histórico paginado con el mismo Bearer, desde la última marca temporal guardada antes de la desconexión. El contrato de recuperación usa histórico. El servidor no reenvía los eventos por `Last-Event-ID`.

```text
GET /api/v1/maquinas/{codigoInterno}/lecturas?desde=<ultimaRegistradoEn>&orden=ASC
```

Pagina en orden ascendente y deduplica las lecturas del histórico y del flujo usando el par `(deviceId, registradoEn)`, incluida la marca compartida entre ambas consultas.

### Respuestas de error y autenticación

- `400`: código de motor en blanco o mayor a 50 caracteres (JSON `{"mensaje": "..."}`).
- `404`: máquina inexistente.
- `503`: se alcanzó el límite de conexiones simultáneas por motor (`SIMAP_LECTURAS_SSE_MAX_SUSCRIPTORES`) o el servicio está apagándose ordenadamente.
- `401` al abrir: Bearer ausente, inválido o vencido. `403`: falta `MAQUINA_VER`. Consulta el [ADR 0012](../../docs/adr/0012-vigencia-jwt-sse.md) para los detalles del cierre y la concurrencia.

## Gestión de áreas (HU #34)

Las cinco rutas están habilitadas y requieren `AREA_GESTIONAR`.

| Ruta | Datos de entrada | Respuesta satisfactoria | Errores del controlador |
| --- | --- | --- | --- |
| `POST /api/v1/areas` | JSON con `codigo` y `nombre` obligatorios. `descripcion` y `areaPadreId` se pueden omitir o enviar como `null`. | 201 con el área creada y la cabecera `Location` de la nueva área | 400 datos inválidos, 404 área padre inexistente, 409 nombre o código duplicado, o área padre inactiva |
| `GET /api/v1/areas` | Sin parámetros | 200 con las áreas activas e inactivas en orden ascendente por ID | — |
| `GET /api/v1/areas/{id}` | ID entero positivo | 200 con el área consultada | 400 ID inválido, 404 área inexistente |
| `PATCH /api/v1/areas/{id}` | ID entero positivo y JSON con solo `nombre` | 200 con el área renombrada | 400 ID o datos inválidos, 404 área inexistente, 409 nombre duplicado |
| `PATCH /api/v1/areas/{id}/desactivar` | ID entero positivo, sin cuerpo | 200 con el área inactiva | 400 ID inválido, 404 área inexistente, 409 si el área o sus descendientes tienen motores activos |

Cada área se representa con `id`, `codigo`, `nombre`, `descripcion`, `areaPadreId` y `activo`. Los errores del controlador incluyen `mensaje`. El 400 explica qué dato de entrada se debe corregir, por ejemplo el cuerpo JSON, el identificador o un campo del área. Si existen motores activos en el área o sus descendientes, el 409 agrega `cantidadMotoresActivos` con el total. Los fallos internos, incluidos los datos inconsistentes al reconstruir un área, se registran internamente y devuelven un 500 genérico sin detalles de persistencia.

### Coordinación con el inventario de motores (HU #35)

La desactivación cuenta los motores del área y de todos sus descendientes. Considera activos los estados `ACTIVA` y `EN_MANTENIMIENTO` y excluye `PENDIENTE_ACTIVACION` y `FUERA_DE_SERVICIO`. Si el total es cero, solo cambia el estado del área solicitada. Una subárea puede seguir activa bajo un ancestro inactivo. Para crear una subárea se exige que su padre inmediato esté activo. El administrador proporciona el código obligatorio. Los nombres y códigos se reservan globalmente, incluso cuando el área está inactiva.

La desactivación bloquea el área y sus ancestros. La creación de una subárea bloquea el padre y sus ancestros antes de consultar su estado. Ambas operaciones adquieren los bloqueos por ID ascendente y los mantienen hasta finalizar la transacción.

Para que el recuento se mantenga válido, las operaciones de motores que puedan aumentar el total deberán bloquear, en una sola secuencia por ID ascendente, las áreas afectadas y todos sus ancestros. Una vez adquiridos los bloqueos, deberán comprobar que el destino y todos sus ancestros estén activos antes de incorporar un motor activo, y mantener los bloqueos hasta finalizar la transacción. La integración de este protocolo y la confirmación de los estados quedan pendientes en la HU #35. Las HU #31, #33, #34 y #35 están asignadas a `JPCanas-dev`.

## Gestión de roles y catálogo de permisos (HU #33)

Todas estas rutas requieren `ROL_GESTIONAR`. Los objetos de rol incluyen `id`, `nombre`, `descripcion`, `activo`, `esSistema`, `esPlantilla` y los códigos de `permisos`. Las marcas `esSistema` y `esPlantilla` son campos de solo lectura.

| Método y ruta | Entrada y respuesta |
| --- | --- |
| `GET /api/v1/roles` | `200` con roles activos e inactivos ordenados por ID |
| `GET /api/v1/roles/{id}` | `200` con el rol y sus permisos |
| `POST /api/v1/roles` | JSON con `nombre`, `descripcion` y `permisos`. Devuelve `201` con el rol activo y el encabezado `Location` |
| `PUT /api/v1/roles/{id}` | JSON con `nombre`, `descripcion`, `activo` y `permisos`. Devuelve `200` con el rol actualizado |
| `DELETE /api/v1/roles/{id}` | `204` al eliminar el rol |
| `GET /api/v1/permisos` | `200` con el catálogo fijo, ordenado por código, con `codigo`, `modulo` y `descripcion` |

Las entradas inválidas devuelven `400`, los roles inexistentes `404` y los conflictos de nombre o de negocio `409`. Los cuerpos de error incluyen un campo `mensaje`.

Los roles de sistema son inmutables. Una plantilla se puede editar cuando carece de usuarios asociados. Los roles personalizados se pueden editar aunque tengan usuarios asociados. Cualquier asociación, incluso con un usuario inactivo, impide eliminar el rol.

Si se retira `ROL_GESTIONAR` de un rol, un JWT emitido antes del cambio puede seguir autorizando operaciones de gestión de roles hasta su vencimiento. Un JWT emitido después del cambio refleja los permisos actualizados. La protección del último gestor activo consulta el estado vigente de la base en cada escritura.

## Escrituras de roles y usuarios (HU #33 y #32)

Cada alta, edición o eliminación de roles pasa por `EjecutarEscrituraRoles`. Las operaciones de la HU #32 que cambien la actividad, la existencia o el rol de un usuario deberán usar el mismo protocolo.

1. Iniciar o compartir una transacción `READ COMMITTED`. Antes de consultar o bloquear roles, permisos o usuarios, adquirir `FOR NO KEY UPDATE` sobre la fila de sistema `ADMINISTRADOR` y conservarlo hasta el final. Este bloqueo entra en conflicto consigo mismo y con el `FOR UPDATE` de la semilla. Si falta la fila, la operación falla.
2. Leer el estado en sentencias posteriores al bloqueo para ver lo confirmado por el escritor anterior. Validar y escribir dentro de esa transacción.
3. Tras aplicar todos los cambios, verificar que exista un usuario activo con rol activo y permiso `ROL_GESTIONAR`. Si falta, propagar el error y revertir la operación completa. El caso de uso de roles realiza esta comprobación dentro del bloque transaccional.

Para crear o renombrar un rol, el repositorio compara los nombres de todos los roles, incluidos los inactivos, con `Rol.claveNombre` en Java. El recorrido es lineal y aplica las mismas reglas de espacios y mayúsculas a los datos históricos. Por ejemplo, `σ` y `ς` tienen la misma clave aunque al convertirlas a minúsculas sigan siendo distintas. La restricción `UNIQUE` de V1 protege el nombre literal. La unicidad normalizada y la protección del último gestor dependen de que todos los escritores respeten el protocolo.

## Administrador semilla

Configura estas variables en el entorno del proceso de `simap-core` antes del primer arranque si todavía no existe un usuario con el rol `ADMINISTRADOR`.

| Variable | Valor esperado |
| --- | --- |
| `SIMAP_ADMIN_NAME` | Nombre completo. |
| `SIMAP_ADMIN_EMAIL` | Correo electrónico. |
| `SIMAP_ADMIN_PASSWORD` | Contraseña inicial. |

1. Prepara PostgreSQL. Para el entorno local con Compose, configura `infra/.env` según la [guía de infraestructura](../../infra/README.md) y ejecuta `docker compose up -d postgres` desde `infra`.
2. Configura `SIMAP_DB_*` y las tres variables de la tabla en el entorno que heredará Java. Usa [`.env.example`](.env.example) como guía. Spring Boot requiere que la terminal o el mecanismo de despliegue suministre las variables de un `.env` al proceso. La sola presencia del archivo no las carga. Mantén cualquier `.env` local fuera de Git y evita poner contraseñas reales en comandos versionados, archivos públicos, capturas o registros. En despliegues, inyecta las credenciales mediante el mecanismo de secretos del entorno.
3. Ejecuta uno de los [comandos de arranque con Maven](#ejecutar-desde-la-raíz-del-repositorio) o el comando del JAR de esta guía. Tras aplicar Flyway, el servicio crea al administrador activo y almacena el hash BCrypt. Si la creación es necesaria y las credenciales faltan, son inválidas o la operación falla, el arranque termina con error.

El Compose versionado prepara PostgreSQL y otros servicios de apoyo. `simap-core` se ejecuta aparte y recibe sus variables de la terminal o del entorno de despliegue, por lo que `infra/.env` por sí solo no suministra las credenciales semilla a Java.

El nombre y el correo son obligatorios y admiten hasta 150 puntos de código Unicode. El nombre no puede estar en blanco ni contener caracteres nulos. El correo debe tener un formato válido según la validación del módulo, con una parte local y un dominio separados por `@`, sin espacios. Los datos deben ser representables en UTF-8.

Antes de persistir el correo, el caso de uso lo convierte a minúsculas con `Locale.ROOT` mediante `NormalizacionCorreo` y valida el resultado. La restricción `UNIQUE` de PostgreSQL distingue mayúsculas y minúsculas, por lo que pueden coexistir variantes históricas de un mismo correo.

La política aceptada para el MVP exige al menos 12 puntos de código Unicode, una mayúscula, una minúscula, un dígito y un carácter especial de puntuación o símbolo. El máximo es de 72 bytes en UTF-8. Un carácter puede ocupar varios bytes. Se rechazan valores ausentes, en blanco o inválidos. El inicializador lee la contraseña literalmente, sin recorte, normalización ni interpolación. Por precaución, un valor completo con forma de placeholder, como `${VARIABLE}`, se trata como ausente. La comprobación de contraseñas comunes o comprometidas queda fuera de la validación actual. Para la activación de cuentas se propone extraer estas reglas y reutilizarlas. [Revisión de la política para el MVP](https://github.com/DylanSrz/SIMAP/pull/103#pullrequestreview-6545335666) · [Issue #32](https://github.com/DylanSrz/SIMAP/issues/32).

Si ya existe un administrador, incluso inactivo, el servicio puede arrancar sin credenciales semilla. Cambiarlas conserva el nombre, el correo histórico, el estado y el hash del usuario existente. Tras confirmar la creación, retira `SIMAP_ADMIN_PASSWORD` de la configuración de despliegue. Reinicia o recrea el proceso si es necesario para retirarla de su entorno efectivo. Esto conserva la contraseña almacenada. Para inicializar una base nueva sin administrador, vuelve a proporcionar credenciales válidas.

Los fallos de consulta, bloqueo del rol, inserción o transacción incluyen el código `SQLState` si está disponible y tiene un formato válido. El diagnóstico omite los detalles del controlador. Ante un conflicto de correo se muestra `No se pudo crear el administrador semilla: SIMAP_ADMIN_EMAIL ya pertenece a otro usuario`. El mensaje omite el valor del correo.

En una ejecución web el puerto HTTP puede abrirse antes de que termine `ApplicationRunner`. Spring Boot publica `ApplicationReadyEvent` después de que los runners terminan correctamente.

## Recorrer el módulo de referencia

La regla 3 de [CLAUDE.md](../../CLAUDE.md) exige al menos un manual técnico para activar una máquina. La consulta comprueba ese requisito sin cambiar el estado de la máquina. Los datos son ficticios y de solo lectura.

`referencia` se conserva como plantilla ejecutable en desarrollo cuando llegue el inventario. `com.simap.core.referencia.domain.Maquina` pertenece al ejemplo. El inventario define su propio modelo y sus casos de uso.

```text
GET /api/v1/referencia/maquinas/{codigo}/requisito-manual
```

| Código | Respuesta |
| --- | --- |
| `MOT-01` | 200 · `{"codigo":"MOT-01","cumple":true}` |
| `MOT-02` | 200 · `{"codigo":"MOT-02","cumple":false}` |
| Otro | 404 sin cuerpo |

`MaquinaController` recibe el código y llama al puerto de entrada `ConsultarRequisitoManual`. El servicio consulta el puerto de salida `RepositorioMaquinas`, que implementa `MaquinasEnMemoria`. Si encuentra la máquina, delega la regla en `Maquina` y devuelve un resultado al controlador. `ReferenciaConfiguracion` conecta las implementaciones en desarrollo.

## Crear un módulo de negocio

Dentro de `src/main/java/com/simap/core`, crea un paquete hermano de [referencia](src/main/java/com/simap/core/referencia). ArchUnit exige que las clases de negocio estén en una de las tres capas, con un único segmento de módulo entre `core` y la capa. Puedes usar subpaquetes dentro de cada capa.

```text
<modulo>/
  domain/          Modelos y reglas en Java puro
  application/     Puertos de entrada y salida, casos de uso
  infrastructure/  Adaptadores y configuración de Spring
```

1. Define una regla del issue en `domain` y prueba sus límites en el paquete equivalente de `src/test/java`.
2. Describe en `application` qué operación ofrece el módulo (puerto de entrada) y qué necesita obtener de afuera (puerto de salida). Implementa el caso de uso e inyecta el puerto por constructor. Prueba con una implementación de prueba.
3. Implementa los puertos de salida en `infrastructure`. Si más adelante se aprueba persistencia, mantén aquí las entidades JPA y su traducción al dominio. El ejemplo en memoria no define el esquema.
4. Crea el adaptador de entrada y ensambla el caso de uso con `@Bean`. El controlador traduce el resultado a HTTP. Actualiza OpenAPI y prueba las respuestas. El filtro `@Profile("dev & !prod")` solo protege la demostración. Decide qué perfiles necesita la funcionalidad real antes de copiarlo.
5. Ejecuta `verify`. Comprueba que las dependencias apunten hacia dentro y que el módulo arranque en sus perfiles previstos.

Usa `com.simap.core.infrastructure` para adaptadores y configuración que apliquen a varios módulos. Ahí irían el filtro JWT, la configuración HTTP de seguridad, un `@ControllerAdvice` global y la configuración global de OpenAPI. Las reglas de permisos pertenecen al módulo correspondiente. La clase de arranque vive en `com.simap.core`.

## Pruebas y CI

Desde `apps/simap-core` puedes ejecutar `.\mvnw.cmd test` o solo las reglas con `.\mvnw.cmd "-Dtest=ArquitecturaTest" test`. Los tests de dominio y aplicación se ejecutan sin Spring ni Docker. Las pruebas de migraciones (`MigracionesFlywayTest`) y de perfiles usan Testcontainers con `postgres:16-alpine` (requieren Docker activo en local; en GitHub Actions `ubuntu-latest` ya incluye Docker). ArchUnit comprueba la ubicación de las clases de producción y analiza las dependencias de su bytecode, incluidas las anotaciones presentes en él. Un import sin usar desaparece al compilar.

Para el job de [CI #22](https://github.com/DylanSrz/SIMAP/issues/22), usa JDK 21, directorio de trabajo `apps/simap-core` y `./mvnw -B -ntp verify` en Linux. Con Maven instalado también funciona `mvn verify`. Surefire deja los informes en `target/surefire-reports/` y Spring Boot empaqueta el JAR ejecutable en `target/`.

`project.build.outputTimestamp` fija las marcas de tiempo del JAR. Se comparó el SHA-256 de dos compilaciones limpias en el mismo entorno.
