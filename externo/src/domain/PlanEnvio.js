import { LIMITE_RANGO_CEDULAS, MAX_TOTAL, OPERACIONES } from './contrato.js';

const entero = (valor, nombre, min, max) => {
  const n = Number(valor);
  if (!Number.isInteger(n) || n < min || n > max) {
    throw new RangeError(`${nombre} debe ser un entero entre ${min} y ${max}.`);
  }
  return n;
};

/** Valida y normaliza los parámetros de un envío. Lanza RangeError con mensajes para el usuario. */
export function crearPlan(entrada) {
  const operacion = OPERACIONES[entrada.operacion];
  if (!operacion) throw new RangeError('Operación SOAP desconocida.');
  const total = entero(entrada.total, 'El total', 1, MAX_TOTAL);
  const tamanoLote = entero(entrada.tamanoLote, 'El tamaño de lote', 1, operacion.maxLote);
  const concurrencia = entero(entrada.concurrencia, 'La concurrencia', 1, 8);
  const inicio = entero(entrada.inicio, 'La cédula inicial', 0, LIMITE_RANGO_CEDULAS - 1);
  if (inicio + total > LIMITE_RANGO_CEDULAS) {
    throw new RangeError(`inicio + total no puede superar ${LIMITE_RANGO_CEDULAS}.`);
  }
  return Object.freeze({
    operacion, total, tamanoLote, concurrencia, inicio, lotes: Math.ceil(total / tamanoLote),
  });
}
