import { mkdtempSync, rmSync } from "node:fs";
import os from "node:os";
import path from "node:path";
import { pathToFileURL } from "node:url";
import { spawnSync } from "node:child_process";

/** Convierte un HTML local a PDF sin pasar rutas ni argumentos por un shell. */
export function renderPdf(htmlPath, pdfPath) {
  const configured = process.env.SAGAB_CHROMIUM_BIN?.trim();
  const candidates = configured ? [configured] : ["chromium", "chromium-browser", "google-chrome"];
  const profile = mkdtempSync(path.join(os.tmpdir(), "sagab-pdf-"));
  const args = [
    "--headless=new",
    "--disable-background-networking",
    "--disable-component-update",
    "--disable-default-apps",
    "--disable-dev-shm-usage",
    "--disable-gpu",
    "--disable-sync",
    "--metrics-recording-only",
    "--no-first-run",
    "--no-pdf-header-footer",
    `--user-data-dir=${profile}`,
    `--print-to-pdf=${pdfPath}`,
    pathToFileURL(htmlPath).href,
  ];
  if (process.env.SAGAB_CHROMIUM_NO_SANDBOX === "1") args.splice(1, 0, "--no-sandbox");

  try {
    for (const command of candidates) {
      const result = spawnSync(command, args, { stdio: "inherit" });
      if (result.error?.code === "ENOENT") continue;
      if (result.error) throw result.error;
      if (result.status !== 0) throw new Error(`${command} terminó con código ${result.status}`);
      console.log(`PDF generado: ${pdfPath}`);
      return;
    }
  } finally {
    rmSync(profile, { recursive: true, force: true });
  }

  throw new Error(
    "No se encontró Chromium. Instálelo o defina SAGAB_CHROMIUM_BIN con la ruta del ejecutable.",
  );
}
