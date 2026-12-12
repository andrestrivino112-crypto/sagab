const MAX_LOTES_VISIBLES = 12;
const MAX_MUESTRAS = 240;

/**
 * Estado observable del envío en curso. Implementa el puerto `observador` del caso de uso y
 * publica instantáneas (sin credenciales) a los suscriptores SSE.
 */
export class SesionEnvio {
  #suscriptores = new Set();
  #control = null;
  #estado = this.#vacio();

  /** @param fabrica ({usuario, clave, plan, observador}) => { ejecutar(plan, senal) } */
  constructor(fabrica) { this.fabrica = fabrica; }

  #vacio() {
    return { estado: 'inactivo', plan: null, progreso: null, velocidad: 0, etaMs: null,
             ultimosLotes: [], serie: [], error: null, inicioEpoch: null };
  }

  get activa() { return this.#estado.estado === 'ejecutando'; }
  instantanea() { return structuredClone(this.#estado); }

  suscribir(escritor) {
    this.#suscriptores.add(escritor);
    escritor(this.instantanea());
    return () => this.#suscriptores.delete(escritor);
  }

  iniciar({ usuario, clave, plan }) {
    if (this.activa) throw new Error('Ya hay un envío en curso.');
    this.#control = new AbortController();
    this.#estado = { ...this.#vacio(), estado: 'ejecutando', plan: { ...plan, operacion: plan.operacion.id },
                     inicioEpoch: Date.now(),
                     progreso: { enviados: 0, aceptados: 0, lotesOk: 0, lotesFallidos: 0, transcurridoMs: 0 } };
    this.#difundir();
    const caso = this.fabrica({ usuario, clave, plan, observador: this });
    caso.ejecutar(plan, this.#control.signal).catch((e) => {
      this.#estado.estado = 'error';
      this.#estado.error = e.message;
      this.#difundir();
    });
  }

  cancelar() { this.#control?.abort(); }

  /** Puerto observador. */
  publicar(evento) {
    const e = this.#estado;
    if (evento.tipo === 'lote') {
      const { enviados, aceptados, lotesOk, lotesFallidos, transcurridoMs } = evento;
      e.progreso = { enviados, aceptados, lotesOk, lotesFallidos, transcurridoMs };
      e.velocidad = transcurridoMs ? Math.round((aceptados * 1000) / transcurridoMs) : 0;
      const restantes = e.plan.total - enviados;
      e.etaMs = e.velocidad ? Math.round((restantes / e.velocidad) * 1000) : null;
      e.ultimosLotes.unshift({ numero: evento.numero, desde: evento.desde, cantidad: evento.cantidad,
        ms: evento.ms, ok: evento.ok, error: evento.error ?? null, intentos: evento.intentos,
        bytes: evento.bytes ?? 0 });
      e.ultimosLotes.length = Math.min(e.ultimosLotes.length, MAX_LOTES_VISIBLES);
      e.serie.push({ t: transcurridoMs, v: e.velocidad });
      if (e.serie.length > MAX_MUESTRAS) e.serie.shift();
    } else if (evento.tipo === 'fin') {
      const r = evento.resumen;
      e.progreso = { enviados: r.enviados, aceptados: r.aceptados, lotesOk: r.lotesOk,
                     lotesFallidos: r.lotesFallidos, transcurridoMs: r.transcurridoMs };
      e.etaMs = 0;
      e.estado = r.cancelado ? 'cancelado' : r.detenidoPorErrores ? 'error' : 'finalizado';
      if (r.detenidoPorErrores) e.error = 'Envío detenido por demasiados lotes rechazados.';
    }
    this.#difundir();
  }

  #difundir() {
    const instantanea = this.instantanea();
    for (const escribir of this.#suscriptores) escribir(instantanea);
  }
}
