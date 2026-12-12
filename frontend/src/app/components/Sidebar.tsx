import {
  BookOpen, Users, DollarSign, Home, LogOut,
  ChevronLeft, ChevronRight, Smartphone, UserPlus, FileUp, FolderOpen, AlertTriangle, History, IdCard, CalendarDays, MessagesSquare, ShieldCheck, UserRoundSearch, ClipboardCheck, Video,
} from "lucide-react";
import type { RolSistema } from "../../api/auth";
import type { Screen } from "../types";
import { initials } from "../helpers";
import { BRANDING } from "../branding";

export const NAV = [
  { id:"dashboard"    as Screen, label:"Inicio",             icon: Home },
  { id:"matricula"    as Screen, label:"Matrícula",          icon: UserPlus },
  { id:"matriculados" as Screen, label:"Estudiantes matriculados", icon: Users },
  { id:"grades"       as Screen, label:"Académico",           icon: BookOpen },
  { id:"evaluaciones" as Screen, label:"Evaluaciones",        icon: ClipboardCheck },
  { id:"aulas-virtuales" as Screen, label:"Aulas virtuales",   icon: Video },
  { id:"resources"    as Screen, label:"Recursos",            icon: FolderOpen },
  { id:"attendance"   as Screen, label:"Asistencia",          icon: Users },
  { id:"calendar"      as Screen, label:"Calendario",          icon: CalendarDays },
  { id:"messages"      as Screen, label:"Mensajes institucionales", icon: MessagesSquare },
  { id:"deceSeguimiento" as Screen, label:"Estudiantes en seguimiento", icon: UserRoundSearch },
  { id:"deceAlertas"  as Screen, label:"Alertas de Asistencia", icon: AlertTriangle },
  { id:"tareas"       as Screen, label:"Deberes",             icon: FileUp },
  { id:"financial"    as Screen, label:"Financiero",          icon: DollarSign },
  { id:"personal"     as Screen, label:"Personal",            icon: IdCard },
  { id:"gestion-cuentas" as Screen, label:"Gestión de cuentas", icon: ShieldCheck },
  { id:"auditoria"    as Screen, label:"Auditoría",           icon: History },
  { id:"parent"       as Screen, label:"Portal Familiar",     icon: Smartphone },
];

/** Qué módulos ve cada rol — el docente no debe ver Matrícula ni Financiero. */
export const NAV_POR_ROL: Record<RolSistema, Screen[]> = {
  SUPER_ADMIN:   ["dashboard", "matriculados", "matricula", "grades", "evaluaciones", "aulas-virtuales", "attendance", "calendar", "messages", "financial", "personal", "gestion-cuentas"],
  ADMIN:         ["dashboard", "personal", "matricula", "financial", "messages", "calendar", "matriculados", "aulas-virtuales"],
  DOCENTE:       ["dashboard", "grades", "evaluaciones", "aulas-virtuales", "resources", "attendance", "calendar", "tareas"],
  DECE:          ["deceSeguimiento", "deceAlertas", "calendar"],
  AUDITOR:       ["dashboard", "auditoria"],
  REPRESENTANTE: [],
  // El estudiante usa el Portal Familiar (mismo componente que el representante, viendo sus
  // propios datos) en vez del layout con Sidebar — ver App.tsx.
  ESTUDIANTE:    [],
};

export const ROL_LABEL: Record<RolSistema, string> = {
  SUPER_ADMIN: "Superadministrador", ADMIN: "Secretaría", DOCENTE: "Docente", REPRESENTANTE: "Representante",
  AUDITOR: "Auditor", DECE: "Consejería DECE", ESTUDIANTE: "Estudiante",
};

export function Sidebar({ active, onNav, onLogout, nav, nombre, rolLabel, mobileOpen, onMobileClose }: {
  active: Screen; onNav: (s: Screen) => void; onLogout: () => void;
  nav: typeof NAV; nombre: string; rolLabel: string; mobileOpen: boolean; onMobileClose: () => void;
}) {
  return (
    <>
      <button type="button" onClick={onMobileClose} aria-label="Cerrar menú de navegación" tabIndex={mobileOpen ? 0 : -1}
        className={`fixed inset-0 z-40 bg-slate-950/45 backdrop-blur-[2px] transition-opacity duration-300 md:hidden
          ${mobileOpen ? "pointer-events-auto opacity-100" : "pointer-events-none opacity-0"}`} />
      <aside aria-label="Menú lateral"
        className={`fixed inset-y-0 left-0 z-50 flex h-full min-h-0 w-[min(84vw,288px)] flex-shrink-0 flex-col overflow-hidden border-r border-white/10
          bg-gradient-to-b from-[#143A5A] via-[#1E5D8E] to-[#173F63] shadow-2xl transition-transform duration-300 ease-out
          md:relative md:inset-auto md:z-auto md:w-[232px] md:translate-x-0 md:shadow-none
          ${mobileOpen ? "translate-x-0" : "-translate-x-full"}`}>
      {/* Logo */}
      <div className="border-b border-white/10 bg-white/[0.035] px-4 py-4 md:py-5">
        <div className="flex items-center gap-3">
          <div className="flex h-10 w-10 flex-shrink-0 items-center justify-center rounded-2xl bg-gradient-to-br from-sky-300/30 to-white/10 shadow-inner ring-1 ring-white/20">
            <img src="/favicon.svg" width={34} height={34} className="rounded-lg" alt="" />
          </div>
          <div>
            <p className="text-sm font-extrabold leading-none tracking-wide text-white">SAGAB</p>
            <p className="mt-1 max-w-36 truncate text-[11px] font-medium text-sky-100/60" title={BRANDING.institucion}>
              {BRANDING.institucionCorta}
            </p>
          </div>
          <button type="button" onClick={onMobileClose} aria-label="Ocultar barra lateral"
            className="ml-auto flex h-9 w-9 items-center justify-center rounded-xl bg-white/10 text-white transition-colors hover:bg-white/20 focus:outline-none focus-visible:ring-2 focus-visible:ring-white/70 md:hidden">
            <ChevronLeft size={20} aria-hidden="true" />
          </button>
        </div>
      </div>

      {/* Nav */}
      <nav className="sagab-sidebar-scroll min-h-0 flex-1 overflow-y-auto overscroll-contain px-2.5 py-4" aria-label="Navegación principal">
        <p className="mb-2.5 px-3 text-[10px] font-bold uppercase tracking-[0.16em] text-sky-100/45">Módulos</p>
        <ul className="space-y-1">
          {nav.map(({ id, label, icon: Icon }) => (
            <li key={id}>
              <button onClick={() => onNav(id)} aria-current={active === id ? "page" : undefined}
                className={`relative flex w-full items-center gap-3 rounded-xl px-3 py-2.5 text-sm font-semibold transition-all duration-200
                  focus:outline-none focus-visible:ring-2 focus-visible:ring-white/60 focus-visible:ring-offset-2 focus-visible:ring-offset-[#1F4E79]
                  ${active === id
                    ? "bg-white text-[#17486E] shadow-lg shadow-[#0B2F4A]/25"
                    : "text-sky-50/75 hover:bg-white/10 hover:text-white"}`}>
                <Icon size={17} className={`flex-shrink-0 ${active === id ? "text-[#2E75B6]" : "text-sky-100/70"}`} aria-hidden="true" />
                {label}
                {active === id && <ChevronRight size={14} className="ml-auto text-[#2E75B6]/70" aria-hidden="true" />}
              </button>
            </li>
          ))}
        </ul>
      </nav>

      {/* User */}
      <div className="border-t border-white/10 bg-[#102F49]/55 px-2.5 py-3 backdrop-blur-sm">
        <div className="flex items-center gap-3 px-3 py-2 mb-1">
          <div className="flex h-8 w-8 flex-shrink-0 items-center justify-center rounded-xl bg-gradient-to-br from-sky-300/35 to-blue-200/15 text-[11px] font-bold text-white ring-1 ring-white/15" aria-hidden="true">
            {initials(nombre)}
          </div>
          <div className="flex-1 min-w-0">
            <p className="text-white text-xs font-medium truncate">{nombre}</p>
            <p className="truncate text-[11px] text-sky-100/50">{rolLabel}</p>
          </div>
        </div>
        <button onClick={onLogout}
          className="flex w-full items-center gap-2 rounded-xl px-3 py-2 text-sm text-sky-100/65 transition-all hover:bg-white/10 hover:text-white
            focus:outline-none focus-visible:ring-2 focus-visible:ring-white/60 focus-visible:ring-offset-2 focus-visible:ring-offset-[#1F4E79]">
          <LogOut size={15} aria-hidden="true" />
          Cerrar sesión
        </button>
      </div>
      </aside>
    </>
  );
}
