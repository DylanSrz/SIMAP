# ADR 0010: Emisión y validación de JWT en simap-core

- Estado: provisional, pendiente de ratificación del equipo en el PR #110
- Fecha: 2026-12-31
- Relacionada con: [issue #31](https://github.com/DylanSrz/SIMAP/issues/31) y [ADR 0008](0008-bcrypt-administrador-semilla.md)

## Contexto

SIMAP requiere un token de acceso que represente la identidad del usuario, sus códigos de permiso y su expiración. El responsable de la HU adopta esta decisión para la implementación. La revisión del equipo se realizará en el PR.

## Dependencias

La emisión y validación usan `JwtEncoder` y `JwtDecoder` de `spring-security-oauth2-jose`, con Nimbus como dependencia transitiva. Durante la etapa JWT se declaró JOSE directamente para probarlo sin activar la seguridad HTTP. El [ADR 0011](0011-login-y-autorizacion-http.md) incorpora `spring-boot-starter-oauth2-resource-server`, gestionado por Spring Boot, y deja JOSE como dependencia transitiva del starter. También se consideró Nimbus directo, que trasladaría al proyecto más configuración JOSE y manejo de errores.

## Firma y claves

Se fija HS256 en emisión y validación bajo el supuesto de que solo `simap-core` firma y verifica. El secreto compartido concede capacidad de firma a cualquiera que lo posea. RS256 permitiría distribuir una clave pública a verificadores independientes y reservar la privada al emisor. Si se amplía el conjunto de verificadores, se debe reconsiderar el algoritmo y la distribución de claves.

`SIMAP_JWT_SECRET` es obligatorio y debe contener al menos 32 bytes aleatorios codificados en Base64. El proceso recibe la clave mediante los secretos del entorno, con una clave distinta por ambiente. La configuración vigente admite una sola clave por instancia. Rotar esa clave invalida los tokens de la anterior. En un despliegue con varias réplicas se debe coordinar el cambio para que todas firmen y validen con la misma clave. Un cambio que requiera solapamiento de claves necesita una decisión posterior.

## Claims y vigencia

- `sub` es el ID positivo del usuario en su representación decimal como texto.
- `iss` es `simap-core` y `aud` identifica a `simap-api`.
- `permisos` contiene los códigos asignados. Una colección vacía representa cero permisos. Los nombres de roles, el correo, el nombre y las credenciales quedan fuera del token.
- `iat` y `exp` se expresan en segundos enteros desde la época Unix. El reloj de emisión se trunca a segundos y `exp` coincide con la expiración devuelta por el puerto.
- La vigencia es `15m` por defecto y admite duraciones en segundos enteros entre `1m` y `15m`. La emisión puede perder la fracción de un segundo al alinearse con la representación del token.
- La duración definitiva y una posible renovación quedan pendientes de acuerdo. Mientras tanto, se conserva la vigencia actual.

## Validación y consecuencias

El decodificador exige firma HS256, emisor y audiencia previstos, un sujeto válido y tipos correctos. Las fechas deben tener precisión entera en segundos y conservar el valor firmado al decodificarse. Se verifica que la emisión haya ocurrido, que la expiración sea posterior a la emisión y que la diferencia esté dentro de la vigencia configurada. Se respeta `nbf` si viene presente. El token se rechaza a partir del instante exacto de `exp`. Emisor y verificador usan un `Clock` y requieren relojes sincronizados en despliegue.

Los tokens son autocontenidos y se validan localmente sin consultas a PostgreSQL. Los permisos y los estados del usuario o rol pueden quedar desactualizados durante la vigencia de un token emitido. El contrato de la HU carece de renovación y revocación individual.
