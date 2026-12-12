import { useState } from "react";
import { z } from "zod";
import { matriculas, type EstudianteMatriculado } from "../../api/sagab";
import { Btn } from "../../app/components/Btn";
import { Modal } from "../../app/components/Modal";
import { Campo, CONTROL } from "../../forms/Campo";
import { contactoEmergencia, opcional, telefonoOpcional, texto } from "../../forms/reglas";
import { aplicarErroresApi, useFormulario } from "../../forms/useFormulario";

const esquema = z.object({
  direccion: texto(8, 150),
  contactoEmergencia,
  telefonoEstudiante: telefonoOpcional,
  institucionProcedencia: opcional(150),
  tipoSangre: z.string(),
  condicionMedica: opcional(500),
});

export function EditarMatricula({ estudiante, onClose, onGuardar }: {
  estudiante: EstudianteMatriculado; onClose: () => void; onGuardar: (ficha: EstudianteMatriculado) => void;
}) {
  const form = useFormulario(esquema, {
    direccion: estudiante.direccion ?? "", telefonoEstudiante: estudiante.telefono ?? "",
    contactoEmergencia: estudiante.contactoEmergencia ?? "", tipoSangre: estudiante.tipoSangre ?? "",
    institucionProcedencia: estudiante.institucionProcedencia ?? "", condicionMedica: estudiante.condicionMedica ?? "",
  }, { mode: "all" });
  const { register, handleSubmit, formState: { errors, isValid, isSubmitting } } = form;
  const [error, setError] = useState("");

  const guardar = handleSubmit(async datos => {
    setError("");
    try {
      onGuardar(await matriculas.actualizar(estudiante.idEstudiante, datos));
    } catch (e) {
      setError(aplicarErroresApi(form, e, {}, "No se pudo guardar la ficha."));
    }
  });

  return <Modal title="Editar ficha de matrícula" onClose={() => { if (!isSubmitting) onClose(); }}>
    <form noValidate className="space-y-4 text-sm" onSubmit={guardar}>
      <p className="font-medium">{estudiante.nombreCompleto} · {estudiante.codigo}</p>
      <Campo label="Dirección domiciliaria" error={errors.direccion?.message}>
        <input className={CONTROL} maxLength={150} {...register("direccion")} />
      </Campo>
      <Campo label="Contacto de emergencia" error={errors.contactoEmergencia?.message}>
        <input className={CONTROL} maxLength={150} {...register("contactoEmergencia")} />
      </Campo>
      <Campo label="Teléfono del estudiante" error={errors.telefonoEstudiante?.message}>
        <input type="tel" className={CONTROL} {...register("telefonoEstudiante")} />
      </Campo>
      <Campo label="Institución de procedencia" error={errors.institucionProcedencia?.message}>
        <input className={CONTROL} maxLength={150} {...register("institucionProcedencia")} />
      </Campo>
      <Campo label="Tipo de sangre" error={errors.tipoSangre?.message}>
        <select className={CONTROL} {...register("tipoSangre")}>
          <option value="">Sin registrar</option>
          {["A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"].map(tipo => <option key={tipo}>{tipo}</option>)}
        </select>
      </Campo>
      <Campo label="Condición médica" error={errors.condicionMedica?.message}>
        <textarea className={CONTROL} maxLength={500} {...register("condicionMedica")} />
      </Campo>
      {error && <p role="alert" className="text-red-700">{error}</p>}
      <div className="flex justify-end gap-2"><Btn type="button" variant="secondary" disabled={isSubmitting} onClick={onClose}>Cancelar</Btn>
        <Btn type="submit" disabled={isSubmitting || !isValid}>{isSubmitting ? "Guardando…" : "Guardar cambios"}</Btn></div>
    </form>
  </Modal>;
}
