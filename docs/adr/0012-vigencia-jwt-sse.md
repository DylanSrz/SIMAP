# ADR 0012: Vigencia del JWT en los streams SSE de lecturas

- Estado: provisional, pendiente de ratificación del equipo en el PR #110
- Fecha: 2026-12-31
- Relacionada con: [issue #31](https://github.com/DylanSrz/SIMAP/issues/31), [ADR 0010](0010-jwt-simap-core.md) y [ADR 0011](0011-login-y-autorizacion-http.md)

## Decisión

Spring Security autentica el Bearer y exige `MAQUINA_VER` al abrir el stream. El controlador toma `exp` del principal JWT autenticado y entrega al broker únicamente el instante de vencimiento. Cada reconexión pasa por la misma cadena de seguridad.

El timeout del emisor es el menor entre el timeout SSE configurado y la vigencia restante. El valor SSE `0` elimina el timeout propio, pero se mantiene el vencimiento del JWT. El planificador programa una tarea de vencimiento por suscriptor, incluso si el heartbeat está deshabilitado. Los pulsos pasan por la cola ordenada de difusión, con un pulso pendiente como máximo. Si esa cola se llena, puede omitirse un pulso.

El broker comprueba el plazo al registrar la suscripción y durante su inicialización. Si detecta el vencimiento mientras prepara la apertura, libera cualquier reserva y responde 401. El registro provisional antes de la consulta inicial mantiene las lecturas concurrentes en cola.

## Concurrencia y alcance

El bloqueo de envío de cada suscriptor conserva su orden. Un bloqueo breve de control separa la admisión de eventos y la retirada de la plaza de las escrituras SSE. El planificador puede retirar a un suscriptor vencido sin esperar su escritura ni la de otros clientes. La limpieza idempotente cancela el vencimiento y descarta las lecturas en espera. El límite por motor y la fase de apagado ordenado se conservan.

Una respuesta SSE ya abierta se completa con su estado HTTP original. Si al vencer hay una escritura en curso, esta completa el emisor al terminar. Los emisores sin escritura en curso se completan en un ejecutor compartido con cola acotada, fuera del planificador. Si esa cola rechaza un cierre, el suscriptor ya está retirado y el timeout del contenedor termina la respuesta. El límite por motor cuenta suscripciones registradas y por tanto puede haber conexiones retiradas todavía en cierre. Una escritura admitida antes del vencimiento puede seguir en curso o permanecer en buffers de MVC, del contenedor, de la red o del proxy. Un cliente lento puede retrasar lecturas y pulsos de la cola de difusión, además de su propio cierre físico. El JWT es autocontenido y el envío no requiere consultas a PostgreSQL ni verificaciones remotas de la credencial.

El cliente debe consumir SSE con un `fetch` que lleve `Authorization: Bearer`. La reconexión requiere un token vigente. El histórico paginado recupera los huecos y el cliente deduplica usando `deviceId` y `registradoEn`.

Quedan pendientes la validación de este contrato con frontend y la revisión de los cambios del broker por Valentina.
