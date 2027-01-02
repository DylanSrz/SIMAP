# Modelo de Base de Datos Relacional — SIMAP

Este documento define el modelo de datos relacional en **Tercera Forma Normal (3FN)** sobre **PostgreSQL** para **SIMAP (Sistema Inteligente de Mantenimiento y Análisis Predictivo)**.

## 1. Fuentes de trazabilidad y alcance

El modelo se diseña estrictamente a partir de los requerimientos del sistema y decisiones vigentes del equipo:

- **Notion — *Definición inicial del proyecto*** (espacio *SIMAP – Proyecto integrador*): 8 módulos funcionales (inventario de motores eléctricos, usuarios/RBAC, planificación de mantenimiento preventivo y correctivo, registro y seguimiento de fallas/anomalías, integración ESP32/MQTT, monitoreo en tiempo real, asistente IA/LLM con confirmación humana y auditoría, historial técnico y trazabilidad).
- **Notion — *Investigación: Tipos de motores eléctricos***: campos normalizados de clasificación del motor (`tipo_alimentacion`, `fases`, `principio_funcionamiento`, `construccion_rotor`, `sistema_control`), los 12 grupos de datos de placa de identificación (*nameplate*), componentes críticos y su relación con temperatura/humedad (clase de aislamiento IEC 60085 y grado IP).
- **Notion — *Roles y permisos***: modelo tipo IAM con catálogo fijo de 14 permisos, rol `ADMINISTRADOR` fijo y 3 plantillas (`SUPERVISOR_MANTENIMIENTO`, `TECNICO_MANTENIMIENTO`, `OPERADOR`) editables cuando carecen de usuarios asociados.
- **Repositorio — [`CLAUDE.md`](../../CLAUDE.md)** y **ADRs [`0001`](../adr/0001-arquitectura-hexagonal.md)–[`0007`](../adr/0007-descarta-auditor-mqtt-y-ordenes-predictivas.md)**:
  - Solo PostgreSQL con `JSONB` para datos variables/extensibles y esquema `auditoria` de solo inserciones (ADR 0002).
  - Arquitectura de 5 microservicios con arquitectura hexagonal interna por servicio (ADRs 0001, 0003, 0004, 0005, 0007).
  - Alcance del MVP: **solo motores eléctricos**, pero usando modelo genérico `tipo_maquina` + `maquina` para admitir generadores y transformadores en fases futuras.
  - Solo órdenes **preventivas y correctivas** (sin órdenes predictivas automáticas; el semáforo y las alertas informan al supervisor — ADR 0007).
  - Lecturas MQTT ingeridas directamente por `simap-core` desde Mosquitto (sin pasar por RabbitMQ — ADR 0007).
  - Scripts DDL de referencia separados por microservicio: [`schema.sql`](schema.sql) (`simap-core`: esquemas `public` y `auditoria`) y [`schema-notifications.sql`](schema-notifications.sql) (`simap-notifications`: esquema `notificaciones`).

### Exclusiones explícitas (fuera de alcance — lista *Won't*)

- **Sin multiempresa (`tenant_id` / `empresa_id`)**: despliegue por planta.
- **Sin costos, precios, presupuestos, facturación ni control de stock/bodega**: `catalogo_repuesto` y `orden_repuesto` registran únicamente trazabilidad técnica de repuestos usados; `orden_servicio_externo` registra proveedor y descripción del trabajo sin valores monetarios.
- **Sin comandos ni actuación remota** sobre maquinaria eléctrica.
- **Sin órdenes predictivas automáticas** ni acciones autónomas de la IA sin confirmación humana.

---

## 2. Diagramas Entidad-Relación (ER)

El modelo se organiza en **4 vistas integradas** (que comparten las entidades núcleo `USUARIO`, `MAQUINA`, `ORDEN_MANTENIMIENTO` y `REPORTE_ANOMALIA`) y **3 esquemas de PostgreSQL**: `public` (`simap-core`), `auditoria` (solo inserciones en `simap-core`) y `notificaciones` (propiedad exclusiva de `simap-notifications`, desacoplado mediante eventos en RabbitMQ).

### 2.1 Seguridad, Roles (IAM), Configuración y Auditoría

```mermaid
erDiagram
    ROL ||--o{ ROL_PERMISO : "agrupa"
    PERMISO ||--o{ ROL_PERMISO : "se asigna en"
    ROL ||--o{ USUARIO : "define acceso de"
    USUARIO ||--o{ TOKEN_ACTIVACION : "recibe enlace"
    USUARIO ||--o{ PARAMETRO_SISTEMA : "actualiza"
    USUARIO ||--o| AI_CUOTA_USUARIO : "tiene limite IA"
    USUARIO ||--o{ AI_CUOTA_USUARIO : "configura limite"
    USUARIO ||--o{ AUDITORIA_REGISTRO : "origina evento (ref. logica)"

    ROL {
        bigint id PK
        varchar nombre UK
        text descripcion
        boolean es_sistema
        boolean es_plantilla
        boolean activo
    }

    PERMISO {
        bigint id PK
        varchar codigo UK
        varchar modulo
        text descripcion
    }

    ROL_PERMISO {
        bigint rol_id PK,FK
        bigint permiso_id PK,FK
    }

    USUARIO {
        bigint id PK
        bigint rol_id FK
        varchar nombre_completo
        varchar correo UK
        varchar contrasena_hash
        boolean activo
        timestamptz activado_en
    }

    TOKEN_ACTIVACION {
        bigint id PK
        bigint usuario_id FK
        varchar token_hash UK
        timestamptz expira_en
        timestamptz usado_en
    }

    PARAMETRO_SISTEMA {
        varchar clave PK
        text valor
        varchar tipo_dato
        text descripcion
        bigint actualizado_por FK
    }

    AI_CUOTA_USUARIO {
        bigint usuario_id PK,FK
        integer max_consultas
        integer max_tokens
        integer ventana_minutos
        bigint actualizado_por FK
    }

    AUDITORIA_REGISTRO {
        bigint id PK
        varchar entidad
        bigint entidad_id
        varchar accion
        bigint usuario_id
        jsonb detalle
        timestamptz registrado_en
    }
```

### 2.2 Inventario de Activos, Placa, Clasificación del Motor y Documentación Técnica

```mermaid
erDiagram
    AREA ||--o{ AREA : "contiene subarea"
    AREA ||--o{ MAQUINA : "ubica"
    TIPO_MAQUINA ||--o{ MAQUINA : "tipifica"
    CLASE_AISLAMIENTO ||--o{ MAQUINA : "limita temperatura de"
    PRINCIPIO_FUNCIONAMIENTO ||--o{ MAQUINA : "clasifica principio"
    CONSTRUCCION_ROTOR ||--o{ MAQUINA : "clasifica rotor"
    SISTEMA_CONTROL ||--o{ MAQUINA : "clasifica accionamiento"

    MAQUINA ||--o{ COMPONENTE : "se compone de"
    MAQUINA ||--o{ MAQUINA_DOCUMENTO : "dispone de"
    DOCUMENTO_TECNICO ||--o{ MAQUINA_DOCUMENTO : "aplica a"
    USUARIO ||--o{ DOCUMENTO_TECNICO : "carga"
    DOCUMENTO_TECNICO ||--o{ DOCUMENTO_INDICE : "se indexa en"

    AREA {
        bigint id PK
        bigint area_padre_id FK
        varchar codigo UK
        varchar nombre
        boolean activo
    }

    TIPO_MAQUINA {
        bigint id PK
        varchar codigo UK
        varchar nombre
        boolean activo
    }

    CLASE_AISLAMIENTO {
        bigint id PK
        varchar codigo UK
        varchar nombre
        smallint temp_max_devanado_c
        boolean activo
    }

    PRINCIPIO_FUNCIONAMIENTO {
        bigint id PK
        varchar codigo UK
        varchar nombre
        boolean requiere_driver_o_vfd
        boolean activo
    }

    CONSTRUCCION_ROTOR {
        bigint id PK
        varchar codigo UK
        varchar nombre
        boolean tiene_escobillas
        boolean riesgo_desmagnetizacion
        boolean activo
    }

    SISTEMA_CONTROL {
        bigint id PK
        varchar codigo UK
        varchar nombre
        boolean activo
    }

    MAQUINA {
        bigint id PK
        bigint area_id FK
        bigint tipo_maquina_id FK
        varchar codigo_interno UK
        uuid token_qr UK
        varchar nombre
        varchar estado
        varchar tipo_alimentacion
        varchar fases
        bigint principio_funcionamiento_id FK
        bigint construccion_rotor_id FK
        bigint sistema_control_id FK
        bigint clase_aislamiento_id FK
        numeric potencia_nominal
        varchar unidad_potencia
        numeric voltaje_nominal_v
        varchar tipo_conexion
        numeric corriente_nominal_a
        numeric frecuencia_hz
        integer velocidad_nominal_rpm
        numeric factor_potencia
        varchar grado_ip
        numeric factor_servicio
        varchar regimen_servicio
        varchar clase_eficiencia
        varchar carcasa
        varchar rodamiento_delantero
        varchar rodamiento_trasero
        numeric horas_uso_acumuladas
        jsonb especificaciones_extra
    }

    COMPONENTE {
        bigint id PK
        bigint maquina_id FK
        varchar nombre
        varchar unidad_intervalo
        integer valor_intervalo
        timestamptz ultimo_mantenimiento_en
        numeric horas_ultimo_mantenimiento
    }

    DOCUMENTO_TECNICO {
        bigint id PK
        varchar codigo_documento UK
        varchar titulo
        varchar tipo_documento
        varchar s3_key UK
        integer total_paginas
        bigint cargado_por FK
    }

    MAQUINA_DOCUMENTO {
        bigint maquina_id PK,FK
        bigint documento_tecnico_id PK,FK
    }

    DOCUMENTO_INDICE {
        bigint id PK
        bigint documento_tecnico_id FK
        varchar codigo_seccion
        varchar tema
        integer pagina_inicio
        integer pagina_fin
    }
```

### 2.3 Reportes de Anomalía, Mantenimiento Preventivo/Correctivo y Memoria de Planta

```mermaid
erDiagram
    MAQUINA ||--o{ REPORTE_ANOMALIA : "presenta"
    USUARIO ||--o{ REPORTE_ANOMALIA : "reporta / confirma / revisa"
    TIPO_FALLA ||--o{ REPORTE_ANOMALIA : "categoriza"
    AI_USAGE ||--o| REPORTE_ANOMALIA : "estructura borrador"
    REPORTE_ANOMALIA ||--o{ REPORTE_ANOMALIA_SINTOMA : "describe"
    SINTOMA ||--o{ REPORTE_ANOMALIA_SINTOMA : "se manifiesta en"
    ORDEN_MANTENIMIENTO ||--o{ REPORTE_ANOMALIA : "atiende"

    MAQUINA ||--o{ ORDEN_MANTENIMIENTO : "recibe"
    COMPONENTE ||--o{ ORDEN_MANTENIMIENTO : "motiva orden sobre"
    USUARIO ||--o{ ORDEN_MANTENIMIENTO : "crea / supervisa / ejecuta"
    CAUSA_FALLA ||--o{ ORDEN_MANTENIMIENTO : "identifica causa raiz"
    TIPO_FALLA ||--o{ CAUSA_FALLA : "agrupa causas"
    AI_USAGE ||--o| ORDEN_MANTENIMIENTO : "asiste dictado cierre"

    ORDEN_MANTENIMIENTO ||--o{ ORDEN_ACTIVIDAD : "contiene"
    CATALOGO_ACTIVIDAD ||--o{ ORDEN_ACTIVIDAD : "estandariza"
    ORDEN_MANTENIMIENTO ||--o{ ORDEN_REPUESTO : "registra"
    CATALOGO_REPUESTO ||--o{ ORDEN_REPUESTO : "referencia"
    ORDEN_MANTENIMIENTO ||--o{ ORDEN_SERVICIO_EXTERNO : "contrata"
    ORDEN_MANTENIMIENTO ||--o{ ORDEN_HISTORIAL : "registra transiciones"
    USUARIO ||--o{ ORDEN_HISTORIAL : "cambia estado"

    ORDEN_MANTENIMIENTO ||--o{ ADJUNTO : "evidencia"
    REPORTE_ANOMALIA ||--o{ ADJUNTO : "adjunta audio o foto"
    USUARIO ||--o{ ADJUNTO : "sube"

    MAQUINA ||--o{ LECCION_APRENDIDA : "documenta caso"
    TIPO_MAQUINA ||--o{ LECCION_APRENDIDA : "generaliza a tipo"
    ORDEN_MANTENIMIENTO ||--o| LECCION_APRENDIDA : "origina leccion"
    TIPO_FALLA ||--o{ LECCION_APRENDIDA : "clasifica falla"
    CAUSA_FALLA ||--o{ LECCION_APRENDIDA : "asocia causa"
    USUARIO ||--o{ LECCION_APRENDIDA : "registra"
```

### 2.4 Telemetría IoT (MQTT), Semáforo de Salud, Alertas, Uso de IA y Notificaciones

```mermaid
erDiagram
    MAQUINA ||--o{ DISPOSITIVO_IOT : "monitoreada por"
    DISPOSITIVO_IOT ||--o{ LECTURA_SENSOR : "publica"
    MAQUINA ||--o{ LECTURA_SENSOR : "acumula historial"

    MAQUINA ||--o{ PUNTAJE_SALUD : "evalua salud"
    MAQUINA ||--o{ ALERTA_PREDICTIVA : "genera alerta"
    PUNTAJE_SALUD ||--o{ ALERTA_PREDICTIVA : "dispara por semaforo"
    LECTURA_SENSOR ||--o{ ALERTA_PREDICTIVA : "dispara por umbral"
    ORDEN_MANTENIMIENTO ||--o{ ALERTA_PREDICTIVA : "resuelve opcionalmente"
    USUARIO ||--o{ ALERTA_PREDICTIVA : "reconoce"

    USUARIO ||--o{ AI_USAGE : "consume IA"
    MAQUINA ||--o{ AI_USAGE : "contextualiza"

    NOTIFICACIONES_NOTIFICACION {
        bigint id PK
        uuid event_id "UK(event_id, destinatario_email)"
        varchar routing_key
        varchar destinatario_email "UK(event_id, destinatario_email)"
        bigint usuario_id_ref
        varchar plantilla
        varchar estado
        smallint intentos
        timestamptz enviada_en
    }
```

> **Nota sobre `notificaciones.notificacion`:** vive en la misma instancia PostgreSQL (ADR 0002), pero en su propio esquema `notificaciones` administrado exclusivamente por las migraciones de `simap-notifications` (ADR 0003; DDL independiente en [`schema-notifications.sql`](schema-notifications.sql)). No tiene claves foráneas físicas contra `public.usuario` ni `public.orden_mantenimiento`; se desacopla vía eventos JSON en RabbitMQ (`simap.events`, ver [`docs/eventos.md`](../eventos.md)) con idempotencia por par `(event_id, destinatario_email)`.

---

## 3. Decisión: Enums vs. Tablas de Catálogo

### Criterio aplicado

| Mecanismo | Cuándo usarlo | Cómo se implementa |
| :--- | :--- | :--- |
| **Enum** | Conjunto corto y cerrado de valores estables que gobierna directamente reglas de negocio, máquinas de estados o estándares físicos cerrados y **no requiere atributos propios** ni administración dinámica por el usuario. | `enum` tipado en el código de dominio (Java/TypeScript) + columna `VARCHAR` con restricción `CHECK` en PostgreSQL (evita bloqueos de `ALTER TYPE` en despliegues incrementales). |
| **Tabla de catálogo** | Clasificaciones que **crecen en el tiempo**, **llevan metadatos técnicos adicionales** (ej. temperatura máxima por clase de aislamiento, atributos para el asistente IA) o **deben ser administrables** desde la plataforma por el rol Administrador sin redesplegar código. | Tabla maestra en PostgreSQL con `id`, `codigo` (`UNIQUE`), `nombre`, metadatos propios y bandera `activo` (desactivación lógica). |

### 3.1 Clasificaciones definidas como ENUM

| Enum | Tabla(s) donde se usa | Valores permitidos | Justificación |
| :--- | :--- | :--- | :--- |
| `estado_maquina` | `maquina` | `PENDIENTE_ACTIVACION`, `ACTIVA`, `EN_MANTENIMIENTO`, `FUERA_DE_SERVICIO` | Máquina de estados fija exigida por las Reglas 3 (manual obligatorio) y 8 (correctiva en ejecución). |
| `tipo_alimentacion` | `maquina` | `CA`, `CC`, `MIXTA` | Clasificación eléctrica fundamental y cerrada (3 valores; *Investigación: Tipos de motores eléctricos*). |
| `fases_motor` | `maquina` | `TRIFASICO`, `MONOFASICO`, `NO_APLICA` | Conjunto físico cerrado de 3 valores; no crece ni requiere atributos propios. |
| `unidad_potencia` | `maquina` | `KW`, `HP` | Solo existen dos unidades estándar de potencia mecánica en placas de motores. |
| `tipo_conexion` | `maquina` | `ESTRELLA`, `TRIANGULO`, `ESTRELLA_TRIANGULO`, `DIRECTA` | Configuraciones estándar cerradas de bornera en motores eléctricos. |
| `regimen_servicio` | `maquina` | `S1`, `S2`, `S3`, `S4`, `S5`, `S6`, `S7`, `S8`, `S9`, `S10` | Estándar normativo cerrado IEC 60034-1 de ciclos de trabajo. |
| `clase_eficiencia` | `maquina` | `IE1`, `IE2`, `IE3`, `IE4`, `IE5` | Estándar normativo cerrado IEC 60034-30-1. |
| `unidad_intervalo` | `componente` | `DIAS`, `HORAS_USO` | Regla 4 fija exactamente dos criterios para intervalos preventivos. |
| `tipo_documento` | `documento_tecnico` | `MANUAL`, `PLANO`, `FICHA_TECNICA`, `PROCEDIMIENTO`, `OTRO` | Regla 3 evalúa directamente el valor `MANUAL` para habilitar la activación de la máquina. |
| `tipo_orden` | `orden_mantenimiento` | `PREVENTIVA`, `CORRECTIVA` | ADR 0007 restringe el sistema únicamente a estos dos tipos (se descartaron órdenes predictivas). |
| `estado_orden` | `orden_mantenimiento`, `orden_historial` | `PROGRAMADA`, `ASIGNADA`, `EN_EJECUCION`, `FINALIZADA`, `APROBADA`, `RECHAZADA` | Máquina de estados exacta y obligatoria definida en la Regla 6. |
| `prioridad` | `orden_mantenimiento` | `BAJA`, `MEDIA`, `ALTA`, `CRITICA` | Escala operativa corta y estable de 4 niveles. |
| `severidad` | `reporte_anomalia`, `alerta_predictiva` | `BAJA`, `MEDIA`, `ALTA`, `CRITICA` | Escala corta y estable de 4 niveles para criticidad de incidentes y alertas. |
| `estado_reporte_anomalia` | `reporte_anomalia` | `BORRADOR_IA`, `REPORTADA`, `EN_REVISION`, `CONVERTIDA_ORDEN`, `DESCARTADA`, `RESUELTA` | Ciclo de vida cerrado ligado a Reglas 10, 11 (anomalías abiertas en 30 días) y 12 (confirmación humana). |
| `origen_reporte` | `reporte_anomalia` | `FORMULARIO`, `VOZ_IA` | Distingue ingreso manual de captura por voz estructurada con IA (Regla 10). |
| `tipo_adjunto` | `adjunto` | `FOTO`, `PDF`, `AUDIO_VOZ`, `FACTURA`, `OTRO` | Clasificación corta de evidencias en S3; permite aplicar el tope de 60 s a `AUDIO_VOZ`. |
| `estado_dispositivo_iot` | `dispositivo_iot` | `ACTIVO`, `INACTIVO`, `DESCONECTADO` | Refleja el ciclo de vida y conectividad LWT (`online`/`offline`) del ESP32. |
| `origen_lectura` | `lectura_sensor` | `ESP32`, `SIMULADOR` | Contrato MQTT definido en *Decisiones de arquitectura* para separar telemetría física de pruebas. |
| `color_semaforo` | `puntaje_salud` | `VERDE`, `AMARILLO`, `ROJO` | Regla 11 fija exactamente tres bandas (70–100, 40–69, < 40). |
| `tipo_alerta` | `alerta_predictiva` | `SEMAFORO_AMARILLO`, `SEMAFORO_ROJO`, `UMBRAL_TEMPERATURA`, `UMBRAL_HUMEDAD`, `TENDENCIA_TERMICA`, `TENDENCIA_HUMEDAD`, `DESCONEXION_SENSOR` | Eventos cerrados evaluados por el motor determinista de salud y monitoreo. |
| `estado_alerta` | `alerta_predictiva` | `ACTIVA`, `RECONOCIDA`, `RESUELTA`, `DESCARTADA` | Flujo corto de atención de alertas por el supervisor. |
| `tipo_operacion_ia` | `ai_usage` | `ESTRUCTURACION_ANOMALIA`, `ESTRUCTURACION_CIERRE`, `ASISTENTE_TECNICO` | Corresponde exactamente a los 3 casos de uso de IA definidos en `CLAUDE.md` y ADR 0004. |
| `estado_operacion_ia` | `ai_usage` | `EXITOSA`, `TIMEOUT`, `RESPALDO`, `ERROR_ESQUEMA`, `ERROR` | Estados fijos de auditoría y resiliencia del servicio de IA (Módulo 7.7.c). |
| `tipo_dato_parametro` | `parametro_sistema` | `STRING`, `INTEGER`, `DECIMAL`, `BOOLEAN`, `JSON` | Tipos primitivos cerrados para tipar valores en `parametro_sistema`. |
| `estado_notificacion` | `notificaciones.notificacion` | `PENDIENTE`, `ENVIADA`, `FALLIDA`, `DLQ` | Ciclo de vida cerrado de entregas y reintentos vía Amazon SES y cola DLQ. |

### 3.2 Clasificaciones definidas como TABLAS DE CATÁLOGO

| Tabla de catálogo | Semilla inicial (MVP) | Justificación para ser tabla y no enum |
| :--- | :--- | :--- |
| `permiso` | 14 permisos IAM (`USUARIO_GESTIONAR`, `ROL_GESTIONAR`, `AREA_GESTIONAR`, `MAQUINA_GESTIONAR`, `DOCUMENTO_GESTIONAR`, `ORDEN_CREAR`, `ORDEN_EJECUTAR`, `ORDEN_APROBAR`, `ANOMALIA_REPORTAR`, `ANOMALIA_REVISAR`, `MAQUINA_VER`, `ASISTENTE_USAR`, `DASHBOARD_VER`, `AUDITORIA_VER`) | Catálogo fijo del sistema con módulo y descripción; requiere tabla para soportar la relación N:M (`rol_permiso`) con integridad referencial en roles configurables (Regla 2). |
| `area` | Definidas por el administrador de cada planta (CRUD) | Varía totalmente en cada planta industrial (plantas, bodegas, salones) y admite jerarquía (`area_padre_id`). |
| `tipo_maquina` | `MOTOR_ELECTRICO` | Decisión explícita del 16 de diciembre (`CLAUDE.md`): permite incorporar `GENERADOR` y `TRANSFORMADOR` después del MVP sin modificar el esquema. |
| `clase_aislamiento` | IEC 60085: `Y` (90 °C), `A` (105 °C), `E` (120 °C), `B` (130 °C), `F` (155 °C), `H` (180 °C) | Aporta un atributo técnico derivado (`temp_max_devanado_c`) crítico para calibrar umbrales de temperatura ESP32 y el semáforo de salud; sacarlo a catálogo evita dependencias transitivas (3FN). |
| `principio_funcionamiento` | `INDUCCION`, `SINCRONO`, `RELUCTANCIA_SINCRONA`, `RELUCTANCIA_CONMUTADA`, `PASO_A_PASO`, `CC_ESCOBILLAS`, `BLDC`, `UNIVERSAL` | Clasificación técnica de 8+ tecnologías que puede ampliarse y almacena atributos técnicos (`requiere_driver_o_vfd`, descripción) útiles para el asistente IA y los planes preventivos. |
| `construccion_rotor` | `JAULA_ARDILLA`, `ROTOR_BOBINADO`, `IMANES_PERMANENTES`, `CON_ESCOBILLAS`, `RELUCTANCIA`, `LINEAL` | Almacena atributos operativos (`tiene_escobillas`, `riesgo_desmagnetizacion`) que orientan automáticamente el mantenimiento preventivo y las alertas térmicas (ej. motores PMSM). |
| `sistema_control` | `ARRANQUE_DIRECTO`, `ARRANCADOR_SUAVE`, `VFD`, `SERVODRIVE`, `DRIVER_CC` | Puede crecer con nuevos accionamientos industriales y provee contexto técnico al diagnóstico (ej. corrientes parásitas en rodamientos con VFD). |
| `tipo_falla` | Categorías base (Rodamientos, Aislamiento/Devanado, Ventilación, Eléctrica/Sobrecarga, Escobillas/Conmutador, Mecánica) | Administrable por el Administrador; estandariza la clasificación de anomalías y lecciones aprendidas para reportes e indicadores. |
| `causa_falla` | Causas raíz frecuentes (Lubricación deficiente, Desalineación, Humedad/condensación, Sobrecalentamiento, Desgaste de escobillas, Obstrucción de ventilación, Sobrecarga) | Crece con la experiencia de planta; vinculable a `tipo_falla` y obligatoria en el cierre de órdenes correctivas (Regla 7). |
| `sintoma` | Síntomas observables (Sobrecalentamiento, Ruido anormal, Vibración excesiva, Olor a quemado, Disparo de protección, Chispas en escobillas, Humedad/condensación) | Catálogo extensible que estandariza la extracción estructurada desde notas de voz (Módulo 7.7.a) y facilita la consulta histórica. |
| `catalogo_actividad` | Actividades estándar (Lubricación de rodamientos, Medición de resistencia de aislamiento, Limpieza de ventilación, Inspección de escobillas, Verificación de bornes) | Crece según los procedimientos de cada planta y estandariza los checklists de `orden_actividad` (permitiendo también actividades libres). |
| `catalogo_repuesto` | Repuestos frecuentes sin stock ni costo (ej. rodamientos `6308-2Z`, escobillas de carbón, sellos, condensadores, ventiladores) | Evita duplicidad por texto libre en `orden_repuesto` y permite trazabilidad por referencia técnica sin violar la exclusión de bodega/costos. |

---

## 4. Catálogo de Relaciones (Cardinalidad y Justificación)

Cada relación del modelo incluye su cardinalidad exacta (`origen` → `destino`) y una línea de justificación ligada al dominio de SIMAP:

### 4.1 Seguridad, Usuarios, Configuración y Auditoría

| # | Relación | Cardinalidad | Justificación |
| :---: | :--- | :---: | :--- |
| 1 | `rol` → `rol_permiso` | `1 : 0..N` | Un rol configurable agrupa cero o más permisos del catálogo fijo (modelo IAM, Regla 2). |
| 2 | `permiso` → `rol_permiso` | `1 : 0..N` | Un permiso del catálogo fijo puede asignarse a múltiples roles distintos. |
| 3 | `rol` → `usuario` | `1 : 0..N` | Cada usuario tiene un único rol asignado que determina sus permisos en la plataforma; un rol aplica a muchos usuarios. |
| 4 | `usuario` → `token_activacion` | `1 : 0..N` | Un usuario puede recibir un enlace inicial de activación y eventuales reenvíos de invitación de un solo uso (Regla 1). |
| 5 | `usuario` → `parametro_sistema` | `1 : 0..N` | Permite auditar qué administrador modificó por última vez cada parámetro general o peso del semáforo. |
| 6 | `usuario` → `ai_cuota_usuario` (`usuario_id`) | `1 : 0..1` | Cada usuario tiene a lo sumo un registro de límite de consultas y tokens hacia la IA por ventana de tiempo (Regla 9). |
| 7 | `usuario` → `ai_cuota_usuario` (`actualizado_por`) | `1 : 0..N` | Registra qué administrador configuró o ajustó la cuota de consumo de IA de cada usuario. |
| 8 | `usuario` → `auditoria.registro_auditoria` *(ref. lógica)* | `1 : 0..N` | Un usuario origina múltiples eventos inmutables de auditoría; se mantiene referencia lógica para no acoplar borrados ni bloqueos sobre el esquema `auditoria` (ADR 0002). |

### 4.2 Inventario de Activos, Clasificación del Motor y Documentación Técnica

| # | Relación | Cardinalidad | Justificación |
| :---: | :--- | :---: | :--- |
| 9 | `area` → `area` (`area_padre_id`) | `0..1 : 0..N` | Permite organizar ubicaciones jerárquicas dentro de la planta (planta → bodega → salón) sin requerir mapa visual. |
| 10 | `area` → `maquina` | `1 : 0..N` | Cada máquina pertenece a un área específica de la planta y un área alberga cero o más máquinas. |
| 11 | `tipo_maquina` → `maquina` | `1 : 0..N` | Cada máquina corresponde a un tipo del catálogo (en el MVP `MOTOR_ELECTRICO`, extensible a generadores y transformadores). |
| 12 | `clase_aislamiento` → `maquina` | `0..1 : 0..N` | Vincula cada motor con su clase térmica IEC 60085 (`B`, `F`, `H`) para calibrar alertas térmicas sin duplicar la temperatura límite en `maquina`. |
| 13 | `principio_funcionamiento` → `maquina` | `0..1 : 0..N` | Clasifica el principio electromagnético del motor (inducción, síncrono, BLDC, etc.) de forma normalizada y reutilizable (nullable para futuros tipos no-motor). |
| 14 | `construccion_rotor` → `maquina` | `0..1 : 0..N` | Normaliza la arquitectura del rotor (jaula de ardilla, imanes permanentes, bobinado, etc.) para guiar preventivos y diagnósticos IA. |
| 15 | `sistema_control` → `maquina` | `0..1 : 0..N` | Identifica el tipo de accionamiento eléctrico (VFD, arranque directo, servodrive, etc.) para contextualizar fallas y mantenimiento. |
| 16 | `maquina` → `componente` | `1 : 0..N` | Una máquina se descompone en varios componentes críticos (rodamientos, devanado, ventilación, escobillas), cada uno con su propio intervalo preventivo (Regla 4). |
| 17 | `usuario` → `documento_tecnico` | `1 : 0..N` | Registra qué usuario (administrador o supervisor) cargó cada documento técnico al banco documental en S3. |
| 18 | `maquina` → `maquina_documento` | `1 : 0..N` | Una máquina requiere al menos un manual asociado para quedar `ACTIVA` (Regla 3) y puede tener múltiples documentos técnicos. |
| 19 | `documento_tecnico` → `maquina_documento` | `1 : 0..N` | Un mismo manual técnico (ej. mismo modelo de motor) puede compartirse entre varias máquinas sin duplicar el PDF ni su índice. |
| 20 | `documento_tecnico` → `documento_indice` | `1 : 0..N` | Cada manual se desglosa en entradas de índice (tema → rango de páginas) que el asistente IA consulta sin enviar PDFs completos. |

### 4.3 Reportes de Anomalía, Mantenimiento y Memoria de Planta

| # | Relación | Cardinalidad | Justificación |
| :---: | :--- | :---: | :--- |
| 21 | `maquina` → `reporte_anomalia` | `1 : 0..N` | Una máquina acumula cero o más reportes de fallas y anomalías a lo largo de su vida útil. |
| 22 | `usuario` → `reporte_anomalia` (`reportado_por`, `confirmado_por`, `revisado_por`) | `1 : 0..N` | Trazabilidad del operador que reporta, la persona que confirma el borrador IA (Regla 12) y el supervisor que revisa la anomalía. |
| 23 | `tipo_falla` → `reporte_anomalia` | `0..1 : 0..N` | Permite categorizar la anomalía reportada (opcional mientras el operador o el supervisor afina el diagnóstico). |
| 24 | `ai_usage` → `reporte_anomalia` | `0..1 : 0..1` | Enlaza un reporte generado por nota de voz con la traza exacta de la inferencia LLM que produjo el borrador estructurado. |
| 25 | `reporte_anomalia` → `reporte_anomalia_sintoma` | `1 : 0..N` | Un reporte de anomalía puede describir uno o varios síntomas observables extraídos del formulario o de la nota de voz. |
| 26 | `sintoma` → `reporte_anomalia_sintoma` | `1 : 0..N` | Un mismo síntoma del catálogo puede presentarse en múltiples reportes de anomalías. |
| 27 | `orden_mantenimiento` → `reporte_anomalia` | `0..1 : 0..N` | Una orden correctiva creada por el supervisor puede atender uno o varios reportes de anomalía relacionados sobre el mismo motor. |
| 28 | `maquina` → `orden_mantenimiento` | `1 : 0..N` | Cada orden de mantenimiento (preventiva o correctiva) se ejecuta sobre una máquina concreta y conforma su historial. |
| 29 | `componente` → `orden_mantenimiento` | `0..1 : 0..N` | Asocia una orden preventiva (o correctiva focalizada) al componente específico cuyo intervalo se cumplió o presentó falla (Reglas 4 y 5). |
| 30 | `usuario` → `orden_mantenimiento` (`creado_por`, `supervisor_id`, `tecnico_asignado_id`) | `0..1 : 0..N` | Identifica quién creó la orden (nulo si la generó automáticamente el intervalo preventivo), el supervisor responsable y el técnico asignado (Regla 5). |
| 31 | `tipo_falla` → `causa_falla` | `0..1 : 0..N` | Agrupa causas raíz frecuentes bajo su categoría de falla para facilitar la selección y el análisis técnico. |
| 32 | `causa_falla` → `orden_mantenimiento` | `0..1 : 0..N` | Identifica la causa raíz estandarizada, obligatoria al finalizar una orden correctiva (Regla 7). |
| 33 | `ai_usage` → `orden_mantenimiento` | `0..1 : 0..1` | Trazabilidad opcional cuando el técnico utiliza dictado de voz asistido por IA para estructurar el informe de cierre. |
| 34 | `orden_mantenimiento` → `orden_actividad` | `1 : 0..N` | Una orden se compone de múltiples actividades que deben completarse antes de pasar a `FINALIZADA` (Regla 7). |
| 35 | `catalogo_actividad` → `orden_actividad` | `0..1 : 0..N` | Permite estandarizar actividades desde el catálogo maestro sin impedir registrar actividades específicas en texto libre. |
| 36 | `orden_mantenimiento` → `orden_repuesto` | `1 : 0..N` | Registra los repuestos utilizados en la intervención (o cero filas si el técnico marca explícitamente `sin_repuestos = TRUE`, Regla 7). |
| 37 | `catalogo_repuesto` → `orden_repuesto` | `0..1 : 0..N` | Vincula el repuesto consumido con su referencia técnica estandarizada, admitiendo también repuestos no catalogados. |
| 38 | `orden_mantenimiento` → `orden_servicio_externo` | `1 : 0..N` | Documenta servicios contratados a terceros durante la intervención (o cero filas si `sin_servicios_externos = TRUE`, Regla 7). |
| 39 | `orden_mantenimiento` → `orden_historial` | `1 : 1..N` | Cada transición de estado de la orden (incluidos rechazos con motivo obligatorio, Regla 6) queda registrada cronológicamente. |
| 40 | `usuario` → `orden_historial` | `0..1 : 0..N` | Registra qué persona ejecutó cada cambio de estado de la orden (nulo solo si el alta inicial fue generada por el planificador preventivo). |
| 41 | `orden_mantenimiento` → `adjunto` | `0..1 : 0..N` | Una orden puede tener cero o más evidencias adjuntas en S3 (fotos, facturas, informes; opcionales según Regla 7). |
| 42 | `reporte_anomalia` → `adjunto` | `0..1 : 0..N` | Un reporte de anomalía puede adjuntar la nota de voz (máx. 60 s) o fotografías de soporte en S3 (Regla 10). |
| 43 | `usuario` → `adjunto` | `1 : 0..N` | Registra el usuario que cargó cada archivo adjunto al sistema. |
| 44 | `maquina` → `leccion_aprendida` | `0..1 : 0..N` | Documenta casos resueltos específicos de un motor para construir la memoria técnica de la planta. |
| 45 | `tipo_maquina` → `leccion_aprendida` | `1 : 0..N` | Permite que el asistente IA consulte soluciones aprendidas aplicables a toda una familia de máquinas (en MVP, motores eléctricos). |
| 46 | `orden_mantenimiento` → `leccion_aprendida` | `0..1 : 0..1` | Permite promover el cierre de una intervención relevante a una lección aprendida reutilizable sin duplicarla. |
| 47 | `tipo_falla` → `leccion_aprendida` | `0..1 : 0..N` | Clasifica las lecciones aprendidas por categoría de falla para acelerar búsquedas del asistente técnico. |
| 48 | `causa_falla` → `leccion_aprendida` | `0..1 : 0..N` | Relaciona la solución documentada con la causa raíz confirmada en campo. |
| 49 | `usuario` → `leccion_aprendida` | `1 : 0..N` | Identifica al técnico o supervisor que redactó la lección aprendida. |

### 4.4 Telemetría IoT, Semáforo, Alertas, IA y Notificaciones

| # | Relación | Cardinalidad | Justificación |
| :---: | :--- | :---: | :--- |
| 50 | `maquina` → `dispositivo_iot` | `1 : 0..N` | Una máquina puede ser monitoreada por uno o varios dispositivos ESP32 identificados por `identificador_dispositivo` (`deviceId` en el payload MQTT); el tópico se deriva de `maquina.codigo_interno`. |
| 51 | `dispositivo_iot` → `lectura_sensor` | `1 : 0..N` | Un ESP32 publica una serie temporal de lecturas; junto con `registrado_en` garantiza idempotencia ante reentregas QoS 1. |
| 52 | `maquina` → `lectura_sensor` | `1 : 0..N` | Preserva el historial de mediciones vinculado directamente al motor aunque el ESP32 sea reubicado a otro equipo en el futuro. |
| 53 | `maquina` → `puntaje_salud` | `1 : 0..N` | Almacena la evolución histórica del semáforo de salud (0–100) de cada motor y el desglose de factores aplicado (Regla 11). |
| 54 | `maquina` → `alerta_predictiva` | `1 : 0..N` | Cada alerta operativa o de salud pertenece a una máquina específica para orientar la decisión del supervisor. |
| 55 | `puntaje_salud` → `alerta_predictiva` | `0..1 : 0..N` | Referencia el cálculo exacto del semáforo que originó una alerta de cambio a amarillo o rojo. |
| 56 | `lectura_sensor` → `alerta_predictiva` | `0..1 : 0..N` | Referencia la lectura de temperatura/humedad específica que superó un umbral o disparó una tendencia anómala. |
| 57 | `orden_mantenimiento` → `alerta_predictiva` | `0..1 : 0..N` | Si el supervisor decide crear una orden tras revisar una alerta, queda trazado qué orden la atendió (ADR 0007). |
| 58 | `usuario` → `alerta_predictiva` | `0..1 : 0..N` | Registra qué supervisor reconoció o gestionó la alerta predictiva. |
| 59 | `usuario` → `ai_usage` | `1 : 0..N` | Registra cada consumo de IA por usuario para aplicar cuotas de consultas y tokens por ventana de tiempo (Regla 9). |
| 60 | `maquina` → `ai_usage` | `0..1 : 0..N` | Contextualiza cada invocación de IA (voz o asistente técnico) con la máquina consultada, complementando las trazas en Langfuse. |
| 61 | Eventos `simap.events` → `notificaciones.notificacion` *(asíncrona)* | `1 : 1..N` | Un evento en RabbitMQ (p. ej. `orden.estado_cambiado` con múltiples `destinatarios`) genera un correo por destinatario en `simap-notifications` con idempotencia por `(event_id, destinatario_email)`. |

---

## 5. Diccionario de Entidades Clave

### 5.1 Núcleo de Inventario: `area`, `tipo_maquina` y `maquina`

#### `area`
| Columna | Tipo PostgreSQL | Restricciones | Descripción |
| :--- | :--- | :--- | :--- |
| `id` | `BIGSERIAL` | `PK` | Identificador único del área. |
| `area_padre_id` | `BIGINT` | `NULL`, `FK -> area(id)`, `CHECK (area_padre_id <> id)` | Permite jerarquía planta → bodega → salón. |
| `codigo` | `VARCHAR(30)` | `NOT NULL`, `UNIQUE`, `ck_area_codigo_normalizado` | Código único que distingue mayúsculas y minúsculas. |
| `nombre` | `VARCHAR(120)` | `NOT NULL`, `ck_area_nombre_normalizado`, `uq_area_nombre_sin_mayusculas` | Nombre único sin distinguir mayúsculas y minúsculas, incluidas las áreas inactivas. |
| `descripcion` | `TEXT` | `NULL` | Detalle opcional de ubicación física. |
| `activo` | `BOOLEAN` | `NOT NULL DEFAULT TRUE` | Desactivación lógica (preserva historial). |
| `creado_en` / `actualizado_en` | `TIMESTAMPTZ` | `NOT NULL DEFAULT NOW()` | Auditoría temporal de registro. |

El nombre y el código se almacenan sin espacios exteriores de la propiedad Unicode `White_Space`. Conservan los espacios interiores y su escritura. Para buscar duplicados de nombre se aplica `lower` con la colación ICU raíz (`und-x-icu`) y se compara el resultado con la colación binaria `C`, sin eliminar acentos ni aplicar normalización Unicode adicional.

#### `tipo_maquina`
| Columna | Tipo PostgreSQL | Restricciones | Descripción |
| :--- | :--- | :--- | :--- |
| `id` | `BIGSERIAL` | `PK` | Identificador del tipo de máquina. |
| `codigo` | `VARCHAR(40)` | `NOT NULL`, `UNIQUE` | Código estable (`MOTOR_ELECTRICO` en MVP; futuro: `GENERADOR`, `TRANSFORMADOR`). |
| `nombre` | `VARCHAR(100)` | `NOT NULL` | Nombre visible del tipo de maquinaria. |
| `descripcion` | `TEXT` | `NULL` | Alcance técnico del tipo de equipo. |
| `activo` | `BOOLEAN` | `NOT NULL DEFAULT TRUE` | Habilita o deshabilita el tipo en formularios. |

#### `maquina` (identificación, QR, datos de placa y clasificación normalizada del motor)
| Grupo | Columna | Tipo PostgreSQL | Restricciones / Origen |
| :--- | :--- | :--- | :--- |
| **Identificación y ubicación** | `id` | `BIGSERIAL` | `PK` |
| | `area_id` | `BIGINT` | `NOT NULL`, `FK -> area(id)` |
| | `tipo_maquina_id` | `BIGINT` | `NOT NULL`, `FK -> tipo_maquina(id)` |
| | `codigo_interno` | `VARCHAR(50)` | `NOT NULL`, `UNIQUE` (usado también en tópico MQTT `simap/maquinas/<codigo>/lecturas`) |
| | `token_qr` | `UUID` | `NOT NULL`, `UNIQUE DEFAULT gen_random_uuid()` (Regla 10) |
| | `nombre` | `VARCHAR(150)` | `NOT NULL` (ej. "Motor bomba centrífuga #3") |
| | `fabricante` / `modelo` / `numero_serie` | `VARCHAR(100)` | `NULL` (`numero_serie` `UNIQUE`) |
| | `estado` | `VARCHAR(30)` | `NOT NULL DEFAULT 'PENDIENTE_ACTIVACION'`, `ENUM estado_maquina` (Reglas 3 y 8) |
| | `fecha_instalacion` | `DATE` | `NULL` |
| | `horas_uso_acumuladas` | `NUMERIC(12,2)` | `NOT NULL DEFAULT 0 CHECK (>= 0)` (Reglas 4 y 11) |
| **Clasificación del motor** (*Investigación §7.3*) | `tipo_alimentacion` | `VARCHAR(15)` | `NULL`, `ENUM tipo_alimentacion` (`CA`, `CC`, `MIXTA`) |
| | `fases` | `VARCHAR(15)` | `NULL`, `ENUM fases_motor` (`TRIFASICO`, `MONOFASICO`, `NO_APLICA`) |
| | `principio_funcionamiento_id` | `BIGINT` | `NULL`, `FK -> principio_funcionamiento(id)` |
| | `construccion_rotor_id` | `BIGINT` | `NULL`, `FK -> construccion_rotor(id)` |
| | `sistema_control_id` | `BIGINT` | `NULL`, `FK -> sistema_control(id)` |
| **Datos de placa** (*Investigación §6*) | `potencia_nominal` | `NUMERIC(10,2)` | `NULL CHECK (> 0)` |
| | `unidad_potencia` | `VARCHAR(5)` | `NULL`, `ENUM unidad_potencia` (`KW`, `HP`) |
| | `voltaje_nominal_v` | `NUMERIC(10,2)` | `NULL CHECK (> 0)` (tensión primaria) |
| | `voltaje_secundario_v` | `NUMERIC(10,2)` | `NULL CHECK (> 0)` (soporte doble tensión ej. 220/440 V) |
| | `tipo_conexion` | `VARCHAR(25)` | `NULL`, `ENUM tipo_conexion` (`ESTRELLA`, `TRIANGULO`, `ESTRELLA_TRIANGULO`, `DIRECTA`) |
| | `corriente_nominal_a` | `NUMERIC(10,2)` | `NULL CHECK (> 0)` (corriente a plena carga FLA) |
| | `corriente_secundaria_a` | `NUMERIC(10,2)` | `NULL CHECK (> 0)` (corriente FLA en segunda tensión) |
| | `frecuencia_hz` | `NUMERIC(6,2)` | `NULL CHECK (> 0)` (ej. 60 Hz en Colombia) |
| | `velocidad_nominal_rpm` | `INTEGER` | `NULL CHECK (> 0)` (ej. 1750 RPM) |
| | `factor_potencia` | `NUMERIC(3,2)` | `NULL CHECK (> 0 AND <= 1)` (cos φ, ej. 0.85) |
| | `clase_aislamiento_id` | `BIGINT` | `NULL`, `FK -> clase_aislamiento(id)` (**crítico** para alertas térmicas y semáforo) |
| | `grado_ip` | `VARCHAR(10)` | `NULL` (ej. `IP55`, `IP65`, **crítico** para riesgo por humedad) |
| | `factor_servicio` | `NUMERIC(3,2)` | `NULL CHECK (>= 1.00)` (ej. 1.00, 1.15) |
| | `regimen_servicio` | `VARCHAR(5)` | `NULL`, `ENUM regimen_servicio` (`S1`..`S10`) |
| | `clase_eficiencia` | `VARCHAR(5)` | `NULL`, `ENUM clase_eficiencia` (`IE1`..`IE5`) |
| | `carcasa` | `VARCHAR(40)` | `NULL` (frame IEC/NEMA, ej. `IEC 132M`) |
| | `rodamiento_delantero` | `VARCHAR(50)` | `NULL` (ej. `6308-2Z`) |
| | `rodamiento_trasero` | `VARCHAR(50)` | `NULL` (ej. `6308-2Z`) |
| **Umbrales y extensibilidad** | `umbral_temp_alerta_c` | `NUMERIC(5,2)` | `NULL` (calibración en carcasa por motor; < `umbral_temp_critica_c`) |
| | `umbral_temp_critica_c` | `NUMERIC(5,2)` | `NULL` (calibración crítica superficial) |
| | `umbral_humedad_max_pct` | `NUMERIC(5,2)` | `NULL CHECK (BETWEEN 0 AND 100)` |
| | `especificaciones_extra` | `JSONB` | `NULL` (atributos específicos futuros para generadores/transformadores) |

> **Validación de dominio para motores eléctricos:** las columnas específicas del motor permiten `NULL` a nivel DDL para que `maquina` admita futuros tipos (`GENERADOR`, `TRANSFORMADOR`), pero cuando `tipo_maquina.codigo = 'MOTOR_ELECTRICO'`, la entidad de dominio `Maquina` exige obligatoriamente la clasificación del motor y los datos mínimos de placa (potencia, unidad, tensión, corriente, frecuencia, velocidad y clase de aislamiento).

### 5.2 Resumen del resto de tablas del sistema

| Módulo (`simap-core` / servicio) | Tablas | Atributos clave de negocio |
| :--- | :--- | :--- |
| **Usuarios y roles** | `rol`, `permiso`, `rol_permiso`, `usuario`, `token_activacion`, `parametro_sistema` | `rol.es_sistema` protege `ADMINISTRADOR`; `token_activacion` asegura enlaces de un solo uso sin contraseñas en texto plano; `parametro_sistema` guarda configuración general y pesos calibrables del semáforo. |
| **Componentes y documentos** | `componente`, `documento_tecnico`, `maquina_documento`, `documento_indice` | `componente` tiene `unidad_intervalo` (`DIAS`/`HORAS_USO`) y `valor_intervalo`; `documento_indice` guarda `(tema, pagina_inicio, pagina_fin, palabras_clave, resumen)` para el asistente IA sin enviar PDFs completos. |
| **Mantenimientos y cierre** | `orden_mantenimiento`, `orden_actividad`, `orden_repuesto`, `orden_servicio_externo`, `adjunto`, `orden_historial`, `leccion_aprendida` | `orden_mantenimiento` incluye `tiempo_real_minutos`, `sin_repuestos`, `sin_servicios_externos`, `causa_falla_id`, `causa_falla_detalle`, `motivo_rechazo`; `orden_historial` audita toda transición de estado; `adjunto` valida pertenencia exclusiva a orden o reporte y límite de 60 s en `AUDIO_VOZ`. |
| **Reportes y QR** | `reporte_anomalia`, `reporte_anomalia_sintoma` | Mantiene `estado = 'BORRADOR_IA'` + `borrador_ia_json` + `transcripcion_voz` hasta confirmación humana (`confirmado_por`, `confirmado_en`); solo tras confirmación pasa a `REPORTADA` y puede convertirse en orden correctiva. |
| **Lecturas y semáforo** | `dispositivo_iot`, `lectura_sensor`, `puntaje_salud`, `alerta_predictiva` | `dispositivo_iot` omite `topico_mqtt` (se deriva de `maquina.codigo_interno`, 3FN) y se identifica por `identificador_dispositivo` (`deviceId` en payload); `lectura_sensor` aplica `UNIQUE(dispositivo_iot_id, registrado_en)` para idempotencia QoS 1, guarda `temperatura_c`, `humedad_relativa_pct`, `extra JSONB` y `recibido_en`; `puntaje_salud` guarda puntaje 0–100, color y snapshot `pesos_aplicados` + `detalle_factores`. |
| **Control de IA** | `ai_cuota_usuario`, `ai_usage` | `ai_cuota_usuario` define límites por ventana de tiempo por usuario; `ai_usage` registra tokens, latencia, modelo, fallback y `trace_id_langfuse`. |
| **Auditoría (esquema `auditoria`)** | `auditoria.registro_auditoria` | Esquema independiente solo `INSERT`/`SELECT`, columna `detalle JSONB` e índice compuesto `(entidad, entidad_id, registrado_en DESC)`. |
| **Notificaciones (`simap-notifications`)** | `notificaciones.notificacion` | Esquema propio en [`schema-notifications.sql`](schema-notifications.sql) desacoplado de `simap-core`; `UNIQUE (event_id, destinatario_email)` para idempotencia multi-destinatario, `routing_key`, `plantilla`, `intentos`, `message_id_ses`, estado `PENDIENTE`, `ENVIADA`, `FALLIDA`, `DLQ`. |

---

## 6. Cumplimiento de las 12 Reglas de Negocio y 3FN

| Regla (`CLAUDE.md`) | Soporte en el modelo de datos | Validación complementaria en `domain/` |
| :---: | :--- | :--- |
| **1** | `usuario.contrasena_hash` nullable hasta activación + tabla `token_activacion` (`token_hash`, `expira_en`, `usado_en`). | Sin endpoint de registro público; invalidar tokens previos al reenviar invitación. |
| **2** | `permiso` (catálogo fijo), `rol` (`es_sistema`, `es_plantilla`), `rol_permiso` (sembrado con la matriz por defecto), `usuario.rol_id`. | Impedir editar/borrar `ADMINISTRADOR`; garantizar siempre ≥ 1 usuario activo con `ROL_GESTIONAR`. El usuario semilla inicial `ADMINISTRADOR` se crea al iniciar `simap-core` leyendo credenciales por entorno (nunca en el DDL). |
| **3** | `maquina.estado` inicia en `PENDIENTE_ACTIVACION`; relación `maquina_documento` → `documento_tecnico` (`tipo_documento = 'MANUAL'`). | Bloquear transición a `ACTIVA` si no existe al menos un documento de tipo `MANUAL` asociado. |
| **4** | `componente` con `unidad_intervalo` (`DIAS`/`HORAS_USO`), `valor_intervalo`, `ultimo_mantenimiento_en`, `horas_ultimo_mantenimiento`. | Calcular vencimiento según días transcurridos o delta de `maquina.horas_uso_acumuladas`. |
| **5** | `orden_mantenimiento` con `generada_automaticamente`, `supervisor_id`, `tecnico_asignado_id`. | El planificador crea la preventiva en `PROGRAMADA`; solo un usuario con `ORDEN_CREAR` programa/asigna; la IA nunca escribe órdenes. |
| **6** | `orden_mantenimiento.estado` + `motivo_rechazo` + `orden_historial` con `CHECK` de motivo obligatorio en `RECHAZADA`. | Máquina de estados estricta (`PROGRAMADA → ASIGNADA → EN_EJECUCION → FINALIZADA → APROBADA`, o `RECHAZADA → EN_EJECUCION`). |
| **7** | `tiempo_real_minutos`, `sin_repuestos`, `sin_servicios_externos`, `causa_falla_id`, `causa_falla_detalle`, `orden_actividad.completada`, `orden_repuesto`, `orden_servicio_externo`, `adjunto` opcional + red de seguridad `CHECK` en BD para tiempo real y causa de falla en correctivas finalizadas/aprobadas. | Verificar al finalizar: todas las actividades completas, tiempo real > 0, (repuestos > 0 o `sin_repuestos`), (servicios > 0 o `sin_servicios_externos`) y causa obligatoria si es `CORRECTIVA`. |
| **8** | `maquina.estado = 'EN_MANTENIMIENTO'`. | Al iniciar una orden `CORRECTIVA` (`EN_EJECUCION`), pasar la máquina a `EN_MANTENIMIENTO`; al aprobarla (`APROBADA`), retornarla a `ACTIVA` si no hay otra correctiva abierta. |
| **9** | `ai_cuota_usuario` + `ai_usage` indexado por `(usuario_id, creado_en DESC)`. | Consultar consumo acumulado en la ventana activa antes de invocar al microservicio de IA (`simap-ai`). |
| **10** | `maquina.token_qr` (`UUID UNIQUE`), `reporte_anomalia` (`origen`, `estado = 'BORRADOR_IA'`, `transcripcion_voz`, `borrador_ia_json`), `adjunto.duracion_segundos <= 60`. | Exigir autenticación al abrir QR; redirigir por permiso (operador → reportar; técnico/supervisor → ficha). |
| **11** | `puntaje_salud` (`puntaje_total`, `color`, 3 penalizaciones, `pesos_aplicados JSONB`, `detalle_factores JSONB`) + `parametro_sistema` para pesos calibrables. | Cálculo determinista puro en dominio: `100 − mant(≤40) − anom(10×n, ≤30) − sens(≤30)`; bandas Verde 70–100, Amarillo 40–69, Rojo < 40. |
| **12** | Restricciones `CHECK` en `reporte_anomalia`: un `BORRADOR_IA` nunca puede vincularse a una orden hasta registrar `confirmado_por` y `confirmado_en`. | Ninguna salida del servicio de IA muta entidades operativas sin acción explícita de confirmación humana. |

### Verificación de Tercera Forma Normal (3FN)

1. **1FN (atomicidad):** no existen listas separadas por comas ni grupos repetitivos; síntomas, permisos, manuales, actividades, repuestos y servicios externos están modelados en tablas hijas/asociativas. `JSONB` se restringe exclusivamente a metadatos semiestructurados y extensibles acordados en ADR 0002 (`lectura_sensor.extra`, `maquina.especificaciones_extra`, `puntaje_salud.detalle_factores`, `auditoria.registro_auditoria.detalle`, `reporte_anomalia.borrador_ia_json`).
2. **2FN (dependencia funcional completa):** todas las tablas con clave compuesta (`rol_permiso`, `maquina_documento`, `reporte_anomalia_sintoma`) no contienen atributos no-clave con dependencia parcial.
3. **3FN (sin dependencias transitivas) e integridad referencial cruzada:**
   - La temperatura máxima admisible del devanado depende de `clase_aislamiento`, no directamente de `maquina` → extraída a `clase_aislamiento`.
   - Los atributos constructivos del motor (`tiene_escobillas`, `riesgo_desmagnetizacion`, `requiere_driver_o_vfd`) viven en `construccion_rotor` y `principio_funcionamiento`, no duplicados en `maquina`.
   - `dispositivo_iot` no almacena `topico_mqtt`, pues el tópico de lecturas (`simap/maquinas/<codigo_interno>/lecturas`) depende transitivamente de `maquina.codigo_interno` y el tópico LWT de `identificador_dispositivo`; así se preserva 3FN y se admiten múltiples ESP32 en una misma máquina.
   - `lectura_sensor.maquina_id` es una desnormalización controlada e intencional (referencia histórica inmutable): registra qué motor estaba siendo medido en ese instante, incluso si el ESP32 (`dispositivo_iot`) es reasignado a otro motor posteriormente.
   - **Claves foráneas compuestas (`MATCH SIMPLE`):** para garantizar consistencia entre entidades relacionadas también en BD (además de `domain/`), `orden_mantenimiento(componente_id, maquina_id)` referencia a `componente(id, maquina_id)`, `reporte_anomalia(orden_mantenimiento_id, maquina_id)` referencia a `orden_mantenimiento(id, maquina_id)` y `leccion_aprendida(maquina_id, tipo_maquina_id)` referencia a `maquina(id, tipo_maquina_id)`.

---

## 7. Alineación con la Arquitectura Hexagonal y Microservicios

- **Propiedad de datos por servicio:**
  - `apps/simap-core` es dueño exclusivo de los esquemas `public` y `auditoria` ([`schema.sql`](schema.sql)). Las entidades JPA residen en `<modulo>/infrastructure/persistence/` y se mapean hacia entidades puras en `<modulo>/domain/` sin anotaciones JPA ni Spring.
  - `apps/simap-notifications` es dueño exclusivo del esquema `notificaciones` ([`schema-notifications.sql`](schema-notifications.sql)) dentro de la misma instancia PostgreSQL de RDS (ADR 0002), con migraciones y credenciales independientes de `simap-core` (ADR 0003) y desacoplado mediante eventos RabbitMQ (`simap.events`).
  - `apps/simap-ai` y `apps/simap-ai-audit` no acceden directamente a la base de `simap-core`; `simap-core` persiste el control de cuotas (`ai_cuota_usuario`, `ai_usage`) y enlaza `trace_id_langfuse` como referencia de auditoría.
- **Particionamiento futuro (ADR 0002):** `lectura_sensor` y `auditoria.registro_auditoria` están diseñadas con `registrado_en TIMESTAMPTZ NOT NULL` e índices descendentes para habilitar particionamiento mensual nativo en PostgreSQL sin cambiar las consultas de negocio.
