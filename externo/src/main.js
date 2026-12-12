import { leerConfig } from './config.js';
import { EnvioMasivo } from './application/EnvioMasivo.js';
import { Integracion } from './application/Integracion.js';
import { OPERACIONES } from './domain/contrato.js';
import { GeneradorEstudiantes } from './domain/GeneradorEstudiantes.js';
import { SagabAuth } from './infrastructure/auth/SagabAuth.js';
import { SagabSalud } from './infrastructure/SagabSalud.js';
import { SagabSoapGateway } from './infrastructure/soap/SagabSoapGateway.js';
import {
  construirConsulta, construirSobre, leerConsulta, leerRegistro, ocultarSecretos,
} from './infrastructure/soap/SobreSoap.js';
import { SesionEnvio } from './interface/http/SesionEnvio.js';
import { crearServidor } from './interface/http/servidor.js';

// Raíz de composición: único lugar que conoce las implementaciones concretas.
const config = leerConfig();
const crearGateway = (usuario, clave, opciones = {}) => new SagabSoapGateway({
  urlBase: config.urlSagab, auth: new SagabAuth(config.urlSagab, usuario, clave), ...opciones,
});
const sesion = new SesionEnvio(({ usuario, clave, observador }) =>
  new EnvioMasivo({ fuente: new GeneradorEstudiantes(), gateway: crearGateway(usuario, clave), observador }));
const integracion = new Integracion({
  crearGateway: (usuario, clave) => crearGateway(usuario, clave, { timeoutMs: 30_000 }),
  sobres: {
    consulta: construirConsulta,
    registro: (estudiante) => construirSobre(OPERACIONES.matriculas, [estudiante]),
    leerConsulta,
    leerRegistro,
    ocultarSecretos,
  },
});
const servidor = crearServidor({ sesion, integracion, salud: new SagabSalud(config.urlSagab), config });

servidor.listen(config.puerto, '127.0.0.1', () => {
  console.log(`Admisiones Andinas (sistema externo ficticio) en http://localhost:${config.puerto}  →  ${config.urlSagab}`);
});
