import { createServer } from 'node:http';
import { readFile } from 'node:fs/promises';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { CAMPOS_ESTUDIANTE, LIMITE_RANGO_CEDULAS, MAX_TOTAL, OPERACIONES } from '../../domain/contrato.js';
import { ErrorAutenticacion, ErrorTransitorio } from '../../domain/errores.js';
import { crearPlan } from '../../domain/PlanEnvio.js';

const WEB = join(dirname(fileURLToPath(import.meta.url)), '..', 'web');
const ESTATICOS = {
  '/': ['index.html', 'text/html; charset=utf-8'],
  '/app.css': ['app.css', 'text/css; charset=utf-8'],
  '/app.js': ['app.js', 'text/javascript; charset=utf-8'],
  '/favicon.svg': ['favicon.svg', 'image/svg+xml'],
  // Reglas de validación compartidas con el navegador.
  '/reglas.js': ['../../domain/reglas.js', 'text/javascript; charset=utf-8'],
  '/cedula.js': ['../../domain/cedula.js', 'text/javascript; charset=utf-8'],
};
const DOCUMENTOS = ['cedula_est', 'partida', 'foto', 'conducta'];
const texto = (v) => (typeof v === 'string' ? v.trim().slice(0, 250) : '');
const conCredenciales = (c) => typeof c.usuario === 'string' && c.usuario && typeof c.clave === 'string' && c.clave;

/** Solo pasan los campos del contrato SOAP; los documentos entregados se marcan como recibidos. */
const comoEstudiante = (datos = {}) => Object.fromEntries(CAMPOS_ESTUDIANTE.map((campo) =>
  [campo, campo === 'documento' ? DOCUMENTOS : texto(datos[campo])]));
const SEGURIDAD = {
  'X-Content-Type-Options': 'nosniff',
  'Referrer-Policy': 'no-referrer',
  'Content-Security-Policy': "default-src 'self'; img-src 'self' data:; frame-ancestors 'none'",
};

const json = (res, status, cuerpo) => {
  res.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'no-store', ...SEGURIDAD });
  res.end(JSON.stringify(cuerpo));
};

async function leerJson(req) {
  let texto = '';
  for await (const parte of req) {
    texto += parte;
    if (texto.length > 4096) throw new RangeError('Solicitud demasiado grande.');
  }
  try { return JSON.parse(texto || '{}'); } catch { throw new RangeError('JSON inválido.'); }
}

/** Solo atiende peticiones cuyo Host sea local (mitiga DNS rebinding) y POST con JSON. */
const hostLocal = (req) => /^(localhost|127\.0\.0\.1|\[::1\])(:\d+)?$/.test(req.headers.host ?? '');

export function crearServidor({ sesion, integracion, salud, config }) {
  return createServer(async (req, res) => {
    try {
      if (!hostLocal(req)) return json(res, 403, { mensaje: 'Host no permitido.' });
      const { pathname } = new URL(req.url, 'http://local');

      if (req.method === 'GET' && ESTATICOS[pathname]) {
        const [archivo, tipo] = ESTATICOS[pathname];
        res.writeHead(200, { 'Content-Type': tipo, 'Cache-Control': 'no-cache', ...SEGURIDAD });
        return res.end(await readFile(join(WEB, archivo)));
      }
      if (req.method === 'GET' && pathname === '/api/config') {
        return json(res, 200, {
          urlSagab: config.urlSagab, inicioSugerido: config.inicioSugerido,
          limites: { maxTotal: MAX_TOTAL, rangoCedulas: LIMITE_RANGO_CEDULAS },
          operaciones: Object.values(OPERACIONES).map(({ id, etiqueta, maxLote, detalle }) => ({ id, etiqueta, maxLote, detalle })),
        });
      }
      if (req.method === 'GET' && pathname === '/api/salud') return json(res, 200, await salud.comprobar());
      if (req.method === 'GET' && pathname === '/api/envio') return json(res, 200, sesion.instantanea());
      if (req.method === 'GET' && pathname === '/api/envio/eventos') {
        res.writeHead(200, { 'Content-Type': 'text/event-stream', 'Cache-Control': 'no-store', Connection: 'keep-alive', ...SEGURIDAD });
        const baja = sesion.suscribir((s) => res.write(`data: ${JSON.stringify(s)}\n\n`));
        const latido = setInterval(() => res.write(': latido\n\n'), 15_000);
        return req.on('close', () => { baja(); clearInterval(latido); });
      }
      if (req.method === 'POST' && pathname === '/api/envio') {
        if (!req.headers['content-type']?.startsWith('application/json')) return json(res, 415, { mensaje: 'Use application/json.' });
        const cuerpo = await leerJson(req);
        if (typeof cuerpo.usuario !== 'string' || !cuerpo.usuario || typeof cuerpo.clave !== 'string' || !cuerpo.clave) {
          return json(res, 400, { mensaje: 'Indique usuario y clave de un administrador de SAGAB.' });
        }
        if (sesion.activa) return json(res, 409, { mensaje: 'Ya hay un envío en curso.' });
        const plan = crearPlan(cuerpo);
        sesion.iniciar({ usuario: cuerpo.usuario, clave: cuerpo.clave, plan });
        return json(res, 202, { mensaje: 'Envío iniciado.' });
      }
      if (req.method === 'POST' && (pathname === '/api/consulta' || pathname === '/api/registro')) {
        if (!req.headers['content-type']?.startsWith('application/json')) return json(res, 415, { mensaje: 'Use application/json.' });
        const cuerpo = await leerJson(req);
        if (!conCredenciales(cuerpo)) return json(res, 400, { mensaje: 'Indique usuario y clave de un administrador de SAGAB.' });
        const { usuario, clave } = cuerpo;
        const resultado = pathname === '/api/consulta'
          ? await integracion.consultar({ usuario, clave, codigo: texto(cuerpo.codigo) })
          : await integracion.registrar({ usuario, clave, estudiante: comoEstudiante(cuerpo.estudiante) });
        return json(res, 200, resultado);
      }
      if (req.method === 'POST' && pathname === '/api/envio/cancelar') {
        sesion.cancelar();
        return json(res, 202, { mensaje: 'Cancelación solicitada.' });
      }
      return json(res, 404, { mensaje: 'No encontrado.' });
    } catch (error) {
      if (error instanceof RangeError) return json(res, 400, { mensaje: error.message });
      if (error instanceof ErrorAutenticacion) return json(res, 401, { mensaje: error.message });
      if (error instanceof ErrorTransitorio) return json(res, 502, { mensaje: error.message });
      console.error('Error interno:', error.name);
      return json(res, 500, { mensaje: 'Error interno.' });
    }
  });
}
