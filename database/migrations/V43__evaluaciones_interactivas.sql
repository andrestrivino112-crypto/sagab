-- Evaluaciones vinculadas al libro académico existente; ninguna nota histórica se modifica.
SELECT pg_advisory_xact_lock(hashtextextended('sagab:migracion:43_evaluaciones',0));
DO $rol$ BEGIN
    IF session_user <> 'sagab_migrator' OR NOT pg_has_role(session_user,'sagab_owner','MEMBER') THEN
        RAISE EXCEPTION 'V43 requiere sagab_migrator provisionado';
    END IF;
END $rol$;
SET LOCAL ROLE sagab_owner;

CREATE TABLE sagab.evaluacion (
    id_evaluacion BIGSERIAL PRIMARY KEY,
    id_asignacion BIGINT NOT NULL REFERENCES sagab.asignacion_docente(id_asignacion),
    id_tarea BIGINT UNIQUE REFERENCES sagab.tarea(id_tarea),
    titulo VARCHAR(150) NOT NULL CHECK (length(trim(titulo))>0),
    descripcion VARCHAR(1000), instrucciones VARCHAR(4000),
    parcial SMALLINT NOT NULL CHECK(parcial BETWEEN 1 AND 3),
    apertura TIMESTAMPTZ NOT NULL, cierre TIMESTAMPTZ NOT NULL CHECK(cierre>apertura),
    duracion_minutos INTEGER NOT NULL CHECK(duracion_minutos BETWEEN 1 AND 240),
    intentos_maximos INTEGER NOT NULL CHECK(intentos_maximos BETWEEN 1 AND 5),
    mezclar_preguntas BOOLEAN NOT NULL DEFAULT false,
    mezclar_opciones BOOLEAN NOT NULL DEFAULT false,
    mostrar_correctas BOOLEAN NOT NULL DEFAULT false,
    publicacion_resultados VARCHAR(20) NOT NULL CHECK(publicacion_resultados IN('INMEDIATO','AL_CIERRE','MANUAL')),
    resultados_publicados BOOLEAN NOT NULL DEFAULT false,
    estado VARCHAR(20) NOT NULL CHECK(estado IN('BORRADOR','PUBLICADA','ARCHIVADA')),
    preguntas JSONB NOT NULL CHECK(jsonb_typeof(preguntas)='array' AND jsonb_array_length(preguntas)<=100),
    creado_por BIGINT NOT NULL REFERENCES sagab.usuario(id_usuario),
    creado_en TIMESTAMPTZ NOT NULL DEFAULT now(), revision BIGINT NOT NULL DEFAULT 0,
    CHECK((estado='BORRADOR' AND id_tarea IS NULL) OR (estado<>'BORRADOR' AND id_tarea IS NOT NULL))
);
CREATE INDEX idx_evaluacion_asignacion ON sagab.evaluacion(id_asignacion,creado_en DESC);
CREATE TABLE sagab.evaluacion_participante (
    id_entrega BIGINT PRIMARY KEY REFERENCES sagab.entrega_tarea(id_entrega),
    id_evaluacion BIGINT NOT NULL REFERENCES sagab.evaluacion(id_evaluacion),
    finalizado_en TIMESTAMPTZ
);
CREATE INDEX idx_eval_participante_evaluacion ON sagab.evaluacion_participante(id_evaluacion);
CREATE INDEX idx_eval_participante_por_cerrar ON sagab.evaluacion_participante(id_evaluacion,id_entrega) WHERE finalizado_en IS NULL;
CREATE TABLE sagab.evaluacion_intento (
    id_intento BIGSERIAL PRIMARY KEY,
    id_evaluacion BIGINT NOT NULL REFERENCES sagab.evaluacion(id_evaluacion),
    id_entrega BIGINT NOT NULL REFERENCES sagab.evaluacion_participante(id_entrega),
    numero INTEGER NOT NULL CHECK(numero BETWEEN 1 AND 5), solicitud UUID NOT NULL,
    estado VARCHAR(30) NOT NULL CHECK(estado IN('EN_CURSO','PENDIENTE_REVISION','CORREGIDO')),
    iniciado_en TIMESTAMPTZ NOT NULL, vence_en TIMESTAMPTZ NOT NULL CHECK(vence_en>iniciado_en),
    entregado_en TIMESTAMPTZ,
    respuestas JSONB NOT NULL DEFAULT '{}' CHECK(jsonb_typeof(respuestas)='object'),
    puntos JSONB NOT NULL DEFAULT '{}' CHECK(jsonb_typeof(puntos)='object'),
    pendientes JSONB NOT NULL DEFAULT '[]' CHECK(jsonb_typeof(pendientes)='array'),
    revisado_por BIGINT REFERENCES sagab.usuario(id_usuario), revisado_en TIMESTAMPTZ,
    observacion VARCHAR(500), revision BIGINT NOT NULL DEFAULT 0,
    UNIQUE(id_entrega,numero), UNIQUE(id_entrega,solicitud),
    CHECK((estado='EN_CURSO' AND entregado_en IS NULL) OR (estado<>'EN_CURSO' AND entregado_en IS NOT NULL))
);
CREATE UNIQUE INDEX uq_eval_intento_activo ON sagab.evaluacion_intento(id_entrega) WHERE estado='EN_CURSO';
CREATE INDEX idx_eval_intento_evaluacion ON sagab.evaluacion_intento(id_evaluacion,id_entrega);
CREATE INDEX idx_eval_intento_vence ON sagab.evaluacion_intento(vence_en) WHERE estado='EN_CURSO';
CREATE TABLE sagab.evaluacion_archivo (
    id_archivo BIGSERIAL PRIMARY KEY,
    id_evaluacion BIGINT NOT NULL REFERENCES sagab.evaluacion(id_evaluacion),
    id_intento BIGINT REFERENCES sagab.evaluacion_intento(id_intento), id_pregunta VARCHAR(64),
    clave VARCHAR(500) NOT NULL UNIQUE, nombre VARCHAR(255) NOT NULL, mime VARCHAR(100) NOT NULL,
    bytes BIGINT NOT NULL CHECK(bytes>0), creado_por BIGINT NOT NULL REFERENCES sagab.usuario(id_usuario),
    CHECK((id_intento IS NULL AND id_pregunta IS NULL) OR (id_intento IS NOT NULL AND id_pregunta IS NOT NULL))
);
CREATE INDEX idx_eval_archivo_evaluacion ON sagab.evaluacion_archivo(id_evaluacion);
CREATE INDEX idx_eval_archivo_intento ON sagab.evaluacion_archivo(id_intento);

-- Auditoría especializada: conserva estados, responsables y notas; excluye respuestas,
-- claves de corrección, documentos, títulos, nombres y ubicaciones de almacenamiento.
CREATE FUNCTION auditoria.fn_auditar_evaluacion()
RETURNS TRIGGER LANGUAGE plpgsql SECURITY DEFINER
SET search_path=pg_catalog,auditoria,sagab AS $fn$
DECLARE a JSONB; d JSONB; cols TEXT[]; pk TEXT; permitidas TEXT[]:=ARRAY[
 'id_evaluacion','id_asignacion','id_tarea','id_entrega','id_intento','id_archivo',
 'numero','estado','parcial','apertura','cierre','duracion_minutos','intentos_maximos',
 'publicacion_resultados','resultados_publicados','iniciado_en','vence_en','entregado_en',
 'finalizado_en','revisado_por','revisado_en','revision','nota','nota_actual','nota_solicitada',
 'id_solicitud','solicitado_por','solicitado_en','resuelto_por','resuelto_en','creado_por','creado_en'];
BEGIN
 IF TG_OP<>'INSERT' THEN a:=to_jsonb(OLD); END IF;
 IF TG_OP<>'DELETE' THEN d:=to_jsonb(NEW); END IF;
 pk:=COALESCE(d->>TG_ARGV[0],a->>TG_ARGV[0]);
 IF TG_OP='UPDATE' THEN
  SELECT array_agg(x.key ORDER BY x.key) INTO cols FROM jsonb_each(a) x
   WHERE x.value IS DISTINCT FROM d->x.key AND x.key=ANY(permitidas);
  IF cols IS NULL THEN RETURN NEW; END IF;
 END IF;
 SELECT jsonb_object_agg(x.key,x.value) INTO a FROM jsonb_each(a) x WHERE x.key=ANY(permitidas);
 SELECT jsonb_object_agg(x.key,x.value) INTO d FROM jsonb_each(d) x WHERE x.key=ANY(permitidas);
 INSERT INTO auditoria.registro_cambio(esquema,tabla,id_fila,operacion,datos_antes,datos_despues,
  columnas_modificadas,usuario_bd,usuario_app,ip_cliente)
 VALUES(TG_TABLE_SCHEMA,TG_TABLE_NAME,pk,TG_OP::auditoria.tipo_operacion,a,d,cols,session_user,
  NULLIF(current_setting('sagab.usuario_app',true),''),NULLIF(current_setting('sagab.ip_cliente',true),'')::INET);
 RETURN COALESCE(NEW,OLD);
END $fn$;
REVOKE ALL ON FUNCTION auditoria.fn_auditar_evaluacion() FROM PUBLIC;
CREATE TRIGGER trg_audit_evaluacion AFTER INSERT OR UPDATE OR DELETE ON sagab.evaluacion
 FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar_evaluacion('id_evaluacion');
CREATE TRIGGER trg_audit_evaluacion_participante AFTER INSERT OR UPDATE OR DELETE ON sagab.evaluacion_participante
 FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar_evaluacion('id_entrega');
CREATE TRIGGER trg_audit_evaluacion_intento AFTER INSERT OR UPDATE OR DELETE ON sagab.evaluacion_intento
 FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar_evaluacion('id_intento');
CREATE TRIGGER trg_audit_evaluacion_archivo AFTER INSERT OR UPDATE OR DELETE ON sagab.evaluacion_archivo
 FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar_evaluacion('id_archivo');
CREATE TRIGGER trg_audit_entrega_nota AFTER UPDATE OF nota ON sagab.entrega_tarea
 FOR EACH ROW WHEN(OLD.nota IS DISTINCT FROM NEW.nota)
 EXECUTE FUNCTION auditoria.fn_auditar_evaluacion('id_entrega');
CREATE TRIGGER trg_audit_solicitud_valores AFTER INSERT OR UPDATE ON sagab.solicitud_cambio_nota
 FOR EACH ROW EXECUTE FUNCTION auditoria.fn_auditar_evaluacion('id_solicitud');

GRANT SELECT,INSERT,UPDATE,DELETE ON sagab.evaluacion,sagab.evaluacion_participante,
 sagab.evaluacion_intento,sagab.evaluacion_archivo TO sagab_app;
GRANT USAGE,SELECT ON SEQUENCE sagab.evaluacion_id_evaluacion_seq,
 sagab.evaluacion_intento_id_intento_seq,sagab.evaluacion_archivo_id_archivo_seq TO sagab_app;
