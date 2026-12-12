import { useState, type FormEvent } from "react";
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

export function LoginScreen({
  onLogin,
  onRecuperar,
}: {
  onLogin: (s: Sesion) => void;
  onRecuperar: () => void;
}) {
  const [usuario, setUsuario] = useState("");
  const [pass, setPass] = useState("");
  const [visible, setVisible] = useState(false);
  const [loading, setLoading] = useState(false);
  const [validar, setValidar] = useState(false);
  const [error, setError] = useState("");
  const faltaUsuario = validar && !usuario.trim();
  const faltaClave = validar && !pass;

  async function submit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (loading) return;
    setValidar(true);
    setError("");
    if (!usuario.trim() || !pass) {
      document
        .getElementById(!usuario.trim() ? "login-usuario" : "login-pass")
        ?.focus();
      return;
    }
    setLoading(true);
    try {
      onLogin(await apiLogin(usuario.trim(), pass));
    } catch (err) {
      setError(
        err instanceof ApiError
          ? err.message
          : "No se pudo conectar con el servidor. Intenta de nuevo.",
      );
    } finally {
      setLoading(false);
    }
  }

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
                value={usuario}
                required
                autoComplete="username"
                autoCapitalize="none"
                spellCheck={false}
                aria-invalid={faltaUsuario}
                aria-describedby={faltaUsuario ? "usuario-error" : undefined}
                onChange={(e) => {
                  setUsuario(e.target.value);
                  setError("");
                }}
                placeholder="Tu usuario"
              />
            </div>
            {faltaUsuario && (
              <p id="usuario-error" className="login-error" role="alert">
                Escribe tu usuario.
              </p>
            )}
            <label htmlFor="login-pass">Contraseña</label>
            <div className="aero-field">
              <KeyRound size={17} aria-hidden="true" />
              <input
                id="login-pass"
                type={visible ? "text" : "password"}
                required
                value={pass}
                aria-invalid={faltaClave}
                aria-describedby={
                  faltaClave
                    ? "clave-error"
                    : error
                      ? "acceso-error"
                      : undefined
                }
                onChange={(e) => {
                  setPass(e.target.value);
                  setError("");
                }}
                autoComplete="current-password"
                placeholder="Tu contraseña"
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
            {faltaClave && (
              <p id="clave-error" className="login-error" role="alert">
                Escribe tu contraseña.
              </p>
            )}
            {error && (
              <p className="login-error" id="acceso-error" role="alert">
                {error}
              </p>
            )}
            <button className="aero-action login-submit" disabled={loading}>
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
