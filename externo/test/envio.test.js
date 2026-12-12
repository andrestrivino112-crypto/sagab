import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { EnvioMasivo } from '../src/application/EnvioMasivo.js';
import { GeneradorEstudiantes } from '../src/domain/GeneradorEstudiantes.js';
import { crearPlan } from '../src/domain/PlanEnvio.js';
import { ErrorNegocio, ErrorTransitorio } from '../src/domain/errores.js';
import { SagabAuth } from '../src/infrastructure/auth/SagabAuth.js';
import { SagabSoapGateway } from '../src/infrastructure/soap/SagabSoapGateway.js';

const plan = (extra = {}) => crearPlan({ operacion: 'masiva', total: 1000, tamanoLote: 100, concurrencia: 3, inicio: 3_000_000, ...extra });
const observador = () => { const eventos = []; return { eventos, publicar: (e) => eventos.push(e) }; };

test('envía todo el plan en lotes y respeta la concurrencia', async () => {
  let activos = 0, pico = 0;
  const gateway = { async enviarLote(_op, est) {
    pico = Math.max(pico, ++activos);
    await new Promise((r) => setTimeout(r, 5));
    activos--;
    return { aceptados: est.length, bytes: 1 };
  } };
  const obs = observador();
  const r = await new EnvioMasivo({ fuente: new GeneradorEstudiantes(), gateway, observador: obs }).ejecutar(plan());
  assert.equal(r.aceptados, 1000);
  assert.equal(r.lotesOk, 10);
  assert.ok(pico <= 3 && pico > 1, `pico ${pico}`);
  assert.equal(obs.eventos.at(-1).tipo, 'fin');
});

test('reintenta fallos transitorios pero no los de negocio', async () => {
  const intentos = new Map();
  const gateway = { async enviarLote(_op, est) {
    const clave = est[0].estudianteCedula;
    const n = (intentos.get(clave) ?? 0) + 1;
    intentos.set(clave, n);
    if (est[0].direccion.endsWith(' 3000000') && n < 3) throw new ErrorTransitorio('red');
    if (est[0].direccion.endsWith(' 3000100')) throw new ErrorNegocio('cédula ya registrada');
    return { aceptados: est.length, bytes: 1 };
  } };
  const e = new EnvioMasivo({ fuente: new GeneradorEstudiantes(), gateway, observador: observador(), pausa: async () => {}, maxLotesFallidos: 99 });
  const r = await e.ejecutar(plan({ total: 300, concurrencia: 1 }));
  assert.equal(r.lotesOk, 2);
  assert.equal(r.lotesFallidos, 1);
  assert.equal(r.aceptados, 200);
});

test('se detiene tras demasiados lotes fallidos y puede cancelarse', async () => {
  const gateway = { enviarLote: async () => { throw new ErrorNegocio('rechazado'); } };
  const r = await new EnvioMasivo({ fuente: new GeneradorEstudiantes(), gateway, observador: observador() })
    .ejecutar(plan({ concurrencia: 1 }));
  assert.equal(r.lotesFallidos, 3);
  assert.ok(r.detenidoPorErrores);

  const control = new AbortController();
  const lento = { enviarLote: async (_o, est) => { control.abort(); return { aceptados: est.length, bytes: 1 }; } };
  const c = await new EnvioMasivo({ fuente: new GeneradorEstudiantes(), gateway: lento, observador: observador() })
    .ejecutar(plan({ concurrencia: 1 }), control.signal);
  assert.ok(c.cancelado);
  assert.equal(c.lotesOk, 1);
});

/** SAGAB simulado: login, WSDL y /api/soap que cuenta <m:estudiante>. */
function sagabSimulado() {
  const estado = { mensajes: 0, estudiantes: 0, logins: 0, tokenValido: 'jwt-1', rechazarUnaVez: false };
  const servidor = createServer(async (req, res) => {
    let cuerpo = '';
    for await (const parte of req) cuerpo += parte;
    if (req.url === '/api/auth/login') {
      estado.logins++;
      const { usuario, password } = JSON.parse(cuerpo);
      if (password !== 'buena') { res.writeHead(401).end('{}'); return; }
      res.setHeader('Content-Type', 'application/json');
      res.end(JSON.stringify({ accessToken: estado.tokenValido, usuario }));
      return;
    }
    if (estado.rechazarUnaVez) { estado.rechazarUnaVez = false; res.writeHead(401).end(); return; }
    if (req.headers.authorization !== `Bearer ${estado.tokenValido}`) { res.writeHead(401).end(); return; }
    const n = (cuerpo.match(/<m:estudiante>/g) ?? []).length;
    estado.mensajes++; estado.estudiantes += n;
    res.setHeader('Content-Type', 'text/xml');
    res.end(`<env:Envelope xmlns:env="http://schemas.xmlsoap.org/soap/envelope/"><env:Body><ns:cargarMatriculasMasivasResponse xmlns:ns="x"><ns:total>${n}</ns:total><ns:milisegundos>1</ns:milisegundos></ns:cargarMatriculasMasivasResponse></env:Body></env:Envelope>`);
  });
  return new Promise((ok) => servidor.listen(0, '127.0.0.1', () => ok({ estado, servidor, url: `http://127.0.0.1:${servidor.address().port}` })));
}

test('integración: 20 000 estudiantes por SOAP contra un SAGAB simulado, renovando un JWT vencido', async () => {
  const { estado, servidor, url } = await sagabSimulado();
  try {
    const auth = new SagabAuth(url, 'admin', 'buena');
    const gateway = new SagabSoapGateway({ urlBase: url, auth });
    estado.rechazarUnaVez = true; // el primer POST recibe 401 → debe volver a iniciar sesión
    const r = await new EnvioMasivo({ fuente: new GeneradorEstudiantes(), gateway, observador: observador() })
      .ejecutar(plan({ total: 20_000, tamanoLote: 2500, concurrencia: 2 }));
    assert.equal(r.aceptados, 20_000);
    assert.equal(estado.estudiantes, 20_000);
    assert.equal(estado.mensajes, 8);
    assert.equal(estado.logins, 2);
  } finally { servidor.close(); }
});

test('credenciales inválidas se rechazan sin reintentos', async () => {
  const { servidor, url } = await sagabSimulado();
  try {
    const gateway = new SagabSoapGateway({ urlBase: url, auth: new SagabAuth(url, 'admin', 'mala') });
    const r = await new EnvioMasivo({ fuente: new GeneradorEstudiantes(), gateway, observador: observador() })
      .ejecutar(plan({ total: 100, tamanoLote: 100 }));
    assert.equal(r.lotesFallidos, 1);
    assert.equal(r.aceptados, 0);
  } finally { servidor.close(); }
});
