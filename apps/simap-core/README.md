# simap-core

Backend de SIMAP con Java 21 y Spring Boot 3.5.16. Un único proyecto Maven contiene los módulos de negocio organizados por paquetes. Cada módulo sigue la arquitectura hexagonal de [CLAUDE.md](../../CLAUDE.md) y los [ADR](../../docs/adr/).

## Ejecutar desde la raíz del repositorio

Instala un **JDK 21** y apunta `JAVA_HOME` a su directorio. La primera ejecución necesita acceso a Maven Central. El Wrapper 3.3.4 descarga Maven 3.9.16 y comprueba el SHA-256 de la distribución. El ejemplo funciona sin base de datos, Docker ni credenciales.

En PowerShell ejecuta estos comandos.

```powershell
Set-Location apps/simap-core
.\mvnw.cmd -v
.\mvnw.cmd clean verify
.\mvnw.cmd spring-boot:run
```

En Linux, macOS o Git Bash usa el script de shell.

```sh
cd apps/simap-core
sh ./mvnw -v
sh ./mvnw clean verify
sh ./mvnw spring-boot:run
```

Comprueba que la salida de `-v` indique Java 21. El ejecutable `java` del PATH puede pertenecer a otro JDK. Detén el servidor con Ctrl+C.

## Perfiles y entorno

| Variable | Valor predeterminado | Uso |
| --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | `dev` | Activa un solo perfil. En despliegues define expresamente `prod`. |
| `SERVER_PORT` | `8080` | Puerto HTTP del servidor embebido. |

`application.yml` contiene los valores comunes. Spring Boot lee las variables del proceso al arrancar. Este esqueleto no necesita secretos. Cuando una integración los requiera, referencia la variable en YAML con `${NOMBRE_VARIABLE}` sin valor de respaldo y suminístrala desde el entorno. Un archivo `.env` local debe quedar ignorado y su contenido debe exportarse al proceso. Spring Boot no lo carga automáticamente.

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

Los enlaces usan el puerto predeterminado. Actuator solo publica `health` y en `prod` omite los detalles internos. Swagger, OpenAPI y el ejemplo requieren `dev` activo o predeterminado y se excluyen si `prod` está activo. El core desactiva el mapeo genérico de archivos estáticos, incluido `/webjars/**`. En desarrollo, springdoc sirve los recursos de la interfaz bajo `/swagger-ui/**`.

## Recorrer el módulo de referencia

La regla 3 de [CLAUDE.md](../../CLAUDE.md) exige al menos un manual técnico para activar una máquina. La consulta comprueba ese requisito sin cambiar el estado de la máquina. Los datos son ficticios y de solo lectura.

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

Dentro de `src/main/java/com/simap/core`, crea un paquete hermano de [referencia](src/main/java/com/simap/core/referencia). ArchUnit exige que cada clase del core esté en una de las tres capas, con un único segmento de módulo entre `core` y la capa. Puedes usar subpaquetes dentro de cada capa. La clase de arranque es la única excepción.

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

## Pruebas y CI

Desde `apps/simap-core` puedes ejecutar `.\mvnw.cmd test` o solo las reglas con `.\mvnw.cmd "-Dtest=ArquitecturaTest" test`. Los tests de dominio y aplicación se ejecutan sin Spring. Las pruebas de perfiles usan MockMvc. ArchUnit comprueba la ubicación de las clases de producción y analiza las dependencias de su bytecode, incluidas las anotaciones presentes en él. Un import sin usar desaparece al compilar.

Para el job de [CI #22](https://github.com/DylanSrz/SIMAP/issues/22), usa JDK 21, directorio de trabajo `apps/simap-core` y `sh ./mvnw -B -ntp verify` en Linux. Con Maven instalado también funciona `mvn verify`. Surefire deja los informes en `target/surefire-reports/` y Spring Boot empaqueta el JAR ejecutable en `target/`.

`project.build.outputTimestamp` fija las marcas de tiempo del JAR. Se comparó el SHA-256 de dos compilaciones limpias en el mismo entorno.

## Mantenimiento de dependencias

El padre de Spring Boot gestiona las versiones y el POM sustituye cuatro de ellas por versiones corregidas. Consulta los avisos de [Tomcat 10.1](https://tomcat.apache.org/security-10), [Jackson 2.21.7](https://github.com/FasterXML/jackson/wiki/Jackson-Release-2.21.7), [Log4j](https://logging.apache.org/security.html) y [Commons Lang](https://commons.apache.org/proper/commons-lang/changes.html).

Spring Boot 3.5.16 es la última versión de la serie con soporte comunitario. Spring Framework 6.2.19 conserva avisos con correcciones comerciales en 6.2. El esqueleto carece de las funciones que activan los tres avisos detectados por OSV. Reevalúa este riesgo con el equipo antes del despliegue y al ampliar el API. Consulta el [anuncio de Spring Boot](https://spring.io/blog/2026/06/25/spring-boot-3-5-16-available-now/) y los avisos [CVE-2026-47884](https://spring.io/security/cve-2026-47884/), [CVE-2026-47890](https://spring.io/security/cve-2026-47890/) y [CVE-2026-59281](https://spring.io/security/cve-2026-59281/).

En el core trabajan Mateo (mantenimientos), Valentina (modelo de datos y semáforo) y Juan (usuarios, roles, permisos y documentos).
