// ============================================================================
// SAGAB — Cliente HTTP central
// Adjunta el JWT a cada petición y gestiona expiración de sesión.
// ============================================================================

// En desarrollo Vite reenvía /api al backend; en una publicación unificada se usa el
// mismo origen. VITE_API_URL solo es necesario cuando frontend y backend viven en dominios
// distintos (por ejemplo, Vercel + Render).
const BASE_URL = (import.meta.env.VITE_API_URL ?? "").replace(/\/$/, "");

const TOKEN_KEY = "sagab_token";

export const tokenStore = {
  get: () => sessionStorage.getItem(TOKEN_KEY),
  set: (t: string) => sessionStorage.setItem(TOKEN_KEY, t),
  clear: () => {
    sessionStorage.removeItem(TOKEN_KEY);
    for (const key of Object.keys(sessionStorage)) {
      if (key.startsWith("sagab:attempt:") || key.startsWith("sagab:eval-start:")) sessionStorage.removeItem(key);
    }
  },
};

export function expirarSesion(token: string) {
  if (token !== tokenStore.get()) return;
  tokenStore.clear();
  window.dispatchEvent(new Event("sagab:sesion-expirada"));
}

export class ApiError extends Error {
  constructor(public status: number, message: string, public errores: Record<string, string> = {}) {
    super(message);
  }
}

export async function api<T>(
  path: string,
  options: { method?: string; body?: unknown } = {},
): Promise<T> {
  const headers: Record<string, string> = { "Content-Type": "application/json" };
  const token = tokenStore.get();
  if (token) headers["Authorization"] = `Bearer ${token}`;

  const res = await fetch(`${BASE_URL}${path}`, {
    method: options.method ?? "GET",
    headers,
    body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
  });

  return manejarRespuesta<T>(res, token);
}

/**
 * Igual que api(), pero para subir archivos: envía FormData (multipart/form-data) en vez de
 * JSON. No se fija el header Content-Type a propósito — el navegador lo genera solo con el
 * boundary correcto; fijarlo a mano rompe el parseo del multipart en el servidor.
 */
export async function apiForm<T>(path: string, formData: FormData): Promise<T> {
  const headers: Record<string, string> = {};
  const token = tokenStore.get();
  if (token) headers["Authorization"] = `Bearer ${token}`;

  const res = await fetch(`${BASE_URL}${path}`, { method: "POST", headers, body: formData });
  return manejarRespuesta<T>(res, token);
}

/** Igual que api(), pero para descargar un archivo binario (p. ej. la papeleta en PDF) — el
 * cuerpo de la respuesta no es JSON, así que no puede pasar por manejarRespuesta(). */
export async function apiBlob(path: string): Promise<Blob> {
  const headers: Record<string, string> = {};
  const token = tokenStore.get();
  if (token) headers["Authorization"] = `Bearer ${token}`;

  const res = await fetch(`${BASE_URL}${path}`, { headers });

  if (res.status === 401 && token) {
    expirarSesion(token);
    throw new ApiError(401, "Sesión expirada. Inicie sesión nuevamente.");
  }
  if (!res.ok) {
    let mensaje = `Error ${res.status}`;
    let errores: Record<string, string> = {};
    try {
      const data = await res.json();
      mensaje = data.mensaje ?? mensaje;
      errores = data.errores ?? errores;
    } catch { /* respuesta sin cuerpo JSON */ }
    throw new ApiError(res.status, mensaje, errores);
  }
  return res.blob();
}

async function manejarRespuesta<T>(res: Response, token: string | null): Promise<T> {
  if (res.status === 401 && token) {
    // Había una sesión activa (se envió token) y el backend la rechazó: sí expiró/es inválida.
    expirarSesion(token);
    throw new ApiError(401, "Sesión expirada. Inicie sesión nuevamente.");
  }

  if (!res.ok) {
    let mensaje = `Error ${res.status}`;
    let errores: Record<string, string> = {};
    try {
      const data = await res.json();
      mensaje = data.mensaje ?? mensaje;
      errores = data.errores ?? errores;
    } catch { /* respuesta sin cuerpo JSON */ }
    throw new ApiError(res.status, mensaje, errores);
  }

  if (res.status === 204) return undefined as T;

  // Algunos endpoints de escritura responden 200 sin cuerpo. Leer primero como texto evita
  // que Response.json() lance un SyntaxError después de una operación que sí fue exitosa.
  const contenido = await res.text();
  if (!contenido.trim()) return undefined as T;
  return JSON.parse(contenido) as T;
}
