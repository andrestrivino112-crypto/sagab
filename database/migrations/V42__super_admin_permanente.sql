BEGIN;

-- Defensa en profundidad: la API ya rechaza estas operaciones, pero una cuenta
-- SUPER_ADMIN tampoco puede quedar inactiva o eliminada por una escritura SQL
-- accidental ejecutada con el rol aplicativo.
CREATE FUNCTION sagab.fn_proteger_cuenta_super_admin()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, sagab
AS $funcion$
DECLARE
    v_id_usuario BIGINT := OLD.id_usuario;
BEGIN
    IF EXISTS (
        SELECT 1
          FROM sagab.usuario_rol ur
          JOIN sagab.rol r ON r.id_rol = ur.id_rol
         WHERE ur.id_usuario = v_id_usuario
           AND r.codigo = 'SUPER_ADMIN'
    ) THEN
        IF TG_OP = 'DELETE'
           OR NEW.estado <> 'ACTIVO'::sagab.estado_usuario
           OR NEW.eliminada_en IS NOT NULL THEN
            RAISE EXCEPTION 'Una cuenta SUPER_ADMIN no puede desactivarse ni eliminarse'
                USING ERRCODE = '42501';
        END IF;
    END IF;

    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END
$funcion$;

ALTER FUNCTION sagab.fn_proteger_cuenta_super_admin() OWNER TO sagab_owner;
REVOKE ALL ON FUNCTION sagab.fn_proteger_cuenta_super_admin() FROM PUBLIC;

CREATE TRIGGER trg_proteger_estado_super_admin
BEFORE UPDATE OF estado, eliminada_en ON sagab.usuario
FOR EACH ROW EXECUTE FUNCTION sagab.fn_proteger_cuenta_super_admin();

CREATE TRIGGER trg_proteger_borrado_super_admin
BEFORE DELETE ON sagab.usuario
FOR EACH ROW EXECUTE FUNCTION sagab.fn_proteger_cuenta_super_admin();

CREATE FUNCTION sagab.fn_proteger_rol_super_admin()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, sagab
AS $funcion$
DECLARE
    v_codigo_anterior TEXT;
    v_codigo_nuevo TEXT;
    v_estado sagab.estado_usuario;
    v_eliminada_en TIMESTAMPTZ;
BEGIN
    IF TG_OP <> 'INSERT' THEN
        SELECT codigo INTO v_codigo_anterior
          FROM sagab.rol
         WHERE id_rol = OLD.id_rol;

        IF v_codigo_anterior = 'SUPER_ADMIN'
           AND (TG_OP = 'DELETE'
                OR NEW.id_usuario IS DISTINCT FROM OLD.id_usuario
                OR NEW.id_rol IS DISTINCT FROM OLD.id_rol) THEN
            RAISE EXCEPTION 'El rol SUPER_ADMIN permanente no puede retirarse de una cuenta'
                USING ERRCODE = '42501';
        END IF;
    END IF;

    IF TG_OP <> 'DELETE' THEN
        SELECT codigo INTO v_codigo_nuevo
          FROM sagab.rol
         WHERE id_rol = NEW.id_rol;

        IF v_codigo_nuevo = 'SUPER_ADMIN' THEN
            SELECT estado, eliminada_en
              INTO STRICT v_estado, v_eliminada_en
              FROM sagab.usuario
             WHERE id_usuario = NEW.id_usuario;

            IF v_estado <> 'ACTIVO'::sagab.estado_usuario OR v_eliminada_en IS NOT NULL THEN
                RAISE EXCEPTION 'El rol SUPER_ADMIN solo puede asignarse a una cuenta activa'
                    USING ERRCODE = '42501';
            END IF;
        END IF;
    END IF;

    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END
$funcion$;

ALTER FUNCTION sagab.fn_proteger_rol_super_admin() OWNER TO sagab_owner;
REVOKE ALL ON FUNCTION sagab.fn_proteger_rol_super_admin() FROM PUBLIC;

CREATE TRIGGER trg_proteger_rol_super_admin
BEFORE INSERT OR UPDATE OR DELETE ON sagab.usuario_rol
FOR EACH ROW EXECUTE FUNCTION sagab.fn_proteger_rol_super_admin();

COMMENT ON FUNCTION sagab.fn_proteger_cuenta_super_admin() IS
    'Impide bajas, inactivacion y eliminacion de cuentas SUPER_ADMIN permanentes.';
COMMENT ON FUNCTION sagab.fn_proteger_rol_super_admin() IS
    'Impide retirar SUPER_ADMIN y exige una cuenta activa al asignarlo.';

COMMIT;
