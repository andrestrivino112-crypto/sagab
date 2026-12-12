import { ErrorTransitorio } from '../domain/errores.js';

const dormir = (ms) => new Promise((resolver) => setTimeout(resolver, ms));

/**
 * Caso de uso: envía un plan completo a SAGAB por lotes, con concurrencia acotada, reintentos
 * de fallos transitorios y cancelación. Depende solo de abstracciones (inversión de dependencias):
 *   fuente    → { lotes(total, tamano, inicio): Iterator<{numero, desde, estudiantes}> }
 *   gateway   → { enviarLote(operacion, estudiantes): Promise<{aceptados, bytes}> }
 *   observador→ { publicar(evento) }
 */
export class EnvioMasivo {
  constructor({ fuente, gateway, observador, reintentos = 2, esperaBaseMs = 1000, maxLotesFallidos = 3,
                reloj = () => performance.now(), pausa = dormir }) {
    Object.assign(this, { fuente, gateway, observador, reintentos, esperaBaseMs, maxLotesFallidos, reloj, pausa });
  }

  async ejecutar(plan, senal = new AbortController().signal) {
    const inicioMs = this.reloj();
    const m = { enviados: 0, aceptados: 0, lotesOk: 0, lotesFallidos: 0 };
    const transcurrido = () => Math.round(this.reloj() - inicioMs);
    const lotes = this.fuente.lotes(plan.total, plan.tamanoLote, plan.inicio);
    this.observador.publicar({ tipo: 'inicio', plan });

    const parar = () => senal.aborted || m.lotesFallidos >= this.maxLotesFallidos;
    const trabajador = async () => {
      while (!parar()) {
        const { value: lote, done } = lotes.next();
        if (done) return;
        const t0 = this.reloj();
        const resultado = await this.#enviarConReintentos(plan.operacion, lote, senal);
        const ms = Math.round(this.reloj() - t0);
        m.enviados += lote.estudiantes.length;
        if (resultado.ok) { m.aceptados += resultado.aceptados; m.lotesOk++; } else { m.lotesFallidos++; }
        this.observador.publicar({
          tipo: 'lote', numero: lote.numero, desde: lote.desde, cantidad: lote.estudiantes.length, ms,
          ok: resultado.ok, error: resultado.error, bytes: resultado.bytes, intentos: resultado.intentos,
          ...m, transcurridoMs: transcurrido(),
        });
      }
    };
    await Promise.all(Array.from({ length: plan.concurrencia }, trabajador));
    lotes.return?.();

    const resumen = {
      ...m, transcurridoMs: transcurrido(), cancelado: senal.aborted,
      detenidoPorErrores: m.lotesFallidos >= this.maxLotesFallidos,
    };
    this.observador.publicar({ tipo: 'fin', resumen });
    return resumen;
  }

  async #enviarConReintentos(operacion, lote, senal) {
    for (let intento = 1; ; intento++) {
      try {
        const { aceptados, bytes } = await this.gateway.enviarLote(operacion, lote.estudiantes, senal);
        return { ok: true, aceptados, bytes, intentos: intento };
      } catch (error) {
        const reintentable = error instanceof ErrorTransitorio && intento <= this.reintentos && !senal.aborted;
        if (!reintentable) return { ok: false, error: error.message, intentos: intento };
        await this.pausa(this.esperaBaseMs * 2 ** (intento - 1));
      }
    }
  }
}
