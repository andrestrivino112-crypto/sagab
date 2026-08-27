import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { renderPdf } from "./renderizar-pdf.mjs";

const dir = path.dirname(fileURLToPath(import.meta.url));
const assets = path.join(dir, "assets", "presentacion-comercial");
const requeridas = ["inicio-sesion.png", "dashboard-secretaria.png", "matricula-estudiante.png"];

for (const archivo of requeridas) {
  if (!fs.existsSync(path.join(assets, archivo))) {
    throw new Error(`Falta la captura ${archivo}. Ejecute primero capturar-presentacion-comercial.mjs.`);
  }
}

const icono = (contenido) => `
  <svg viewBox="0 0 24 24" aria-hidden="true" focusable="false">
    ${contenido}
  </svg>`;

const iconos = {
  matricula: icono('<path d="M8 4h8M9 2h6v4H9zM6 4H4v18h16V4h-2M8 11h8M8 15h8M8 19h5"/>'),
  personal: icono('<circle cx="8" cy="8" r="3"/><path d="M2.5 19c.5-4 2.4-6 5.5-6s5 2 5.5 6M16 7h6M19 4v6M16 14h6M16 18h4"/>'),
  academico: icono('<path d="M3 6.5 12 3l9 3.5-9 3.5zM6 8v5c3 2 9 2 12 0V8M21 7v7"/>'),
  asistencia: icono('<path d="M5 4h14v17H5zM8 2v4M16 2v4M5 9h14M8 14l2 2 5-5"/>'),
  familia: icono('<path d="M4 10 12 3l8 7v10H4zM9 20v-6h6v6M7 10h10"/>'),
  finanzas: icono('<circle cx="12" cy="12" r="9"/><path d="M15.5 8.5c-.7-.6-1.8-1-3.1-1-1.8 0-3 .9-3 2.2 0 3.1 6.1 1.4 6.1 4.5 0 1.4-1.3 2.3-3.3 2.3-1.4 0-2.8-.5-3.7-1.2M12 5.5v13"/>'),
  comunicacion: icono('<path d="M4 5h16v11H9l-5 4zM8 9h8M8 12h5"/>'),
  seguridad: icono('<path d="M12 2 20 5v6c0 5.2-3.2 8.8-8 11-4.8-2.2-8-5.8-8-11V5zM8.5 12l2.2 2.2 4.8-5"/>'),
  llave: icono('<circle cx="8" cy="12" r="4"/><path d="M12 12h9M18 12v3M15 12v2"/>'),
  archivo: icono('<path d="M5 2h9l5 5v15H5zM14 2v6h5M8 13h8M8 17h6"/>'),
  registro: icono('<path d="M4 4h16v16H4zM8 8h8M8 12h8M8 16h5"/><circle cx="18" cy="18" r="4"/>'),
  nube: icono('<path d="M7 19h11a4 4 0 0 0 .5-8 7 7 0 0 0-13.4-1.8A5 5 0 0 0 7 19zM12 10v6M9.5 13.5 12 16l2.5-2.5"/>'),
};

const modulo = (icon, titulo, texto) => `
  <article class="module-card">
    <div class="module-icon">${icon}</div>
    <div><h3>${titulo}</h3><p>${texto}</p></div>
  </article>`;

const html = `<!doctype html>
<html lang="es">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width,initial-scale=1">
  <title>SAGAB — Presentación comercial</title>
  <style>
    :root {
      --navy:#06172f; --navy-2:#082b57; --blue:#1267a5; --cyan:#10d7e7;
      --aqua:#7ff4eb; --lime:#a8ed65; --ice:#f6fdff; --ink:#10243b;
      --muted:#597087; --line:#cfe2ee; --white:#fff;
    }
    * { box-sizing:border-box; }
    html, body { margin:0; padding:0; background:#dfeaf1; }
    body { font-family:"Noto Sans","Liberation Sans",Arial,sans-serif; color:var(--ink); }
    @page { size:A4; margin:0; }
    .page {
      position:relative; width:210mm; height:297mm; overflow:hidden; break-after:page;
      page-break-after:always; background:var(--ice); isolation:isolate;
      -webkit-print-color-adjust:exact; print-color-adjust:exact;
    }
    .page:last-child { break-after:auto; page-break-after:auto; }
    .inner { position:relative; z-index:3; height:100%; padding:15mm 16mm 12mm; }
    h1,h2,h3,p { margin:0; }
    h1 { font-size:33pt; line-height:1.02; letter-spacing:-1.3px; }
    h2 { font-size:23pt; line-height:1.08; letter-spacing:-.7px; }
    p { line-height:1.48; }
    .brand {
      display:inline-flex; align-items:center; gap:2.5mm; color:var(--navy-2);
      font-size:8pt; font-weight:900; letter-spacing:.16em; text-transform:uppercase;
    }
    .brand-mark {
      display:grid; place-items:center; width:8mm; height:8mm; border-radius:2.5mm;
      color:white; font-size:7pt; letter-spacing:-.03em;
      background:linear-gradient(145deg,var(--blue),var(--navy-2));
      box-shadow:0 2mm 5mm rgba(8,43,87,.2), inset 0 .6mm .8mm rgba(255,255,255,.3);
    }
    .kicker { margin-top:12mm; color:var(--blue); font-size:8.2pt; font-weight:900; letter-spacing:.18em; text-transform:uppercase; }
    .page-num { position:absolute; right:16mm; bottom:8mm; z-index:5; color:#6b8194; font-size:7.5pt; font-weight:800; letter-spacing:.12em; }
    .fine { font-size:7.5pt; color:#6b8194; }
    .glass {
      border:1px solid rgba(255,255,255,.82); background:rgba(255,255,255,.78);
      box-shadow:0 5mm 15mm rgba(16,69,109,.12), inset 0 .6mm 1mm rgba(255,255,255,.85);
      backdrop-filter:blur(8px);
    }
    .orb { position:absolute; z-index:1; border-radius:50%; border:1px solid rgba(255,255,255,.7); }

    /* Página 1 */
    .cover { background:linear-gradient(148deg,#f9feff 0%,#e4f7ff 44%,#c8f6f1 100%); }
    .cover:before {
      content:""; position:absolute; inset:0; z-index:0;
      background:
        radial-gradient(circle at 83% 11%,rgba(255,255,255,.98) 0 4%,rgba(16,215,231,.23) 12%,transparent 25%),
        radial-gradient(circle at 16% 41%,rgba(126,190,255,.28),transparent 30%),
        linear-gradient(105deg,transparent 0 62%,rgba(255,255,255,.48) 62% 63%,transparent 63%);
    }
    .cover-wave { position:absolute; z-index:1; left:-8%; right:-8%; bottom:-22mm; height:96mm; border-radius:50% 50% 0 0 / 35% 35% 0 0; background:linear-gradient(175deg,rgba(87,181,235,.55),#1267a5 63%,#082b57); transform:rotate(-2deg); }
    .cover .orb.a { width:16mm; height:16mm; right:13mm; top:56mm; background:rgba(255,255,255,.24); }
    .cover .orb.b { width:8mm; height:8mm; left:12mm; top:98mm; background:rgba(168,237,101,.24); }
    .cover-title { max-width:164mm; margin-top:4mm; color:var(--navy); }
    .cover-title .gradient { color:var(--blue); }
    .cover-lead { max-width:159mm; margin-top:5mm; color:#405c72; font-size:11.6pt; line-height:1.55; }
    .value-row { display:flex; flex-wrap:wrap; gap:2.4mm; margin-top:6mm; }
    .value-pill { padding:2.2mm 3.4mm; border:1px solid rgba(18,103,165,.15); border-radius:99px; background:rgba(255,255,255,.72); color:#244b69; font-size:7.7pt; font-weight:800; box-shadow:0 1mm 3mm rgba(8,43,87,.07); }
    .headline-strip { display:flex; align-items:center; gap:3mm; margin-top:5mm; color:var(--navy-2); font-size:8pt; font-weight:800; }
    .headline-strip i { width:7mm; height:1.4mm; border-radius:99px; background:linear-gradient(90deg,var(--cyan),var(--lime)); }
    .console { position:absolute; left:16mm; right:16mm; bottom:19mm; height:110mm; z-index:4; padding:5mm 8mm 6mm; border-radius:12mm; background:linear-gradient(145deg,#06172f,#0b3567 62%,#1267a5); border:1px solid rgba(255,255,255,.32); box-shadow:0 9mm 24mm rgba(3,29,58,.3), inset 0 1mm 1.5mm rgba(255,255,255,.2); }
    .console:before { content:""; position:absolute; left:18mm; right:18mm; top:1.2mm; height:.6mm; border-radius:50%; background:linear-gradient(90deg,transparent,rgba(127,244,235,.8),transparent); }
    .console-top { height:7mm; display:flex; align-items:center; justify-content:space-between; padding:0 2mm; color:#b7d9ec; font-size:6.8pt; letter-spacing:.11em; text-transform:uppercase; }
    .console-lights { display:flex; gap:1.5mm; }
    .console-lights span { width:2mm; height:2mm; border-radius:50%; background:var(--cyan); box-shadow:0 0 2.5mm rgba(16,215,231,.8); }
    .console-lights span:last-child { background:var(--lime); box-shadow:0 0 2.5mm rgba(168,237,101,.8); }
    .screen { height:86mm; overflow:hidden; border:1.2mm solid #020b16; border-radius:5.5mm; background:#dff5ff; box-shadow:inset 0 0 0 .6mm rgba(255,255,255,.12); }
    .screen img { display:block; width:100%; height:100%; object-fit:cover; object-position:center top; }
    .screen-label { position:absolute; right:10mm; bottom:1.9mm; color:#a9cce1; font-size:6.5pt; }

    /* Página 2 */
    .modules-page { background:linear-gradient(180deg,#f9feff 0%,#f1fbff 72%,#e2f7f3 100%); }
    .top-ribbon { position:absolute; z-index:1; top:0; left:0; right:0; height:29mm; background:linear-gradient(110deg,var(--navy),#0c4274 72%,#0c6d8d); box-shadow:0 2mm 6mm rgba(6,23,47,.18); }
    .top-ribbon:after { content:""; position:absolute; right:-8mm; top:-18mm; width:82mm; height:55mm; border-radius:50%; border:1px solid rgba(127,244,235,.3); box-shadow:0 0 0 8mm rgba(255,255,255,.025),0 0 0 16mm rgba(255,255,255,.02); }
    .modules-page .inner { padding-top:10mm; }
    .modules-page .brand { color:#e9fbff; }
    .modules-page .brand-mark { background:rgba(255,255,255,.12); border:1px solid rgba(255,255,255,.22); }
    .section-intro { margin-top:14mm; display:flex; align-items:flex-end; justify-content:space-between; gap:8mm; }
    .section-intro h2 { color:var(--navy); max-width:112mm; }
    .section-intro p { max-width:56mm; color:var(--muted); font-size:8.4pt; }
    .roles { margin-top:4.3mm; display:flex; gap:1.8mm; flex-wrap:wrap; }
    .roles span { color:#29566f; background:#e2f4fb; border:1px solid #c4e2ef; border-radius:99px; padding:1.4mm 2.5mm; font-size:6.6pt; font-weight:800; }
    .module-grid { display:grid; grid-template-columns:1fr 1fr; gap:2.6mm; margin-top:5mm; }
    .module-card { min-height:23.2mm; display:grid; grid-template-columns:12mm 1fr; gap:3mm; align-items:start; padding:3.6mm; border:1px solid #d5e6ef; border-radius:4.2mm; background:rgba(255,255,255,.92); box-shadow:0 1.5mm 4.5mm rgba(8,43,87,.07); break-inside:avoid; }
    .module-card:nth-child(3n+1) .module-icon { background:linear-gradient(145deg,#d9f6ff,#c5edf9); color:#0d6ea4; }
    .module-card:nth-child(3n+2) .module-icon { background:linear-gradient(145deg,#dcfff5,#caf5e8); color:#087967; }
    .module-card:nth-child(3n) .module-icon { background:linear-gradient(145deg,#f0fbdc,#dff2bd); color:#4c7d19; }
    .module-icon { display:grid; place-items:center; width:11mm; height:11mm; border-radius:3mm; box-shadow:inset 0 .6mm .8mm rgba(255,255,255,.7); }
    .module-icon svg { width:6.2mm; height:6.2mm; fill:none; stroke:currentColor; stroke-width:1.7; stroke-linecap:round; stroke-linejoin:round; }
    .module-card h3 { margin:.3mm 0 1mm; color:var(--navy-2); font-size:9.2pt; }
    .module-card p { color:#5c7285; font-size:7.25pt; line-height:1.36; }
    .flow { margin-top:4mm; display:flex; align-items:center; justify-content:center; gap:2mm; color:#2c5972; font-size:7.1pt; font-weight:850; }
    .flow b { color:#0b7b91; font-size:9pt; }
    .dashboard-frame { position:absolute; z-index:4; left:16mm; right:16mm; bottom:25mm; height:58mm; padding:3.2mm; border-radius:7mm; background:linear-gradient(145deg,#06172f,#0a3768); box-shadow:0 6mm 15mm rgba(6,38,70,.22), inset 0 .7mm 1mm rgba(255,255,255,.22); }
    .dashboard-frame img { width:100%; height:100%; object-fit:cover; object-position:center top; border-radius:4.5mm; border:.7mm solid #020b16; }
    .dashboard-tag { position:absolute; z-index:5; left:23mm; bottom:21mm; padding:1.6mm 3mm; border-radius:99px; background:var(--lime); color:#244519; font-size:6.4pt; font-weight:900; box-shadow:0 1.5mm 4mm rgba(31,90,56,.15); }

    /* Página 3 */
    .trust-page { color:white; background:linear-gradient(150deg,#041329 0%,#082b57 55%,#0d6586 100%); }
    .trust-page:before { content:""; position:absolute; inset:0; z-index:0; background:radial-gradient(circle at 88% 8%,rgba(16,215,231,.38),transparent 25%),radial-gradient(circle at 4% 76%,rgba(168,237,101,.14),transparent 26%); }
    .trust-wave { position:absolute; z-index:1; left:-18mm; right:-18mm; bottom:-33mm; height:93mm; border-radius:50% 50% 0 0; background:linear-gradient(180deg,rgba(127,244,235,.22),rgba(7,41,78,.08)); border-top:1px solid rgba(127,244,235,.4); transform:rotate(2deg); }
    .trust-page .brand { color:#d9f7ff; }
    .trust-page .brand-mark { background:rgba(255,255,255,.12); border:1px solid rgba(255,255,255,.2); }
    .trust-heading { margin-top:8mm; max-width:160mm; color:white; }
    .trust-heading em { color:var(--aqua); font-style:normal; }
    .trust-lead { margin-top:3mm; max-width:158mm; color:#c8e4f2; font-size:9.2pt; }
    .trust-grid { display:grid; grid-template-columns:1.08fr .92fr; gap:5mm; margin-top:7mm; height:103mm; }
    .security-panel { padding:5mm; border:1px solid rgba(255,255,255,.18); border-radius:6mm; background:rgba(255,255,255,.085); box-shadow:inset 0 .7mm 1mm rgba(255,255,255,.12); }
    .security-panel h3 { font-size:11pt; color:#f7fdff; }
    .security-list { list-style:none; padding:0; margin:4mm 0 0; display:grid; gap:2.7mm; }
    .security-list li { display:grid; grid-template-columns:8mm 1fr; gap:2.5mm; align-items:start; color:#d5e9f3; font-size:7.25pt; line-height:1.35; }
    .security-list .tick { display:grid; place-items:center; width:7mm; height:7mm; border-radius:2mm; color:#073d50; background:linear-gradient(145deg,var(--aqua),#baf7dc); font-weight:1000; box-shadow:inset 0 .5mm .7mm rgba(255,255,255,.8); }
    .mini-device { position:relative; padding:4mm; border-radius:8mm; background:linear-gradient(145deg,#030d1a,#0a3970); border:1px solid rgba(255,255,255,.2); box-shadow:0 6mm 15mm rgba(0,10,27,.35),inset 0 .7mm 1mm rgba(255,255,255,.18); }
    .mini-device:before { content:""; position:absolute; top:1.8mm; left:50%; width:14mm; height:.8mm; transform:translateX(-50%); border-radius:99px; background:#1c86ad; box-shadow:0 0 2mm rgba(16,215,231,.7); }
    .mini-device .mini-screen { height:100%; overflow:hidden; border:1mm solid #020812; border-radius:4.5mm; background:#dff5ff; }
    .mini-device img { width:100%; height:100%; object-fit:cover; object-position:left top; }
    .steps-title { margin-top:6mm; color:white; font-size:12pt; }
    .steps { display:grid; grid-template-columns:repeat(3,1fr); gap:3mm; margin-top:3mm; }
    .step { position:relative; min-height:34mm; padding:4mm; border:1px solid rgba(255,255,255,.18); border-radius:4.5mm; background:rgba(255,255,255,.085); }
    .step-num { display:grid; place-items:center; width:8mm; height:8mm; border-radius:2.5mm; margin-bottom:2.5mm; color:#073d50; background:linear-gradient(145deg,var(--aqua),var(--lime)); font-size:7.5pt; font-weight:1000; }
    .step h3 { font-size:9pt; color:white; }
    .step p { margin-top:1mm; color:#c9dfec; font-size:6.8pt; line-height:1.35; }
    .production-note { margin-top:4mm; display:flex; align-items:center; gap:3mm; padding:3.2mm 4mm; border-radius:4mm; color:#cfe6f2; background:rgba(2,17,37,.42); border:1px solid rgba(127,244,235,.18); font-size:6.9pt; line-height:1.4; }
    .production-note svg { flex:0 0 auto; width:7mm; height:7mm; fill:none; stroke:var(--aqua); stroke-width:1.6; stroke-linecap:round; stroke-linejoin:round; }
    .cta { position:absolute; z-index:4; left:16mm; right:16mm; bottom:14mm; min-height:39mm; display:flex; align-items:center; justify-content:space-between; gap:7mm; padding:5mm 6mm; border-radius:7mm; color:var(--navy); background:linear-gradient(110deg,#f7feff,#d9fbf5 70%,#dff5c6); box-shadow:0 7mm 18mm rgba(0,16,39,.34), inset 0 .7mm 1mm white; }
    .cta h2 { font-size:17pt; }
    .cta p { margin-top:1.5mm; max-width:115mm; color:#47657a; font-size:7.4pt; }
    .cta-badge { flex:0 0 auto; display:grid; place-items:center; width:29mm; height:29mm; border-radius:50%; color:white; background:linear-gradient(145deg,#10aebe,#1267a5 62%,#082b57); box-shadow:0 3mm 8mm rgba(8,43,87,.24),inset 0 .7mm 1mm rgba(255,255,255,.3); font-size:7pt; font-weight:900; text-align:center; line-height:1.2; }
    .trust-page .page-num { color:#9bc3d9; }
  </style>
</head>
<body>
  <section class="page cover">
    <div class="orb a"></div><div class="orb b"></div><div class="cover-wave"></div>
    <div class="inner">
      <div class="brand"><span class="brand-mark">SG</span>SAGAB · Plataforma educativa</div>
      <div class="kicker">Gestión escolar conectada</div>
      <h1 class="cover-title">Todo el colegio,<br><span class="gradient">en un solo lugar.</span></h1>
      <p class="cover-lead">SAGAB reúne los procesos académicos y administrativos de una institución educativa en una sola experiencia web, clara para trabajar y sencilla para consultar.</p>
      <div class="value-row">
        <span class="value-pill">Información conectada</span>
        <span class="value-pill">Flujos según cada rol</span>
        <span class="value-pill">Indicadores claros</span>
        <span class="value-pill">Documentos y archivos</span>
      </div>
      <div class="headline-strip"><i></i>Secretaría · docentes · estudiantes · familias</div>
    </div>
    <div class="console" aria-label="Captura real de la pantalla de acceso de SAGAB">
      <div class="console-top"><span>Acceso web adaptable</span><span class="console-lights"><span></span><span></span></span></div>
      <div class="screen"><img src="assets/presentacion-comercial/inicio-sesion.png" alt="Pantalla real de inicio de sesión de SAGAB"></div>
      <div class="screen-label">Interfaz real · sin datos personales</div>
    </div>
    <div class="page-num">01 / 03</div>
  </section>

  <section class="page modules-page">
    <div class="top-ribbon"></div>
    <div class="inner">
      <div class="brand"><span class="brand-mark">SG</span>SAGAB · Panorama funcional</div>
      <div class="section-intro">
        <h2>Una experiencia para toda la comunidad educativa</h2>
        <p>Cada persona accede a las herramientas que corresponden a su función.</p>
      </div>
      <div class="roles">
        <span>Secretaría</span><span>Docentes</span><span>Estudiantes</span><span>Representantes</span><span>DECE</span><span>Auditoría</span>
      </div>
      <div class="module-grid">
        ${modulo(iconos.matricula, "Matrícula y estudiantes", "Alta, expediente, ficha PDF y cuenta del estudiante.")}
        ${modulo(iconos.personal, "Personal y clases", "Docentes, materias, paralelos y asignaciones organizadas.")}
        ${modulo(iconos.academico, "Gestión académica", "Tareas, entregas, recursos, calificaciones y papeletas.")}
        ${modulo(iconos.asistencia, "Asistencia", "Registro diario, alertas y reportes para acompañar a tiempo.")}
        ${modulo(iconos.familia, "Portal familiar", "Notas, asistencia, tareas, recursos y pagos vinculados.")}
        ${modulo(iconos.finanzas, "Finanzas", "Rubros, obligaciones, comprobantes y estados de revisión.")}
        ${modulo(iconos.comunicacion, "Comunicación", "Calendario, mensajes institucionales y notificaciones.")}
        ${modulo(iconos.seguridad, "DECE y auditoría", "Seguimiento restringido y trazabilidad de acciones.")}
      </div>
      <div class="flow"><span>Matricular</span><b>›</b><span>Organizar</span><b>›</b><span>Enseñar</span><b>›</b><span>Acompañar</span><b>›</b><span>Informar</span></div>
    </div>
    <div class="dashboard-frame"><img src="assets/presentacion-comercial/dashboard-secretaria.png" alt="Indicadores demostrativos de Secretaría en SAGAB"></div>
    <div class="dashboard-tag">Interfaz real · cifras demostrativas</div>
    <div class="page-num">02 / 03</div>
  </section>

  <section class="page trust-page">
    <div class="trust-wave"></div>
    <div class="inner">
      <div class="brand"><span class="brand-mark">SG</span>SAGAB · Confianza e implementación</div>
      <h1 class="trust-heading">Tecnología para operar con <em>orden y confianza.</em></h1>
      <p class="trust-lead">La plataforma combina una interfaz fácil de usar con controles de acceso, trazabilidad y una instalación independiente para cada institución.</p>
      <div class="trust-grid">
        <article class="security-panel">
          <h3>Protección integrada en el flujo</h3>
          <ul class="security-list">
            <li><span class="tick">✓</span><span>Permisos por rol y comprobación de acceso a cada recurso.</span></li>
            <li><span class="tick">✓</span><span>Contraseñas protegidas y enlaces de activación o recuperación de un solo uso.</span></li>
            <li><span class="tick">✓</span><span>Sesiones con vencimiento y revocación ante cambios sensibles.</span></li>
            <li><span class="tick">✓</span><span>Archivos validados y descargas mediante enlaces temporales.</span></li>
            <li><span class="tick">✓</span><span>Registro de operaciones importantes para consulta autorizada.</span></li>
            <li><span class="tick">✓</span><span>Base de datos y almacenamiento separados por institución.</span></li>
          </ul>
        </article>
        <div class="mini-device" aria-label="Captura del formulario real de matrícula con campos vacíos">
          <div class="mini-screen"><img src="assets/presentacion-comercial/matricula-estudiante.png" alt="Formulario vacío de matrícula en SAGAB"></div>
        </div>
      </div>
      <h3 class="steps-title">Puesta en marcha en tres pasos</h3>
      <div class="steps">
        <article class="step"><div class="step-num">01</div><h3>Conocer</h3><p>Revisamos procesos, perfiles, año lectivo y alcance esperado.</p></article>
        <article class="step"><div class="step-num">02</div><h3>Configurar</h3><p>Ajustamos identidad, catálogos, correo, dominio y respaldos.</p></article>
        <article class="step"><div class="step-num">03</div><h3>Acompañar</h3><p>Capacitamos, validamos y apoyamos la puesta en marcha.</p></article>
      </div>
      <div class="production-note">${iconos.nube}<span><strong>Para producción:</strong> dominio HTTPS, correo institucional, almacenamiento privado, copias de seguridad, monitoreo y políticas de privacidad aprobadas.</span></div>
    </div>
    <div class="cta">
      <div><h2>Solicite una demostración guiada</h2><p>Recorra SAGAB con información ficticia y evalúe cómo puede adaptarse al trabajo de su colegio. La propuesta final define alojamiento, soporte, respaldo y responsabilidades.</p></div>
      <div class="cta-badge">HABLEMOS<br>DE SU<br>COLEGIO</div>
    </div>
    <div class="page-num">03 / 03</div>
  </section>
</body>
</html>`;

const htmlOutput = path.join(dir, "SAGAB-PRESENTACION-COMERCIAL.html");
const pdfOutput = path.join(dir, "SAGAB-PRESENTACION-COMERCIAL.pdf");
fs.writeFileSync(htmlOutput, html);
console.log(`HTML generado: ${htmlOutput}`);
renderPdf(htmlOutput, pdfOutput);
