import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { renderPdf } from "./renderizar-pdf.mjs";

const dir = path.dirname(fileURLToPath(import.meta.url));
const chapters = [
  ["Auditoría y seguridad", "auditoria-sagab.md"],
  ["Manual de usuario y requerimientos funcionales", "manual-usuario.md"],
  ["Manual técnico y requerimientos no funcionales", "manual-tecnico.md"],
  ["Instalación, ejecución y Cloudflare", "como-ejecutar-sagab.md"],
  ["Guía de aprendizaje y mantenimiento", "guia-aprendizaje-sagab.md"],
  ["Referencia del código", "referencia-codigo.md"],
  ["Checklist de desarrollo", "checklist-desarrollo.md"],
  ["Alcance comercial y privacidad", "alcance-comercial-y-privacidad.md"],
  ["Runbook de base de datos", "runbook-base-datos-produccion.md"],
];

const escapeHtml = (value) => value
  .replaceAll("&", "&amp;").replaceAll("<", "&lt;").replaceAll(">", "&gt;");

function inline(value) {
  let out = escapeHtml(value);
  out = out.replace(/`([^`]+)`/g, "<code>$1</code>");
  out = out.replace(/\*\*([^*]+)\*\*/g, "<strong>$1</strong>");
  out = out.replace(/\[([^\]]+)\]\(([^)]+)\)/g, '<a href="$2">$1</a>');
  return out;
}

function markdown(source) {
  const lines = source.replaceAll("\r\n", "\n").split("\n");
  let html = "";
  let code = false;
  let language = "";
  let codeLines = [];
  let list = null;
  let table = false;

  const closeList = () => {
    if (list) html += `</${list}>`;
    list = null;
  };
  const closeTable = () => {
    if (table) html += "</tbody></table></div>";
    table = false;
  };

  for (let i = 0; i < lines.length; i += 1) {
    const line = lines[i];
    if (line.startsWith("```")) {
      closeList(); closeTable();
      if (!code) {
        code = true; language = line.slice(3).trim(); codeLines = [];
      } else {
        const body = escapeHtml(codeLines.join("\n"));
        html += language === "mermaid"
          ? `<div class="diagram-code"><div class="label">Diagrama de flujo (fuente Mermaid)</div><pre>${body}</pre></div>`
          : `<pre class="code"><span class="lang">${escapeHtml(language || "texto")}</span><code>${body}</code></pre>`;
        code = false; language = ""; codeLines = [];
      }
      continue;
    }
    if (code) { codeLines.push(line); continue; }

    const heading = line.match(/^(#{1,6})\s+(.+)$/);
    if (heading) {
      closeList(); closeTable();
      const level = heading[1].length;
      html += `<h${level}>${inline(heading[2])}</h${level}>`;
      continue;
    }

    const next = lines[i + 1] || "";
    if (line.includes("|") && /^\s*\|?\s*:?-{3,}/.test(next)) {
      closeList(); closeTable();
      const cells = line.split("|").map(x => x.trim()).filter(Boolean);
      html += `<div class="table-wrap"><table><thead><tr>${cells.map(c => `<th>${inline(c)}</th>`).join("")}</tr></thead><tbody>`;
      table = true; i += 1; continue;
    }
    if (table && line.includes("|")) {
      const cells = line.split("|").map(x => x.trim()).filter(Boolean);
      html += `<tr>${cells.map(c => `<td>${inline(c)}</td>`).join("")}</tr>`;
      continue;
    }
    if (table) closeTable();

    const unordered = line.match(/^\s*[-*]\s+(.+)$/);
    const ordered = line.match(/^\s*\d+\.\s+(.+)$/);
    if (unordered || ordered) {
      const wanted = unordered ? "ul" : "ol";
      if (list !== wanted) { closeList(); list = wanted; html += `<${wanted}>`; }
      html += `<li>${inline((unordered || ordered)[1])}</li>`;
      continue;
    }
    closeList();

    if (line.startsWith("> ")) {
      html += `<blockquote>${inline(line.slice(2))}</blockquote>`;
    } else if (/^---+$/.test(line.trim())) {
      html += "<hr>";
    } else if (line.trim()) {
      html += `<p>${inline(line.trim())}</p>`;
    }
  }
  closeList(); closeTable();
  return html;
}

const rendered = chapters.map(([title, file], index) => {
  const content = fs.readFileSync(path.join(dir, file), "utf8");
  return `<section class="chapter" id="chapter-${index + 1}"><div class="chapter-kicker">CAPÍTULO ${index + 1}</div>${markdown(content)}</section>`;
}).join("\n");

const html = `<!doctype html>
<html lang="es"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>SAGAB — Documentación completa</title>
<style>
  :root{--navy:#123b5a;--blue:#246c9e;--sky:#e7f3fa;--ink:#142333;--muted:#566779;--line:#d8e2ea;--green:#17735b;--amber:#a65d05;--red:#a63030}
  *{box-sizing:border-box} html{font-family:Inter,"Segoe UI",Arial,sans-serif;color:var(--ink);font-size:10.4pt;line-height:1.52}
  body{margin:0;background:#fff} @page{size:A4;margin:19mm 16mm 18mm} @page:first{margin:0}
  .cover{height:297mm;padding:28mm 25mm;color:white;background:linear-gradient(145deg,#0d2e47 0%,#18567e 57%,#2f86b5 100%);position:relative;overflow:hidden;page-break-after:always}
  .cover:before,.cover:after{content:"";position:absolute;border:1px solid rgba(255,255,255,.17);border-radius:50%}.cover:before{width:160mm;height:160mm;right:-55mm;top:-45mm}.cover:after{width:110mm;height:110mm;left:-48mm;bottom:-40mm}
  .brand{font-size:13pt;font-weight:800;letter-spacing:.18em}.cover h1{font-size:38pt;line-height:1.02;margin:55mm 0 8mm;max-width:155mm;color:#fff}.cover .subtitle{font-size:17pt;line-height:1.35;max-width:145mm;color:#dff3ff}.cover .rule{width:28mm;height:2px;background:#8ed5f7;margin:12mm 0}.cover .meta{font-size:10.5pt;color:#d5eaf5}.cover .seal{position:absolute;right:23mm;bottom:22mm;border:1px solid rgba(255,255,255,.28);border-radius:15px;padding:7mm 9mm;text-align:right}.cover .seal strong{font-size:18pt;display:block}
  .front{page-break-after:always}.front h1{font-size:25pt}.status-grid{display:grid;grid-template-columns:repeat(4,1fr);gap:4mm;margin:7mm 0}.metric{background:var(--sky);border-radius:10px;padding:5mm}.metric b{display:block;font-size:20pt;color:var(--blue)}
  .notice{padding:4mm 5mm;border-left:4px solid var(--blue);background:#f1f7fb;margin:5mm 0}.notice.warn{border-color:var(--amber);background:#fff7e8}
  .toc{columns:2;column-gap:12mm}.toc a{display:block;padding:2.2mm 0;border-bottom:1px dotted var(--line);text-decoration:none;color:var(--ink)}
  .architecture{margin:8mm 0;padding:6mm;border:1px solid var(--line);border-radius:14px;background:#fbfdff}.architecture svg{width:100%;height:auto}.arch-box{fill:white;stroke:#6da6c6;stroke-width:1.2}.arch-title{font-size:16px;font-weight:700;fill:#173e59}.arch-sub{font-size:11px;fill:#586d7d}.arch-line{stroke:#2b78a5;stroke-width:2;marker-end:url(#arrow)}
  .chapter{page-break-before:always}.chapter-kicker{color:var(--blue);font-weight:800;letter-spacing:.16em;font-size:8.5pt;margin-bottom:3mm}.chapter>h1:first-of-type{font-size:28pt;color:var(--navy);border-bottom:3px solid #7fc5e9;padding-bottom:4mm}
  h1{font-size:23pt;line-height:1.15;color:var(--navy);margin:8mm 0 4mm}h2{font-size:16pt;color:var(--navy);margin:7mm 0 3mm;break-after:avoid}h3{font-size:12.5pt;color:var(--blue);margin:5mm 0 2mm;break-after:avoid}h4{font-size:11pt;margin:4mm 0 1.5mm}p{margin:0 0 3mm;orphans:3;widows:3}ul,ol{margin:2mm 0 4mm;padding-left:7mm}li{margin:1mm 0}a{color:#17699b}
  code{font-family:"SFMono-Regular",Consolas,monospace;background:#eef3f6;border-radius:3px;padding:.2mm .8mm;font-size:9pt}.code,.diagram-code pre{position:relative;background:#102838;color:#e8f5fc;border-radius:9px;padding:6mm 5mm 4mm;white-space:pre-wrap;overflow-wrap:anywhere;font-size:8.5pt;line-height:1.45;break-inside:avoid}.code code{background:none;padding:0;color:inherit}.lang,.diagram-code .label{display:block;color:#8fd5f7;font-size:7.5pt;text-transform:uppercase;letter-spacing:.12em;margin-bottom:2mm}
  .diagram-code{border:1px solid var(--line);border-radius:10px;overflow:hidden;margin:4mm 0;break-inside:avoid}.diagram-code .label{background:#eaf4fa;color:var(--blue);padding:3mm 5mm;margin:0;font-weight:800}.diagram-code pre{margin:0;border-radius:0}
  .table-wrap{overflow:hidden;border:1px solid var(--line);border-radius:8px;margin:4mm 0;break-inside:avoid}table{border-collapse:collapse;width:100%;font-size:8.4pt}th{background:var(--navy);color:white;text-align:left;padding:2.5mm}td{padding:2.2mm 2.5mm;border-top:1px solid var(--line);vertical-align:top}tr:nth-child(even) td{background:#f7fafc}
  blockquote{margin:4mm 0;padding:3mm 5mm;border-left:4px solid #75badf;background:#f1f8fc;color:#37566b}hr{border:0;border-top:1px solid var(--line);margin:7mm 0}
  img.screenshot{display:block;width:100%;border:1px solid var(--line);border-radius:12px;margin:5mm 0;box-shadow:0 2mm 7mm rgba(21,54,78,.12)}
  .glossary dt{font-weight:800;color:var(--navy);margin-top:3mm}.glossary dd{margin-left:0;color:var(--muted)}
  .footer{display:none}
  @media print{.chapter a{color:inherit;text-decoration:none}} @media screen{body{max-width:210mm;margin:auto;box-shadow:0 0 30px #ccd4da}.cover{height:297mm}.chapter,.front{padding:16mm}}
</style></head><body>
<section class="cover"><div class="brand">SAGAB · DOCUMENTACIÓN TÉCNICA</div><h1>Documentación completa del sistema</h1><div class="subtitle">Auditoría profesional, manual de usuario, manual técnico, arquitectura, seguridad, instalación, Cloudflare y guía de mantenimiento.</div><div class="rule"></div><div class="meta">Edición verificada · 24 de agosto de 2026<br>Java 17 · Spring Boot 3.5.16 · React 18 · PostgreSQL 17 · Flyway V42</div><div class="seal"><strong>132</strong>pruebas backend<br><strong>0</strong>vulnerabilidades npm</div></section>
<section class="front"><h1>Resumen y alcance</h1><p>Este documento consolida el conocimiento operativo y técnico actual de SAGAB después de revisar el repositorio, endurecer identidad e infraestructura, migrar una base existente, reconstruir Docker y ejecutar aceptación aislada de backup/restore.</p><div class="status-grid"><div class="metric"><b>V42</b>esquema Flyway</div><div class="metric"><b>134</b>pruebas backend</div><div class="metric"><b>7</b>roles de aplicación</div><div class="metric"><b>16</b>contratos frontend</div></div><div class="notice"><strong>Estado:</strong> candidato técnico para una instalación dedicada por institución. Migraciones, concurrencia financiera, backup/restore DB + storage y el escaneo final de imágenes sin hallazgos HIGH/CRITICAL pasan la aceptación aislada; la publicación real queda sujeta a la puerta comercial documentada.</div><div class="notice warn"><strong>Transparencia:</strong> dominio/túnel administrado, SMTP y storage del cliente, PITR/RPO/RTO, monitoreo, carga, política LOPDP y aceptación contractual solo pueden aprobarse en la infraestructura y organización reales.</div>
<h2>Arquitectura real</h2><div class="architecture"><svg viewBox="0 0 900 270" role="img" aria-label="Arquitectura de SAGAB"><defs><marker id="arrow" markerWidth="8" markerHeight="8" refX="7" refY="4" orient="auto"><path d="M0,0 L8,4 L0,8 z" fill="#2b78a5"/></marker></defs><rect class="arch-box" x="20" y="75" rx="14" width="150" height="95"/><text class="arch-title" x="95" y="112" text-anchor="middle">Usuarios</text><text class="arch-sub" x="95" y="136" text-anchor="middle">7 roles</text><line class="arch-line" x1="170" y1="122" x2="230" y2="122"/><rect class="arch-box" x="235" y="55" rx="14" width="165" height="135"/><text class="arch-title" x="317" y="95" text-anchor="middle">Nginx + React</text><text class="arch-sub" x="317" y="120" text-anchor="middle">127.0.0.1:8088</text><text class="arch-sub" x="317" y="143" text-anchor="middle">SPA + proxy /api</text><line class="arch-line" x1="400" y1="122" x2="460" y2="122"/><rect class="arch-box" x="465" y="55" rx="14" width="165" height="135"/><text class="arch-title" x="547" y="95" text-anchor="middle">Spring Boot</text><text class="arch-sub" x="547" y="120" text-anchor="middle">JWT · Controllers</text><text class="arch-sub" x="547" y="143" text-anchor="middle">Services · JPA</text><line class="arch-line" x1="630" y1="95" x2="690" y2="70"/><line class="arch-line" x1="630" y1="150" x2="690" y2="185"/><rect class="arch-box" x="695" y="20" rx="14" width="180" height="95"/><text class="arch-title" x="785" y="57" text-anchor="middle">PostgreSQL 17</text><text class="arch-sub" x="785" y="82" text-anchor="middle">sagab + auditoria</text><rect class="arch-box" x="695" y="150" rx="14" width="180" height="95"/><text class="arch-title" x="785" y="187" text-anchor="middle">Storage privado</text><text class="arch-sub" x="785" y="212" text-anchor="middle">volumen o S3/R2</text></svg></div>
<h2>Índice</h2><div class="toc">${chapters.map(([title], i) => `<a href="#chapter-${i + 1}">${String(i + 1).padStart(2,"0")} · ${title}</a>`).join("")}<a href="#flows">10 · Flujos principales y glosario</a></div><h2>Interfaz real verificada</h2><img class="screenshot" src="assets/sagab-login.png" alt="Pantalla real de inicio de sesión de SAGAB"><p>La captura se obtuvo del frontend Docker construido durante la auditoría, sin iniciar sesión ni usar datos personales.</p></section>
${rendered}
<section class="chapter" id="flows"><div class="chapter-kicker">CAPÍTULO 10</div><h1>Flujos principales y glosario</h1><h2>Operación importante: tarea a promedio</h2><div class="architecture"><svg viewBox="0 0 900 180"><defs><marker id="arrow2" markerWidth="8" markerHeight="8" refX="7" refY="4" orient="auto"><path d="M0,0 L8,4 L0,8 z" fill="#2b78a5"/></marker></defs>${[20,235,450,665].map((x,i)=>`<rect class="arch-box" x="${x}" y="45" rx="14" width="190" height="90"/><text class="arch-title" x="${x+95}" y="80" text-anchor="middle">${["Docente publica","Familia entrega","Docente revisa","Libro sincroniza"][i]}</text><text class="arch-sub" x="${x+95}" y="106" text-anchor="middle">${["tarea + pendientes","archivo una vez","lock + nota","promedio parcial"][i]}</text>`).join("")}${[210,425,640].map(x=>`<line x1="${x}" y1="90" x2="${x+25}" y2="90" stroke="#2b78a5" stroke-width="2" marker-end="url(#arrow2)"/>`).join("")}</svg></div><h2>Glosario</h2><dl class="glossary"><dt>Asignación docente</dt><dd>Relación de un docente con una materia, paralelo y período; es la frontera principal de sus permisos.</dd><dt>Auth version</dt><dd>Versión guardada en usuario y JWT. Al incrementarse invalida tokens anteriores.</dd><dt>DTO</dt><dd>Objeto de contrato que valida y transporta datos sin exponer entidades JPA.</dd><dt>IDOR</dt><dd>Acceso indebido a un recurso cambiando su ID; SAGAB lo evita con chequeos de propiedad.</dd><dt>Paralelo</dt><dd>Grupo compuesto por nivel, sección y año lectivo.</dd><dt>Quick Tunnel</dt><dd>URL temporal trycloudflare.com exclusiva para pruebas, no producción.</dd><dt>RBAC</dt><dd>Control de acceso basado en roles.</dd><dt>Storage opaco</dt><dd>Archivo descargado como binario attachment, sin ejecutarse dentro del origen web.</dd></dl><h2>Cierre</h2><p>El mantenedor debe tratar autorización, privacidad de menores, integridad académica y migraciones como una sola cadena. Toda funcionalidad nueva atraviesa UI, contrato HTTP, service, persistencia, pruebas y documentación.</p></section>
<div class="footer"><span>SAGAB · Documentación completa · 2026</span><span>Generado desde el repositorio verificado hasta Flyway V42</span></div>
</body></html>`;

const htmlOutput = path.join(dir, "SAGAB-DOCUMENTACION-COMPLETA.html");
fs.writeFileSync(htmlOutput, html);
console.log(`HTML generado: ${htmlOutput}`);
renderPdf(htmlOutput, path.join(dir, "SAGAB-DOCUMENTACION-COMPLETA.pdf"));
