const LOCALES = new Set(['localhost', '127.0.0.1', '[::1]']);

/** Configuración por variables de entorno. Por seguridad solo se acepta un SAGAB local salvo permiso explícito. */
export function leerConfig(env = process.env) {
  const urlSagab = (env.SAGAB_URL ?? 'http://127.0.0.1:8080').replace(/\/+$/, '');
  const { hostname } = new URL(urlSagab);
  if (!LOCALES.has(hostname) && env.EXTERNO_PERMITIR_REMOTO !== 'true') {
    throw new Error(`SAGAB_URL apunta a ${hostname}. Use un destino local o EXTERNO_PERMITIR_REMOTO=true (con HTTPS).`);
  }
  return Object.freeze({
    urlSagab,
    puerto: Number(env.EXTERNO_PUERTO ?? 8090),
    inicioSugerido: Number(env.EXTERNO_CEDULA_INICIAL ?? 3_000_000),
  });
}
