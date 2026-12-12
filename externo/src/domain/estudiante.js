import { completarCedula } from './cedula.js';

const NOMBRES = ['Alfa', 'Beta', 'Gama', 'Delta', 'Sigma', 'Omega', 'Kappa', 'Lambda'];
const APELLIDOS = ['Ficticio', 'Prueba', 'Ensayo', 'Muestra', 'Ejemplo', 'Simulado'];
const DOCUMENTOS = ['cedula_est', 'partida', 'foto', 'conducta'];

/** PRNG determinista (mulberry32): el mismo número produce siempre el mismo estudiante. */
function crearAzar(semilla) {
  let s = semilla >>> 0;
  return () => {
    s = (s + 0x6d2b79f5) >>> 0;
    let t = s;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

const entre = (azar, min, max) => min + Math.floor(azar() * (max - min + 1));
const elegir = (azar, lista) => lista[Math.floor(azar() * lista.length)];
const dos = (n) => String(n).padStart(2, '0');

/** Estudiante FICTICIO nº `n` (0 a 5 999 999). Nunca contiene datos reales. */
export function crearEstudianteFicticio(n) {
  const azar = crearAzar(n);
  const apellidos = `${elegir(azar, APELLIDOS)} ${elegir(azar, APELLIDOS)}`;
  const telefono = `09${String(n).padStart(8, '0')}`;
  return {
    estudianteNombres: `${elegir(azar, NOMBRES)} ${elegir(azar, NOMBRES)}`,
    estudianteApellidos: apellidos,
    estudianteCedula: completarCedula(`17${String(n).padStart(7, '0')}`),
    fechaNacimiento: `${entre(azar, 2008, 2011)}-${dos(entre(azar, 1, 12))}-${dos(entre(azar, 1, 28))}`,
    genero: elegir(azar, ['M', 'F']),
    nivel: `${entre(azar, 1, 3)}° BGU`,
    seccion: elegir(azar, ['A', 'B']),
    anioLectivo: '2025-2026',
    direccion: `Calle Ficticia ${n}`,
    tipoSangre: elegir(azar, ['O+', 'A+', 'B+', '']),
    representanteNombres: 'Representante Demo',
    representanteApellidos: apellidos,
    representanteCedula: completarCedula(`09${String(n).padStart(7, '0')}`),
    parentesco: elegir(azar, ['Padre', 'Madre']),
    representanteEmail: `representante${n}@example.com`,
    representanteTelefono: telefono,
    contactoEmergencia: `Contacto Demo ${telefono}`,
    documento: DOCUMENTOS,
  };
}
