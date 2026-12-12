import { useState } from "react";
import { z } from "zod";
import { MensajeError } from "../../forms/Campo";
import { useFormulario } from "../../forms/useFormulario";
import { AlertCircle, CheckCircle2, KeyRound, Loader2 } from "lucide-react";
import { solicitarRecuperacion } from "../../api/auth";
import { ApiError } from "../../api/client";
import { AeroBackdrop } from "../components/AeroBackdrop";
import { Btn } from "../components/Btn";

const esquema = z.object({
  identificador: z.string()
    .refine(v => v.trim().length > 0, "Ingrese su usuario o correo electrónico.")
    .max(120, "Máximo 120 caracteres"),
});

const MENSAJE_GENERICO = "Si existe una cuenta habilitada con esos datos, recibirá un enlace de recuperación. Revise también el correo no deseado.";

export function SolicitarRecuperacionScreen({ onVolver }: { onVolver: () => void }) {
  const { register, handleSubmit, formState: { errors, isValid } } =
    useFormulario(esquema, { identificador: "" });
  const [loading, setLoading] = useState(false);
  const [enviado, setEnviado] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const submit = handleSubmit(async ({ identificador }) => {
    setLoading(true);
    setError(null);
    try {
      await solicitarRecuperacion(identificador.trim());
      setEnviado(true);
    } catch (err) {
      setError(err instanceof ApiError
        ? err.message
        : "No se pudo conectar con el servidor. Intente nuevamente.");
    } finally {
      setLoading(false);
    }
  });

  return (
    <main className="relative flex min-h-screen items-center justify-center overflow-hidden bg-[#DFF5FF] p-4">
      <AeroBackdrop />
      <div className="relative z-[1] w-full max-w-md">
        <div className="mb-5 text-center sm:mb-8">
          <div className="mb-4 inline-flex h-16 w-16 items-center justify-center rounded-2xl bg-[#1F4E79] shadow-lg">
            <KeyRound size={30} className="text-white" aria-hidden="true" />
          </div>
          <h1 className="text-[24px] font-bold text-[#1A1A1A]">Recuperar acceso</h1>
          <p className="mt-1 text-sm text-gray-600">Le enviaremos un enlace seguro y de un solo uso.</p>
        </div>

        <section className="rounded-2xl border border-white/70 bg-white/90 p-5 shadow-[0_20px_60px_rgba(10,74,126,0.22)] backdrop-blur-sm sm:p-8">
          {enviado ? (
            <div role="status" className="text-center">
              <CheckCircle2 size={42} className="mx-auto mb-4 text-emerald-600" aria-hidden="true" />
              <h2 className="text-lg font-semibold text-gray-900">Solicitud recibida</h2>
              <p className="mt-2 text-sm leading-6 text-gray-600">{MENSAJE_GENERICO}</p>
              <Btn type="button" size="lg" className="mt-6 w-full" onClick={onVolver}>Volver al ingreso</Btn>
            </div>
          ) : (
            <form onSubmit={submit}>
              {error && (
                <div role="alert" className="mb-5 flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3 py-2.5 text-sm text-[#C62828]">
                  <AlertCircle size={15} className="mt-0.5 shrink-0" aria-hidden="true" />{error}
                </div>
              )}
              <label htmlFor="recuperacion-identificador" className="mb-1.5 block text-sm font-medium text-gray-700">
                Usuario o correo electrónico
              </label>
              <input id="recuperacion-identificador" {...register("identificador")} aria-invalid={!!errors.identificador} maxLength={120}
                autoComplete="username" autoFocus
                className="w-full rounded-lg border border-gray-300 bg-white px-3 py-2.5 text-sm outline-none focus:border-[#2E75B6] focus:ring-2 focus:ring-[#2E75B6]/20" />
              <MensajeError>{errors.identificador?.message}</MensajeError>
              <Btn size="lg" className="mt-6 w-full" disabled={loading || !isValid}>
                {loading ? <><Loader2 size={16} className="animate-spin" aria-hidden="true" />Enviando…</> : "Enviar enlace"}
              </Btn>
              <button type="button" onClick={onVolver}
                className="mt-4 w-full text-center text-sm text-gray-600 hover:text-gray-900">
                Volver al ingreso
              </button>
            </form>
          )}
        </section>
      </div>
    </main>
  );
}
