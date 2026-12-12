import { CAMPOS_ESTUDIANTE, NAMESPACE } from '../../domain/contrato.js';

const ESCAPES = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&apos;' };
// Quita caracteres no válidos en XML 1.0 y escapa los reservados.
const limpiar = (valor) => String(valor)
  // eslint-disable-next-line no-control-regex
  .replace(/[\u0000-\u0008\u000B\u000C\u000E-\u001F￾￿]/g, '')
  .replace(/[&<>"']/g, (c) => ESCAPES[c]);

function estudianteXml(e) {
  let xml = '<m:estudiante>';
  for (const campo of CAMPOS_ESTUDIANTE) {
    const valor = e[campo];
    if (campo === 'documento') {
      for (const d of valor) xml += `<m:documento>${limpiar(d)}</m:documento>`;
    } else if (valor !== undefined && valor !== null && valor !== '') {
      xml += `<m:${campo}>${limpiar(valor)}</m:${campo}>`;
    }
  }
  return `${xml}</m:estudiante>`;
}

/** Construye el sobre SOAP 1.1 de una operación con su lote de estudiantes. */
export function construirSobre(operacion, estudiantes) {
  return '<?xml version="1.0" encoding="UTF-8"?>'
    + `<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" xmlns:m="${NAMESPACE}"><s:Body>`
    + `<m:${operacion.elemento}>${estudiantes.map(estudianteXml).join('')}</m:${operacion.elemento}>`
    + '</s:Body></s:Envelope>';
}

/** Extrae el resultado de una respuesta SOAP (`total`) o el texto de un Fault. */
export function leerRespuesta(xml) {
  const falla = /<(?:\w+:)?faultstring[^>]*>([\s\S]*?)<\/(?:\w+:)?faultstring>/.exec(xml);
  if (falla) return { falla: falla[1].trim().slice(0, 400) };
  const total = /<(?:\w+:)?total(?:\s[^>]*)?>(\d+)<\/(?:\w+:)?total>/.exec(xml);
  return total ? { total: Number(total[1]) } : { falla: 'Respuesta SOAP sin total.' };
}
