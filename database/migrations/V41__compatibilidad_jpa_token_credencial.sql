-- SAGAB V41 - alinea token_credencial con el contrato JPA sin alterar hashes.

SELECT pg_advisory_xact_lock(
    hashtextextended('sagab:migracion:41_token_hash_varchar', 0)
);

DO $preflight$
BEGIN
    IF session_user <> 'sagab_migrator'
       OR NOT pg_has_role(session_user, 'sagab_owner', 'MEMBER') THEN
        RAISE EXCEPTION 'V41 debe ejecutarse como sagab_migrator provisionado';
    END IF;
    IF to_regclass('sagab.token_credencial') IS NULL THEN
        RAISE EXCEPTION 'No se puede aplicar V41: falta token_credencial de V37';
    END IF;
    IF EXISTS (
        SELECT 1 FROM sagab.token_credencial
         WHERE token_hash IS NULL
            OR btrim(token_hash) !~ '^[0-9a-f]{64}$'
    ) THEN
        RAISE EXCEPTION 'V41 encontró un hash de credencial inválido';
    END IF;
END
$preflight$;

SET LOCAL ROLE sagab_owner;

ALTER TABLE sagab.token_credencial
    ALTER COLUMN token_hash TYPE VARCHAR(64)
    USING btrim(token_hash)::VARCHAR(64);

COMMENT ON COLUMN sagab.token_credencial.token_hash IS
    'SHA-256 hexadecimal de 64 caracteres; nunca contiene el token en claro.';

