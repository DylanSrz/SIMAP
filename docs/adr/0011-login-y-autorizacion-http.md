# ADR 0011: Login y autorización HTTP transitoria en simap-core

- Estado: aceptada
- Fecha: 2026-12-31
- Relacionada con: [issue #31](https://github.com/DylanSrz/SIMAP/issues/31), [issue #33](https://github.com/DylanSrz/SIMAP/issues/33) y [ADR 0010](0010-jwt-simap-core.md)

## Contexto

El responsable de la HU incorpora el login y una política temporal para las rutas existentes en simap-core. La gestión de roles y asignaciones corresponde a la HU #33.

## Decisión

- Usar `spring-boot-starter-oauth2-resource-server` gestionado por Spring Boot. El starter incorpora JOSE. La cadena estándar usa el decodificador del ADR 0010, emplea `sub` como identidad y convierte los códigos de `permisos` en autoridades exactas.
- Exponer `POST /api/auth/login` con solicitud JSON y respuesta con token, tipo y expiración. Usar `Cache-Control: no-store`. Limitar el cuerpo a 4096 bytes durante la lectura y devolver 413 si se supera, antes de autenticar. El lector JSON exige tipos textuales para las credenciales y sanitiza los errores de lectura. Los rechazos de credenciales comparten el mismo mensaje. Los fallos operativos se devuelven como 500.
- Mantener la API sin sesión ni caché de solicitudes. Deshabilitar el formulario, Basic y el logout por sesión. Deshabilitar CSRF porque la API protegida usa credenciales explícitas en `Authorization`, sin cookies de autenticación. Los orígenes CORS se definirán cuando se acuerde el despliegue del frontend.
- Autorizar por método y ruta. Solo el login, salud y la documentación habilitada en desarrollo son públicos. Lecturas, consulta de umbrales y los ejemplos de desarrollo requieren `MAQUINA_VER`. Actualizar umbrales requiere `MAQUINA_GESTIONAR`. Denegar por defecto y conservar 404 para las rutas de desarrollo deshabilitadas por perfil.
- Conservar la clasificación de Spring Security en los desafíos `WWW-Authenticate: Bearer`. `invalid_request` conserva el estado 400 e `invalid_token` el estado 401. La falta de token devuelve 401 y la falta del permiso devuelve 403. Los desafíos usan descripciones genéricas. Los fallos operativos del login y las `AuthenticationServiceException` del filtro Bearer devuelven 500 y se registran mediante mensajes fijos.
- Guardar el contexto en atributos de la solicitud para reevaluar la autorización en despachos ASYNC. Permitir el despacho interno ERROR únicamente hacia `/error` para que Spring MVC conserve sus respuestas de error.

## Consecuencias

La configuración de CORS se trata en el [issue #111](https://github.com/DylanSrz/SIMAP/issues/111) y la limitación de intentos de login en el [issue #112](https://github.com/DylanSrz/SIMAP/issues/112). La HU #31 conserva la búsqueda actual de correos. Se propone trasladar la búsqueda indexada a la HU #32, después de sanear las colisiones y garantizar la unicidad canónica.

La apertura SSE exige Bearer válido y `MAQUINA_VER`. El [ADR 0012](0012-vigencia-jwt-sse.md) define el cierre al expirar el JWT y el contrato del cliente SSE. Los JWT autocontenidos conservan los permisos del momento de emisión hasta el vencimiento.

En la HU #33, las reglas HTTP explícitas comprueban los permisos antes de que MVC resuelva la entrada y las operaciones protegidas los vuelven a comprobar con `@PreAuthorize`. Retirar un permiso afecta a los JWT emitidos después del cambio. Un JWT anterior con `ROL_GESTIONAR` puede seguir autorizando la gestión de roles hasta su vencimiento, incluida una escritura que cumpla las reglas vigentes en la base.

La búsqueda de correos y los límites ante intentos abusivos se documentan en el [README de simap-core](../../apps/simap-core/README.md#límites-operativos-del-login). El aprovisionamiento de `SIMAP_JWT_SECRET` es un requisito de arranque, incluido el uso de Actuator para comprobar salud.
