\set ON_ERROR_STOP on

-- Invocado por bootstrap-admin.sh DESPUES de V37. Recibe solo hashes; el
-- token en claro y la contraseña aleatoria descartable nunca llegan a PostgreSQL.
BEGIN;

SELECT pg_advisory_xact_lock(
    hashtextextended('sagab:bootstrap:super_admin', 0)
);

CREATE TEMP TABLE bootstrap_admin_input ON COMMIT DROP AS
SELECT :'bootstrap_username'::TEXT AS username,
       lower(:'bootstrap_email'::TEXT) AS email,
       :'bootstrap_nombres'::TEXT AS nombres,
       :'bootstrap_apellidos'::TEXT AS apellidos,
       :'disabled_password_hash'::TEXT AS disabled_password_hash,
       :'activation_token_hash'::TEXT AS activation_token_hash,
       :'activation_minutes'::INTEGER AS activation_minutes;

DO $validacion$
DECLARE
    v bootstrap_admin_input%ROWTYPE;
BEGIN
    SELECT * INTO STRICT v FROM bootstrap_admin_input;

    IF to_regclass('sagab.token_credencial') IS NULL THEN
        RAISE EXCEPTION 'Ejecute Flyway V37 antes del bootstrap administrativo';
    END IF;
    IF v.username !~ '^[A-Za-z0-9._-]{3,40}$' THEN
        RAISE EXCEPTION 'Username bootstrap invalido';
    END IF;
    IF length(v.email) > 120 OR v.email !~ '^[^@[:space:]]+@[^@[:space:]]+$' THEN
        RAISE EXCEPTION 'Email bootstrap invalido';
    END IF;
    IF btrim(v.nombres) = '' OR length(v.nombres) > 80
       OR btrim(v.apellidos) = '' OR length(v.apellidos) > 80 THEN
        RAISE EXCEPTION 'Nombre/apellido bootstrap invalido';
    END IF;
    IF v.disabled_password_hash !~ '^\$2[aby]\$12\$[./A-Za-z0-9]{53}$' THEN
        RAISE EXCEPTION 'El hash de password deshabilitado no es BCrypt costo 12';
    END IF;
    IF v.activation_token_hash !~ '^[0-9a-f]{64}$' THEN
        RAISE EXCEPTION 'Hash de activacion invalido';
    END IF;
    IF v.activation_minutes NOT BETWEEN 10 AND 1440 THEN
        RAISE EXCEPTION 'La vigencia de activacion debe estar entre 10 y 1440 minutos';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM sagab.usuario u
        JOIN sagab.usuario_rol ur ON ur.id_usuario = u.id_usuario
        JOIN sagab.rol r ON r.id_rol = ur.id_rol
        WHERE r.codigo = 'SUPER_ADMIN'
          AND u.estado = 'ACTIVO'
          AND u.eliminada_en IS NULL
    ) THEN
        RAISE EXCEPTION
            'Ya existe un SUPER_ADMIN utilizable; el bootstrap de emergencia fue rechazado';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM sagab.usuario u
        WHERE lower(u.username) = lower(v.username)
           OR u.email = v.email
    ) THEN
        RAISE EXCEPTION 'Username o email bootstrap ya existe';
    END IF;
END
$validacion$;

WITH entrada AS (
    SELECT * FROM bootstrap_admin_input
), nuevo AS (
    INSERT INTO sagab.usuario
        (username, email, hash_password, nombres, apellidos, estado,
         intentos_fallidos, bloqueado_hasta, debe_cambiar_clave, auth_version)
    SELECT username, email, disabled_password_hash, btrim(nombres), btrim(apellidos),
           'ACTIVO', 0, NULL, true, 0
      FROM entrada
    RETURNING id_usuario, email
), rol_asignado AS (
    INSERT INTO sagab.usuario_rol (id_usuario, id_rol)
    SELECT n.id_usuario, r.id_rol
      FROM nuevo n
      JOIN sagab.rol r ON r.codigo = 'SUPER_ADMIN'
    RETURNING id_usuario
)
INSERT INTO sagab.token_credencial
    (id_usuario, tipo, token_hash, expira_en, creado_por,
     destino_enmascarado, envio_estado, intentos_envio)
SELECT n.id_usuario,
       'ACTIVACION',
       e.activation_token_hash,
       now() + make_interval(mins => e.activation_minutes),
       NULL,
       left(n.email, 1) || '***@' || split_part(n.email, '@', 2),
       'ENVIADO',
       1
  FROM nuevo n
 CROSS JOIN entrada e
 JOIN rol_asignado ra ON ra.id_usuario = n.id_usuario;

COMMIT;

SELECT 'Bootstrap creado; entregue el token una sola vez y complete la activacion' AS resultado;
