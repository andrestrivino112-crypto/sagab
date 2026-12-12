export const portalTabs = [
  "home",
  "grades",
  "attendance",
  "tareas",
  "materias",
  "calendar",
  "payments",
  "evaluaciones",
  "aulas-virtuales",
] as const;
export type ParentTab = (typeof portalTabs)[number];

export function portalTab(pathname: string): ParentTab | undefined {
  const path = pathname.replace(/^\/|\/$/g, "");
  if (path === "parent") return "home";
  return portalTabs.find((tab) => tab === path);
}

export const rutaPortal = (tab: ParentTab) =>
  tab === "home" ? "/parent" : "/" + tab;
