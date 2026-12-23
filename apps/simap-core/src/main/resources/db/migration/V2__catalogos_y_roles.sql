-- ============================================================================
-- SIMAP - Migración Flyway V2: Catálogos, roles, permisos y administrador semilla
-- Compatible con Docker Compose (postgres:16-alpine) y Amazon RDS PostgreSQL.
-- Referencia: docs/datos/schema.sql (§9), CLAUDE.md (Reglas 1, 2, 9 y 11)
-- ============================================================================

-- 1. Roles (Regla 2: Administrador fijo + 3 plantillas editables)
INSERT INTO rol (nombre, descripcion, es_sistema, es_plantilla) VALUES
    ('ADMINISTRADOR', 'Acceso completo y administración de usuarios, roles, catálogos y parámetros.', TRUE, FALSE),
    ('SUPERVISOR_MANTENIMIENTO', 'Planifica, asigna y supervisa mantenimientos, aprueba cierres y revisa alertas.', FALSE, TRUE),
    ('TECNICO_MANTENIMIENTO', 'Ejecuta órdenes asignadas, consulta manuales y registra informes de cierre.', FALSE, TRUE),
    ('OPERADOR', 'Reporta fallas y anomalías de los motores eléctricos mediante formulario o QR + voz.', FALSE, TRUE);

-- 2. Catálogo fijo de permisos (modelo tipo IAM)
INSERT INTO permiso (codigo, modulo, descripcion) VALUES
    ('USUARIO_GESTIONAR', 'usuarios', 'Crear, desactivar y reenviar invitación a usuarios'),
    ('ROL_GESTIONAR', 'usuarios', 'Crear y editar roles y asignarles permisos'),
    ('AREA_GESTIONAR', 'inventario', 'Crear, renombrar y desactivar áreas'),
    ('MAQUINA_GESTIONAR', 'inventario', 'Registrar motores, sus datos de placa y componentes'),
    ('DOCUMENTO_GESTIONAR', 'documentos', 'Subir manuales y revisar su índice'),
    ('ORDEN_CREAR', 'mantenimiento', 'Crear, programar y asignar órdenes'),
    ('ORDEN_EJECUTAR', 'mantenimiento', 'Iniciar y cerrar las órdenes asignadas'),
    ('ORDEN_APROBAR', 'mantenimiento', 'Aprobar o rechazar órdenes finalizadas'),
    ('ANOMALIA_REPORTAR', 'reportes', 'Reportar anomalías, por formulario o por voz'),
    ('ANOMALIA_REVISAR', 'reportes', 'Descartar anomalías o convertirlas en órdenes'),
    ('MAQUINA_VER', 'inventario', 'Ver la ficha, el historial, las lecturas y el semáforo'),
    ('ASISTENTE_USAR', 'ia', 'Consultar al asistente de IA'),
    ('DASHBOARD_VER', 'monitoreo', 'Ver el dashboard e indicadores'),
    ('AUDITORIA_VER', 'auditoria', 'Consultar la auditoría de acciones');

-- 3. Matriz de permisos por defecto para el rol fijo y las 3 plantillas
INSERT INTO rol_permiso (rol_id, permiso_id)
SELECT r.id, p.id
FROM rol r
JOIN permiso p ON (
    (r.nombre = 'ADMINISTRADOR' AND p.codigo IN (
        'USUARIO_GESTIONAR', 'ROL_GESTIONAR', 'AREA_GESTIONAR',
        'MAQUINA_GESTIONAR', 'DOCUMENTO_GESTIONAR', 'ORDEN_CREAR',
        'ANOMALIA_REPORTAR', 'ANOMALIA_REVISAR', 'MAQUINA_VER',
        'DASHBOARD_VER', 'AUDITORIA_VER'
    ))
    OR (r.nombre = 'SUPERVISOR_MANTENIMIENTO' AND p.codigo IN (
        'MAQUINA_GESTIONAR', 'DOCUMENTO_GESTIONAR', 'ORDEN_CREAR',
        'ORDEN_APROBAR', 'ANOMALIA_REPORTAR', 'ANOMALIA_REVISAR',
        'MAQUINA_VER', 'ASISTENTE_USAR', 'DASHBOARD_VER'
    ))
    OR (r.nombre = 'TECNICO_MANTENIMIENTO' AND p.codigo IN (
        'ORDEN_EJECUTAR', 'ANOMALIA_REPORTAR', 'MAQUINA_VER', 'ASISTENTE_USAR'
    ))
    OR (r.nombre = 'OPERADOR' AND p.codigo IN (
        'ANOMALIA_REPORTAR', 'MAQUINA_VER', 'ASISTENTE_USAR', 'DASHBOARD_VER'
    ))
);

-- 4. Tipo de máquina (MVP: solo motor eléctrico)
INSERT INTO tipo_maquina (codigo, nombre, descripcion) VALUES
    ('MOTOR_ELECTRICO', 'Motor eléctrico', 'Máquina eléctrica rotativa o lineal contemplada en el alcance del MVP.');

-- 5. Clases de aislamiento (IEC 60085)
INSERT INTO clase_aislamiento (codigo, nombre, temp_max_devanado_c, descripcion) VALUES
    ('Y', 'Clase Y', 90, 'Límite térmico de punto caliente 90 °C (IEC 60085)'),
    ('A', 'Clase A', 105, 'Límite térmico de punto caliente 105 °C (IEC 60085)'),
    ('E', 'Clase E', 120, 'Límite térmico de punto caliente 120 °C (IEC 60085)'),
    ('B', 'Clase B', 130, 'Límite térmico de punto caliente 130 °C (IEC 60085)'),
    ('F', 'Clase F', 155, 'Límite térmico de punto caliente 155 °C (IEC 60085)'),
    ('H', 'Clase H', 180, 'Límite térmico de punto caliente 180 °C (IEC 60085)');

-- 6. Clasificación normalizada del motor eléctrico
INSERT INTO principio_funcionamiento (codigo, nombre, requiere_driver_o_vfd) VALUES
    ('INDUCCION', 'Inducción (asíncrono)', FALSE),
    ('SINCRONO', 'Síncrono', FALSE),
    ('RELUCTANCIA_SINCRONA', 'Reluctancia síncrona (SynRM)', TRUE),
    ('RELUCTANCIA_CONMUTADA', 'Reluctancia conmutada (SRM)', TRUE),
    ('PASO_A_PASO', 'Paso a paso (Stepper)', TRUE),
    ('CC_ESCOBILLAS', 'Corriente continua con escobillas', FALSE),
    ('BLDC', 'Corriente continua sin escobillas (BLDC)', TRUE),
    ('UNIVERSAL', 'Universal (CA/CC)', FALSE);

INSERT INTO construccion_rotor (codigo, nombre, tiene_escobillas, riesgo_desmagnetizacion) VALUES
    ('JAULA_ARDILLA', 'Jaula de ardilla', FALSE, FALSE),
    ('ROTOR_BOBINADO', 'Rotor bobinado (anillos rozantes)', TRUE, FALSE),
    ('IMANES_PERMANENTES', 'Imanes permanentes', FALSE, TRUE),
    ('CON_ESCOBILLAS', 'Rotor devanado con conmutador y escobillas', TRUE, FALSE),
    ('RELUCTANCIA', 'Rotor de reluctancia (láminas/macizo)', FALSE, FALSE),
    ('LINEAL', 'Primario/secundario lineal', FALSE, FALSE);

INSERT INTO sistema_control (codigo, nombre) VALUES
    ('ARRANQUE_DIRECTO', 'Arranque directo (DOL / estrella-triángulo)'),
    ('ARRANCADOR_SUAVE', 'Arrancador suave (Soft Starter)'),
    ('VFD', 'Variador de frecuencia (VFD)'),
    ('SERVODRIVE', 'Servodrive (lazo cerrado)'),
    ('DRIVER_CC', 'Controlador / Driver CC');

-- 7. Parámetros calibrables iniciales del semáforo (Regla 11) y cuotas IA (Regla 9)
INSERT INTO parametro_sistema (clave, valor, tipo_dato, descripcion) VALUES
    ('semaforo.peso_mantenimiento_max', '40', 'INTEGER', 'Penalización máxima por horas desde último mantenimiento frente al intervalo'),
    ('semaforo.penalizacion_por_anomalia', '10', 'INTEGER', 'Penalización por cada anomalía abierta en los últimos 30 días'),
    ('semaforo.peso_anomalias_max', '30', 'INTEGER', 'Tope máximo de penalización por anomalías abiertas'),
    ('semaforo.peso_sensores_max', '30', 'INTEGER', 'Penalización máxima por lecturas fuera de rango o con tendencia al umbral'),
    ('semaforo.umbral_verde_min', '70', 'INTEGER', 'Puntaje mínimo para color VERDE (70-100)'),
    ('semaforo.umbral_amarillo_min', '40', 'INTEGER', 'Puntaje mínimo para color AMARILLO (40-69); menor es ROJO'),
    ('ia.cuota_defecto_consultas', '50', 'INTEGER', 'Límite por defecto de consultas IA por ventana de tiempo'),
    ('ia.cuota_defecto_tokens', '100000', 'INTEGER', 'Límite por defecto de tokens IA por ventana de tiempo'),
    ('ia.cuota_defecto_ventana_minutos', '1440', 'INTEGER', 'Ventana de tiempo por defecto en minutos (24 horas)');

-- 8. Usuario administrador semilla (Reglas 1 y 2)
-- Los valores provienen de variables de entorno mediante placeholders de Flyway
-- y la contraseña se almacena exclusivamente como hash bcrypt (pgcrypto).
DO $seed_admin$
DECLARE
    v_admin_nombre   TEXT := trim($p_nombre$ ${admin_nombre} $p_nombre$);
    v_admin_correo   TEXT := lower(trim($p_correo$ ${admin_correo} $p_correo$));
    v_admin_password TEXT := substr($p_pwd$ ${admin_password}$p_pwd$, 2);
    v_rol_admin_id   BIGINT;
BEGIN
    IF v_admin_nombre = '' THEN
        RAISE EXCEPTION 'SIMAP_ADMIN_NOMBRE no puede estar vacío al ejecutar V2__catalogos_y_roles.sql';
    END IF;

    IF v_admin_correo = '' OR position('@' IN v_admin_correo) = 0 THEN
        RAISE EXCEPTION 'SIMAP_ADMIN_CORREO debe ser un correo válido al ejecutar V2__catalogos_y_roles.sql';
    END IF;

    IF length(trim(v_admin_password)) < 8 OR v_admin_password = '$' || '{admin_password}' THEN
        RAISE EXCEPTION 'SIMAP_ADMIN_PASSWORD es obligatorio y debe tener al menos 8 caracteres al ejecutar V2__catalogos_y_roles.sql';
    END IF;

    SELECT id INTO STRICT v_rol_admin_id
    FROM rol
    WHERE nombre = 'ADMINISTRADOR';

    INSERT INTO usuario (
        rol_id,
        nombre_completo,
        correo,
        contrasena_hash,
        activo,
        activado_en
    ) VALUES (
        v_rol_admin_id,
        v_admin_nombre,
        v_admin_correo,
        crypt(v_admin_password, gen_salt('bf', 10)),
        TRUE,
        NOW()
    );
END
$seed_admin$;
