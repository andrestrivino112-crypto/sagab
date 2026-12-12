/**
 * Reglas del formulario de registro. Son las mismas de SAGAB (Bean Validation y CHECK de la base),
 * para avisar antes de enviar. Este módulo también se sirve al navegador: no usa APIs de Node.
 */
import { esCedulaValida } from './cedula.js';

const NOMBRE = /^[\p{L}' -]{3,80}$/u;
const CORREO = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const TELEFONO = /^(09\d{8}|0[2-7]\d{7})$/;

function edad(iso, hoy = new Date()) {
  const [anio, mes, dia] = iso.split('-').map(Number);
  const cumplio = hoy.getMonth() + 1 > mes || (hoy.getMonth() + 1 === mes && hoy.getDate() >= dia);
  return hoy.getFullYear() - anio - (cumplio ? 0 : 1);
}

const nombre = (v) => (NOMBRE.test(v) ? '' : 'De 3 a 80 letras.');
const cedula = (v) => (esCedulaValida(v) ? '' : 'Cédula ecuatoriana inválida (10 dígitos).');
const obligatorio = (max) => (v) => (v && v.length <= max ? '' : `Obligatorio, hasta ${max} caracteres.`);

export const REGLAS = Object.freeze({
  estudianteNombres: nombre,
  estudianteApellidos: nombre,
  estudianteCedula: cedula,
  fechaNacimiento: (v) => {
    if (!/^\d{4}-\d{2}-\d{2}$/.test(v)) return 'Elija una fecha.';
    const anios = edad(v);
    return anios >= 3 && anios <= 20 ? '' : 'La edad debe estar entre 3 y 20 años.';
  },
  genero: (v) => (v ? '' : 'Seleccione una opción.'),
  nivel: obligatorio(20),
  seccion: (v) => (/^[A-Z]$/.test(v) ? '' : 'Una letra mayúscula.'),
  anioLectivo: (v) => (/^\d{4}-\d{4}$/.test(v) ? '' : 'Formato 2025-2026.'),
  direccion: obligatorio(200),
  representanteNombres: nombre,
  representanteApellidos: nombre,
  representanteCedula: cedula,
  parentesco: (v) => (v ? '' : 'Seleccione una opción.'),
  representanteEmail: (v) => (CORREO.test(v) && v.length <= 120 ? '' : 'Correo electrónico no válido.'),
  representanteTelefono: (v) => (TELEFONO.test(v) ? '' : 'Celular 09… o fijo 02…07.'),
  contactoEmergencia: (v) => (v.length <= 150 && /\d{7,}/.test(v) ? '' : 'Incluya nombre y un teléfono.'),
});

/** Devuelve { campo: mensaje } solo con los campos que fallan. */
export function validarRegistro(datos) {
  const errores = {};
  for (const [campo, regla] of Object.entries(REGLAS)) {
    let mensaje = regla(String(datos[campo] ?? '').trim());
    if (!mensaje && campo === 'representanteCedula' && datos.representanteCedula === datos.estudianteCedula) {
      mensaje = 'Debe ser distinta de la cédula del estudiante.';
    }
    if (mensaje) errores[campo] = mensaje;
  }
  return errores;
}

export const CODIGO_MATRICULA = /^EST-[0-9]{4,9}$/;
