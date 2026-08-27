import { useState } from "react";
import { AlertCircle, Eye, EyeOff, GraduationCap, Loader2 } from "lucide-react";
import { login as apiLogin, type Sesion } from "../../api/auth";
import { ApiError } from "../../api/client";
import { Btn } from "../components/Btn";
import { AeroBackdrop } from "../components/AeroBackdrop";
import { BRANDING } from "../branding";

export function LoginScreen({ onLogin, onRecuperar }: {
  onLogin: (s: Sesion) => void;
  onRecuperar: () => void;
}) {
  const [usuario, setUsuario] = useState("");
  const [pass, setPass] = useState("");
  const [showPass, setShowPass] = useState(false);
  const [uFocus, setUFocus] = useState(false);
  const [pFocus, setPFocus] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!usuario.trim() || !pass) { setError("Ingrese su usuario y contraseña."); return; }
    setLoading(true);
    setError(null);
    try {
      const sesion = await apiLogin(usuario.trim(), pass);
      onLogin(sesion);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : "No se pudo conectar con el servidor. Intente nuevamente.");
    } finally {
      setLoading(false);
    }
  };

  return (
    <main className="relative flex min-h-screen items-center justify-center overflow-hidden bg-[#DFF5FF] p-4" style={{ fontFamily:"'Inter', sans-serif" }}>
      <AeroBackdrop />
      <div className="relative z-[1] w-full max-w-md">
        {/* Logo */}
        <div className="mb-5 text-center sm:mb-8">
          <div className="inline-flex items-center justify-center w-16 h-16 bg-[#1F4E79] rounded-2xl mb-4 shadow-lg">
            <GraduationCap size={32} className="text-white" aria-hidden="true" />
          </div>
          <h1 className="text-[28px] font-bold text-[#1A1A1A] tracking-tight">SAGAB</h1>
          <p className="text-sm text-gray-500 mt-1">Sistema Avanzado de Gestión Académica</p>
          <p className="mt-0.5 text-xs font-medium text-[#1F4E79]">{BRANDING.institucion}</p>
        </div>

        <form onSubmit={submit} className="rounded-2xl border border-white/70 bg-white/90 p-5 shadow-[0_20px_60px_rgba(10,74,126,0.22)] backdrop-blur-sm sm:p-8">
          <h2 className="text-[20px] font-semibold text-[#1A1A1A] mb-6">Iniciar sesión</h2>

          {error && (
            <div role="alert" className="mb-5 flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3 py-2.5 text-sm text-[#C62828]">
              <AlertCircle size={15} className="mt-0.5 flex-shrink-0" aria-hidden="true" />
              {error}
            </div>
          )}

          {/* User */}
          <div className="mb-4">
            <label htmlFor="login-usuario" className="block text-sm font-medium text-gray-700 mb-1.5">Usuario</label>
            <input id="login-usuario" type="text" value={usuario} onChange={e => setUsuario(e.target.value)}
              onFocus={() => setUFocus(true)} onBlur={() => setUFocus(false)}
              placeholder="Ingrese su usuario" autoComplete="username"
              className={`w-full px-3 py-2.5 rounded-lg border text-sm bg-white transition-all outline-none
                ${uFocus ? "border-[#2E75B6] ring-2 ring-[#2E75B6]/20" : "border-gray-300 hover:border-gray-400"}`} />
          </div>

          {/* Password */}
          <div className="mb-6">
            <label htmlFor="login-pass" className="block text-sm font-medium text-gray-700 mb-1.5">Contraseña</label>
            <div className="relative">
              <input id="login-pass" type={showPass ? "text" : "password"} value={pass} onChange={e => setPass(e.target.value)}
                onFocus={() => setPFocus(true)} onBlur={() => setPFocus(false)}
                placeholder="Ingrese su contraseña" autoComplete="current-password"
                className={`w-full px-3 py-2.5 pr-10 rounded-lg border text-sm bg-white transition-all outline-none
                  ${pFocus ? "border-[#2E75B6] ring-2 ring-[#2E75B6]/20" : "border-gray-300 hover:border-gray-400"}`} />
              <button type="button" onClick={() => setShowPass(!showPass)}
                aria-label={showPass ? "Ocultar contraseña" : "Mostrar contraseña"}
                aria-pressed={showPass}
                className="absolute right-2.5 top-1/2 -translate-y-1/2 flex items-center justify-center w-8 h-8 rounded-md text-gray-400 hover:text-gray-600 hover:bg-gray-100 focus:outline-none focus:ring-2 focus:ring-[#2E75B6]/40 transition-colors">
                {showPass ? <EyeOff size={16} aria-hidden="true" /> : <Eye size={16} aria-hidden="true" />}
              </button>
            </div>
          </div>

          <Btn size="lg" className="w-full" disabled={loading}>
            {loading ? <><Loader2 size={16} className="animate-spin" aria-hidden="true" />Ingresando…</> : "Ingresar al sistema"}
          </Btn>

          <button type="button" onClick={onRecuperar}
            className="mt-4 w-full text-center text-sm font-medium text-[#1F4E79] underline-offset-4 hover:underline focus:outline-none focus:ring-2 focus:ring-[#2E75B6]/40">
            ¿Olvidó su contraseña?
          </button>
          <p className="mt-2 text-center text-xs text-gray-500">
            Si no tiene acceso a su correo, contacte a la institución.
          </p>
        </form>

        <p className="text-center text-xs text-gray-500 mt-6">
          © {new Date().getFullYear()} {BRANDING.institucion} · SAGAB v{BRANDING.version}
        </p>
      </div>
    </main>
  );
}
