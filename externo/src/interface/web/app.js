const $ = (id) => document.getElementById(id);
const numero = new Intl.NumberFormat('es-EC');
let estadoActual = null;
let temporizador = null;

const ETIQUETAS = { inactivo: 'Inactivo', ejecutando: 'Enviando', finalizado: 'Finalizado', cancelado: 'Cancelado', error: 'Detenido con errores' };
const CLASES = { inactivo: 'espera', ejecutando: 'activo', finalizado: 'ok', cancelado: 'espera', error: 'error' };

const duracion = (ms) => {
  if (ms == null) return '—';
  const s = Math.max(0, Math.round(ms / 1000));
  return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`;
};

async function api(ruta, opciones) {
  const respuesta = await fetch(ruta, opciones);
  const cuerpo = await respuesta.json().catch(() => ({}));
  if (!respuesta.ok) throw new Error(cuerpo.mensaje ?? `Error HTTP ${respuesta.status}`);
  return cuerpo;
}

function mostrarAviso(texto) {
  $('aviso').hidden = !texto;
  $('aviso').textContent = texto ?? '';
}

function dibujarSerie(serie) {
  const svg = $('serie');
  svg.replaceChildren();
  if (serie.length < 2) return;
  const maxT = serie[serie.length - 1].t || 1;
  const maxV = Math.max(...serie.map((p) => p.v), 1);
  const puntos = serie.map((p) => `${(p.t / maxT) * 600},${115 - (p.v / maxV) * 105}`).join(' ');
  const ns = 'http://www.w3.org/2000/svg';
  const area = document.createElementNS(ns, 'polygon');
  area.setAttribute('points', `0,120 ${puntos} 600,120`);
  area.setAttribute('fill', '#2e75b633');
  const linea = document.createElementNS(ns, 'polyline');
  linea.setAttribute('points', puntos);
  linea.setAttribute('fill', 'none');
  linea.setAttribute('stroke', '#1f4e79');
  linea.setAttribute('stroke-width', '2.5');
  linea.setAttribute('vector-effect', 'non-scaling-stroke');
  svg.append(area, linea);
}

function celda(fila, texto, clase) {
  const td = document.createElement('td');
  td.textContent = texto;
  if (clase) td.className = clase;
  fila.append(td);
}

function dibujarLotes(lotes) {
  const cuerpo = $('lotes');
  cuerpo.replaceChildren();
  if (!lotes.length) {
    const fila = cuerpo.insertRow();
    const td = fila.insertCell();
    td.colSpan = 7; td.className = 'vacio'; td.textContent = 'Aún no se ha enviado ningún lote.';
    return;
  }
  for (const l of lotes) {
    const fila = cuerpo.insertRow();
    celda(fila, `#${l.numero}`);
    celda(fila, numero.format(l.desde));
    celda(fila, numero.format(l.cantidad));
    celda(fila, (l.bytes / 1_048_576).toFixed(1));
    celda(fila, `${(l.ms / 1000).toFixed(1)} s`);
    celda(fila, String(l.intentos));
    celda(fila, l.ok ? 'Aceptado' : (l.error ?? 'Rechazado'), l.ok ? 'res-ok' : 'res-error');
  }
}

function pintarTiempo() {
  if (estadoActual?.estado === 'ejecutando') $('m-tiempo').textContent = duracion(Date.now() - estadoActual.inicioEpoch);
}

function pintar(e) {
  estadoActual = e;
  const p = e.progreso;
  const total = e.plan?.total ?? 0;
  const pct = total ? Math.min(100, Math.floor(((p?.enviados ?? 0) / total) * 100)) : 0;
  $('estado').textContent = ETIQUETAS[e.estado];
  $('estado').className = `pildora pildora--${CLASES[e.estado]}`;
  $('relleno').style.width = `${pct}%`;
  $('porcentaje').textContent = `${pct} %`;
  $('barra').setAttribute('aria-valuenow', String(pct));
  $('m-enviados').textContent = `${numero.format(p?.enviados ?? 0)}${total ? ` / ${numero.format(total)}` : ''}`;
  $('m-aceptados').textContent = numero.format(p?.aceptados ?? 0);
  $('m-velocidad').firstChild.textContent = `${numero.format(e.velocidad)} `;
  $('m-tiempo').textContent = duracion(p?.transcurridoMs ?? 0);
  $('m-eta').textContent = e.estado === 'ejecutando' ? duracion(e.etaMs) : '—';
  $('m-lotes').textContent = `${p?.lotesOk ?? 0} / ${p?.lotesFallidos ?? 0}`;
  dibujarSerie(e.serie);
  dibujarLotes(e.ultimosLotes);
  const activo = e.estado === 'ejecutando';
  $('iniciar').disabled = activo;
  $('cancelar').disabled = !activo;
  if (e.error) mostrarAviso(e.error);
  if (e.estado === 'finalizado') $('anuncio').textContent = `Envío finalizado: ${numero.format(p.aceptados)} estudiantes aceptados.`;
  clearInterval(temporizador);
  if (activo) temporizador = setInterval(pintarTiempo, 1000);
}

async function pintarSalud() {
  const { disponible, detalle } = await api('/api/salud');
  $('salud').textContent = disponible ? 'SAGAB disponible' : `SAGAB no responde · ${detalle}`;
  $('salud').className = `pildora pildora--${disponible ? 'ok' : 'error'}`;
}

$('formulario').addEventListener('submit', async (evento) => {
  evento.preventDefault();
  mostrarAviso(null);
  try {
    await api('/api/envio', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        operacion: $('operacion').value, usuario: $('usuario').value, clave: $('clave').value,
        total: $('total').value, tamanoLote: $('tamanoLote').value,
        concurrencia: $('concurrencia').value, inicio: $('inicio').value,
      }),
    });
    $('clave').value = '';
    $('inicio').value = Number($('inicio').value) + Number($('total').value);
  } catch (error) {
    mostrarAviso(error.message);
  }
});

$('cancelar').addEventListener('click', () => api('/api/envio/cancelar', { method: 'POST' }).catch((e) => mostrarAviso(e.message)));

$('operacion').addEventListener('change', () => {
  const op = operaciones.find((o) => o.id === $('operacion').value);
  $('ayuda-operacion').textContent = op.detalle;
  $('tamanoLote').max = op.maxLote;
  $('tamanoLote').value = Math.min(Number($('tamanoLote').value), op.maxLote);
});

let operaciones = [];
const config = await api('/api/config');
operaciones = config.operaciones;
$('url').value = config.urlSagab;
$('inicio').value = config.inicioSugerido;
for (const op of operaciones) $('operacion').add(new Option(`${op.etiqueta} (hasta ${numero.format(op.maxLote)} por lote)`, op.id));
$('operacion').dispatchEvent(new Event('change'));
pintarSalud().catch(() => {});
setInterval(() => pintarSalud().catch(() => {}), 15_000);
new EventSource('/api/envio/eventos').onmessage = (m) => pintar(JSON.parse(m.data));
