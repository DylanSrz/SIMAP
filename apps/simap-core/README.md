# simap-core

Backend de SIMAP con Java 21 y Spring Boot 3.5.16. Un único proyecto Maven contiene los módulos de negocio organizados por paquetes. Cada módulo sigue la arquitectura hexagonal de [CLAUDE.md](../../CLAUDE.md) y los [ADR](../../docs/adr/).

## Ejecutar desde la raíz del repositorio

Instala un **JDK 21** y apunta `JAVA_HOME` a su directorio. La primera ejecución necesita acceso a Maven Central. El Wrapper 3.3.4 descarga Maven 3.9.16 y comprueba el SHA-256 de la distribución. El ejemplo funciona sin base de datos, Docker ni credenciales.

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
| `SIMAP_MQTT_ENABLED` | `false` | Activa la suscripción MQTT con Spring Integration (`true` al conectar con Mosquitto). |
| `SIMAP_MQTT_BROKER_URL` | `tcp://localhost:1883` | URL del broker Eclipse Mosquitto. |
| `SIMAP_MQTT_CLIENT_ID` | `simap-core-mqtt` | Identificador del cliente MQTT (sesión persistente para QoS 1). |
| `SIMAP_MQTT_TOPIC_LECTURAS` | `simap/maquinas/+/lecturas` | Tópico de suscripción de lecturas de sensores. |
| `SIMAP_MQTT_QOS` | `1` | Nivel QoS de la suscripción MQTT. |
| `SIMAP_MQTT_USERNAME` / `SIMAP_MQTT_PASSWORD` | *(vacío)* | Credenciales opcionales para brokers con autenticación (AWS). |

`application.yml` contiene los valores comunes. Usa [`.env.example`](.env.example) como referencia para configurar las variables del proceso. Si creas un `.env` local, mantenlo ignorado por Git y exporta su contenido al proceso antes de arrancar. Spring Boot lee las variables del entorno. Cuando una integración requiera secretos, referencia la variable en YAML con `${NOMBRE_VARIABLE}` sin valor de respaldo.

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

| Ruta GET | `dev` | `prod` |
| --- | --- | --- |
| [Salud](http://localhost:8080/actuator/health) | 200 con `{"status":"UP"}` si está sano | Igual |
| [Swagger UI](http://localhost:8080/swagger-ui) | 302 a `/swagger-ui/index.html`, luego 200 | 404 |
| [OpenAPI](http://localhost:8080/v3/api-docs) | 200 con el contrato generado | 404 |
| [Consulta de ejemplo](http://localhost:8080/api/v1/referencia/maquinas/MOT-01/requisito-manual) | 200 o 404 según el código | 404 |
| [Lecturas MQTT recientes (demo)](http://localhost:8080/api/v1/lecturas/recientes) | 200 con las últimas lecturas recibidas en memoria | 404 |

Los enlaces usan el puerto predeterminado. Actuator solo publica `health` y en `prod` omite los detalles internos. Swagger, OpenAPI y el ejemplo se habilitan con `dev` y quedan desactivados si también se activa `prod`. En desarrollo, springdoc sirve los recursos de la interfaz bajo `/swagger-ui/**`.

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

Desde `apps/simap-core` puedes ejecutar `.\mvnw.cmd test` o solo las reglas con `.\mvnw.cmd "-Dtest=ArquitecturaTest" test`. Los tests de dominio y aplicación se ejecutan sin Spring. Las pruebas de perfiles usan MockMvc. ArchUnit comprueba la ubicación de las clases de producción y analiza las dependencias de su bytecode, incluidas las anotaciones presentes en él. Un import sin usar desaparece al compilar.

Para el job de [CI #22](https://github.com/DylanSrz/SIMAP/issues/22), usa JDK 21, directorio de trabajo `apps/simap-core` y `./mvnw -B -ntp verify` en Linux. Con Maven instalado también funciona `mvn verify`. Surefire deja los informes en `target/surefire-reports/` y Spring Boot empaqueta el JAR ejecutable en `target/`.

`project.build.outputTimestamp` fija las marcas de tiempo del JAR. Se comparó el SHA-256 de dos compilaciones limpias en el mismo entorno.
