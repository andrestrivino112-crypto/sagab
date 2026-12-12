-- Evolución aditiva: los estados y las obligaciones/pagos anteriores se conservan.
SET LOCAL ROLE sagab_owner;
SET LOCAL search_path = sagab, pg_catalog;

ALTER TABLE sagab.pago ADD COLUMN clave_idempotencia VARCHAR(100);
CREATE UNIQUE INDEX uq_pago_operacion ON sagab.pago(id_obligacion, registrado_por, clave_idempotencia)
    WHERE clave_idempotencia IS NOT NULL;

CREATE TABLE sagab.fin_politica_pension (
    id BIGSERIAL PRIMARY KEY,
    id_periodo INT NOT NULL REFERENCES sagab.periodo_academico(id_periodo),
    id_rubro INT NOT NULL REFERENCES sagab.rubro(id_rubro),
    valor_base NUMERIC(8,2) NOT NULL CHECK (valor_base >= 0),
    mes_inicio DATE NOT NULL CHECK (extract(day from mes_inicio) = 1),
    mes_fin DATE NOT NULL CHECK (extract(day from mes_fin) = 1 AND mes_fin >= mes_inicio),
    dia_vencimiento INT NOT NULL CHECK (dia_vencimiento BETWEEN 1 AND 31),
    dias_recordatorio INT NOT NULL DEFAULT 3 CHECK (dias_recordatorio BETWEEN 0 AND 30),
    automatica BOOLEAN NOT NULL DEFAULT false,
    creado_por BIGINT NOT NULL REFERENCES sagab.usuario(id_usuario),
    actualizado_en TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE(id_periodo, id_rubro)
);

CREATE TABLE sagab.fin_beneficio (
    id BIGSERIAL PRIMARY KEY,
    id_politica BIGINT NOT NULL REFERENCES sagab.fin_politica_pension(id),
    id_estudiante BIGINT NOT NULL REFERENCES sagab.estudiante(id_estudiante),
    categoria VARCHAR(12) NOT NULL CHECK (categoria IN ('BECA','DESCUENTO')),
    tipo VARCHAR(12) NOT NULL CHECK (tipo IN ('FIJO','PORCENTAJE')),
    valor NUMERIC(8,2) NOT NULL CHECK (valor >= 0 AND (tipo <> 'PORCENTAJE' OR valor <= 100)),
    mes_inicio DATE NOT NULL CHECK (extract(day from mes_inicio) = 1),
    mes_fin DATE NOT NULL CHECK (extract(day from mes_fin) = 1 AND mes_fin >= mes_inicio),
    autorizado_por BIGINT NOT NULL REFERENCES sagab.usuario(id_usuario),
    actualizado_en TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE(id_politica, id_estudiante)
);
ALTER TABLE sagab.obligacion_pago
    ADD COLUMN id_politica_pension BIGINT REFERENCES sagab.fin_politica_pension(id),
    ADD COLUMN valor_base_generado NUMERIC(8,2),
    ADD COLUMN descuento_generado NUMERIC(8,2),
    ADD CONSTRAINT ck_obligacion_descuento_generado CHECK
        (valor_base_generado IS NULL OR (valor_base_generado >= 0 AND descuento_generado >= 0
          AND descuento_generado <= valor_base_generado));

CREATE TABLE sagab.fin_importacion_bancaria (
    id BIGSERIAL PRIMARY KEY,
    alias_cuenta VARCHAR(60) NOT NULL,
    hash_archivo CHAR(64) NOT NULL,
    importado_por BIGINT NOT NULL REFERENCES sagab.usuario(id_usuario),
    creado_en TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE(alias_cuenta, hash_archivo)
);

CREATE TABLE sagab.fin_movimiento_bancario (
    id BIGSERIAL PRIMARY KEY,
    id_importacion BIGINT NOT NULL REFERENCES sagab.fin_importacion_bancaria(id),
    alias_cuenta VARCHAR(60) NOT NULL,
    identificador VARCHAR(100) NOT NULL,
    fecha DATE NOT NULL,
    valor NUMERIC(8,2) NOT NULL CHECK (valor > 0),
    moneda VARCHAR(3) NOT NULL CHECK (moneda = 'USD'),
    referencia VARCHAR(100) NOT NULL,
    codigo_estudiante VARCHAR(15),
    estado VARCHAR(15) NOT NULL DEFAULT 'EN_REVISION'
        CHECK (estado IN ('EN_REVISION','VALIDADO','RECHAZADO','CONCILIADO')),
    revisado_por BIGINT REFERENCES sagab.usuario(id_usuario),
    revisado_en TIMESTAMPTZ,
    observaciones VARCHAR(500),
    UNIQUE(alias_cuenta, identificador),
    CHECK (estado = 'EN_REVISION' OR (revisado_por IS NOT NULL AND revisado_en IS NOT NULL))
);
CREATE INDEX idx_fin_movimiento_estado ON sagab.fin_movimiento_bancario(estado, fecha, id);
ALTER TABLE sagab.pago ADD COLUMN id_movimiento_bancario BIGINT
    REFERENCES sagab.fin_movimiento_bancario(id) UNIQUE;
-- Una transferencia conciliada tiene evidencia bancaria; no inventa un comprobante.
ALTER TABLE sagab.pago DROP CONSTRAINT chk_pago_transferencia_comprobante;
ALTER TABLE sagab.pago ADD CONSTRAINT chk_pago_transferencia_comprobante
    CHECK (metodo <> 'TRANSFERENCIA' OR comprobante_url IS NOT NULL OR id_movimiento_bancario IS NOT NULL);

CREATE FUNCTION sagab.fn_validar_pago_bancario() RETURNS trigger
LANGUAGE plpgsql SET search_path = pg_catalog, sagab AS $$
BEGIN
    IF NEW.id_movimiento_bancario IS NOT NULL AND NOT EXISTS (
        SELECT 1 FROM sagab.fin_movimiento_bancario m
        WHERE m.id = NEW.id_movimiento_bancario AND m.estado IN ('VALIDADO','CONCILIADO')
          AND m.valor = NEW.valor_pagado AND m.moneda = 'USD'
          AND NEW.metodo = 'TRANSFERENCIA' AND NEW.estado_revision = 'APROBADO'
    ) THEN
        RAISE EXCEPTION 'Movimiento bancario no validado o incompatible' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER trg_validar_pago_bancario BEFORE INSERT OR UPDATE ON sagab.pago
    FOR EACH ROW EXECUTE FUNCTION sagab.fn_validar_pago_bancario();

CREATE TABLE sagab.fin_transicion_pago (
    id BIGSERIAL PRIMARY KEY,
    id_pago BIGINT NOT NULL REFERENCES sagab.pago(id_pago),
    estado_anterior VARCHAR(15),
    estado_nuevo VARCHAR(15) NOT NULL CHECK (estado_nuevo IN ('EN_REVISION','APROBADO','RECHAZADO')),
    responsable BIGINT NOT NULL REFERENCES sagab.usuario(id_usuario),
    creado_en TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_fin_transicion_pago ON sagab.fin_transicion_pago(id_pago, id);

CREATE TABLE sagab.fin_preferencia_notificacion (
    rol VARCHAR(20) PRIMARY KEY CHECK (rol IN ('ESTUDIANTE','REPRESENTANTE','ADMIN','SUPER_ADMIN')),
    activa BOOLEAN NOT NULL DEFAULT true
);
INSERT INTO sagab.fin_preferencia_notificacion(rol)
    VALUES ('ESTUDIANTE'), ('REPRESENTANTE'), ('ADMIN'), ('SUPER_ADMIN');
CREATE TABLE sagab.fin_evento_notificacion (
    evento VARCHAR(120) NOT NULL,
    id_destinatario BIGINT NOT NULL REFERENCES sagab.usuario(id_usuario),
    creado_en TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY(evento, id_destinatario)
);

-- Bitácora mínima de configuración/conciliación: nunca copia referencias ni CSV.
CREATE TABLE sagab.fin_historial (
    id BIGSERIAL PRIMARY KEY,
    tabla VARCHAR(60) NOT NULL,
    id_registro BIGINT NOT NULL,
    operacion VARCHAR(6) NOT NULL,
    actor TEXT NOT NULL,
    estado_anterior VARCHAR(15),
    estado_nuevo VARCHAR(15),
    creado_en TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE FUNCTION sagab.fn_auditar_finanzas() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, sagab AS $$
BEGIN
    INSERT INTO sagab.fin_historial(tabla,id_registro,operacion,actor,estado_anterior,estado_nuevo)
    VALUES(TG_TABLE_NAME, (to_jsonb(NEW)->>'id')::BIGINT, TG_OP,
           coalesce(nullif(current_setting('sagab.usuario_app',true),''),'sistema'),
           CASE WHEN TG_OP = 'UPDATE' THEN to_jsonb(OLD)->>'estado' ELSE NULL END,
           to_jsonb(NEW)->>'estado');
    RETURN NEW;
END $$;
CREATE TRIGGER trg_fin_politica_auditoria AFTER INSERT OR UPDATE ON sagab.fin_politica_pension
    FOR EACH ROW EXECUTE FUNCTION sagab.fn_auditar_finanzas();
CREATE TRIGGER trg_fin_beneficio_auditoria AFTER INSERT OR UPDATE ON sagab.fin_beneficio
    FOR EACH ROW EXECUTE FUNCTION sagab.fn_auditar_finanzas();
CREATE TRIGGER trg_fin_movimiento_auditoria AFTER INSERT OR UPDATE ON sagab.fin_movimiento_bancario
    FOR EACH ROW EXECUTE FUNCTION sagab.fn_auditar_finanzas();
CREATE TRIGGER trg_fin_importacion_auditoria AFTER INSERT ON sagab.fin_importacion_bancaria
    FOR EACH ROW EXECUTE FUNCTION sagab.fn_auditar_finanzas();

CREATE FUNCTION sagab.fn_fin_historial_inmutable() RETURNS trigger
LANGUAGE plpgsql SET search_path = pg_catalog, sagab AS $$
BEGIN
    RAISE EXCEPTION 'La bitacora financiera es inmutable' USING ERRCODE = '42501';
END $$;
CREATE TRIGGER trg_fin_historial_inmutable BEFORE UPDATE OR DELETE ON sagab.fin_historial
    FOR EACH ROW EXECUTE FUNCTION sagab.fn_fin_historial_inmutable();
CREATE TRIGGER trg_fin_transicion_inmutable BEFORE UPDATE OR DELETE ON sagab.fin_transicion_pago
    FOR EACH ROW EXECUTE FUNCTION sagab.fn_fin_historial_inmutable();

GRANT SELECT, INSERT, UPDATE ON sagab.fin_politica_pension, sagab.fin_beneficio,
    sagab.fin_movimiento_bancario, sagab.fin_preferencia_notificacion TO sagab_app;
GRANT SELECT, INSERT ON sagab.fin_importacion_bancaria, sagab.fin_transicion_pago,
    sagab.fin_evento_notificacion TO sagab_app;
GRANT SELECT ON sagab.fin_historial TO sagab_app;
GRANT USAGE, SELECT ON SEQUENCE sagab.fin_politica_pension_id_seq, sagab.fin_beneficio_id_seq,
    sagab.fin_importacion_bancaria_id_seq, sagab.fin_movimiento_bancario_id_seq,
    sagab.fin_transicion_pago_id_seq TO sagab_app;
REVOKE ALL ON FUNCTION sagab.fn_auditar_finanzas(), sagab.fn_fin_historial_inmutable(),
    sagab.fn_validar_pago_bancario() FROM PUBLIC;
