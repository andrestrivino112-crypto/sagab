import { ErrorAutenticacion, ErrorNegocio, ErrorTransitorio } from '../../domain/errores.js';
import { construirSobre, leerRespuesta } from './SobreSoap.js';

/** Adaptador del puerto `gateway`: habla SOAP/HTTP con `POST /api/soap` de SAGAB. */
export class SagabSoapGateway {
  constructor({ urlBase, auth, http = fetch, timeoutMs = 600_000 }) {
    Object.assign(this, { urlBase, auth, http, timeoutMs });
  }

  async enviarLote(operacion, estudiantes, senal) {
    const cuerpo = Buffer.from(construirSobre(operacion, estudiantes), 'utf-8');
    return this.#interpretar(await this.#conSesion(cuerpo, senal), cuerpo.length);
  }

  /** Envía un sobre ya construido y devuelve la respuesta tal cual (incluidos los SOAP Fault). */
  async intercambiar(xml) {
    const respuesta = await this.#conSesion(Buffer.from(xml, 'utf-8'));
    if (respuesta.status === 401 || respuesta.status === 403) {
      throw new ErrorAutenticacion('SAGAB rechazó el token o el rol (se requiere ADMIN).');
    }
    return respuesta;
  }

  async #conSesion(cuerpo, senal) {
    for (let renovada = false; ; renovada = true) {
      const respuesta = await this.#publicar(cuerpo, await this.auth.token(), senal);
      if (respuesta.status === 401 && !renovada) { this.auth.invalidar(); continue; } // JWT vencido
      return respuesta;
    }
  }

  async #publicar(cuerpo, token, senal) {
    try {
      const respuesta = await this.http(`${this.urlBase}/api/soap`, {
        method: 'POST',
        headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'text/xml; charset=utf-8' },
        body: cuerpo,
        signal: senal ? AbortSignal.any([senal, AbortSignal.timeout(this.timeoutMs)]) : AbortSignal.timeout(this.timeoutMs),
      });
      return { status: respuesta.status, texto: await respuesta.text() };
    } catch (error) {
      if (senal?.aborted) throw new ErrorNegocio('Envío cancelado.');
      throw new ErrorTransitorio(`Sin respuesta de SAGAB (${error.cause?.code ?? error.name}).`);
    }
  }

  #interpretar({ status, texto }, bytes) {
    if (status === 401 || status === 403) throw new ErrorAutenticacion('SAGAB rechazó el token o el rol (se requiere ADMIN).');
    if (status === 413) throw new ErrorNegocio('El mensaje supera el límite del servidor; reduzca el tamaño de lote.');
    const resultado = leerRespuesta(texto);
    if (status === 200 && resultado.total !== undefined) return { aceptados: resultado.total, bytes };
    if (status >= 502 || status === 429) throw new ErrorTransitorio(`SAGAB no disponible (HTTP ${status}).`);
    throw new ErrorNegocio(resultado.falla ?? `HTTP ${status}`);
  }
}
