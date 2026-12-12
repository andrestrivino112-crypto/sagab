import { leerConfig } from './config.js';
import { EnvioMasivo } from './application/EnvioMasivo.js';
import { GeneradorEstudiantes } from './domain/GeneradorEstudiantes.js';
import { SagabAuth } from './infrastructure/auth/SagabAuth.js';
import { SagabSalud } from './infrastructure/SagabSalud.js';
import { SagabSoapGateway } from './infrastructure/soap/SagabSoapGateway.js';
import { SesionEnvio } from './interface/http/SesionEnvio.js';
import { crearServidor } from './interface/http/servidor.js';

// Raíz de composición: único lugar que conoce las implementaciones concretas.
const config = leerConfig();
const sesion = new SesionEnvio(({ usuario, clave, observador }) => {
  const auth = new SagabAuth(config.urlSagab, usuario, clave);
  const gateway = new SagabSoapGateway({ urlBase: config.urlSagab, auth });
  return new EnvioMasivo({ fuente: new GeneradorEstudiantes(), gateway, observador });
});
const servidor = crearServidor({ sesion, salud: new SagabSalud(config.urlSagab), config });

servidor.listen(config.puerto, '127.0.0.1', () => {
  console.log(`Conector externo SAGAB en http://localhost:${config.puerto}  →  ${config.urlSagab}`);
});
