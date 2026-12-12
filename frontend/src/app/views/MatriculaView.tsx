import { useEffect, useState } from "react";
import { useWatch, type Path } from "react-hook-form";
import { z } from "zod";
import * as reglas from "../../forms/reglas";
import { aplicarErroresApi, useFormulario } from "../../forms/useFormulario";
import { AlertCircle, AlertTriangle, CheckCircle, Clock, Copy, Info, Loader2, Save } from "lucide-react";
import { ApiError } from "../../api/client";
import { paralelos as paralelosApi, matriculas as matriculasApi, type ParaleloOpcion, type MatriculaRequest } from "../../api/sagab";
import { ImportarMatriculas } from "../../features/enrollments/ImportarMatriculas";
import { DateField } from "../components/DateField";
import { useController } from "react-hook-form";
import { FormField } from "../components/FormField";
import { TopBar } from "../components/TopBar";
import { useToast } from "../components/Toast";
// Bootstrap solo lo usa este formulario: se importa aquí (no en index.css global)
// para que el code-splitting de MatriculaView lo cargue únicamente cuando se navega a esta vista.
import "../../styles/forms-scoped.css";

// ── Datos y validación ──────────────────────────────────────────────────────
const GENEROS = [{ v: "M", l: "Masculino" }, { v: "F", l: "Femenino" }, { v: "O", l: "Otro" }];
const TIPOS_SANGRE = ["A+","A-","B+","B-","AB+","AB-","O+","O-"];
const PARENTESCOS = ["Padre", "Madre", "Tutor legal", "Otro"];
const NIVEL_EDAD: Record<string, [number, number]> = {
  "1° BGU": [14, 16],
  "2° BGU": [15, 17],
  "3° BGU": [16, 18],
};
const DOCUMENTOS_REQUERIDOS = [
  { id: "cedula_est", label: "Copia de cédula del estudiante" },
  { id: "partida",    label: "Partida de nacimiento" },
  { id: "foto",       label: "Foto tamaño carnet" },
  { id: "conducta",   label: "Certificado de conducta" },
];

const esquema = z.object({
  estudianteNombres: reglas.nombre(),
  estudianteApellidos: reglas.nombre(),
  estudianteCedula: reglas.cedula,
  fechaNacimiento: reglas.fechaNacimiento,
  genero: reglas.seleccion,
  idParalelo: reglas.seleccion,
  institucionProcedencia: reglas.opcional(150),
  direccion: reglas.texto(8, 150),
  telefonoEstudiante: reglas.telefonoOpcional,
  tipoSangre: z.string(),
  condicionMedica: reglas.opcional(500),
  representanteNombres: reglas.nombre(),
  representanteApellidos: reglas.nombre(),
  representanteCedula: reglas.cedula,
  parentesco: reglas.seleccion,
  representanteEmail: reglas.correo,
  representanteTelefono: reglas.telefono,
  contactoEmergencia: reglas.contactoEmergencia,
  documentos: z.array(z.string()).length(DOCUMENTOS_REQUERIDOS.length,
    "Debe confirmar la entrega de todos los documentos para matricular"),
}).superRefine((v, ctx) => {
  if (v.estudianteCedula && v.estudianteCedula === v.representanteCedula) {
    ctx.addIssue({ code: "custom", path: ["representanteCedula"],
      message: "No puede ser igual a la cédula del estudiante" });
  }
});

type MatriculaData = z.infer<typeof esquema>;
type FieldKey = keyof MatriculaData;

const MATRICULA_EMPTY: MatriculaData = {
  estudianteNombres: "", estudianteApellidos: "", estudianteCedula: "", fechaNacimiento: "", genero: "",
  idParalelo: "", institucionProcedencia: "",
  direccion: "", telefonoEstudiante: "", tipoSangre: "", condicionMedica: "",
  representanteNombres: "", representanteApellidos: "", representanteCedula: "", parentesco: "",
  representanteEmail: "", representanteTelefono: "", contactoEmergencia: "",
  documentos: [],
};

interface Alerta { msg: string; tipo: "error" | "warning" | "info"; }

function businessAlerts(fechaNacimiento: string, condicionMedica: string, nivelSeleccionado?: string): Alerta[] {
  const alerts: Alerta[] = [];
  const edad = fechaNacimiento ? reglas.edad(fechaNacimiento) : null;
  if (edad !== null && nivelSeleccionado && NIVEL_EDAD[nivelSeleccionado]) {
    const [min, max] = NIVEL_EDAD[nivelSeleccionado];
    if (edad < min || edad > max) {
      alerts.push({ msg: `La edad del estudiante (${edad} años) no es la típica para ${nivelSeleccionado} (${min}–${max} años).`, tipo: "warning" });
    }
  }
  if (condicionMedica.trim()) {
    alerts.push({ msg: `Estudiante con condición médica registrada: "${condicionMedica.trim()}". Notificar a docentes.`, tipo: "info" });
  }
  return alerts;
}

// ── Vista ────────────────────────────────────────────────────────────────────
export function MatriculaView() {
  const toast = useToast();
  const formulario = useFormulario(esquema, MATRICULA_EMPTY, { mode: "onTouched" });
  const { register, handleSubmit, reset, getValues, setValue, control,
    formState: { errors, isValid, touchedFields, dirtyFields, submitCount } } = formulario;
  const { field: campoFecha } = useController({ control, name: "fechaNacimiento" });
  const valores = useWatch({ control }) as MatriculaData;
  const [saving, setSaving] = useState(false);
  const [saved, setSaved] = useState<{
    codigo: string;
    usuarioEstudiante: string;
    canalActivacion: "EMAIL" | "ADMIN_LINK" | "BOTH";
    enlaceActivacion: string | null;
  } | null>(null);
  const [paralelosOpciones, setParalelosOpciones] = useState<ParaleloOpcion[]>([]);
  const [loadingParalelos, setLoadingParalelos] = useState(true);
  const [errorParalelos, setErrorParalelos] = useState<string | null>(null);

  const cargarParalelos = async () => {
    setLoadingParalelos(true);
    setErrorParalelos(null);
    try {
      const opciones = await paralelosApi.listar();
      setParalelosOpciones(opciones);
      const elegido = getValues("idParalelo");
      if (elegido && !opciones.some(p => String(p.id) === elegido)) setValue("idParalelo", "", { shouldValidate: true });
    } catch (e) {
      setParalelosOpciones([]);
      setErrorParalelos(e instanceof ApiError
        ? e.message
        : "No se pudieron cargar los períodos y paralelos disponibles.");
    } finally {
      setLoadingParalelos(false);
    }
  };

  useEffect(() => { void cargarParalelos(); }, []); // eslint-disable-line react-hooks/exhaustive-deps

  const paraleloSeleccionado = paralelosOpciones.find(p => String(p.id) === valores.idParalelo);
  const alerts = businessAlerts(valores.fechaNacimiento, valores.condicionMedica, paraleloSeleccionado?.nivel);

  // Un campo se pinta en cuanto el usuario lo toca (o lo escribe) y al intentar enviar.
  const revisado = (key: FieldKey) => Boolean(touchedFields[key] || dirtyFields[key] || submitCount > 0 || errors[key]?.type === "server");
  const err = (key: FieldKey) => revisado(key) ? errors[key]?.message : undefined;
  const cls = (key: FieldKey, base: string) => {
    if (!revisado(key)) return base;
    if (errors[key]) return `${base} is-invalid`;
    return String(valores[key] ?? "").trim() ? `${base} is-valid` : base;
  };

  const submit = handleSubmit(async datos => {
    const paralelo = paralelosOpciones.find(p => String(p.id) === datos.idParalelo);
    if (!paralelo) return;
    setSaving(true);
    setSaved(null);
    const { idParalelo: _idParalelo, ...campos } = datos;
    const req: MatriculaRequest = {
      ...campos,
      estudianteNombres: datos.estudianteNombres.trim(),
      estudianteApellidos: datos.estudianteApellidos.trim(),
      nivel: paralelo.nivel,
      seccion: paralelo.seccion,
      anioLectivo: paralelo.anioLectivo,
      institucionProcedencia: datos.institucionProcedencia || undefined,
      direccion: datos.direccion.trim(),
      telefonoEstudiante: datos.telefonoEstudiante || undefined,
      tipoSangre: datos.tipoSangre || undefined,
      condicionMedica: datos.condicionMedica || undefined,
      representanteNombres: datos.representanteNombres.trim(),
      representanteApellidos: datos.representanteApellidos.trim(),
      representanteEmail: datos.representanteEmail.trim().toLowerCase(),
      contactoEmergencia: datos.contactoEmergencia.trim(),
    };
    try {
      const resp = await matriculasApi.crear(req);
      setSaved({
        codigo: resp.codigo,
        usuarioEstudiante: resp.usuarioEstudiante,
        canalActivacion: resp.canalActivacion,
        enlaceActivacion: resp.enlaceActivacion,
      });
      toast.success(`Matrícula registrada correctamente · código ${resp.codigo}`);
      toast.success(`Usuario creado correctamente: ${resp.usuarioEstudiante}`);
      reset(MATRICULA_EMPTY);
    } catch (e) {
      // Los errores por campo del back (400/409) se muestran debajo de su campo.
      const alias: Record<string, Path<MatriculaData>> = {
        nivel: "idParalelo", seccion: "idParalelo", anioLectivo: "idParalelo",
      };
      toast.error(aplicarErroresApi(formulario, e, alias, "No se pudo registrar la matrícula. Intente nuevamente."));
    } finally {
      setSaving(false);
    }
  });

  const docsOk = valores.documentos.length === DOCUMENTOS_REQUERIDOS.length;

  const copiarActivacion = async (enlace: string) => {
    try {
      await navigator.clipboard.writeText(enlace);
      toast.success("Enlace de activación copiado. Entréguelo únicamente al representante.");
    } catch {
      toast.error("No se pudo copiar automáticamente. Seleccione y copie el enlace manualmente.");
    }
  };

  return (
    <div className="matricula-form">
      <style>{`
        .matricula-form .form-control.is-valid,
        .matricula-form .form-select.is-valid {
          border-color: #2E75B6;
          box-shadow: none;
          background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 8 8'%3E%3Cpath fill='%232E75B6' d='M2.3 6.73L.6 4.53c-.39-.51-.28-1.24.24-1.62.51-.38 1.24-.28 1.62.24l.9 1.15L6.4 1.4c.4-.5 1.12-.58 1.62-.18.5.4.58 1.13.18 1.63L3.6 6.6c-.4.5-1.1.53-1.3.13z'/%3E%3C/svg%3E");
          background-repeat: no-repeat;
          background-size: 1rem 1rem;
        }
        .matricula-form .form-control.is-valid {
          background-position: right .75rem center;
          padding-right: 2.5rem;
        }
        .matricula-form .form-select.is-valid {
          background-position: right 2rem center;
          padding-right: 3.25rem;
        }
        .matricula-form .form-control.is-valid:focus,
        .matricula-form .form-select.is-valid:focus {
          border-color: #2E75B6;
          box-shadow: 0 0 0 .25rem rgba(46,117,182,.25);
        }
        .matricula-form .form-control.is-invalid,
        .matricula-form .form-select.is-invalid {
          border-width: 2px;
          background-color: #FDECEC;
        }
        .matricula-form .form-control.is-invalid:focus,
        .matricula-form .form-select.is-invalid:focus {
          box-shadow: 0 0 0 .25rem rgba(198,40,40,.25);
        }
        .matricula-form .invalid-feedback { font-weight: 600; }
        .matricula-form .form-label { font-weight: 500; color: #33414F; }
        .matricula-form .card-header { font-weight: 600; color: #1A1A1A; }
        .matricula-form .docs-box.is-valid { border-color: #2E75B6 !important; background: #EAF2FB; }
        .matricula-form .docs-box.is-invalid { border-color: #C62828 !important; border-width: 2px; background: #FDECEC; }
        .matricula-form .rdp { --rdp-accent-color: #2E75B6; --rdp-background-color: #EAF2FB; margin: 0; }
      `}</style>

      <TopBar title="Matrícula de Estudiante" subtitle="Formulario de inscripción · registra al estudiante y los datos de contacto de su representante" />
      <div className="p-4" style={{ maxWidth: 560 }}>

        <ImportarMatriculas />

        {/* Alertas de negocio (no dependen de un solo campo) */}
        {alerts.length > 0 && (
          <div className="mb-3">
            {alerts.map((a, i) => (
              <div key={i} className={`alert d-flex align-items-start gap-2 py-2 mb-2 ${
                a.tipo === "error" ? "alert-danger" : a.tipo === "warning" ? "alert-warning" : "alert-info"}`} role="alert">
                {a.tipo === "error"   && <AlertTriangle size={16} className="flex-shrink-0 mt-1" aria-hidden="true" />}
                {a.tipo === "warning" && <Clock         size={16} className="flex-shrink-0 mt-1" aria-hidden="true" />}
                {a.tipo === "info"    && <Info          size={16} className="flex-shrink-0 mt-1" aria-hidden="true" />}
                <span className="small mb-0">{a.msg}</span>
              </div>
            ))}
          </div>
        )}

        {/* 1. Datos del estudiante — un campo por fila */}
        <div className="card shadow-sm mb-3">
          <h2 className="card-header bg-white h6 mb-0">Datos del estudiante</h2>
          <div className="card-body d-flex flex-column gap-3">
            <FormField label="Nombres" error={err("estudianteNombres")}>
              <input className={cls("estudianteNombres", "form-control")} {...register("estudianteNombres")} placeholder="Ej. Alejandra Nicole" autoComplete="given-name" maxLength={80} />
            </FormField>
            <FormField label="Apellidos" error={err("estudianteApellidos")}>
              <input className={cls("estudianteApellidos", "form-control")} {...register("estudianteApellidos")} placeholder="Ej. Morales Vega" autoComplete="family-name" maxLength={80} />
            </FormField>
            <FormField label="Cédula de identidad" error={err("estudianteCedula")} hint={!revisado("estudianteCedula") ? "10 dígitos, cédula ecuatoriana" : undefined}>
              <input className={cls("estudianteCedula", "form-control")} {...register("estudianteCedula")} placeholder="1712345678" inputMode="numeric" maxLength={10} />
            </FormField>
            <FormField label="Fecha de nacimiento" error={err("fechaNacimiento")}>
              <DateField value={campoFecha.value} onChange={v => { campoFecha.onChange(v); campoFecha.onBlur(); }}
                className={cls("fechaNacimiento", "form-control")} maxDate={new Date()} />
            </FormField>
            <FormField label="Género" error={err("genero")}>
              <select className={cls("genero", "form-select")} {...register("genero")}>
                <option value="">No registra</option>
                {GENEROS.map(g => <option key={g.v} value={g.v}>{g.l}</option>)}
              </select>
            </FormField>
            <FormField
              label="Período y paralelo a matricular"
              error={err("idParalelo")}
              hint={!loadingParalelos && !errorParalelos && paralelosOpciones.length > 0
                ? "Seleccione el curso correspondiente al período lectivo."
                : undefined}
            >
              <select
                className={cls("idParalelo", "form-select")}
                {...register("idParalelo")}
                disabled={loadingParalelos || errorParalelos !== null || paralelosOpciones.length === 0}
              >
                <option value="">
                  {loadingParalelos
                    ? "Cargando períodos y paralelos…"
                    : errorParalelos
                      ? "No se pudieron cargar las opciones"
                      : paralelosOpciones.length === 0
                        ? "No hay períodos y paralelos configurados"
                        : "Seleccione…"}
                </option>
                {paralelosOpciones.map(p => (
                  <option key={p.id} value={p.id}>{p.nivel} · {p.anioLectivo} · {p.seccion}</option>
                ))}
              </select>
              {errorParalelos && (
                <div role="alert" className="alert alert-danger d-flex align-items-center justify-content-between gap-2 py-2 px-3 mt-2 mb-0 small">
                  <span><AlertCircle size={14} className="me-1" style={{ verticalAlign: "-2px" }} aria-hidden="true" />{errorParalelos}</span>
                  <button type="button" className="btn btn-sm btn-outline-danger flex-shrink-0" onClick={() => void cargarParalelos()} disabled={loadingParalelos}>
                    Reintentar
                  </button>
                </div>
              )}
              {!loadingParalelos && !errorParalelos && paralelosOpciones.length === 0 && (
                <div role="status" className="alert alert-warning d-flex align-items-center justify-content-between gap-2 py-2 px-3 mt-2 mb-0 small">
                  <span>No hay estructura académica disponible para matricular.</span>
                  <button type="button" className="btn btn-sm btn-outline-secondary flex-shrink-0" onClick={() => void cargarParalelos()}>
                    Actualizar
                  </button>
                </div>
              )}
            </FormField>
            <FormField label="Dirección domiciliaria" error={err("direccion")}>
              <input className={cls("direccion", "form-control")} {...register("direccion")} placeholder="Calle, número, sector" autoComplete="street-address" maxLength={150} />
            </FormField>
            <FormField label="Teléfono del estudiante" error={err("telefonoEstudiante")} required={false} hint={!revisado("telefonoEstudiante") ? "Opcional · Ej. 0991234567" : undefined}>
              <input className={cls("telefonoEstudiante", "form-control")} {...register("telefonoEstudiante")} placeholder="09XXXXXXXX" inputMode="numeric" maxLength={10} />
            </FormField>
          </div>
        </div>

        {/* 2. Salud */}
        <div className="card shadow-sm mb-3">
          <h2 className="card-header bg-white h6 mb-0">Información de salud</h2>
          <div className="card-body d-flex flex-column gap-3">
            <FormField label="Tipo de sangre" required={false}>
              <select className={cls("tipoSangre", "form-select")} {...register("tipoSangre")}>
                <option value="">Seleccione…</option>
                {TIPOS_SANGRE.map(t => <option key={t}>{t}</option>)}
              </select>
            </FormField>
            <FormField label="Alergias / condición médica" required={false}>
              <textarea className={cls("condicionMedica", "form-control")} {...register("condicionMedica")} placeholder="Ninguna, si no aplica" rows={2} maxLength={500} />
            </FormField>
          </div>
        </div>

        {/* 3. Representante legal y contacto (información, sin cuenta de acceso) */}
        <div className="card shadow-sm mb-3">
          <div className="card-header bg-white">
            <h2 className="h6 mb-1">Padre, madre o representante legal</h2>
            <div
              className="mt-2 d-flex align-items-start gap-2 rounded-3 border px-3 py-2"
              style={{ backgroundColor: "#EAF6FF", borderColor: "#7EB8D8", color: "#123B5A" }}
            >
              <Info size={17} className="flex-shrink-0 mt-1" aria-hidden="true" />
              <p className="mb-0 small fw-semibold lh-sm">
                Estos datos se guardan únicamente en la ficha de matrícula. <strong>No se creará una cuenta de usuario para el representante.</strong>
              </p>
            </div>
          </div>
          <div className="card-body d-flex flex-column gap-3">
            <FormField label="Nombres del representante" error={err("representanteNombres")}>
              <input className={cls("representanteNombres", "form-control")} {...register("representanteNombres")} placeholder="Ej. Ana María" autoComplete="given-name" maxLength={80} />
            </FormField>
            <FormField label="Apellidos del representante" error={err("representanteApellidos")}>
              <input className={cls("representanteApellidos", "form-control")} {...register("representanteApellidos")} placeholder="Ej. Morales Vega" autoComplete="family-name" maxLength={80} />
            </FormField>
            <FormField label="Cédula del representante" error={err("representanteCedula")} hint={!revisado("representanteCedula") ? "10 dígitos, cédula ecuatoriana" : undefined}>
              <input className={cls("representanteCedula", "form-control")} {...register("representanteCedula")} placeholder="1712345678" inputMode="numeric" maxLength={10} />
            </FormField>
            <FormField label="Parentesco" error={err("parentesco")}>
              <select className={cls("parentesco", "form-select")} {...register("parentesco")}>
                <option value="">Seleccione…</option>
                {PARENTESCOS.map(p => <option key={p}>{p}</option>)}
              </select>
            </FormField>
            <FormField label="Correo electrónico" error={err("representanteEmail")} hint={!revisado("representanteEmail") ? "Ej. nombre@correo.com" : undefined}>
              <input type="email" className={cls("representanteEmail", "form-control")} {...register("representanteEmail")} placeholder="correo@ejemplo.com" autoComplete="email" />
            </FormField>
            <FormField label="Teléfono del representante" error={err("representanteTelefono")} hint={!revisado("representanteTelefono") ? "Ej. 0991234567" : undefined}>
              <input className={cls("representanteTelefono", "form-control")} {...register("representanteTelefono")} placeholder="09XXXXXXXX" inputMode="numeric" maxLength={10} />
            </FormField>
            <FormField label="Contacto de emergencia" error={err("contactoEmergencia")} hint={!revisado("contactoEmergencia") ? "Nombre y teléfono de contacto" : undefined}>
              <input className={cls("contactoEmergencia", "form-control")} {...register("contactoEmergencia")} placeholder="Ej. María Pérez 0991234567" maxLength={150} />
            </FormField>
          </div>
        </div>

        {/* 4. Procedencia y documentos */}
        <div className="card shadow-sm mb-3">
          <h2 className="card-header bg-white h6 mb-0">Procedencia y documentos</h2>
          <div className="card-body d-flex flex-column gap-3">
            <FormField label="Institución de procedencia" required={false}>
              <input className={cls("institucionProcedencia", "form-control")} {...register("institucionProcedencia")} placeholder="Nombre de la institución anterior" maxLength={150} />
            </FormField>
            <div>
              <label className="form-label">Documentos entregados <span className="text-danger">*</span></label>
              <div className={`docs-box border rounded p-2 ${revisado("documentos") ? (docsOk ? "is-valid" : "is-invalid") : ""}`}>
                {DOCUMENTOS_REQUERIDOS.map(doc => (
                  <div className="form-check" key={doc.id}>
                    <input className="form-check-input" type="checkbox" id={`doc-${doc.id}`} value={doc.id}
                      {...register("documentos")} />
                    <label className="form-check-label" htmlFor={`doc-${doc.id}`}>{doc.label}</label>
                  </div>
                ))}
              </div>
              {revisado("documentos") && (
                docsOk
                  ? <div className="form-text text-primary fw-semibold"><CheckCircle size={12} className="me-1" style={{ verticalAlign: "-1px" }} />Documentación completa</div>
                  : <div role="alert" className="invalid-feedback d-block"><AlertCircle size={12} className="me-1" style={{ verticalAlign: "-1px" }} aria-hidden="true" />{errors.documentos?.message}</div>
              )}
            </div>
          </div>
        </div>

        {/* Resultado y envío */}
        {saved && (
          <div role="status" className="alert alert-success d-flex align-items-start gap-2 mb-3">
            <CheckCircle size={18} className="flex-shrink-0 mt-1" aria-hidden="true" />
            <div>
              <p className="mb-1 fw-semibold">Matrícula registrada correctamente · código {saved.codigo}</p>
              <p className="mb-1 small">Usuario del estudiante (Portal Familiar): <strong>{saved.usuarioEstudiante}</strong>.</p>
              {saved.enlaceActivacion ? <>
                <p className="mb-2 small">La cuenta fue creada y quedó pendiente de definir su contraseña. Copie este enlace de un solo uso y entréguelo únicamente al representante:</p>
                {saved.canalActivacion === "BOTH" && <p className="mb-2 small">También se enviará al correo registrado un mensaje con el código de matrícula, el usuario y este enlace.</p>}
                <div className="d-flex flex-column gap-2 rounded border bg-white p-2">
                  <span className="small text-break user-select-all">{saved.enlaceActivacion}</span>
                  <button type="button" className="btn btn-sm btn-outline-primary align-self-start"
                    onClick={() => void copiarActivacion(saved.enlaceActivacion!)}>
                    <Copy size={14} className="me-1" aria-hidden="true" />Copiar enlace de activación
                  </button>
                </div>
              </> : <p className="mb-1 small">La cuenta quedó pendiente de activación. El enlace seguro de un solo uso se está enviando al correo del representante.</p>}
              <p className="mb-0 small">Los datos del padre, madre o representante quedaron registrados solo como contacto; no se creó ninguna cuenta adicional.</p>
            </div>
          </div>
        )}
        <div className="d-flex align-items-center justify-content-end gap-3 pb-4">
          {!isValid && <span className="small text-secondary">Complete los campos obligatorios para registrar.</span>}
          <button type="button" disabled={!isValid || saving || loadingParalelos || errorParalelos !== null || paralelosOpciones.length === 0}
            className="btn btn-primary d-flex align-items-center gap-2" onClick={() => void submit()}>
            {saving ? <Loader2 size={14} className="animate-spin" aria-hidden="true" /> : <Save size={14} aria-hidden="true" />}
            {saving ? "Registrando…" : "Registrar matrícula"}
          </button>
        </div>
      </div>
    </div>
  );
}
