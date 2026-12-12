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

const sobre = (cuerpo) => '<?xml version="1.0" encoding="UTF-8"?>'
  + `<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" xmlns:m="${NAMESPACE}"><s:Body>`
  + `${cuerpo}</s:Body></s:Envelope>`;

/** Construye el sobre SOAP 1.1 de una operación con su lote de estudiantes. */
export function construirSobre(operacion, estudiantes) {
  return sobre(`<m:${operacion.elemento}>${estudiantes.map(estudianteXml).join('')}</m:${operacion.elemento}>`);
}

export function construirConsulta(codigo) {
  return sobre(`<m:consultarMatriculaRequest><m:codigo>${limpiar(codigo)}</m:codigo></m:consultarMatriculaRequest>`);
}

const DESESCAPES = { '&amp;': '&', '&lt;': '<', '&gt;': '>', '&quot;': '"', '&apos;': "'" };
const desescapar = (t) => t.replace(/&(amp|lt|gt|quot|apos);/g, (m) => DESESCAPES[m]);

/** Texto del primer elemento con ese nombre local, sin importar el prefijo. */
function etiqueta(xml, nombre) {
  const m = new RegExp(`<(?:[\\w-]+:)?${nombre}(?:\\s[^>]*)?>([\\s\\S]*?)</(?:[\\w-]+:)?${nombre}>`).exec(xml);
  return m ? desescapar(m[1].trim()) : undefined;
}

const leerCampos = (xml, obligatorio, nombres) => {
  const falla = etiqueta(xml, 'faultstring');
  if (falla !== undefined) return { falla: falla.slice(0, 400) };
  if (etiqueta(xml, obligatorio) === undefined) return { falla: 'Respuesta SOAP inesperada.' };
  return { datos: Object.fromEntries(nombres.map((n) => [n, etiqueta(xml, n) ?? ''])) };
};

export const leerConsulta = (xml) => leerCampos(xml, 'codigo',
  ['codigo', 'nombres', 'apellidos', 'nivel', 'seccion', 'anioLectivo', 'activo', 'origen']);

export const leerRegistro = (xml) => leerCampos(xml, 'codigo',
  ['total', 'idEstudiante', 'codigo', 'usuarioEstudiante', 'canalActivacion']);

/** El enlace de activación es una credencial de un solo uso: no se muestra en este sistema. */
export const ocultarSecretos = (xml) => xml.replace(
  /(<(?:[\w-]+:)?enlaceActivacion[^>]*>)[\s\S]*?(<\/(?:[\w-]+:)?enlaceActivacion>)/g, '$1[oculto]$2');

/** Extrae el resultado de una respuesta SOAP (`total`) o el texto de un Fault. */
export function leerRespuesta(xml) {
  const falla = /<(?:\w+:)?faultstring[^>]*>([\s\S]*?)<\/(?:\w+:)?faultstring>/.exec(xml);
  if (falla) return { falla: falla[1].trim().slice(0, 400) };
  const total = /<(?:\w+:)?total(?:\s[^>]*)?>(\d+)<\/(?:\w+:)?total>/.exec(xml);
  return total ? { total: Number(total[1]) } : { falla: 'Respuesta SOAP sin total.' };
}
