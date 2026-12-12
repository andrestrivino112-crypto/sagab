import { useEffect, useRef, type ElementType } from "react";
import { Link, NavLink, useLocation } from "react-router-dom";
import {
  ArrowUpRight,
  CalendarDays,
  ChevronDown,
  Clock3,
  LogOut,
} from "lucide-react";
import type { EntregaResponse } from "../../api/sagab";
import { AeroBrand } from "./AeroBrand";
import { initials } from "../helpers";
import { rutaPortal, type ParentTab } from "../portalRoutes";

type Tab = { id: ParentTab; label: string; icon: ElementType };

export function StudentBar({
  nombre,
  tabs,
  onLogout,
}: {
  nombre: string;
  tabs: Tab[];
  onLogout: () => void;
}) {
  const menu = useRef<HTMLDetailsElement>(null);
  const location = useLocation();
  useEffect(() => {
    if (menu.current) menu.current.open = false;
  }, [location.pathname]);
  useEffect(() => {
    const dismiss = (event: PointerEvent) => {
      if (menu.current && !menu.current.contains(event.target as Node))
        menu.current.open = false;
    };
    document.addEventListener("pointerdown", dismiss);
    return () => document.removeEventListener("pointerdown", dismiss);
  }, []);
  return (
    <header className="student-bar">
      <div className="student-bar-inner">
        <Link to="/parent" aria-label="SAGAB, inicio del estudiante">
          <AeroBrand />
        </Link>
        <nav aria-label="Navegación principal" className="student-nav">
          {tabs
            .filter((t) =>
              ["home", "evaluaciones", "aulas-virtuales"].includes(t.id),
            )
            .map(({ id, label }) => (
              <NavLink key={id} to={rutaPortal(id)}>
                {label}
              </NavLink>
            ))}
        </nav>
        <details
          ref={menu}
          className="student-account"
          onKeyDown={(e) => {
            if (e.key === "Escape" && menu.current?.open) {
              menu.current.open = false;
              menu.current.querySelector("summary")?.focus();
            }
          }}
        >
          <summary aria-label="Menú del estudiante">
            <b>{initials(nombre)}</b>
            <span>{nombre}</span>
            <ChevronDown size={16} />
          </summary>
          <nav aria-label="Secciones del estudiante">
            {tabs.map(({ id, label, icon: Icon }) => (
              <NavLink
                to={rutaPortal(id)}
                key={id}
                onClick={() => {
                  if (menu.current) menu.current.open = false;
                }}
              >
                <Icon size={16} />
                {label}
              </NavLink>
            ))}
            <button onClick={onLogout}>
              <LogOut size={16} />
              Cerrar sesión
            </button>
          </nav>
        </details>
      </div>
    </header>
  );
}

const accesos = [
  { tab: "materias", label: "Mis materias", imagen: "materias" },
  { tab: "tareas", label: "Tareas", imagen: "tareas" },
  { tab: "grades", label: "Calificaciones", imagen: "calificaciones" },
  { tab: "calendar", label: "Calendario", imagen: "calendario" },
] as const;

export function StudentDesktop({
  nombre,
  curso,
  entregas,
  cargando,
  fallo,
  animar,
  alAnimar,
}: {
  nombre: string;
  curso: string | null;
  entregas: EntregaResponse[];
  cargando: boolean;
  fallo: boolean;
  animar: boolean;
  alAnimar: () => void;
}) {
  const ahora = new Date();
  const siguiente = entregas
    .filter(
      (e) =>
        e.estado === "PENDIENTE" &&
        !e.evaluacion &&
        new Date(e.fechaLimite) >= ahora,
    )
    .sort((a, b) => Date.parse(a.fechaLimite) - Date.parse(b.fechaLimite))[0];
  return (
    <>
      <section className="student-hero" aria-labelledby="saludo-estudiante">
        <div className="student-hero-art" aria-hidden="true" />
        <div className="student-greeting">
          <p>Escritorio estudiantil</p>
          <h1 id="saludo-estudiante">Hola, {nombre}</h1>
          <div>
            {curso && <span>{curso}</span>}
            <span>
              <CalendarDays size={14} />
              {ahora.toLocaleDateString("es-EC", {
                day: "numeric",
                month: "long",
                timeZone: "America/Guayaquil",
              })}
            </span>
          </div>
        </div>
        <img className="hero-book" src="/aero/materias.webp" alt="" />
      </section>
      <section aria-labelledby="accesos-titulo" className="student-access">
        <h2 id="accesos-titulo">Mis accesos</h2>
        <div
          className={animar ? "student-tiles tiles-entrance" : "student-tiles"}
          onAnimationEnd={(e) => {
            if (
              e.animationName === "tile-enter" &&
              e.target === e.currentTarget.lastElementChild
            )
              alAnimar();
          }}
        >
          {accesos.map(({ tab, label, imagen }) => (
            <Link
              to={rutaPortal(tab)}
              className={"student-tile tile-" + imagen}
              key={tab}
            >
              <div className="tile-object">
                <img src={"/aero/" + imagen + ".webp"} alt="" />
              </div>
              <div className="tile-label">
                {label}
                <ArrowUpRight size={16} />
              </div>
            </Link>
          ))}
        </div>
      </section>
      <section className="next-assignment" aria-labelledby="proxima-titulo">
        <div className="agenda-clock">
          <Clock3 size={23} />
        </div>
        <div>
          <h2 id="proxima-titulo">Próxima entrega</h2>
          <p>
            {cargando
              ? "Consultando tus tareas…"
              : fallo
                ? "No se pudieron cargar las tareas."
                : siguiente
                  ? siguiente.tituloTarea +
                    " · " +
                    siguiente.materia +
                    " · " +
                    new Date(siguiente.fechaLimite).toLocaleString("es-EC", {
                      dateStyle: "short",
                      timeStyle: "short",
                      timeZone: "America/Guayaquil",
                    })
                  : "No tienes tareas pendientes con una próxima fecha de entrega."}
          </p>
        </div>
        <Link to={rutaPortal("tareas")} aria-label="Ver todas las tareas">
          <ArrowUpRight size={18} />
        </Link>
      </section>
    </>
  );
}
