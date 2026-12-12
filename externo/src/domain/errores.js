/** Fallo recuperable (red, 5xx, sesión vencida): el lote puede reintentarse. */
export class ErrorTransitorio extends Error {
  name = 'ErrorTransitorio';
}

/** SAGAB rechazó el lote por reglas de negocio o contrato: reintentar no lo arregla. */
export class ErrorNegocio extends Error {
  name = 'ErrorNegocio';
}

/** Credenciales rechazadas o sin permiso de administrador. */
export class ErrorAutenticacion extends Error {
  name = 'ErrorAutenticacion';
}
