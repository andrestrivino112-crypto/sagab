import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { renderPdf } from "./renderizar-pdf.mjs";

const dir = path.dirname(fileURLToPath(import.meta.url));
const source = fs.readFileSync(path.join(dir, "manual-usuario.md"), "utf8").replaceAll("\r\n", "\n");

const escapeHtml = value => value
  .replaceAll("&", "&amp;").replaceAll("<", "&lt;")
  .replaceAll(">", "&gt;").replaceAll('"', "&quot;");

const slugify = value => value.normalize("NFD").replace(/[\u0300-\u036f]/g, "")
  .toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "");

function inline(value) {
  let out = escapeHtml(value);
  out = out.replace(/\[([^\]]+)\]\(([^)]+)\)/g, '<a href="$2">$1</a>');
  out = out.replace(/\x60([^\x60]+)\x60/g, "<code>$1</code>");
  out = out.replace(/\*\*([^*]+)\*\*/g, "<strong>$1</strong>");
  out = out.replace(/\*([^*]+)\*/g, "<em>$1</em>");
  return out;
}

function renderMarkdown(text) {
  const lines = text.split("\n");
  const headings = [];
  const ids = new Map();
  let html = "";
  let paragraph = [];
  let list = null;
  let table = false;
  let code = false;
  let language = "";
  let codeLines = [];

  const uniqueId = title => {
    const base = slugify(title) || "seccion";
    const count = ids.get(base) || 0;
    ids.set(base, count + 1);
    return count ? base + "-" + (count + 1) : base;
  };
  const closeParagraph = () => {
    if (paragraph.length) html += "<p>" + inline(paragraph.join(" ")) + "</p>";
    paragraph = [];
  };
  const closeList = () => {
    if (list) html += "</" + list + ">";
    list = null;
  };
  const closeTable = () => {
    if (table) html += "</tbody></table></div>";
    table = false;
  };
  const closeBlocks = () => {
    closeParagraph();
    closeList();
    closeTable();
  };

  for (let index = 0; index < lines.length; index += 1) {
    const line = lines[index];
    if (line.startsWith(String.fromCharCode(96).repeat(3))) {
      closeBlocks();
      if (!code) {
        code = true;
        language = line.slice(3).trim();
        codeLines = [];
      } else {
        html += '<pre class="code"><span>' + escapeHtml(language || "ejemplo") + "</span><code>" +
          escapeHtml(codeLines.join("\n")) + "</code></pre>";
        code = false;
      }
      continue;
    }
    if (code) {
      codeLines.push(line);
      continue;
    }

    const heading = line.match(/^(#{1,6})\s+(.+)$/);
    if (heading) {
      closeBlocks();
      const level = heading[1].length;
      const title = heading[2].trim();
      const id = uniqueId(title);
      const kind = level === 1 ? "chapter-title" :
        /^RF-\d+/.test(title) ? "requirement-title" :
        /^\d+\./.test(title) ? "numbered-title" : "";
      html += "<h" + level + ' id="' + id + '" class="' + kind + '">' + inline(title) + "</h" + level + ">";
      if (level <= 2) headings.push({ level, title, id });
      continue;
    }

    const next = lines[index + 1] || "";
    if (line.includes("|") && /^\s*\|?\s*:?-{3,}/.test(next)) {
      closeBlocks();
      const cells = line.split("|").map(cell => cell.trim()).filter(Boolean);
      html += '<div class="table-wrap"><table><thead><tr>' +
        cells.map(cell => "<th>" + inline(cell) + "</th>").join("") + "</tr></thead><tbody>";
      table = true;
      index += 1;
      continue;
    }
    if (table && line.includes("|")) {
      const cells = line.split("|").map(cell => cell.trim()).filter(Boolean);
      html += "<tr>" + cells.map(cell => "<td>" + inline(cell) + "</td>").join("") + "</tr>";
      continue;
    }
    if (table) closeTable();

    const callout = line.match(/^>\s+\[!(TIP|IMPORTANT|WARNING|NOTE)\]\s*(.*)$/);
    if (callout) {
      closeBlocks();
      const labels = { TIP: "Consejo", IMPORTANT: "Importante", WARNING: "Atención", NOTE: "Nota" };
      html += '<aside class="callout ' + callout[1].toLowerCase() + '"><strong>' +
        labels[callout[1]] + "</strong><p>" + inline(callout[2]) + "</p></aside>";
      continue;
    }
    if (line.startsWith("> ")) {
      closeBlocks();
      html += "<blockquote>" + inline(line.slice(2)) + "</blockquote>";
      continue;
    }

    const checkbox = line.match(/^\s*-\s+\[([ xX])\]\s+(.+)$/);
    const unordered = line.match(/^\s*[-*]\s+(.+)$/);
    const ordered = line.match(/^\s*\d+\.\s+(.+)$/);
    if (checkbox || unordered || ordered) {
      closeParagraph();
      closeTable();
      const wanted = ordered ? "ol" : "ul";
      if (list !== wanted) {
        closeList();
        list = wanted;
        html += "<" + wanted + (checkbox ? ' class="checklist"' : "") + ">";
      }
      if (checkbox) {
        html += '<li class="check-item"><span class="box">' +
          (checkbox[1].trim() ? "✓" : "") + "</span>" + inline(checkbox[2]) + "</li>";
      } else {
        html += "<li>" + inline((unordered || ordered)[1]) + "</li>";
      }
      continue;
    }
    closeList();

    if (/^---+$/.test(line.trim())) {
      closeBlocks();
      html += '<div class="aero-divider"><i></i><i></i><i></i></div>';
      continue;
    }
    if (!line.trim()) {
      closeParagraph();
      continue;
    }
    paragraph.push(line.trim());
  }
  closeBlocks();
  return { html, headings };
}

const rendered = renderMarkdown(source);
const toc = rendered.headings
  .filter(item => item.level === 1 || /^\d+\./.test(item.title) ||
    /Requerimientos|Recorridos|Privacidad|Glosario|Lista final/.test(item.title))
  .map(item => '<a class="toc-' + item.level + '" href="#' + item.id + '"><span>' +
    inline(item.title) + "</span><b>›</b></a>").join("");

const template = fs.readFileSync(path.join(dir, "manual-usuario-template.html"), "utf8");
const html = template.replace("{{TOC}}", toc).replace("{{CONTENT}}", rendered.html);
const output = path.join(dir, "SAGAB-MANUAL-DE-USUARIO.html");
fs.writeFileSync(output, html);
console.log("Manual HTML generado: " + output);
renderPdf(output, path.join(dir, "SAGAB-MANUAL-DE-USUARIO.pdf"));
