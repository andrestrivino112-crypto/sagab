import { ErrorAutenticacion, ErrorTransitorio } from '../../domain/errores.js';

/** Obtiene y conserva en memoria el JWT de SAGAB. Las credenciales nunca se escriben a disco ni a logs. */
export class SagabAuth {
  #token = null;
  #pendiente = null;

  constructor(urlBase, usuario, clave, http = fetch) {
    this.urlBase = urlBase;
    this.http = http;
    this.usuario = usuario;
    this.clave = clave;
  }

  token() {
    if (this.#token) return Promise.resolve(this.#token);
    this.#pendiente ??= this.#iniciarSesion().finally(() => { this.#pendiente = null; });
    return this.#pendiente;
  }

  invalidar() { this.#token = null; }

  async #iniciarSesion() {
    let respuesta;
    try {
      respuesta = await this.http(`${this.urlBase}/api/auth/login`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ usuario: this.usuario, password: this.clave }),
        signal: AbortSignal.timeout(30_000),
      });
    } catch {
      throw new ErrorTransitorio('No se pudo contactar a SAGAB para iniciar sesión.');
    }
    if (respuesta.status >= 500) throw new ErrorTransitorio('SAGAB no pudo iniciar sesión (error del servidor).');
    const cuerpo = await respuesta.json().catch(() => ({}));
    if (!respuesta.ok || !cuerpo.accessToken) throw new ErrorAutenticacion('Credenciales rechazadas por SAGAB.');
    this.#token = cuerpo.accessToken;
    return this.#token;
  }
}
