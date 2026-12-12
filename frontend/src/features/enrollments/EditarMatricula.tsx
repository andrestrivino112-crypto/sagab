import { useState } from "react";
import { matriculas, type ActualizarMatriculaRequest, type EstudianteMatriculado } from "../../api/sagab";
import { Btn } from "../../app/components/Btn";
import { Modal } from "../../app/components/Modal";

export function EditarMatricula({ estudiante, onClose, onGuardar }: {
  estudiante: EstudianteMatriculado; onClose: () => void; onGuardar: (ficha: EstudianteMatriculado) => void;
}) {
  const [datos, setDatos] = useState<ActualizarMatriculaRequest>({
    direccion: estudiante.direccion ?? "", telefonoEstudiante: estudiante.telefono ?? "",
    contactoEmergencia: estudiante.contactoEmergencia ?? "", tipoSangre: estudiante.tipoSangre ?? "",
    institucionProcedencia: estudiante.institucionProcedencia ?? "", condicionMedica: estudiante.condicionMedica ?? "",
  });
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState("");
  const campo = (key: keyof ActualizarMatriculaRequest) => ({
    value: datos[key],
    onChange: (e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement>) =>
      setDatos(d => ({ ...d, [key]: e.target.value })),
    className: "mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-2",
  });
  return <Modal title="Editar ficha de matrícula" onClose={() => { if (!guardando) onClose(); }}>
    <form className="space-y-4 text-sm" onSubmit={async e => {
      e.preventDefault(); setGuardando(true); setError("");
      try { onGuardar(await matriculas.actualizar(estudiante.idEstudiante, datos)); }
      catch (e) { setError(e instanceof Error ? e.message : "No se pudo guardar la ficha."); }
      finally { setGuardando(false); }
    }}>
      <p className="font-medium">{estudiante.nombreCompleto} · {estudiante.codigo}</p>
      <label className="block">Dirección domiciliaria<input {...campo("direccion")} minLength={8} maxLength={150} required /></label>
      <label className="block">Contacto de emergencia<input {...campo("contactoEmergencia")} minLength={5} maxLength={150} required /></label>
      <label className="block">Teléfono del estudiante<input {...campo("telefonoEstudiante")} type="tel" pattern="09[0-9]{8}|0[2-7][0-9]{7}" /></label>
      <label className="block">Institución de procedencia<input {...campo("institucionProcedencia")} maxLength={150} /></label>
      <label className="block">Tipo de sangre<select {...campo("tipoSangre")}><option value="">Sin registrar</option>
        {["A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"].map(tipo => <option key={tipo}>{tipo}</option>)}</select></label>
      <label className="block">Condición médica<textarea {...campo("condicionMedica")} maxLength={500} /></label>
      {error && <p role="alert" className="text-red-700">{error}</p>}
      <div className="flex justify-end gap-2"><Btn type="button" variant="secondary" disabled={guardando} onClick={onClose}>Cancelar</Btn>
        <Btn type="submit" disabled={guardando}>{guardando ? "Guardando…" : "Guardar cambios"}</Btn></div>
    </form>
  </Modal>;
}
