-- ============================================================================
-- SIMAP - Migración Flyway V1: Esquema inicial de simap-core (PostgreSQL 16+)
-- Esquemas propiedad exclusiva de apps/simap-core: public (37 tablas) y
-- auditoria (1 tabla de solo inserción).
-- Compatible con Docker Compose (postgres:16-alpine) y Amazon RDS PostgreSQL.
-- Referencia: docs/datos/schema.sql y docs/datos/modelo-datos.md
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;

CREATE SCHEMA IF NOT EXISTS auditoria;

-- ============================================================================
-- 1. SEGURIDAD, ROLES (IAM), USUARIOS Y CONFIGURACIÓN
-- ============================================================================

CREATE TABLE rol (
    id              BIGSERIAL PRIMARY KEY,
    nombre          VARCHAR(60) NOT NULL UNIQUE,
    descripcion     TEXT NOT NULL,
    es_sistema      BOOLEAN NOT NULL DEFAULT FALSE,
    es_plantilla    BOOLEAN NOT NULL DEFAULT FALSE,
    activo          BOOLEAN NOT NULL DEFAULT TRUE,
    creado_en       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    actualizado_en  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE permiso (
    id              BIGSERIAL PRIMARY KEY,
    codigo          VARCHAR(60) NOT NULL UNIQUE,
    modulo          VARCHAR(50) NOT NULL,
    descripcion     TEXT NOT NULL
);

CREATE TABLE rol_permiso (
    rol_id          BIGINT NOT NULL REFERENCES rol(id) ON DELETE CASCADE,
    permiso_id      BIGINT NOT NULL REFERENCES permiso(id) ON DELETE CASCADE,
    PRIMARY KEY (rol_id, permiso_id)
);

CREATE TABLE usuario (
    id              BIGSERIAL PRIMARY KEY,
    rol_id          BIGINT NOT NULL REFERENCES rol(id) ON DELETE RESTRICT,
    nombre_completo VARCHAR(150) NOT NULL,
    correo          VARCHAR(150) NOT NULL UNIQUE,
    contrasena_hash VARCHAR(255) NULL,
    activo          BOOLEAN NOT NULL DEFAULT FALSE,
    activado_en     TIMESTAMPTZ NULL,
    creado_en       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    actualizado_en  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_usuario_rol ON usuario(rol_id);
CREATE INDEX idx_usuario_activo ON usuario(activo);

CREATE TABLE token_activacion (
    id              BIGSERIAL PRIMARY KEY,
    usuario_id      BIGINT NOT NULL REFERENCES usuario(id) ON DELETE CASCADE,
    token_hash      VARCHAR(128) NOT NULL UNIQUE,
    expira_en       TIMESTAMPTZ NOT NULL,
    usado_en        TIMESTAMPTZ NULL,
    creado_en       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (expira_en > creado_en)
);

CREATE INDEX idx_token_activacion_usuario ON token_activacion(usuario_id, creado_en DESC);

CREATE TABLE parametro_sistema (
    clave           VARCHAR(100) PRIMARY KEY,
    valor           TEXT NOT NULL,
    tipo_dato       VARCHAR(20) NOT NULL
                    CHECK (tipo_dato IN ('STRING', 'INTEGER', 'DECIMAL', 'BOOLEAN', 'JSON')),
    descripcion     TEXT NOT NULL,
    actualizado_por BIGINT NULL REFERENCES usuario(id) ON DELETE SET NULL,
    actualizado_en  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ============================================================================
-- 2. CATÁLOGOS DE CLASIFICACIÓN DE ACTIVOS Y MOTORES
-- ============================================================================

CREATE TABLE area (
    id              BIGSERIAL PRIMARY KEY,
    area_padre_id   BIGINT NULL REFERENCES area(id) ON DELETE RESTRICT,
    codigo          VARCHAR(30) NOT NULL UNIQUE,
    nombre          VARCHAR(120) NOT NULL,
    descripcion     TEXT NULL,
    activo          BOOLEAN NOT NULL DEFAULT TRUE,
    creado_en       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    actualizado_en  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (area_padre_id IS NULL OR area_padre_id <> id)
);

CREATE INDEX idx_area_padre ON area(area_padre_id);

CREATE TABLE tipo_maquina (
    id              BIGSERIAL PRIMARY KEY,
    codigo          VARCHAR(40) NOT NULL UNIQUE,
    nombre          VARCHAR(100) NOT NULL,
    descripcion     TEXT NULL,
    activo          BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE clase_aislamiento (
    id                  BIGSERIAL PRIMARY KEY,
    codigo              VARCHAR(10) NOT NULL UNIQUE,
    nombre              VARCHAR(60) NOT NULL,
    temp_max_devanado_c SMALLINT NOT NULL CHECK (temp_max_devanado_c > 0),
    descripcion         TEXT NULL,
    activo              BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE principio_funcionamiento (
    id                    BIGSERIAL PRIMARY KEY,
    codigo                VARCHAR(40) NOT NULL UNIQUE,
    nombre                VARCHAR(100) NOT NULL,
    requiere_driver_o_vfd BOOLEAN NOT NULL DEFAULT FALSE,
    descripcion           TEXT NULL,
    activo                BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE construccion_rotor (
    id                      BIGSERIAL PRIMARY KEY,
    codigo                  VARCHAR(40) NOT NULL UNIQUE,
    nombre                  VARCHAR(100) NOT NULL,
    tiene_escobillas        BOOLEAN NOT NULL DEFAULT FALSE,
    riesgo_desmagnetizacion BOOLEAN NOT NULL DEFAULT FALSE,
    descripcion             TEXT NULL,
    activo                  BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE sistema_control (
    id              BIGSERIAL PRIMARY KEY,
    codigo          VARCHAR(40) NOT NULL UNIQUE,
    nombre          VARCHAR(100) NOT NULL,
    descripcion     TEXT NULL,
    activo          BOOLEAN NOT NULL DEFAULT TRUE
);

-- ============================================================================
-- 3. INVENTARIO DE MÁQUINAS, COMPONENTES Y DOCUMENTACIÓN TÉCNICA
-- ============================================================================

CREATE TABLE maquina (
    id                          BIGSERIAL PRIMARY KEY,
    area_id                     BIGINT NOT NULL REFERENCES area(id) ON DELETE RESTRICT,
    tipo_maquina_id             BIGINT NOT NULL REFERENCES tipo_maquina(id) ON DELETE RESTRICT,
    codigo_interno              VARCHAR(50) NOT NULL UNIQUE,
    token_qr                    UUID NOT NULL UNIQUE DEFAULT gen_random_uuid(),
    nombre                      VARCHAR(150) NOT NULL,
    fabricante                  VARCHAR(100) NULL,
    modelo                      VARCHAR(100) NULL,
    numero_serie                VARCHAR(100) NULL UNIQUE,
    estado                      VARCHAR(30) NOT NULL DEFAULT 'PENDIENTE_ACTIVACION'
                                CHECK (estado IN ('PENDIENTE_ACTIVACION', 'ACTIVA', 'EN_MANTENIMIENTO', 'FUERA_DE_SERVICIO')),
    fecha_instalacion           DATE NULL,
    horas_uso_acumuladas        NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (horas_uso_acumuladas >= 0),

    -- Clasificación normalizada del motor (Investigación: Tipos de motores eléctricos §7.3)
    tipo_alimentacion           VARCHAR(15) NULL
                                CHECK (tipo_alimentacion IS NULL OR tipo_alimentacion IN ('CA', 'CC', 'MIXTA')),
    fases                       VARCHAR(15) NULL
                                CHECK (fases IS NULL OR fases IN ('TRIFASICO', 'MONOFASICO', 'NO_APLICA')),
    principio_funcionamiento_id BIGINT NULL REFERENCES principio_funcionamiento(id) ON DELETE RESTRICT,
    construccion_rotor_id       BIGINT NULL REFERENCES construccion_rotor(id) ON DELETE RESTRICT,
    sistema_control_id          BIGINT NULL REFERENCES sistema_control(id) ON DELETE RESTRICT,

    -- Datos de placa de identificación (Investigación: Tipos de motores eléctricos §6)
    potencia_nominal            NUMERIC(10, 2) NULL CHECK (potencia_nominal IS NULL OR potencia_nominal > 0),
    unidad_potencia             VARCHAR(5) NULL
                                CHECK (unidad_potencia IS NULL OR unidad_potencia IN ('KW', 'HP')),
    voltaje_nominal_v           NUMERIC(10, 2) NULL CHECK (voltaje_nominal_v IS NULL OR voltaje_nominal_v > 0),
    voltaje_secundario_v        NUMERIC(10, 2) NULL CHECK (voltaje_secundario_v IS NULL OR voltaje_secundario_v > 0),
    tipo_conexion               VARCHAR(25) NULL
                                CHECK (tipo_conexion IS NULL OR tipo_conexion IN ('ESTRELLA', 'TRIANGULO', 'ESTRELLA_TRIANGULO', 'DIRECTA')),
    corriente_nominal_a         NUMERIC(10, 2) NULL CHECK (corriente_nominal_a IS NULL OR corriente_nominal_a > 0),
    corriente_secundaria_a      NUMERIC(10, 2) NULL CHECK (corriente_secundaria_a IS NULL OR corriente_secundaria_a > 0),
    frecuencia_hz               NUMERIC(6, 2) NULL CHECK (frecuencia_hz IS NULL OR frecuencia_hz > 0),
    velocidad_nominal_rpm       INTEGER NULL CHECK (velocidad_nominal_rpm IS NULL OR velocidad_nominal_rpm > 0),
    factor_potencia             NUMERIC(3, 2) NULL CHECK (factor_potencia IS NULL OR (factor_potencia > 0 AND factor_potencia <= 1)),
    clase_aislamiento_id        BIGINT NULL REFERENCES clase_aislamiento(id) ON DELETE RESTRICT,
    grado_ip                    VARCHAR(10) NULL,
    factor_servicio             NUMERIC(3, 2) NULL CHECK (factor_servicio IS NULL OR factor_servicio >= 1.00),
    regimen_servicio            VARCHAR(5) NULL
                                CHECK (regimen_servicio IS NULL OR regimen_servicio IN ('S1', 'S2', 'S3', 'S4', 'S5', 'S6', 'S7', 'S8', 'S9', 'S10')),
    clase_eficiencia            VARCHAR(5) NULL
                                CHECK (clase_eficiencia IS NULL OR clase_eficiencia IN ('IE1', 'IE2', 'IE3', 'IE4', 'IE5')),
    carcasa                     VARCHAR(40) NULL,
    rodamiento_delantero        VARCHAR(50) NULL,
    rodamiento_trasero          VARCHAR(50) NULL,

    -- Umbrales calibrables de monitoreo en carcasa y extensibilidad futura
    umbral_temp_alerta_c        NUMERIC(5, 2) NULL,
    umbral_temp_critica_c       NUMERIC(5, 2) NULL,
    umbral_humedad_max_pct      NUMERIC(5, 2) NULL CHECK (umbral_humedad_max_pct IS NULL OR (umbral_humedad_max_pct >= 0 AND umbral_humedad_max_pct <= 100)),
    especificaciones_extra      JSONB NULL,

    creado_en                   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    actualizado_en              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (id, tipo_maquina_id),
    CHECK (
        umbral_temp_alerta_c IS NULL
        OR umbral_temp_critica_c IS NULL
        OR umbral_temp_critica_c > umbral_temp_alerta_c
    )
);

CREATE INDEX idx_maquina_area ON maquina(area_id);
CREATE INDEX idx_maquina_tipo ON maquina(tipo_maquina_id);
CREATE INDEX idx_maquina_estado ON maquina(estado);

CREATE TABLE componente (
    id                         BIGSERIAL PRIMARY KEY,
    maquina_id                 BIGINT NOT NULL REFERENCES maquina(id) ON DELETE RESTRICT,
    nombre                     VARCHAR(120) NOT NULL,
    descripcion                TEXT NULL,
    unidad_intervalo           VARCHAR(15) NOT NULL
                               CHECK (unidad_intervalo IN ('DIAS', 'HORAS_USO')),
    valor_intervalo            INTEGER NOT NULL CHECK (valor_intervalo > 0),
    ultimo_mantenimiento_en    TIMESTAMPTZ NULL,
    horas_ultimo_mantenimiento NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (horas_ultimo_mantenimiento >= 0),
    activo                     BOOLEAN NOT NULL DEFAULT TRUE,
    creado_en                  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    actualizado_en             TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (id, maquina_id)
);

CREATE INDEX idx_componente_maquina ON componente(maquina_id);

CREATE TABLE documento_tecnico (
    id               BIGSERIAL PRIMARY KEY,
    codigo_documento VARCHAR(80) NOT NULL UNIQUE,
    titulo           VARCHAR(200) NOT NULL,
    tipo_documento   VARCHAR(25) NOT NULL DEFAULT 'MANUAL'
                     CHECK (tipo_documento IN ('MANUAL', 'PLANO', 'FICHA_TECNICA', 'PROCEDIMIENTO', 'OTRO')),
    fabricante       VARCHAR(100) NULL,
    version          VARCHAR(30) NULL,
    s3_key           VARCHAR(500) NOT NULL UNIQUE,
    total_paginas    INTEGER NOT NULL CHECK (total_paginas > 0),
    cargado_por      BIGINT NOT NULL REFERENCES usuario(id) ON DELETE RESTRICT,
    creado_en        TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE maquina_documento (
    maquina_id           BIGINT NOT NULL REFERENCES maquina(id) ON DELETE CASCADE,
    documento_tecnico_id BIGINT NOT NULL REFERENCES documento_tecnico(id) ON DELETE CASCADE,
    PRIMARY KEY (maquina_id, documento_tecnico_id)
);

CREATE TABLE documento_indice (
    id                   BIGSERIAL PRIMARY KEY,
    documento_tecnico_id BIGINT NOT NULL REFERENCES documento_tecnico(id) ON DELETE CASCADE,
    codigo_seccion       VARCHAR(40) NULL,
    tema                 VARCHAR(250) NOT NULL,
    pagina_inicio        INTEGER NOT NULL CHECK (pagina_inicio >= 1),
    pagina_fin           INTEGER NOT NULL CHECK (pagina_fin >= pagina_inicio),
    palabras_clave       TEXT NULL,
    resumen              TEXT NULL
);

CREATE INDEX idx_documento_indice_doc ON documento_indice(documento_tecnico_id, pagina_inicio);

-- ============================================================================
-- 4. CATÁLOGOS OPERATIVOS DE FALLAS, ACTIVIDADES Y REPUESTOS
-- ============================================================================

CREATE TABLE tipo_falla (
    id              BIGSERIAL PRIMARY KEY,
    codigo          VARCHAR(40) NOT NULL UNIQUE,
    nombre          VARCHAR(120) NOT NULL,
    descripcion     TEXT NULL,
    activo          BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE causa_falla (
    id              BIGSERIAL PRIMARY KEY,
    tipo_falla_id   BIGINT NULL REFERENCES tipo_falla(id) ON DELETE SET NULL,
    codigo          VARCHAR(40) NOT NULL UNIQUE,
    nombre          VARCHAR(150) NOT NULL,
    descripcion     TEXT NULL,
    activo          BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE INDEX idx_causa_falla_tipo ON causa_falla(tipo_falla_id);

CREATE TABLE sintoma (
    id              BIGSERIAL PRIMARY KEY,
    codigo          VARCHAR(40) NOT NULL UNIQUE,
    nombre          VARCHAR(120) NOT NULL,
    descripcion     TEXT NULL,
    activo          BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE catalogo_actividad (
    id              BIGSERIAL PRIMARY KEY,
    codigo          VARCHAR(40) NOT NULL UNIQUE,
    nombre          VARCHAR(150) NOT NULL,
    descripcion     TEXT NULL,
    activo          BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE catalogo_repuesto (
    id              BIGSERIAL PRIMARY KEY,
    codigo          VARCHAR(60) NOT NULL UNIQUE,
    nombre          VARCHAR(150) NOT NULL,
    unidad_medida   VARCHAR(30) NOT NULL DEFAULT 'UNIDAD',
    descripcion     TEXT NULL,
    activo          BOOLEAN NOT NULL DEFAULT TRUE
);

-- ============================================================================
-- 5. CONTROL DE CONSUMO DE IA (trazas detalladas en Langfuse)
-- ============================================================================

CREATE TABLE ai_cuota_usuario (
    usuario_id      BIGINT PRIMARY KEY REFERENCES usuario(id) ON DELETE CASCADE,
    max_consultas   INTEGER NOT NULL CHECK (max_consultas > 0),
    max_tokens      INTEGER NOT NULL CHECK (max_tokens > 0),
    ventana_minutos INTEGER NOT NULL DEFAULT 1440 CHECK (ventana_minutos > 0),
    actualizado_por BIGINT NULL REFERENCES usuario(id) ON DELETE SET NULL,
    actualizado_en  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE ai_usage (
    id                BIGSERIAL PRIMARY KEY,
    usuario_id        BIGINT NOT NULL REFERENCES usuario(id) ON DELETE RESTRICT,
    maquina_id        BIGINT NULL REFERENCES maquina(id) ON DELETE SET NULL,
    tipo_operacion    VARCHAR(40) NOT NULL
                      CHECK (tipo_operacion IN ('ESTRUCTURACION_ANOMALIA', 'ESTRUCTURACION_CIERRE', 'ASISTENTE_TECNICO')),
    modelo            VARCHAR(100) NOT NULL,
    version_prompt    VARCHAR(50) NULL,
    tokens_entrada    INTEGER NOT NULL DEFAULT 0 CHECK (tokens_entrada >= 0),
    tokens_salida     INTEGER NOT NULL DEFAULT 0 CHECK (tokens_salida >= 0),
    latencia_ms       INTEGER NOT NULL CHECK (latencia_ms >= 0),
    estado            VARCHAR(25) NOT NULL
                      CHECK (estado IN ('EXITOSA', 'TIMEOUT', 'RESPALDO', 'ERROR_ESQUEMA', 'ERROR')),
    uso_respaldo      BOOLEAN NOT NULL DEFAULT FALSE,
    trace_id_langfuse VARCHAR(120) NULL,
    creado_en         TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_ai_usage_usuario_fecha ON ai_usage(usuario_id, creado_en DESC);
CREATE INDEX idx_ai_usage_maquina ON ai_usage(maquina_id);

-- ============================================================================
-- 6. MANTENIMIENTO PREVENTIVO/CORRECTIVO, ANOMALÍAS Y MEMORIA DE PLANTA
-- ============================================================================

CREATE TABLE orden_mantenimiento (
    id                       BIGSERIAL PRIMARY KEY,
    maquina_id               BIGINT NOT NULL REFERENCES maquina(id) ON DELETE RESTRICT,
    componente_id            BIGINT NULL,
    tipo                     VARCHAR(20) NOT NULL
                             CHECK (tipo IN ('PREVENTIVA', 'CORRECTIVA')),
    prioridad                VARCHAR(20) NOT NULL DEFAULT 'MEDIA'
                             CHECK (prioridad IN ('BAJA', 'MEDIA', 'ALTA', 'CRITICA')),
    estado                   VARCHAR(20) NOT NULL DEFAULT 'PROGRAMADA'
                             CHECK (estado IN ('PROGRAMADA', 'ASIGNADA', 'EN_EJECUCION', 'FINALIZADA', 'APROBADA', 'RECHAZADA')),
    generada_automaticamente BOOLEAN NOT NULL DEFAULT FALSE,
    titulo                   VARCHAR(180) NOT NULL,
    descripcion              TEXT NOT NULL,
    fecha_programada         TIMESTAMPTZ NOT NULL,
    fecha_inicio_real        TIMESTAMPTZ NULL,
    fecha_fin_real           TIMESTAMPTZ NULL,
    tiempo_real_minutos      INTEGER NULL CHECK (tiempo_real_minutos IS NULL OR tiempo_real_minutos > 0),

    creado_por               BIGINT NULL REFERENCES usuario(id) ON DELETE RESTRICT,
    supervisor_id            BIGINT NULL REFERENCES usuario(id) ON DELETE SET NULL,
    tecnico_asignado_id      BIGINT NULL REFERENCES usuario(id) ON DELETE SET NULL,

    -- Campos de cierre (Regla 7) y rechazo (Regla 6)
    causa_falla_id           BIGINT NULL REFERENCES causa_falla(id) ON DELETE RESTRICT,
    causa_falla_detalle      TEXT NULL,
    sin_repuestos            BOOLEAN NOT NULL DEFAULT FALSE,
    sin_servicios_externos   BOOLEAN NOT NULL DEFAULT FALSE,
    observaciones_cierre     TEXT NULL,
    motivo_rechazo           TEXT NULL,
    ai_usage_cierre_id       BIGINT NULL UNIQUE REFERENCES ai_usage(id) ON DELETE SET NULL,

    creado_en                TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    actualizado_en           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (id, maquina_id),
    -- Garantiza que si se indica componente_id, pertenezca a la misma maquina_id (MATCH SIMPLE permite NULL)
    FOREIGN KEY (componente_id, maquina_id) REFERENCES componente(id, maquina_id) ON DELETE RESTRICT,
    CHECK (fecha_fin_real IS NULL OR fecha_inicio_real IS NULL OR fecha_fin_real >= fecha_inicio_real),
    -- Regla 6: rechazo exige motivo obligatorio
    CHECK (estado <> 'RECHAZADA' OR (motivo_rechazo IS NOT NULL AND length(trim(motivo_rechazo)) > 0)),
    -- Regla 7 (red de seguridad en BD): cierre exige tiempo real y causa de falla en correctivas
    CHECK (estado NOT IN ('FINALIZADA', 'APROBADA') OR tiempo_real_minutos IS NOT NULL),
    CHECK (
        tipo <> 'CORRECTIVA'
        OR estado NOT IN ('FINALIZADA', 'APROBADA')
        OR causa_falla_id IS NOT NULL
        OR (causa_falla_detalle IS NOT NULL AND length(trim(causa_falla_detalle)) > 0)
    )
);

CREATE INDEX idx_orden_maquina_estado ON orden_mantenimiento(maquina_id, estado);
CREATE INDEX idx_orden_tecnico_estado ON orden_mantenimiento(tecnico_asignado_id, estado);
CREATE INDEX idx_orden_programada ON orden_mantenimiento(fecha_programada);

CREATE TABLE orden_actividad (
    id                    BIGSERIAL PRIMARY KEY,
    orden_id              BIGINT NOT NULL REFERENCES orden_mantenimiento(id) ON DELETE CASCADE,
    catalogo_actividad_id BIGINT NULL REFERENCES catalogo_actividad(id) ON DELETE SET NULL,
    descripcion           VARCHAR(250) NOT NULL,
    orden_secuencia       SMALLINT NOT NULL DEFAULT 1 CHECK (orden_secuencia >= 1),
    completada            BOOLEAN NOT NULL DEFAULT FALSE,
    completada_en         TIMESTAMPTZ NULL
);

CREATE INDEX idx_orden_actividad_orden ON orden_actividad(orden_id, orden_secuencia);

CREATE TABLE orden_repuesto (
    id                   BIGSERIAL PRIMARY KEY,
    orden_id             BIGINT NOT NULL REFERENCES orden_mantenimiento(id) ON DELETE CASCADE,
    catalogo_repuesto_id BIGINT NULL REFERENCES catalogo_repuesto(id) ON DELETE SET NULL,
    descripcion          VARCHAR(200) NOT NULL,
    cantidad             NUMERIC(10, 2) NOT NULL DEFAULT 1 CHECK (cantidad > 0),
    unidad               VARCHAR(30) NULL,
    observaciones        TEXT NULL
);

CREATE INDEX idx_orden_repuesto_orden ON orden_repuesto(orden_id);

CREATE TABLE orden_servicio_externo (
    id                   BIGSERIAL PRIMARY KEY,
    orden_id             BIGINT NOT NULL REFERENCES orden_mantenimiento(id) ON DELETE CASCADE,
    proveedor_nombre     VARCHAR(150) NOT NULL,
    descripcion_servicio TEXT NOT NULL,
    fecha_servicio       DATE NULL,
    observaciones        TEXT NULL
);

CREATE INDEX idx_orden_servicio_orden ON orden_servicio_externo(orden_id);

CREATE TABLE orden_historial (
    id              BIGSERIAL PRIMARY KEY,
    orden_id        BIGINT NOT NULL REFERENCES orden_mantenimiento(id) ON DELETE CASCADE,
    usuario_id      BIGINT NULL REFERENCES usuario(id) ON DELETE SET NULL,
    estado_anterior VARCHAR(20) NULL
                    CHECK (estado_anterior IS NULL OR estado_anterior IN ('PROGRAMADA', 'ASIGNADA', 'EN_EJECUCION', 'FINALIZADA', 'APROBADA', 'RECHAZADA')),
    estado_nuevo    VARCHAR(20) NOT NULL
                    CHECK (estado_nuevo IN ('PROGRAMADA', 'ASIGNADA', 'EN_EJECUCION', 'FINALIZADA', 'APROBADA', 'RECHAZADA')),
    motivo          TEXT NULL,
    registrado_en   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (estado_nuevo <> 'RECHAZADA' OR (motivo IS NOT NULL AND length(trim(motivo)) > 0))
);

CREATE INDEX idx_orden_historial_orden ON orden_historial(orden_id, registrado_en DESC);

CREATE TABLE reporte_anomalia (
    id                     BIGSERIAL PRIMARY KEY,
    maquina_id             BIGINT NOT NULL REFERENCES maquina(id) ON DELETE RESTRICT,
    reportado_por          BIGINT NOT NULL REFERENCES usuario(id) ON DELETE RESTRICT,
    tipo_falla_id          BIGINT NULL REFERENCES tipo_falla(id) ON DELETE SET NULL,
    orden_mantenimiento_id BIGINT NULL,
    ai_usage_id            BIGINT NULL UNIQUE REFERENCES ai_usage(id) ON DELETE SET NULL,
    origen                 VARCHAR(15) NOT NULL DEFAULT 'FORMULARIO'
                           CHECK (origen IN ('FORMULARIO', 'VOZ_IA')),
    estado                 VARCHAR(25) NOT NULL DEFAULT 'REPORTADA'
                           CHECK (estado IN ('BORRADOR_IA', 'REPORTADA', 'EN_REVISION', 'CONVERTIDA_ORDEN', 'DESCARTADA', 'RESUELTA')),
    severidad              VARCHAR(20) NOT NULL DEFAULT 'MEDIA'
                           CHECK (severidad IN ('BAJA', 'MEDIA', 'ALTA', 'CRITICA')),
    titulo                 VARCHAR(180) NOT NULL,
    descripcion            TEXT NOT NULL,
    transcripcion_voz      TEXT NULL,
    borrador_ia_json       JSONB NULL,
    confirmado_por         BIGINT NULL REFERENCES usuario(id) ON DELETE SET NULL,
    confirmado_en          TIMESTAMPTZ NULL,
    revisado_por           BIGINT NULL REFERENCES usuario(id) ON DELETE SET NULL,
    motivo_descarte        TEXT NULL,
    fecha_ocurrencia       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    creado_en              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    actualizado_en         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    -- Garantiza que la orden asociada pertenezca a la misma maquina_id del reporte
    FOREIGN KEY (orden_mantenimiento_id, maquina_id) REFERENCES orden_mantenimiento(id, maquina_id) ON DELETE RESTRICT,
    -- Regla 12: un borrador IA no surte efecto ni se convierte en orden hasta confirmación humana
    CHECK (
        estado <> 'BORRADOR_IA'
        OR (orden_mantenimiento_id IS NULL AND confirmado_en IS NULL)
    ),
    CHECK (
        origen <> 'VOZ_IA'
        OR estado IN ('BORRADOR_IA', 'DESCARTADA')
        OR (confirmado_por IS NOT NULL AND confirmado_en IS NOT NULL)
    )
);

CREATE INDEX idx_reporte_maquina_estado ON reporte_anomalia(maquina_id, estado);
CREATE INDEX idx_reporte_maquina_fecha ON reporte_anomalia(maquina_id, fecha_ocurrencia DESC);

CREATE TABLE reporte_anomalia_sintoma (
    reporte_anomalia_id BIGINT NOT NULL REFERENCES reporte_anomalia(id) ON DELETE CASCADE,
    sintoma_id          BIGINT NOT NULL REFERENCES sintoma(id) ON DELETE CASCADE,
    PRIMARY KEY (reporte_anomalia_id, sintoma_id)
);

CREATE TABLE adjunto (
    id                  BIGSERIAL PRIMARY KEY,
    orden_id            BIGINT NULL REFERENCES orden_mantenimiento(id) ON DELETE CASCADE,
    reporte_anomalia_id BIGINT NULL REFERENCES reporte_anomalia(id) ON DELETE CASCADE,
    subido_por          BIGINT NOT NULL REFERENCES usuario(id) ON DELETE RESTRICT,
    tipo_adjunto        VARCHAR(20) NOT NULL
                        CHECK (tipo_adjunto IN ('FOTO', 'PDF', 'AUDIO_VOZ', 'FACTURA', 'OTRO')),
    nombre_archivo      VARCHAR(255) NOT NULL,
    mime_type           VARCHAR(100) NOT NULL,
    tamano_bytes        BIGINT NOT NULL CHECK (tamano_bytes > 0),
    s3_key              VARCHAR(500) NOT NULL UNIQUE,
    duracion_segundos   SMALLINT NULL CHECK (duracion_segundos IS NULL OR (duracion_segundos > 0 AND duracion_segundos <= 60)),
    creado_en           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK ((orden_id IS NOT NULL)::INT + (reporte_anomalia_id IS NOT NULL)::INT = 1)
);

CREATE INDEX idx_adjunto_orden ON adjunto(orden_id) WHERE orden_id IS NOT NULL;
CREATE INDEX idx_adjunto_reporte ON adjunto(reporte_anomalia_id) WHERE reporte_anomalia_id IS NOT NULL;

CREATE TABLE leccion_aprendida (
    id                     BIGSERIAL PRIMARY KEY,
    maquina_id             BIGINT NULL,
    tipo_maquina_id        BIGINT NOT NULL REFERENCES tipo_maquina(id) ON DELETE RESTRICT,
    orden_mantenimiento_id BIGINT NULL UNIQUE REFERENCES orden_mantenimiento(id) ON DELETE SET NULL,
    tipo_falla_id          BIGINT NULL REFERENCES tipo_falla(id) ON DELETE SET NULL,
    causa_falla_id         BIGINT NULL REFERENCES causa_falla(id) ON DELETE SET NULL,
    creado_por             BIGINT NOT NULL REFERENCES usuario(id) ON DELETE RESTRICT,
    titulo                 VARCHAR(200) NOT NULL,
    sintoma_resumen        TEXT NOT NULL,
    solucion_aplicada      TEXT NOT NULL,
    palabras_clave         TEXT NULL,
    verificada             BOOLEAN NOT NULL DEFAULT FALSE,
    creado_en              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    actualizado_en         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    -- Si se especifica maquina_id, garantiza coherencia con tipo_maquina_id
    FOREIGN KEY (maquina_id, tipo_maquina_id) REFERENCES maquina(id, tipo_maquina_id) ON DELETE RESTRICT
);

CREATE INDEX idx_leccion_tipo_maquina ON leccion_aprendida(tipo_maquina_id, verificada);

-- ============================================================================
-- 7. TELEMETRÍA MQTT (ESP32), SEMÁFORO DE SALUD Y ALERTAS
-- ============================================================================

-- El tópico MQTT de lecturas (simap/maquinas/<codigo_interno>/lecturas) se deriva
-- de maquina.codigo_interno (3FN) y el tópico LWT de identificador_dispositivo;
-- simap-core identifica el ESP32 mediante deviceId en el payload JSON.
CREATE TABLE dispositivo_iot (
    id                        BIGSERIAL PRIMARY KEY,
    maquina_id                BIGINT NOT NULL REFERENCES maquina(id) ON DELETE RESTRICT,
    identificador_dispositivo VARCHAR(100) NOT NULL UNIQUE,
    nombre                    VARCHAR(120) NOT NULL,
    estado                    VARCHAR(20) NOT NULL DEFAULT 'ACTIVO'
                              CHECK (estado IN ('ACTIVO', 'INACTIVO', 'DESCONECTADO')),
    ultima_conexion_en        TIMESTAMPTZ NULL,
    creado_en                 TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    actualizado_en            TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_dispositivo_maquina ON dispositivo_iot(maquina_id);

CREATE TABLE lectura_sensor (
    id                   BIGSERIAL PRIMARY KEY,
    dispositivo_iot_id   BIGINT NOT NULL REFERENCES dispositivo_iot(id) ON DELETE RESTRICT,
    maquina_id           BIGINT NOT NULL REFERENCES maquina(id) ON DELETE RESTRICT,
    temperatura_c        NUMERIC(6, 2) NULL,
    humedad_relativa_pct NUMERIC(5, 2) NULL
                         CHECK (humedad_relativa_pct IS NULL OR (humedad_relativa_pct >= 0 AND humedad_relativa_pct <= 100)),
    extra                JSONB NULL,
    origen               VARCHAR(15) NOT NULL DEFAULT 'ESP32'
                         CHECK (origen IN ('ESP32', 'SIMULADOR')),
    fuera_de_rango       BOOLEAN NOT NULL DEFAULT FALSE,
    registrado_en        TIMESTAMPTZ NOT NULL,
    recibido_en          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (dispositivo_iot_id, registrado_en)
);

CREATE INDEX idx_lectura_maquina_fecha ON lectura_sensor(maquina_id, registrado_en DESC);
CREATE INDEX idx_lectura_fuera_rango ON lectura_sensor(maquina_id, registrado_en DESC)
    WHERE fuera_de_rango = TRUE;

CREATE TABLE puntaje_salud (
    id                         BIGSERIAL PRIMARY KEY,
    maquina_id                 BIGINT NOT NULL REFERENCES maquina(id) ON DELETE RESTRICT,
    puntaje_total              SMALLINT NOT NULL CHECK (puntaje_total BETWEEN 0 AND 100),
    color                      VARCHAR(10) NOT NULL
                               CHECK (color IN ('VERDE', 'AMARILLO', 'ROJO')),
    penalizacion_mantenimiento SMALLINT NOT NULL DEFAULT 0 CHECK (penalizacion_mantenimiento BETWEEN 0 AND 100),
    penalizacion_anomalias     SMALLINT NOT NULL DEFAULT 0 CHECK (penalizacion_anomalias BETWEEN 0 AND 100),
    penalizacion_sensores      SMALLINT NOT NULL DEFAULT 0 CHECK (penalizacion_sensores BETWEEN 0 AND 100),
    pesos_aplicados            JSONB NOT NULL,
    detalle_factores           JSONB NOT NULL,
    calculado_en               TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_puntaje_maquina_fecha ON puntaje_salud(maquina_id, calculado_en DESC);

CREATE TABLE alerta_predictiva (
    id                     BIGSERIAL PRIMARY KEY,
    maquina_id             BIGINT NOT NULL REFERENCES maquina(id) ON DELETE RESTRICT,
    puntaje_salud_id       BIGINT NULL REFERENCES puntaje_salud(id) ON DELETE SET NULL,
    lectura_sensor_id      BIGINT NULL REFERENCES lectura_sensor(id) ON DELETE SET NULL,
    orden_mantenimiento_id BIGINT NULL REFERENCES orden_mantenimiento(id) ON DELETE SET NULL,
    tipo_alerta            VARCHAR(30) NOT NULL
                           CHECK (tipo_alerta IN (
                               'SEMAFORO_AMARILLO', 'SEMAFORO_ROJO',
                               'UMBRAL_TEMPERATURA', 'UMBRAL_HUMEDAD',
                               'TENDENCIA_TERMICA', 'TENDENCIA_HUMEDAD',
                               'DESCONEXION_SENSOR'
                           )),
    severidad              VARCHAR(20) NOT NULL
                           CHECK (severidad IN ('BAJA', 'MEDIA', 'ALTA', 'CRITICA')),
    estado                 VARCHAR(20) NOT NULL DEFAULT 'ACTIVA'
                           CHECK (estado IN ('ACTIVA', 'RECONOCIDA', 'RESUELTA', 'DESCARTADA')),
    mensaje                TEXT NOT NULL,
    reconocida_por         BIGINT NULL REFERENCES usuario(id) ON DELETE SET NULL,
    reconocida_en          TIMESTAMPTZ NULL,
    creado_en              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_alerta_maquina_estado ON alerta_predictiva(maquina_id, estado, creado_en DESC);

-- ============================================================================
-- 8. AUDITORÍA EN ESQUEMA PROPIO (SOLO INSERCIONES - ADR 0002)
-- ============================================================================

CREATE TABLE auditoria.registro_auditoria (
    id            BIGSERIAL PRIMARY KEY,
    entidad       VARCHAR(60) NOT NULL,
    entidad_id    BIGINT NOT NULL,
    accion        VARCHAR(40) NOT NULL,
    usuario_id    BIGINT NULL,
    ip_origen     INET NULL,
    detalle       JSONB NOT NULL,
    registrado_en TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_auditoria_entidad_fecha
    ON auditoria.registro_auditoria(entidad, entidad_id, registrado_en DESC);
CREATE INDEX idx_auditoria_fecha
    ON auditoria.registro_auditoria(registrado_en DESC);

-- Bloquea modificaciones y borrados accidentales (también para el propietario de la tabla,
-- salvo desactivación explícita del trigger); mismo comportamiento en Docker Compose
-- y Amazon RDS sin requerir SUPERUSER.
CREATE OR REPLACE FUNCTION auditoria.impedir_modificacion_registro()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'La tabla auditoria.registro_auditoria es de solo inserción: la operación % no está permitida', TG_OP
        USING ERRCODE = '42501';
END;
$$;

CREATE TRIGGER trg_registro_auditoria_solo_insercion
    BEFORE UPDATE OR DELETE OR TRUNCATE
    ON auditoria.registro_auditoria
    FOR EACH STATEMENT
    EXECUTE FUNCTION auditoria.impedir_modificacion_registro();

REVOKE UPDATE, DELETE, TRUNCATE ON auditoria.registro_auditoria FROM PUBLIC;
