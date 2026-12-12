import { spawn } from "node:child_process";
import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from "node:fs";
import os from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";

const dir = path.dirname(fileURLToPath(import.meta.url));
const destino = path.join(dir, "assets", "presentacion-comercial");
const origen = (process.env.SAGAB_CAPTURE_URL || "http://127.0.0.1:8088").replace(/\/$/, "");
const chromium = process.env.SAGAB_CHROMIUM_BIN?.trim() || "chromium";

mkdirSync(destino, { recursive: true });

const perfil = mkdtempSync(path.join(os.tmpdir(), "sagab-captura-"));
const argumentosChromium = [
  "--headless=new",
  "--disable-background-networking",
  "--disable-component-update",
  "--disable-default-apps",
  "--disable-dev-shm-usage",
  "--disable-gpu",
  "--disable-sync",
  "--metrics-recording-only",
  "--no-first-run",
  "--remote-debugging-address=127.0.0.1",
  "--remote-debugging-port=0",
  `--user-data-dir=${perfil}`,
  "about:blank",
];
if (process.env.SAGAB_CHROMIUM_NO_SANDBOX === "1") argumentosChromium.splice(1, 0, "--no-sandbox");
const navegador = spawn(chromium, argumentosChromium, { stdio: ["ignore", "ignore", "pipe"] });

const demora = (ms) => new Promise(resolve => setTimeout(resolve, ms));

function endpointDepuracion() {
  return new Promise((resolve, reject) => {
    let salida = "";
    const timeout = setTimeout(() => reject(new Error("Chromium no abrió el puerto de depuración.")), 12_000);
    navegador.once("error", reject);
    navegador.stderr.on("data", bloque => {
      salida += bloque.toString();
      const match = salida.match(/DevTools listening on (ws:\/\/[^\s]+)/);
      if (match) {
        clearTimeout(timeout);
        resolve(match[1]);
      }
    });
  });
}

class Cdp {
  constructor(url) {
    this.socket = new WebSocket(url);
    this.siguienteId = 1;
    this.pendientes = new Map();
    this.manejadores = new Set();
    this.socket.onmessage = evento => {
      const mensaje = JSON.parse(evento.data);
      if (!mensaje.id) {
        for (const manejar of this.manejadores) manejar(mensaje);
        return;
      }
      const pendiente = this.pendientes.get(mensaje.id);
      if (!pendiente) return;
      this.pendientes.delete(mensaje.id);
      if (mensaje.error) pendiente.reject(new Error(mensaje.error.message));
      else pendiente.resolve(mensaje.result ?? {});
    };
  }

  esperarConexion() {
    if (this.socket.readyState === WebSocket.OPEN) return Promise.resolve();
    return new Promise((resolve, reject) => {
      this.socket.onopen = resolve;
      this.socket.onerror = () => reject(new Error("No se pudo conectar con Chromium."));
    });
  }

  enviar(method, params = {}, sessionId) {
    const id = this.siguienteId++;
    return new Promise((resolve, reject) => {
      this.pendientes.set(id, { resolve, reject });
      this.socket.send(JSON.stringify({ id, method, params, ...(sessionId ? { sessionId } : {}) }));
    });
  }

  alEvento(manejar) {
    this.manejadores.add(manejar);
    return () => this.manejadores.delete(manejar);
  }

  cerrar() {
    this.socket.close();
  }
}

function respuestaDemo(url) {
  const ruta = new URL(url).pathname;
  if (ruta === "/api/auth/me") {
    return { nombre: "Equipo demostración", roles: ["ADMIN"], debeCambiarClave: false };
  }
  if (ruta === "/api/dashboard/administrativo") {
    return {
      anioLectivoActivo: "2026–2027",
      estudiantesMatriculados: 486,
      matriculasRecientes: [],
      pagosPendientesRevision: 7,
      estudiantesConValoresPendientes: 32,
      proximosEventos: [],
      mensajesNoLeidos: 0,
      mensajesRecientes: [],
    };
  }
  if (ruta === "/api/v1/paralelos") {
    return [
      { id: 1, nivel: "1° BGU", seccion: "A", anioLectivo: "2026–2027", etiqueta: "1° BGU · A · 2026–2027" },
      { id: 2, nivel: "2° BGU", seccion: "A", anioLectivo: "2026–2027", etiqueta: "2° BGU · A · 2026–2027" },
      { id: 3, nivel: "3° BGU", seccion: "B", anioLectivo: "2026–2027", etiqueta: "3° BGU · B · 2026–2027" },
    ];
  }
  if (ruta === "/api/mensajes/mias" || ruta === "/api/notificaciones/mias") return [];
  return [];
}

async function habilitarDatosDemo(cdp, sessionId) {
  cdp.alEvento(mensaje => {
    if (mensaje.method !== "Fetch.requestPaused") return;
    const { requestId, request } = mensaje.params;
    const body = Buffer.from(JSON.stringify(respuestaDemo(request.url))).toString("base64");
    void cdp.enviar("Fetch.fulfillRequest", {
      requestId,
      responseCode: 200,
      responseHeaders: [
        { name: "Content-Type", value: "application/json; charset=utf-8" },
        { name: "Cache-Control", value: "no-store" },
      ],
      body,
    }, sessionId).catch(error => {
      console.error(`No se pudo responder la petición ficticia: ${error.message}`);
    });
  });
  await cdp.enviar("Fetch.enable", {
    patterns: [{ urlPattern: "*/api/*", requestStage: "Request" }],
  }, sessionId);
}

async function esperarTexto(cdp, sessionId, texto, timeoutMs = 15_000) {
  const inicio = Date.now();
  while (Date.now() - inicio < timeoutMs) {
    const { result } = await cdp.enviar("Runtime.evaluate", {
      expression: `document.body?.innerText.includes(${JSON.stringify(texto)}) === true`,
      returnByValue: true,
    }, sessionId);
    if (result?.value === true) return;
    await demora(250);
  }
  const { result } = await cdp.enviar("Runtime.evaluate", {
    expression: "document.body?.innerText.slice(0, 500) || ''",
    returnByValue: true,
  }, sessionId);
  throw new Error(`La pantalla no terminó de cargar: ${texto}. Vista actual: ${result?.value || "(vacía)"}`);
}

async function navegar(cdp, sessionId, ruta, textoEsperado) {
  const url = ruta === "/"
    ? `${origen}/`
    : `${origen}/?captura=${encodeURIComponent(ruta)}#${ruta}`;
  await cdp.enviar("Page.navigate", { url }, sessionId);
  await esperarTexto(cdp, sessionId, textoEsperado);
  await demora(700);
}

async function capturar(cdp, sessionId, nombre, clip) {
  const { data } = await cdp.enviar("Page.captureScreenshot", {
    format: "png",
    fromSurface: true,
    captureBeyondViewport: false,
    ...(clip ? { clip: { ...clip, scale: 1 } } : {}),
  }, sessionId);
  writeFileSync(path.join(destino, nombre), Buffer.from(data, "base64"));
}

let cdp;
try {
  cdp = new Cdp(await endpointDepuracion());
  await cdp.esperarConexion();
  const { targetId } = await cdp.enviar("Target.createTarget", { url: "about:blank" });
  const { sessionId } = await cdp.enviar("Target.attachToTarget", { targetId, flatten: true });
  await cdp.enviar("Page.enable", {}, sessionId);
  await cdp.enviar("Runtime.enable", {}, sessionId);
  await cdp.enviar("Emulation.setDeviceMetricsOverride", {
    width: 1440,
    height: 1000,
    deviceScaleFactor: 1,
    mobile: false,
    screenWidth: 1440,
    screenHeight: 1000,
  }, sessionId);

  // Toda llamada /api queda respondida dentro de Chromium con información ficticia.
  // Así las capturas usan la interfaz real sin autenticar ni consultar la base activa.
  await habilitarDatosDemo(cdp, sessionId);

  await navegar(cdp, sessionId, "/", "Iniciar sesión");
  await capturar(cdp, sessionId, "inicio-sesion.png");
  await cdp.enviar("Runtime.evaluate", {
    expression: `sessionStorage.setItem("sagab_token", "captura-local-demostrativa")`,
  }, sessionId);

  // Se recorta el menú lateral y cualquier lista inferior para conservar únicamente
  // indicadores institucionales, sin nombres, correos ni otros datos personales.
  await navegar(cdp, sessionId, "/dashboard", "INDICADORES ADMINISTRATIVOS");
  await capturar(cdp, sessionId, "dashboard-secretaria.png", {
    x: 232, y: 0, width: 1208, height: 360,
  });

  // El formulario vacío muestra el flujo real sin exponer matrículas registradas.
  await navegar(cdp, sessionId, "/matricula", "Datos del estudiante");
  await capturar(cdp, sessionId, "matricula-estudiante.png", {
    x: 232, y: 0, width: 1208, height: 900,
  });

  console.log(`Capturas comerciales generadas en ${destino}`);
} finally {
  cdp?.cerrar();
  navegador.kill("SIGTERM");
  rmSync(perfil, { recursive: true, force: true });
}
