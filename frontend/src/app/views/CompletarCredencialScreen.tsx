import { useEffect, useState } from "react";
import { z } from "zod";
import { MensajeError } from "../../forms/Campo";
import { useFormulario } from "../../forms/useFormulario";
import { AlertCircle, CheckCircle2, Eye, EyeOff, KeyRound, Loader2 } from "lucide-react";
import { completarCredencial, type TipoEnlaceCredencial } from "../../api/auth";
import { ApiError } from "../../api/client";
import { AeroBackdrop } from "../components/AeroBackdrop";
import { Btn } from "../components/Btn";
import {
  PASSWORD_LENGTH_MESSAGE, PASSWORD_MAX_LENGTH, PASSWORD_MIN_LENGTH, passwordLengthIsValid,
} from "../passwordPolicy";

const esquema = z.object({
  clave: z.string().min(1, "Campo obligatorio")
    .refine(clave => clave === "" || passwordLengthIsValid(clave), PASSWORD_LENGTH_MESSAGE),
  confirmacion: z.string().min(1, "Campo obligatorio"),
}).superRefine((v, ctx) => {
  if (v.confirmacion && v.clave !== v.confirmacion) {
    ctx.addIssue({ code: "custom", path: ["confirmacion"], message: "Las contraseñas no coinciden." });
  }
});

export function CompletarCredencialScreen({ tipo, tokenInicial, onOcultarToken, onVolver }: {
  tipo: TipoEnlaceCredencial;
  tokenInicial: string;
  onOcultarToken: () => void;
  onVolver: () => void;
}) {
  // Capturamos el secreto una sola vez y borramos la consulta de la URL inmediatamente.
  const [token] = useState(tokenInicial);
  const { register, handleSubmit, formState: { errors, isValid } } =
    useFormulario(esquema, { clave: "", confirmacion: "" });
  const [mostrar, setMostrar] = useState(false);
  const [loading, setLoading] = useState(false);
  const [completado, setCompletado] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => { onOcultarToken(); }, [onOcultarToken]);

  const submit = handleSubmit(async ({ clave }) => {
    if (!token) { setError("El enlace no es válido o está incompleto."); return; }
    setLoading(true);
    setError(null);
    try {
      await completarCredencial(tipo, token, clave);
      setCompletado(true);
    } catch (err) {
      setError(err instanceof ApiError
        ? err.message
        : "No se pudo conectar con el servidor. Intente nuevamente.");
    } finally {
      setLoading(false);
    }
  });

  const titulo = tipo === "activacion" ? "Activar cuenta" : "Restablecer contraseña";
  return (
    <main className="relative flex min-h-screen items-center justify-center overflow-hidden bg-[#DFF5FF] p-4">
      <AeroBackdrop />
      <div className="relative z-[1] w-full max-w-md">
        <div className="mb-5 text-center sm:mb-8">
          <div className="mb-4 inline-flex h-16 w-16 items-center justify-center rounded-2xl bg-[#1F4E79] shadow-lg">
            <KeyRound size={30} className="text-white" aria-hidden="true" />
          </div>
          <h1 className="text-[24px] font-bold text-[#1A1A1A]">{titulo}</h1>
          <p className="mt-1 text-sm text-gray-600">Cree una frase de acceso larga, única y fácil de recordar.</p>
        </div>

        <section className="rounded-2xl border border-white/70 bg-white/90 p-5 shadow-[0_20px_60px_rgba(10,74,126,0.22)] backdrop-blur-sm sm:p-8">
          {completado ? (
            <div role="status" className="text-center">
              <CheckCircle2 size={42} className="mx-auto mb-4 text-emerald-600" aria-hidden="true" />
              <h2 className="text-lg font-semibold text-gray-900">Contraseña guardada</h2>
              <p className="mt-2 text-sm text-gray-600">Ya puede ingresar con sus nuevas credenciales.</p>
              <Btn type="button" size="lg" className="mt-6 w-full" onClick={onVolver}>Ir al ingreso</Btn>
            </div>
          ) : (
            <form onSubmit={submit}>
              {error && (
                <div role="alert" className="mb-5 flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3 py-2.5 text-sm text-[#C62828]">
                  <AlertCircle size={15} className="mt-0.5 shrink-0" aria-hidden="true" />{error}
                </div>
              )}
              <label htmlFor="credencial-clave" className="mb-1.5 block text-sm font-medium text-gray-700">Nueva contraseña</label>
              <div className="relative">
                <input id="credencial-clave" type={mostrar ? "text" : "password"} {...register("clave")} aria-invalid={!!errors.clave}
                  minLength={PASSWORD_MIN_LENGTH} maxLength={PASSWORD_MAX_LENGTH}
                  autoComplete="new-password" autoFocus aria-describedby="credencial-ayuda"
                  className="w-full rounded-lg border border-gray-300 bg-white px-3 py-2.5 pr-11 text-sm outline-none focus:border-[#2E75B6] focus:ring-2 focus:ring-[#2E75B6]/20" />
                <button type="button" onClick={() => setMostrar(valor => !valor)}
                  aria-label={mostrar ? "Ocultar contraseñas" : "Mostrar contraseñas"}
                  className="absolute right-2 top-1/2 flex h-8 w-8 -translate-y-1/2 items-center justify-center rounded-md text-gray-500 hover:bg-gray-100">
                  {mostrar ? <EyeOff size={17} aria-hidden="true" /> : <Eye size={17} aria-hidden="true" />}
                </button>
              </div>
              <MensajeError>{errors.clave?.message}</MensajeError>
              <p id="credencial-ayuda" className="mt-1 text-xs leading-5 text-gray-500">
                Entre 8 y 64 caracteres; no use su nombre, usuario, correo ni documento.
              </p>

              <label htmlFor="credencial-confirmacion" className="mb-1.5 mt-4 block text-sm font-medium text-gray-700">Confirmar contraseña</label>
              <input id="credencial-confirmacion" type={mostrar ? "text" : "password"}
                {...register("confirmacion")} aria-invalid={!!errors.confirmacion}
                maxLength={PASSWORD_MAX_LENGTH}
                autoComplete="new-password"
                className="w-full rounded-lg border border-gray-300 bg-white px-3 py-2.5 text-sm outline-none focus:border-[#2E75B6] focus:ring-2 focus:ring-[#2E75B6]/20" />

              <MensajeError>{errors.confirmacion?.message}</MensajeError>

              <Btn size="lg" className="mt-6 w-full" disabled={loading || !token || !isValid}>
                {loading ? <><Loader2 size={16} className="animate-spin" aria-hidden="true" />Guardando…</> : "Guardar contraseña"}
              </Btn>
              {!token && <p className="mt-3 text-center text-xs text-red-700">Solicite un enlace nuevo; este no contiene un token válido.</p>}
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
