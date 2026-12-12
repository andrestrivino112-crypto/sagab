-- Recuperación observable de generación mensual y recordatorios financieros.
CREATE TABLE sagab.fin_trabajo (
  clave VARCHAR(100) PRIMARY KEY,
  tipo VARCHAR(12) NOT NULL CHECK(tipo IN ('PENSION','AVISOS')),
  id_politica BIGINT REFERENCES sagab.fin_politica_pension(id),
  estado VARCHAR(12) NOT NULL DEFAULT 'PENDIENTE'
    CHECK(estado IN ('PENDIENTE','ERROR','AGOTADO','RESUELTO')),
  intentos SMALLINT NOT NULL DEFAULT 0 CHECK(intentos BETWEEN 0 AND 5),
  proximo_intento TIMESTAMPTZ NOT NULL DEFAULT now(),
  ultimo_error_codigo VARCHAR(80),
  actualizado_en TIMESTAMPTZ NOT NULL DEFAULT now(),
  CHECK((tipo='PENSION' AND id_politica IS NOT NULL) OR (tipo='AVISOS' AND id_politica IS NULL))
);
CREATE INDEX idx_fin_trabajo_proximo ON sagab.fin_trabajo(proximo_intento)
 WHERE estado IN ('PENDIENTE','ERROR');
CREATE TRIGGER trg_audit_fin_trabajo AFTER INSERT OR UPDATE ON sagab.fin_trabajo
 FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar_automatizacion('clave');
GRANT SELECT,INSERT,UPDATE ON sagab.fin_trabajo TO sagab_app;
