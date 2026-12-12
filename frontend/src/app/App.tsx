import { lazy, Suspense, useEffect, useState } from "react";
import { Navigate, useLocation, useNavigate } from "react-router-dom";
import { haySesionGuardada, logout as apiLogout, recuperarSesion, type Sesion } from "../api/auth";
import { expirarSesion, tokenStore } from "../api/client";
import { LoginScreen } from "./views/LoginScreen";
import { CambiarClaveScreen } from "./views/CambiarClaveScreen";
import { SolicitarRecuperacionScreen } from "./views/SolicitarRecuperacionScreen";
import { CompletarCredencialScreen } from "./views/CompletarCredencialScreen";
import { useInternalHistoryBoundary } from "./hooks/useInternalHistoryBoundary";
import { guardarClaseActiva } from "./contextoDocente";
import { ViewFallback } from "./components/ViewFallback";
import { pantallaInicial } from "./routing";

// Toda la navegación y las vistas privadas se descargan solo después de autenticar.
const AuthenticatedApp = lazy(() => import("./AuthenticatedApp"));

export default function App() {
  const navigate = useNavigate();
  const location = useLocation();
  const [sesion, setSesion] = useState<Sesion | null>(null);
  // Sin token no hay nada que consultar: mostrar el login en el primer render evita un
  // destello de spinner y mejora de forma real la estabilidad visual en redes lentas.
  const [bootstrapping, setBootstrapping] = useState(haySesionGuardada);
  useInternalHistoryBoundary(Boolean(sesion));

  const logout = () => {
    void apiLogout();
    guardarClaseActiva(null);
    setSesion(null);
    navigate("/login", { replace: true });
  };

  useEffect(() => {
    let vigente = true;
    void recuperarSesion().then(recuperada => {
      if (vigente) {
        setSesion(recuperada);
        setBootstrapping(false);
      }
    });
    return () => { vigente = false; };
  }, []);

  useEffect(() => {
    const onExpirada = () => { guardarClaseActiva(null); setSesion(null); };
    window.addEventListener("sagab:sesion-expirada", onExpirada);
    return () => window.removeEventListener("sagab:sesion-expirada", onExpirada);
  }, []);

  useEffect(() => {
    if (!sesion) return;
    const token = sesion.accessToken;
    const payload = token.split(".")[1];
    if (!payload) return;
    try {
      const { exp } = JSON.parse(atob(payload.replace(/-/g, "+").replace(/_/g, "/")));
      if (!Number.isFinite(exp)) return;
      const timer = window.setTimeout(() => expirarSesion(token), Math.max(0, exp * 1000 - Date.now()));
      return () => window.clearTimeout(timer);
    } catch { /* El servidor valida el token en cada consulta. */ }
  }, [sesion]);

  // Estas pantallas se resuelven antes del bootstrap de sesión para retirar el token de la URL
  // de inmediato, incluso si el navegador todavía conserva una sesión anterior.
  if (location.pathname === "/recuperar-acceso") {
    return <SolicitarRecuperacionScreen onVolver={() => navigate("/login", { replace: true })} />;
  }
  if (location.pathname === "/activar-cuenta" || location.pathname === "/restablecer-clave") {
    const tipo = location.pathname === "/activar-cuenta" ? "activacion" : "recuperacion";
    return <CompletarCredencialScreen
      key={location.pathname}
      tipo={tipo}
      tokenInicial={new URLSearchParams(location.search).get("token") ?? ""}
      onOcultarToken={() => {
        if (location.search) navigate(location.pathname, { replace: true });
      }}
      onVolver={() => navigate("/login", { replace: true })}
    />;
  }

  if (bootstrapping) return <ViewFallback />;

  if (!sesion) {
    if (location.pathname !== "/login") return <Navigate to="/login" replace />;
    return <LoginScreen onLogin={nuevaSesion => {
      setSesion(nuevaSesion);
      navigate(pantallaInicial(nuevaSesion.roles[0]), { replace: true });
    }} onRecuperar={() => navigate("/recuperar-acceso")} />;
  }

  if (location.pathname === "/login" || location.pathname === "/") return <Navigate to={pantallaInicial(sesion.roles[0])} replace />;

  if (sesion.debeCambiarClave) {
    return <CambiarClaveScreen nombre={sesion.nombre} onLogout={logout}
      onCompletado={() => setSesion({ ...sesion, accessToken: tokenStore.get() ?? sesion.accessToken, debeCambiarClave: false })} />;
  }

  return (
    <Suspense fallback={<ViewFallback />}>
      <AuthenticatedApp sesion={sesion} onLogout={logout} />
    </Suspense>
  );
}
