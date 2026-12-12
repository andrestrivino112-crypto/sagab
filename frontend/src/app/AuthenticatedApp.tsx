import { lazy, Suspense, useEffect, useState, type ReactNode } from "react";
import { Navigate, Route, Routes, useLocation, useNavigate } from "react-router-dom";
import { Menu } from "lucide-react";
import { esRolAdministrativo, type RolSistema, type Sesion } from "../api/auth";
import { NAV, NAV_POR_ROL, ROL_LABEL, Sidebar } from "./components/Sidebar";
import { AeroBackdrop } from "./components/AeroBackdrop";
import { ViewFallback } from "./components/ViewFallback";
import type { Screen } from "./types";
import { portalTab } from "./portalRoutes";
import { pantallaInicial } from "./routing";

// Cada vista es su propio chunk: solo se descarga después de autenticar y al visitarla.
const DashboardView = lazy(() => import("./views/DashboardView").then(m => ({ default: m.DashboardView })));
const AdminDashboard = lazy(() => import("./views/AdminDashboard").then(m => ({ default: m.AdminDashboard })));
const EstudiantesMatriculadosView = lazy(() => import("./views/EstudiantesMatriculadosView").then(m => ({ default: m.EstudiantesMatriculadosView })));
const GestionCuentasView = lazy(() => import("./views/GestionCuentasView").then(m => ({ default: m.GestionCuentasView })));
const GradesView = lazy(() => import("./views/GradesView").then(m => ({ default: m.GradesView })));
const AttendanceView = lazy(() => import("./views/AttendanceView").then(m => ({ default: m.AttendanceView })));
const MatriculaView = lazy(() => import("./views/MatriculaView").then(m => ({ default: m.MatriculaView })));
const FinancialView = lazy(() => import("./views/FinancialView").then(m => ({ default: m.FinancialView })));
const ParentPortal = lazy(() => import("./views/ParentPortal").then(m => ({ default: m.ParentPortal })));
const TareasView = lazy(() => import("./views/TareasView").then(m => ({ default: m.TareasView })));
const DeceAlertasView = lazy(() => import("./views/DeceAlertasView").then(m => ({ default: m.DeceAlertasView })));
const DeceSeguimientoView = lazy(() => import("./views/DeceSeguimientoView").then(m => ({ default: m.DeceSeguimientoView })));
const AuditoriaView = lazy(() => import("./views/AuditoriaView").then(m => ({ default: m.AuditoriaView })));
const PersonalView = lazy(() => import("./views/PersonalView").then(m => ({ default: m.PersonalView })));
const CalendarView = lazy(() => import("./views/CalendarView").then(m => ({ default: m.CalendarView })));
const MensajesInstitucionalesView = lazy(() => import("./views/MensajesInstitucionalesView").then(m => ({ default: m.MensajesInstitucionalesView })));
const EvaluationsView = lazy(() => import("../features/evaluations/EvaluationsView").then(m => ({ default: m.EvaluationsView })));
const VirtualClassroomsView = lazy(() => import("../features/virtual-classrooms/VirtualClassroomsView").then(m => ({ default: m.VirtualClassroomsView })));

export default function AuthenticatedApp({ sesion, onLogout }: { sesion: Sesion; onLogout: () => void }) {
  const navigate = useNavigate();
  const location = useLocation();
  const [menuMovilAbierto, setMenuMovilAbierto] = useState(false);
  const rolPrincipal: RolSistema = sesion.roles[0];

  useEffect(() => setMenuMovilAbierto(false), [location.pathname]);

  useEffect(() => {
    if (!menuMovilAbierto) return;
    const cerrarConEscape = (event: KeyboardEvent) => {
      if (event.key === "Escape") setMenuMovilAbierto(false);
    };
    window.addEventListener("keydown", cerrarConEscape);
    return () => window.removeEventListener("keydown", cerrarConEscape);
  }, [menuMovilAbierto]);

  if (rolPrincipal === "REPRESENTANTE" || rolPrincipal === "ESTUDIANTE") {
    if (!portalTab(location.pathname)) return <Navigate to={pantallaInicial(rolPrincipal)} replace />;
    return (
      <div className="aero-workspace relative min-h-screen overflow-x-hidden" style={{ fontFamily:"'Inter', sans-serif" }}>
        {rolPrincipal === "REPRESENTANTE" && <AeroBackdrop />}
        <div className="relative z-[1] min-h-screen">
          <Suspense fallback={<ViewFallback />}>
            <Routes>
              <Route path="*" element={<ParentPortal onLogout={onLogout} nombre={sesion.nombre} rol={rolPrincipal} />} />
            </Routes>
          </Suspense>
        </div>
      </div>
    );
  }

  const navPermitido = NAV.filter(item => NAV_POR_ROL[rolPrincipal].includes(item.id));
  const ordenDocente: Screen[] = ["dashboard", "evaluaciones", "aulas-virtuales", "attendance", "tareas", "resources", "grades", "calendar"];
  const ordenSecretaria: Screen[] = ["dashboard", "personal", "matricula", "financial", "messages", "calendar", "aulas-virtuales", "matriculados"];
  const ordenDelRol = rolPrincipal === "DOCENTE" ? ordenDocente : rolPrincipal === "ADMIN" ? ordenSecretaria : null;
  const nav = ordenDelRol
    ? ordenDelRol.flatMap(id => {
        const item = navPermitido.find(opcion => opcion.id === id);
        return item ? [item] : [];
      })
    : navPermitido;
  const permitido = (screen: Screen) => NAV_POR_ROL[rolPrincipal].includes(screen);
  const irA = (screen: Screen) => navigate(`/${screen}`);
  const activo = location.pathname.slice(1) as Screen;
  const conPermiso = (screen: Screen, elemento: ReactNode) =>
    permitido(screen) ? elemento : <Navigate to={pantallaInicial(rolPrincipal)} replace />;

  return (
    <div className="aero-workspace fixed inset-0 flex overflow-hidden bg-[#DFF5FF]" style={{ fontFamily:"'Inter', sans-serif" }}>
      <AeroBackdrop />
      <Sidebar active={activo} onNav={screen => { irA(screen); setMenuMovilAbierto(false); }} onLogout={onLogout}
        nav={nav} nombre={sesion.nombre} rolLabel={ROL_LABEL[rolPrincipal]}
        mobileOpen={menuMovilAbierto} onMobileClose={() => setMenuMovilAbierto(false)} />
      <div className="relative z-[1] flex min-w-0 flex-1 flex-col">
        <header className="flex h-14 flex-shrink-0 items-center gap-3 border-b border-white/10 bg-gradient-to-r from-[#143A5A] via-[#1E5D8E] to-[#17486E] px-3 text-white shadow-md md:hidden">
          <button type="button" onClick={() => setMenuMovilAbierto(true)} aria-label="Abrir menú de navegación" aria-expanded={menuMovilAbierto}
            className="flex h-10 w-10 items-center justify-center rounded-xl bg-white/10 transition-colors hover:bg-white/20 focus:outline-none focus-visible:ring-2 focus-visible:ring-white/70">
            <Menu size={21} aria-hidden="true" />
          </button>
          <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-white/15"><img className="rounded-lg" src="/favicon.svg" width={32} height={32} alt="" /></div>
          <div className="min-w-0"><p className="text-sm font-bold leading-none">SAGAB</p><p className="mt-1 truncate text-[10px] text-white/65">{ROL_LABEL[rolPrincipal]}</p></div>
        </header>
        <main className="min-h-0 min-w-0 flex-1 overflow-x-hidden overflow-y-auto overscroll-contain bg-white/55">
          <Suspense fallback={<ViewFallback />}>
            <Routes>
              <Route path="/" element={<Navigate to={pantallaInicial(rolPrincipal)} replace />} />
              <Route path="/dashboard" element={conPermiso("dashboard", esRolAdministrativo(rolPrincipal) ? <AdminDashboard mostrarActividadComplementaria={rolPrincipal === "SUPER_ADMIN"} /> : <DashboardView rol={rolPrincipal} />)} />
              <Route path="/matriculados" element={conPermiso("matriculados", <EstudiantesMatriculadosView />)} />
              <Route path="/gestion-cuentas" element={conPermiso("gestion-cuentas", <GestionCuentasView />)} />
              <Route path="/matricula" element={conPermiso("matricula", <MatriculaView />)} />
              <Route path="/grades" element={conPermiso("grades", <GradesView rol={rolPrincipal} />)} />
              <Route path="/evaluaciones" element={conPermiso("evaluaciones", <EvaluationsView rol={rolPrincipal} />)} />
              <Route path="/aulas-virtuales" element={conPermiso("aulas-virtuales", <VirtualClassroomsView rol={rolPrincipal} />)} />
              <Route path="/resources" element={conPermiso("resources", <GradesView rol={rolPrincipal} initialMode="recursos" />)} />
              <Route path="/attendance" element={conPermiso("attendance", <AttendanceView onNavigate={irA} />)} />
              <Route path="/calendar" element={conPermiso("calendar", <CalendarView rol={rolPrincipal} />)} />
              <Route path="/messages" element={conPermiso("messages", <MensajesInstitucionalesView />)} />
              <Route path="/deceSeguimiento" element={conPermiso("deceSeguimiento", <DeceSeguimientoView />)} />
              <Route path="/deceAlertas" element={conPermiso("deceAlertas", <DeceAlertasView />)} />
              <Route path="/tareas" element={conPermiso("tareas", <TareasView soloLectura={rolPrincipal !== "DOCENTE"} />)} />
              <Route path="/financial" element={conPermiso("financial", <FinancialView />)} />
              <Route path="/personal" element={conPermiso("personal", <PersonalView />)} />
              <Route path="/auditoria" element={conPermiso("auditoria", <AuditoriaView />)} />
              <Route path="/parent" element={conPermiso("parent", <ParentPortal onLogout={onLogout} embed nombre={sesion.nombre} />)} />
              <Route path="*" element={<Navigate to={pantallaInicial(rolPrincipal)} replace />} />
            </Routes>
          </Suspense>
        </main>
      </div>
    </div>
  );
}
