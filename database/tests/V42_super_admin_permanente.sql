\set ON_ERROR_STOP on

BEGIN;

DO $contrato$
DECLARE
    v_id_usuario BIGINT;
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_trigger
         WHERE tgrelid = 'sagab.usuario'::regclass
           AND tgname IN ('trg_proteger_estado_super_admin', 'trg_proteger_borrado_super_admin')
           AND NOT tgisinternal
        HAVING count(*) = 2
    ) OR NOT EXISTS (
        SELECT 1 FROM pg_trigger
         WHERE tgrelid = 'sagab.usuario_rol'::regclass
           AND tgname = 'trg_proteger_rol_super_admin'
           AND NOT tgisinternal
    ) THEN
        RAISE EXCEPTION 'V42: faltan triggers de permanencia SUPER_ADMIN';
    END IF;

    SELECT u.id_usuario
      INTO STRICT v_id_usuario
      FROM sagab.usuario u
      JOIN sagab.usuario_rol ur ON ur.id_usuario = u.id_usuario
      JOIN sagab.rol r ON r.id_rol = ur.id_rol
     WHERE r.codigo = 'SUPER_ADMIN'
       AND u.eliminada_en IS NULL
     ORDER BY u.id_usuario
     LIMIT 1;

    -- Una semilla neutralizada puede activarse de forma segura; desde ese
    -- momento ni su estado, ni su baja lógica, ni su rol pueden retirarse.
    UPDATE sagab.usuario
       SET estado = 'ACTIVO', eliminada_en = NULL
     WHERE id_usuario = v_id_usuario;

    BEGIN
        UPDATE sagab.usuario SET estado = 'INACTIVO' WHERE id_usuario = v_id_usuario;
        RAISE EXCEPTION 'V42 permitio inactivar un SUPER_ADMIN';
    EXCEPTION WHEN insufficient_privilege THEN
        NULL;
    END;

    BEGIN
        UPDATE sagab.usuario SET eliminada_en = now() WHERE id_usuario = v_id_usuario;
        RAISE EXCEPTION 'V42 permitio eliminar logicamente un SUPER_ADMIN';
    EXCEPTION WHEN insufficient_privilege THEN
        NULL;
    END;

    BEGIN
        DELETE FROM sagab.usuario_rol ur
         USING sagab.rol r
         WHERE ur.id_usuario = v_id_usuario
           AND r.id_rol = ur.id_rol
           AND r.codigo = 'SUPER_ADMIN';
        RAISE EXCEPTION 'V42 permitio retirar el rol SUPER_ADMIN';
    EXCEPTION WHEN insufficient_privilege THEN
        NULL;
    END;
END
$contrato$;

SELECT 'Contrato V42 SUPER_ADMIN permanente verificado' AS resultado;

ROLLBACK;
