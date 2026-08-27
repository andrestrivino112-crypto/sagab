import { lazy, Suspense, useEffect, useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import { haySesionGuardada, logout as apiLogout, recuperarSesion, type Sesion } from "../api/auth";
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
    navigate("/", { replace: true });
  };

  useEffect(() => {
    recuperarSesion().then(sesionRecuperada => {
      setSesion(sesionRecuperada);
      if (sesionRecuperada && (location.pathname === "/" || location.pathname === "")) {
        navigate(pantallaInicial(sesionRecuperada.roles[0]), { replace: true });
      }
    }).finally(() => setBootstrapping(false));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    const onExpirada = () => { guardarClaseActiva(null); setSesion(null); };
    window.addEventListener("sagab:sesion-expirada", onExpirada);
    return () => window.removeEventListener("sagab:sesion-expirada", onExpirada);
  }, []);

  // Estas pantallas se resuelven antes del bootstrap de sesión para retirar el token de la URL
  // de inmediato, incluso si el navegador todavía conserva una sesión anterior.
  if (location.pathname === "/recuperar-acceso") {
    return <SolicitarRecuperacionScreen onVolver={() => navigate("/", { replace: true })} />;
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
      onVolver={() => navigate("/", { replace: true })}
    />;
  }

  if (bootstrapping) return <ViewFallback />;

  if (!sesion) {
    return <LoginScreen onLogin={nuevaSesion => {
      setSesion(nuevaSesion);
      navigate(pantallaInicial(nuevaSesion.roles[0]));
    }} onRecuperar={() => navigate("/recuperar-acceso")} />;
  }

  if (sesion.debeCambiarClave) {
    return <CambiarClaveScreen nombre={sesion.nombre} onLogout={logout}
      onCompletado={() => setSesion({ ...sesion, debeCambiarClave: false })} />;
  }

  return (
    <Suspense fallback={<ViewFallback />}>
      <AuthenticatedApp sesion={sesion} onLogout={logout} />
    </Suspense>
  );
}
