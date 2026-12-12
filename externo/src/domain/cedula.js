/** Cédula ecuatoriana: algoritmo módulo 10 (mismo criterio que el backend de SAGAB). */
function digitoVerificador(base9) {
  let suma = 0;
  for (let i = 0; i < 9; i++) {
    const valor = Number(base9[i]) * (i % 2 === 0 ? 2 : 1);
    suma += valor >= 10 ? valor - 9 : valor;
  }
  return (10 - (suma % 10)) % 10;
}

export function completarCedula(base9) {
  return `${base9}${digitoVerificador(base9)}`;
}

export function esCedulaValida(cedula) {
  if (!/^\d{10}$/.test(cedula)) return false;
  const provincia = Number(cedula.slice(0, 2));
  if (provincia < 1 || provincia > 24 || Number(cedula[2]) > 5) return false;
  return digitoVerificador(cedula.slice(0, 9)) === Number(cedula[9]);
}
