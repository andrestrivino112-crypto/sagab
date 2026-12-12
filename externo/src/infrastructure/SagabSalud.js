/** Comprueba que el WSDL público de SAGAB responda (sin autenticación). */
export class SagabSalud {
  constructor(urlBase, http = fetch) { this.urlBase = urlBase; this.http = http; }

  async comprobar() {
    try {
      const r = await this.http(`${this.urlBase}/api/soap/matriculas.wsdl`, { signal: AbortSignal.timeout(4000) });
      return { disponible: r.ok, detalle: r.ok ? 'WSDL disponible' : `HTTP ${r.status}` };
    } catch {
      return { disponible: false, detalle: 'Sin conexión con SAGAB' };
    }
  }
}
