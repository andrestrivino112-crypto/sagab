-- Solo lo invoca verify-sagab3.py sobre el proyecto Docker aislado sagab3-review.
-- Identidades enteramente sintéticas; nunca se ejecuta en una institución real.
\getenv fixture_hash SAGAB_TEST_HASH
SET search_path=sagab,public;
BEGIN;
INSERT INTO sagab.usuario(email,username,hash_password,nombres,apellidos,estado,debe_cambiar_clave)
SELECT name||'@example.invalid',name,:'fixture_hash','CI',name,'ACTIVO',false
FROM unnest(ARRAY['ci_super','ci_admin','ci_teacher','ci_teacher_other','ci_student','ci_other','ci_parent']) name
ON CONFLICT(username) DO UPDATE SET hash_password=excluded.hash_password,estado='ACTIVO',debe_cambiar_clave=false;
INSERT INTO sagab.usuario_rol(id_usuario,id_rol)
SELECT u.id_usuario,r.id_rol FROM sagab.usuario u JOIN
 (VALUES('ci_super','SUPER_ADMIN'),('ci_admin','ADMIN'),('ci_teacher','DOCENTE'),
 ('ci_teacher_other','DOCENTE'),('ci_student','ESTUDIANTE'),('ci_other','ESTUDIANTE'),('ci_parent','REPRESENTANTE')) v(name,role)
 ON u.username=v.name JOIN sagab.rol r ON r.codigo=v.role
ON CONFLICT DO NOTHING;
INSERT INTO sagab.periodo_academico(nombre,anio_lectivo,fecha_inicio,fecha_fin,activo)
VALUES('CI SAGAB 3','2026-2027','2026-09-01','2027-08-31',true) ON CONFLICT(nombre,anio_lectivo) DO NOTHING;
INSERT INTO sagab.paralelo(nivel,seccion,anio_lectivo) VALUES('CI Curso','A','2026-2027'),('CI Curso','B','2026-2027') ON CONFLICT DO NOTHING;
INSERT INTO sagab.materia(codigo,nombre,area) VALUES('CI-MAT','CI Matemática','CI') ON CONFLICT DO NOTHING;
INSERT INTO sagab.docente(id_usuario) SELECT id_usuario FROM sagab.usuario WHERE username IN ('ci_teacher','ci_teacher_other') ON CONFLICT(id_usuario) DO NOTHING;
INSERT INTO sagab.representante(id_usuario,parentesco) SELECT id_usuario,'OTRO' FROM sagab.usuario WHERE username='ci_parent' ON CONFLICT(id_usuario) DO NOTHING;
INSERT INTO sagab.estudiante(codigo,nombres,apellidos,fecha_nacimiento,id_paralelo,id_representante,id_usuario,creado_en)
SELECT 'CI-STU-A','CI','Estudiante A','2012-01-01',p.id_paralelo,r.id_representante,u.id_usuario,'2026-09-01'
FROM sagab.paralelo p,sagab.representante r,sagab.usuario u
WHERE p.nivel='CI Curso' AND p.seccion='A' AND p.anio_lectivo='2026-2027'
 AND r.id_usuario=(SELECT id_usuario FROM sagab.usuario WHERE username='ci_parent') AND u.username='ci_student'
ON CONFLICT(codigo) DO NOTHING;
INSERT INTO sagab.estudiante(codigo,nombres,apellidos,fecha_nacimiento,id_paralelo,id_usuario,creado_en)
SELECT 'CI-STU-B','CI','Estudiante B','2012-01-01',p.id_paralelo,u.id_usuario,'2026-09-01'
FROM sagab.paralelo p,sagab.usuario u
WHERE p.nivel='CI Curso' AND p.seccion='B' AND p.anio_lectivo='2026-2027' AND u.username='ci_other'
ON CONFLICT(codigo) DO NOTHING;
INSERT INTO sagab.asignacion_docente(id_docente,id_materia,id_paralelo,id_periodo)
SELECT d.id_docente,m.id_materia,p.id_paralelo,pa.id_periodo
FROM sagab.docente d JOIN sagab.usuario u USING(id_usuario),sagab.materia m,sagab.paralelo p,sagab.periodo_academico pa
WHERE m.codigo='CI-MAT' AND p.nivel='CI Curso' AND p.anio_lectivo='2026-2027'
 AND pa.nombre='CI SAGAB 3' AND ((p.seccion='A' AND u.username='ci_teacher') OR (p.seccion='B' AND u.username='ci_teacher_other'))
ON CONFLICT DO NOTHING;
INSERT INTO sagab.rubro(tipo,nombre,valor,anio_lectivo)
SELECT 'PENSION','CI Pensión',100.00,'2026-2027'
WHERE NOT EXISTS(SELECT 1 FROM sagab.rubro WHERE nombre='CI Pensión' AND anio_lectivo='2026-2027');
COMMIT;
