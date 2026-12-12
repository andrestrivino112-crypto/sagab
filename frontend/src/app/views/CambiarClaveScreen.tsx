import { useState } from "react";
import { z } from "zod";
import { MensajeError } from "../../forms/Campo";
import { useFormulario } from "../../forms/useFormulario";
import { AlertCircle, Eye, EyeOff, KeyRound, Loader2 } from "lucide-react";
import { cambiarClave } from "../../api/auth";
import { ApiError } from "../../api/client";
import { Btn } from "../components/Btn";
import { AeroBackdrop } from "../components/AeroBackdrop";
import {
  PASSWORD_LENGTH_MESSAGE, PASSWORD_MAX_LENGTH, PASSWORD_MIN_LENGTH, passwordLengthIsValid,
} from "../passwordPolicy";

const esquema = z.object({
  claveActual: z.string().min(1, "Campo obligatorio").max(72, "Máximo 72 caracteres"),
  claveNueva: z.string().min(1, "Campo obligatorio")
    .refine(claveNueva => claveNueva === "" || passwordLengthIsValid(claveNueva), PASSWORD_LENGTH_MESSAGE),
  confirmacion: z.string().min(1, "Campo obligatorio"),
}).superRefine((v, ctx) => {
  if (v.confirmacion && v.claveNueva !== v.confirmacion) {
    ctx.addIssue({ code: "custom", path: ["confirmacion"], message: "Las contraseñas no coinciden." });
  }
  if (v.claveActual && v.claveNueva === v.claveActual) {
    ctx.addIssue({ code: "custom", path: ["claveNueva"], message: "Debe ser distinta de la actual." });
  }
});

/**
 * Pantalla obligatoria tras el primer login (o cuando un admin resetea la clave de alguien):
 * el backend marca debeCambiarClave=true y el usuario no puede continuar sin cambiarla
 * La cuenta no puede acceder a ninguna otra función hasta establecer una frase segura.
 */
export function CambiarClaveScreen({ nombre, onCompletado, onLogout }: {
  nombre: string; onCompletado: () => void; onLogout: () => void;
}) {
  const { register, handleSubmit, formState: { errors, isValid } } =
    useFormulario(esquema, { claveActual: "", claveNueva: "", confirmacion: "" });
  const [mostrar, setMostrar] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const submit = handleSubmit(async datos => {
    setLoading(true);
    setError(null);
    try {
      await cambiarClave(datos.claveActual, datos.claveNueva);
      onCompletado();
    } catch (err) {
      setError(err instanceof ApiError ? err.message : "No se pudo conectar con el servidor. Intente nuevamente.");
    } finally {
      setLoading(false);
    }
  });

  return (
    <main className="relative flex min-h-screen items-center justify-center overflow-hidden bg-[#DFF5FF] p-4" style={{ fontFamily: "'Inter', sans-serif" }}>
      <AeroBackdrop />
      <div className="relative z-[1] w-full max-w-md">
        <div className="mb-5 text-center sm:mb-8">
          <div className="inline-flex items-center justify-center w-16 h-16 bg-[#1F4E79] rounded-2xl mb-4 shadow-lg">
            <KeyRound size={32} className="text-white" aria-hidden="true" />
          </div>
          <h1 className="text-[22px] font-bold text-[#1A1A1A] tracking-tight">Cambio de contraseña obligatorio</h1>
          <p className="text-sm text-gray-500 mt-1">Hola {nombre}, por seguridad debe establecer una nueva contraseña antes de continuar.</p>
        </div>

        <form onSubmit={submit} className="rounded-2xl border border-white/70 bg-white/90 p-5 shadow-[0_20px_60px_rgba(10,74,126,0.22)] backdrop-blur-sm sm:p-8">
          {error && (
            <div role="alert" className="mb-5 flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3 py-2.5 text-sm text-[#C62828]">
              <AlertCircle size={15} className="mt-0.5 flex-shrink-0" aria-hidden="true" />
              {error}
            </div>
          )}

          <div className="mb-4">
            <label htmlFor="clave-actual" className="block text-sm font-medium text-gray-700 mb-1.5">Contraseña actual</label>
            <input id="clave-actual" type={mostrar ? "text" : "password"} {...register("claveActual")} aria-invalid={!!errors.claveActual} autoComplete="current-password"
              className="w-full px-3 py-2.5 rounded-lg border border-gray-300 text-sm bg-white outline-none focus:border-[#2E75B6] focus:ring-2 focus:ring-[#2E75B6]/20" />
            <MensajeError>{errors.claveActual?.message}</MensajeError>
          </div>

          <div className="mb-4">
            <label htmlFor="clave-nueva" className="block text-sm font-medium text-gray-700 mb-1.5">Nueva contraseña</label>
            <div className="relative">
              <input id="clave-nueva" type={mostrar ? "text" : "password"} {...register("claveNueva")} aria-invalid={!!errors.claveNueva} autoComplete="new-password"
                minLength={PASSWORD_MIN_LENGTH} maxLength={PASSWORD_MAX_LENGTH}
                aria-describedby="clave-nueva-ayuda"
                className="w-full px-3 py-2.5 pr-10 rounded-lg border border-gray-300 text-sm bg-white outline-none focus:border-[#2E75B6] focus:ring-2 focus:ring-[#2E75B6]/20" />
              <button type="button" onClick={() => setMostrar(!mostrar)}
                aria-label={mostrar ? "Ocultar contraseñas" : "Mostrar contraseñas"} aria-pressed={mostrar}
                className="absolute right-2.5 top-1/2 -translate-y-1/2 flex items-center justify-center w-8 h-8 rounded-md text-gray-400 hover:text-gray-600 hover:bg-gray-100 focus:outline-none focus:ring-2 focus:ring-[#2E75B6]/40 transition-colors">
                {mostrar ? <EyeOff size={16} aria-hidden="true" /> : <Eye size={16} aria-hidden="true" />}
              </button>
            </div>
            <MensajeError>{errors.claveNueva?.message}</MensajeError>
            <p id="clave-nueva-ayuda" className="text-xs text-gray-500 mt-1">
              Use una contraseña única de 8 a 64 caracteres que no contenga su nombre, usuario ni documento.
            </p>
          </div>

          <div className="mb-6">
            <label htmlFor="clave-confirmar" className="block text-sm font-medium text-gray-700 mb-1.5">Confirmar nueva contraseña</label>
            <input id="clave-confirmar" type={mostrar ? "text" : "password"} {...register("confirmacion")} aria-invalid={!!errors.confirmacion} autoComplete="new-password"
              maxLength={PASSWORD_MAX_LENGTH}
              className="w-full px-3 py-2.5 rounded-lg border border-gray-300 text-sm bg-white outline-none focus:border-[#2E75B6] focus:ring-2 focus:ring-[#2E75B6]/20" />
            <MensajeError>{errors.confirmacion?.message}</MensajeError>
          </div>

          <Btn size="lg" className="w-full" disabled={loading || !isValid}>
            {loading ? <><Loader2 size={16} className="animate-spin" aria-hidden="true" />Guardando…</> : "Guardar y continuar"}
          </Btn>

          <button type="button" onClick={onLogout}
            className="w-full text-center text-xs text-gray-500 hover:text-gray-700 mt-4 cursor-pointer">
            Cerrar sesión
          </button>
        </form>
      </div>
    </main>
  );
}
