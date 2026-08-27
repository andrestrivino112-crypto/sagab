const leer = (valor: string | undefined, respaldo: string) => valor?.trim() || respaldo;

/** Identidad visual configurable por instalación; evita bifurcar el código para cada cliente. */
export const BRANDING = {
  institucion: leer(import.meta.env.VITE_INSTITUTION_NAME, "Unidad Educativa Bellini"),
  institucionCorta: leer(import.meta.env.VITE_INSTITUTION_SHORT, "Institución educativa"),
  version: leer(import.meta.env.VITE_APP_VERSION, "2.1.0"),
} as const;
