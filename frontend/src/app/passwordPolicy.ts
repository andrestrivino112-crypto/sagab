export const PASSWORD_MIN_LENGTH = 8;
export const PASSWORD_MAX_LENGTH = 64;

export const PASSWORD_LENGTH_MESSAGE =
  `La contraseña debe tener entre ${PASSWORD_MIN_LENGTH} y ${PASSWORD_MAX_LENGTH} caracteres.`;

/** Cuenta puntos de código sobre NFC para coincidir con la validación definitiva del backend. */
export function passwordLengthIsValid(password: string): boolean {
  const length = Array.from(password.normalize("NFC")).length;
  return length >= PASSWORD_MIN_LENGTH && length <= PASSWORD_MAX_LENGTH;
}
