import { useState } from "react";
import { z } from "zod";
import { useFormulario } from "../../forms/useFormulario";
import {
  ArrowRight,
  Eye,
  EyeOff,
  KeyRound,
  Loader2,
  LockKeyhole,
  UserRound,
} from "lucide-react";
import { login as apiLogin, type Sesion } from "../../api/auth";
import { ApiError } from "../../api/client";
import { AeroBrand } from "../components/AeroBrand";
import { BRANDING } from "../branding";

const esquema = z.object({
  usuario: z.string().refine(v => v.trim().length > 0, "Escribe tu usuario.").max(40, "Máximo 40 caracteres."),
  password: z.string().min(1, "Escribe tu contraseña.").max(72, "Máximo 72 caracteres."),
});

export function LoginScreen({
  onLogin,
  onRecuperar,
}: {
  onLogin: (s: Sesion) => void;
  onRecuperar: () => void;
}) {
  const { register, handleSubmit, formState: { errors, isValid } } =
    useFormulario(esquema, { usuario: "", password: "" });
  const [visible, setVisible] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");

  const submit = handleSubmit(async ({ usuario, password }) => {
    if (loading) return;
    setError("");
    setLoading(true);
    try {
      onLogin(await apiLogin(usuario.trim(), password));
    } catch (err) {
      setError(
        err instanceof ApiError
          ? err.message
          : "No se pudo conectar con el servidor. Intenta de nuevo.",
      );
    } finally {
      setLoading(false);
    }
  });

  return (
    <main className="campus-login">
      <div className="campus-landscape" aria-hidden="true">
        <picture>
          <source
            media="(max-width: 700px)"
            srcSet="/aero/campus-vertical.webp"
          />
          <img src="/aero/campus.webp" alt="" fetchPriority="high" />
        </picture>
        <div className="campus-bubbles">
          <i />
          <i />
          <i />
        </div>
      </div>
      <header className="campus-mast">
        <AeroBrand />
      </header>
      <div className="campus-layout">
        <div className="campus-caption">
          <h1>
            Campus
            <br /> académico
          </h1>
        </div>
        <section className="login-window" aria-labelledby="login-titulo">
          <div className="aero-caption">
            <LockKeyhole size={15} aria-hidden="true" /> Acceso al campus
          </div>
          <form noValidate onSubmit={submit} className="login-sheet">
            <h2 id="login-titulo">Iniciar sesión</h2>
            <p className="login-intro">Ingresa con tu cuenta institucional.</p>
            <label htmlFor="login-usuario">Usuario</label>
            <div className="aero-field">
              <UserRound size={17} aria-hidden="true" />
              <input
                id="login-usuario"
                autoComplete="username"
                autoCapitalize="none"
                spellCheck={false}
                aria-invalid={errors.usuario ? true : undefined}
                aria-describedby={errors.usuario ? "usuario-error" : undefined}
                placeholder="Tu usuario"
                {...register("usuario", { onChange: () => setError("") })}
              />
            </div>
            {errors.usuario && (
              <p id="usuario-error" className="login-error" role="alert">
                {errors.usuario.message}
              </p>
            )}
            <label htmlFor="login-pass">Contraseña</label>
            <div className="aero-field">
              <KeyRound size={17} aria-hidden="true" />
              <input
                id="login-pass"
                type={visible ? "text" : "password"}
                aria-invalid={errors.password ? true : undefined}
                aria-describedby={
                  errors.password ? "clave-error" : error ? "acceso-error" : undefined
                }
                autoComplete="current-password"
                placeholder="Tu contraseña"
                {...register("password", { onChange: () => setError("") })}
              />
              <button
                type="button"
                onClick={() => setVisible(!visible)}
                aria-pressed={visible}
                aria-label={
                  visible ? "Ocultar contraseña" : "Mostrar contraseña"
                }
              >
                {visible ? <EyeOff size={17} /> : <Eye size={17} />}
              </button>
            </div>
            {errors.password && (
              <p id="clave-error" className="login-error" role="alert">
                {errors.password.message}
              </p>
            )}
            {error && (
              <p className="login-error" id="acceso-error" role="alert">
                {error}
              </p>
            )}
            <button className="aero-action login-submit" disabled={loading || !isValid}>
              {loading ? (
                <>
                  <Loader2 size={16} className="animate-spin" />
                  Ingresando…
                </>
              ) : (
                <>
                  Iniciar sesión <ArrowRight size={17} />
                </>
              )}
            </button>
            <button
              type="button"
              className="login-recover"
              onClick={onRecuperar}
            >
              ¿Olvidó su contraseña?
            </button>
          </form>
        </section>
      </div>
      <footer className="campus-footer">
        Sistema Avanzado de Gestión Académica <span>·</span> SAGAB v
        {BRANDING.version}
      </footer>
    </main>
  );
}
