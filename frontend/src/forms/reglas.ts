// Reglas de validación compartidas. Son el espejo de Bean Validation (back) y de los CHECK (base).
import { z } from "zod";
import { PASSWORD_LENGTH_MESSAGE, passwordLengthIsValid } from "../app/passwordPolicy";

const REQUERIDO = "Campo obligatorio";

export function cedulaValida(cedula: string): boolean {
  if (!/^\d{10}$/.test(cedula)) return false;
  const d = cedula.split("").map(Number);
  const provincia = Number(cedula.slice(0, 2));
  if (provincia < 1 || provincia > 24 || d[2] > 6) return false;
  const suma = d.slice(0, 9).reduce((total, n, i) => {
    const v = i % 2 === 0 ? n * 2 : n;
    return total + (v > 9 ? v - 9 : v);
  }, 0);
  return (10 - (suma % 10)) % 10 === d[9];
}

export function edad(fechaIso: string, hoy = new Date()): number {
  const [anio, mes, dia] = fechaIso.split("-").map(Number);
  const cumplio = hoy.getMonth() + 1 > mes || (hoy.getMonth() + 1 === mes && hoy.getDate() >= dia);
  return hoy.getFullYear() - anio - (cumplio ? 0 : 1);
}

const TELEFONO = /^(09\d{8}|0[2-7]\d{7})$/;
const TELEFONO_MAL = "Teléfono inválido (celular 09… o fijo 02…07)";
const fechaReal = (v: string) => /^\d{4}-\d{2}-\d{2}$/.test(v) && !Number.isNaN(Date.parse(v))
  && new Date(v).toISOString().startsWith(v);

export const texto = (min: number, max: number) => z.string()
  .refine(v => v.trim().length > 0, { error: REQUERIDO, abort: true })
  .refine(v => v.trim().length >= min, `Mínimo ${min} caracteres`)
  .max(max, `Máximo ${max} caracteres`);

export const opcional = (max: number) => z.string().max(max, `Máximo ${max} caracteres`);

export const seleccion = z.string().min(1, "Seleccione una opción");

export const nombre = (min = 3, max = 80) => texto(min, max)
  .refine(v => /^[\p{L}' -]*$/u.test(v), "Use solo letras y espacios");

export const cedula = texto(10, 10)
  .refine(v => /^\d{10}$/.test(v), { error: "La cédula tiene 10 dígitos", abort: true })
  .refine(cedulaValida, "Cédula ecuatoriana inválida");

export const correo = texto(5, 120)
  .refine(v => /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(v.trim()), "Correo electrónico no válido");

export const telefono = z.string().min(1, REQUERIDO).refine(v => v === "" || TELEFONO.test(v), TELEFONO_MAL);

export const telefonoOpcional = z.string().refine(v => v === "" || TELEFONO.test(v), TELEFONO_MAL);

export const contactoEmergencia = texto(5, 150)
  .refine(v => /\d{7,}/.test(v), "Incluya nombre y un teléfono de contacto");

export const fecha = z.string().min(1, REQUERIDO).refine(v => v === "" || fechaReal(v), "Fecha no válida");

export const fechaNacimiento = fecha.refine(v => {
  if (!fechaReal(v)) return true;
  const anios = edad(v);
  return anios >= 3 && anios <= 20;
}, "Edad fuera del rango permitido (3 a 20 años)");

export const numero = (min: number, max: number) => z.string().min(1, REQUERIDO)
  .refine(v => v === "" || /^-?\d+([.,]\d{1,2})?$/.test(v.trim()), { error: "Ingrese un número (máx. 2 decimales)", abort: true })
  .refine(v => v === "" || (aNumero(v) >= min && aNumero(v) <= max), `Debe estar entre ${min} y ${max}`);

export const entero = (min: number, max: number) => z.string().min(1, REQUERIDO)
  .refine(v => v === "" || /^\d+$/.test(v.trim()), { error: "Ingrese un número entero", abort: true })
  .refine(v => v === "" || (Number(v) >= min && Number(v) <= max), `Debe estar entre ${min} y ${max}`);

/** Valor de un <input type="month">. */
export const mes = z.string().min(1, REQUERIDO).refine(v => v === "" || /^\d{4}-(0[1-9]|1[0-2])$/.test(v), "Mes no válido");

export const aNumero = (v: string) => Number(v.trim().replace(",", "."));

export const url = z.string().min(1, REQUERIDO).max(500, "Máximo 500 caracteres")
  .refine(v => v === "" || /^https?:\/\/[^\s/$.?#].[^\s]*$/i.test(v.trim()), "Escriba un enlace que empiece con http:// o https://");

export const claveNueva = z.string().min(1, REQUERIDO)
  .refine(v => v === "" || passwordLengthIsValid(v), PASSWORD_LENGTH_MESSAGE);

/** Lista de archivos de un <input type="file">. */
export const archivo = (opciones: { extensiones?: string[]; maxMb?: number; requerido?: boolean } = {}) => {
  const { extensiones, maxMb, requerido = true } = opciones;
  return z.custom<FileList | null | undefined>()
    .refine(v => !requerido || Boolean(v?.length), "Seleccione un archivo")
    .refine(v => !v?.length || !extensiones
      || Array.from(v).every(f => extensiones.some(x => f.name.toLowerCase().endsWith(x))),
    `Formato no permitido${extensiones ? ` (use ${extensiones.join(", ")})` : ""}`)
    .refine(v => !v?.length || !maxMb || Array.from(v).every(f => f.size <= maxMb * 1024 * 1024),
      `El archivo supera ${maxMb} MB`);
};
