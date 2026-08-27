\set ON_ERROR_STOP on

BEGIN;

SELECT pg_advisory_xact_lock(
    hashtextextended('sagab:reactivate:legacy-super-admin', 0)
);

CREATE TEMP TABLE reactivacion_super_admin_input ON COMMIT DROP AS
SELECT :'legacy_username'::TEXT AS username,
       lower(:'legacy_email'::TEXT) AS email,
       :'disabled_password_hash'::TEXT AS disabled_password_hash,
       :'activation_token_hash'::TEXT AS activation_token_hash,
       :'activation_minutes'::INTEGER AS activation_minutes;

DO $validacion$
DECLARE
    v reactivacion_super_admin_input%ROWTYPE;
    v_id BIGINT;
    v_estado sagab.estado_usuario;
    v_debe_cambiar BOOLEAN;
BEGIN
    SELECT * INTO STRICT v FROM reactivacion_super_admin_input;

    IF v.disabled_password_hash !~ '^\$2[aby]\$12\$[./A-Za-z0-9]{53}$'
       OR v.activation_token_hash !~ '^[0-9a-f]{64}$'
       OR v.activation_minutes NOT BETWEEN 10 AND 1440 THEN
        RAISE EXCEPTION 'Credenciales de reactivacion invalidas';
    END IF;

    SELECT u.id_usuario, u.estado, u.debe_cambiar_clave
      INTO STRICT v_id, v_estado, v_debe_cambiar
      FROM sagab.usuario u
      JOIN sagab.usuario_rol ur ON ur.id_usuario = u.id_usuario
      JOIN sagab.rol r ON r.id_rol = ur.id_rol
     WHERE lower(u.username) = lower(v.username)
       AND u.email = v.email
       AND r.codigo = 'SUPER_ADMIN'
       AND u.eliminada_en IS NULL;

    IF v_estado = 'ACTIVO' AND NOT v_debe_cambiar THEN
        RAISE EXCEPTION 'La cuenta SUPER_ADMIN ya tiene una credencial propia; no se modifico';
    END IF;
END
$validacion$;

WITH entrada AS (
    SELECT * FROM reactivacion_super_admin_input
), objetivo AS (
    SELECT u.id_usuario
      FROM sagab.usuario u
      JOIN sagab.usuario_rol ur ON ur.id_usuario = u.id_usuario
      JOIN sagab.rol r ON r.id_rol = ur.id_rol
      JOIN entrada e ON lower(u.username) = lower(e.username) AND u.email = e.email
     WHERE r.codigo = 'SUPER_ADMIN'
       AND u.eliminada_en IS NULL
     FOR UPDATE OF u
), actualizado AS (
    UPDATE sagab.usuario u
       SET hash_password = e.disabled_password_hash,
           estado = 'ACTIVO',
           intentos_fallidos = 0,
           bloqueado_hasta = NULL,
           debe_cambiar_clave = true,
           auth_version = u.auth_version + 1
      FROM entrada e, objetivo o
     WHERE u.id_usuario = o.id_usuario
    RETURNING u.id_usuario, u.email
), sesiones_revocadas AS (
    UPDATE sagab.refresh_token rt
       SET revocado = true
      FROM actualizado a
     WHERE rt.id_usuario = a.id_usuario
       AND NOT rt.revocado
    RETURNING rt.id_usuario
), tokens_revocados AS (
    UPDATE sagab.token_credencial tc
       SET revocado_en = now()
      FROM actualizado a
     WHERE tc.id_usuario = a.id_usuario
       AND tc.usado_en IS NULL
       AND tc.revocado_en IS NULL
    RETURNING tc.id_token
)
INSERT INTO sagab.token_credencial
    (id_usuario, tipo, token_hash, expira_en, creado_por,
     destino_enmascarado, envio_estado, intentos_envio)
SELECT a.id_usuario,
       'ACTIVACION',
       e.activation_token_hash,
       now() + make_interval(mins => e.activation_minutes),
       NULL,
       left(a.email, 1) || '***@' || split_part(a.email, '@', 2),
       'ENVIADO',
       1
  FROM actualizado a
 CROSS JOIN entrada e;

COMMIT;
