/**
 * Contrato SOAP de SAGAB (backend/src/main/resources/soap/matriculas.xsd).
 * Cada operación es una estrategia: agregar una nueva no modifica el caso de uso.
 */
export const NAMESPACE = 'http://bellini.edu.ec/sagab/matriculas';

/** Orden obligatorio del XSD (xs:sequence); `documento` se repite cuatro veces. */
export const CAMPOS_ESTUDIANTE = [
  'estudianteNombres', 'estudianteApellidos', 'estudianteCedula', 'fechaNacimiento', 'genero',
  'nivel', 'seccion', 'anioLectivo', 'institucionProcedencia', 'direccion', 'telefonoEstudiante',
  'tipoSangre', 'condicionMedica', 'representanteNombres', 'representanteApellidos',
  'representanteCedula', 'parentesco', 'representanteEmail', 'representanteTelefono',
  'contactoEmergencia', 'documento',
];

export const OPERACIONES = Object.freeze({
  masiva: Object.freeze({
    id: 'masiva',
    etiqueta: 'Carga masiva de fichas',
    elemento: 'cargarMatriculasMasivasRequest',
    maxLote: 20_000,
    detalle: 'Registra fichas sin cuentas de acceso. Requiere SAGAB_SOAP_CARGA_MASIVA=true.',
  }),
  matriculas: Object.freeze({
    id: 'matriculas',
    etiqueta: 'Matrícula con cuentas',
    elemento: 'importarMatriculasRequest',
    maxLote: 100,
    detalle: 'Operación productiva: crea cuentas e invitaciones, máximo 100 por mensaje.',
  }),
});

/** Cédulas válidas: la tercera cifra debe ser menor que 6, de ahí el tope del rango. */
export const LIMITE_RANGO_CEDULAS = 6_000_000;
export const MAX_TOTAL = 1_000_000;
