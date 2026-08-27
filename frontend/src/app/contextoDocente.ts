const CLAVE_CLASE_ACTIVA = "sagab.docente.clase-activa";
export const EVENTO_CLASE_ACTIVA = "sagab:clase-docente-actualizada";

export function leerClaseActiva(): number | null {
  try {
    const valor = sessionStorage.getItem(CLAVE_CLASE_ACTIVA);
    if (!valor) return null;
    const id = Number(valor);
    return Number.isInteger(id) && id > 0 ? id : null;
  } catch {
    return null;
  }
}

export function guardarClaseActiva(idAsignacion: number | null): void {
  try {
    if (idAsignacion == null) sessionStorage.removeItem(CLAVE_CLASE_ACTIVA);
    else sessionStorage.setItem(CLAVE_CLASE_ACTIVA, String(idAsignacion));
  } catch {
    // La aplicación continúa aun si el navegador bloquea sessionStorage.
  }
  window.dispatchEvent(new CustomEvent(EVENTO_CLASE_ACTIVA, { detail: idAsignacion }));
}

export const TEMAS_CLASE = [
  { gradiente: "from-blue-600 to-cyan-500", suave: "bg-blue-50", borde: "border-blue-200", texto: "text-blue-800" },
  { gradiente: "from-violet-600 to-fuchsia-500", suave: "bg-violet-50", borde: "border-violet-200", texto: "text-violet-800" },
  { gradiente: "from-emerald-600 to-teal-500", suave: "bg-emerald-50", borde: "border-emerald-200", texto: "text-emerald-800" },
  { gradiente: "from-amber-500 to-orange-500", suave: "bg-amber-50", borde: "border-amber-200", texto: "text-amber-900" },
  { gradiente: "from-rose-600 to-pink-500", suave: "bg-rose-50", borde: "border-rose-200", texto: "text-rose-800" },
  { gradiente: "from-indigo-600 to-sky-500", suave: "bg-indigo-50", borde: "border-indigo-200", texto: "text-indigo-800" },
] as const;

export type TemaClase = (typeof TEMAS_CLASE)[number];

export function temaDeMateria(materia: string): TemaClase {
  let hash = 0;
  for (const caracter of materia.toLocaleLowerCase("es")) {
    hash = ((hash << 5) - hash + caracter.charCodeAt(0)) | 0;
  }
  return TEMAS_CLASE[Math.abs(hash) % TEMAS_CLASE.length];
}
