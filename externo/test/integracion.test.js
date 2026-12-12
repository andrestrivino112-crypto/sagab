import { test } from 'node:test';
import assert from 'node:assert/strict';
import { Integracion } from '../src/application/Integracion.js';
import { OPERACIONES } from '../src/domain/contrato.js';
import { completarCedula } from '../src/domain/cedula.js';
import { validarRegistro } from '../src/domain/reglas.js';
import { SagabSoapGateway } from '../src/infrastructure/soap/SagabSoapGateway.js';
import {
  construirConsulta, construirSobre, leerConsulta, leerRegistro, ocultarSecretos,
} from '../src/infrastructure/soap/SobreSoap.js';

const sobres = {
  consulta: construirConsulta,
  registro: (e) => construirSobre(OPERACIONES.matriculas, [e]),
  leerConsulta, leerRegistro, ocultarSecretos,
};
const conRespuesta = (status, texto) => new Integracion({
  sobres,
  crearGateway: () => new SagabSoapGateway({
    urlBase: 'http://sagab', auth: { token: async () => 'jwt', invalidar() {} },
    http: async () => ({ status, text: async () => texto }),
  }),
});

test('consultar devuelve los datos reales que responde el servicio', async () => {
  const r = await conRespuesta(200, '<s:Envelope><s:Body><ns2:consultarMatriculaResponse><ns2:codigo>EST-100001</ns2:codigo>'
    + '<ns2:nombres>Ana &amp; Luz</ns2:nombres><ns2:activo>true</ns2:activo><ns2:origen>SOAP_EXTERNO</ns2:origen>'
    + '</ns2:consultarMatriculaResponse></s:Body></s:Envelope>').consultar({ usuario: 'u', clave: 'c', codigo: 'EST-100001' });
  assert.ok(r.ok);
  assert.equal(r.datos.nombres, 'Ana & Luz');
  assert.equal(r.datos.origen, 'SOAP_EXTERNO');
  assert.match(r.peticion, /<m:codigo>EST-100001<\/m:codigo>/);
});

test('un SOAP Fault se entrega como falla, sin lanzar excepción', async () => {
  const r = await conRespuesta(500, '<S:Envelope><S:Body><S:Fault><faultcode>S:Client</faultcode>'
    + '<faultstring xml:lang="en">No existe un estudiante con ese código</faultstring></S:Fault></S:Body></S:Envelope>')
    .consultar({ usuario: 'u', clave: 'c', codigo: 'EST-999999' });
  assert.equal(r.ok, false);
  assert.equal(r.status, 500);
  assert.match(r.falla, /No existe/);
});

test('registrar no muestra el enlace de activación', async () => {
  const r = await conRespuesta(200, '<ns2:importarMatriculasResponse><ns2:total>1</ns2:total><ns2:matricula>'
    + '<ns2:codigo>EST-100002</ns2:codigo><ns2:enlaceActivacion>https://sagab/activar?t=secreto</ns2:enlaceActivacion>'
    + '</ns2:matricula></ns2:importarMatriculasResponse>')
    .registrar({ usuario: 'u', clave: 'c', estudiante: { estudianteNombres: '<x>', documento: ['foto'] } });
  assert.equal(r.datos.codigo, 'EST-100002');
  assert.doesNotMatch(r.respuesta, /secreto/);
  assert.match(r.peticion, /&lt;x&gt;/);
});

test('las reglas del formulario coinciden con las de SAGAB', () => {
  const valido = {
    estudianteNombres: 'Aspirante Demo', estudianteApellidos: 'Ficticio Prueba',
    estudianteCedula: completarCedula('170000001'), fechaNacimiento: `${new Date().getFullYear() - 15}-03-15`,
    genero: 'F', nivel: '1° BGU', seccion: 'A', anioLectivo: '2025-2026', direccion: 'Calle 1',
    representanteNombres: 'Representante Demo', representanteApellidos: 'Ficticio Prueba',
    representanteCedula: completarCedula('090000002'), parentesco: 'Madre',
    representanteEmail: 'a@example.com', representanteTelefono: '0990000000',
    contactoEmergencia: 'Contacto 0990000000',
  };
  assert.deepEqual(validarRegistro(valido), {});
  const errores = validarRegistro({ ...valido, estudianteCedula: '123', representanteEmail: 'mal', fechaNacimiento: '1990-01-01' });
  assert.deepEqual(Object.keys(errores), ['estudianteCedula', 'fechaNacimiento', 'representanteEmail']);
});
