// Prueba con cuentas sintéticas del fixture sagab3, sobre una instancia local aislada.
import assert from "node:assert/strict";
import { mkdir } from "node:fs/promises";
import { join } from "node:path";
import { chromium } from "playwright-core";

const origin = new URL(
  process.env.SAGAB_REVIEW_URL || "http://127.0.0.1:18086",
);
assert.ok(["localhost", "127.0.0.1"].includes(origin.hostname));
const password = process.env.SAGAB_TEST_PASSWORD;
const otro = Number(process.env.SAGAB_TEST_OTHER_STUDENT_ID);
assert.ok(
  password && Number.isSafeInteger(otro) && otro > 0,
  "Indique la contraseña del fixture y el ID del segundo estudiante.",
);
const capturas = process.env.SAGAB_CAPTURAS;
if (capturas) await mkdir(capturas, { recursive: true });
const browser = await chromium.launch({
  executablePath: process.env.SAGAB_CHROMIUM_BIN || "/usr/bin/chromium",
});
const page = await browser.newPage({
  viewport: { width: 1366, height: 768 },
  locale: "es-EC",
  timezoneId: "America/Guayaquil",
});
const errores = [];
page.on("pageerror", (e) => errores.push(e.message));
const url = (path) => origin.origin + "/#" + path;
const ir = (path) => page.goto(url(path));
const esperar = (path) => page.waitForURL(url(path));
const movil = () => page.setViewportSize({ width: 390, height: 844 });
const escritorio = () => page.setViewportSize({ width: 1366, height: 768 });

async function capturar(nombre) {
  await page.locator("body").evaluate(async () => {
    await document.fonts.ready;
    await Promise.all(Array.from(document.images, (img) => img.decode()));
  });
  assert.ok(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= innerWidth,
    ),
  );
  if (capturas)
    await page.screenshot({
      path: join(capturas, nombre + ".png"),
      animations: "disabled",
    });
}
async function entrar(usuario, ruta) {
  await page.locator("#login-usuario").fill(usuario);
  await page.locator("#login-pass").fill(password);
  for (let i = 0; i < 3; i++) {
    const respuesta = page.waitForResponse((r) =>
      r.url().endsWith("/api/auth/login"),
    );
    await page
      .getByRole("button", { name: "Iniciar sesión", exact: true })
      .click();
    const r = await respuesta;
    if (r.status() !== 429 || i === 2) {
      assert.equal(r.status(), 200, "Login " + usuario);
      break;
    }
    const segundos = Number(r.headers()["retry-after"]) || 15;
    await new Promise((resolve) => setTimeout(resolve, segundos * 1000));
  }
  await esperar(ruta);
}
async function estadoApi(path) {
  return page.evaluate(async (path) => {
    const token = sessionStorage.getItem("sagab_token");
    return (
      await fetch(path, {
        headers: token ? { Authorization: "Bearer " + token } : {},
      })
    ).status;
  }, path);
}

try {
  await page.goto(new URL("/gestion-cuentas", origin).href);
  await esperar("/login");
  assert.equal(await estadoApi("/api/super-admin/usuarios"), 401);
  await capturar("login-escritorio");
  await movil();
  await capturar("login-movil");
  await page
    .getByRole("button", { name: "Iniciar sesión", exact: true })
    .click();
  assert.equal(
    await page.locator("#login-usuario").getAttribute("aria-invalid"),
    "true",
  );
  assert.equal(
    await page.locator("#login-pass").getAttribute("aria-describedby"),
    "clave-error",
  );
  // El viewport reducido reproduce el espacio disponible para el formulario con teclado.
  await page.setViewportSize({ width: 390, height: 420 });
  await page.locator("#login-pass").focus();
  await entrar("ci_student", "/parent");
  await page.locator(".student-tile").first().waitFor();
  await movil();
  if (process.env.SAGAB_TEST_NEXT_TASK)
    await page
      .locator(".next-assignment")
      .getByText(process.env.SAGAB_TEST_NEXT_TASK, { exact: false })
      .waitFor();
  await capturar("panel-movil");
  const columnas = () =>
    page
      .locator(".student-tiles")
      .evaluate(
        (e) => getComputedStyle(e).gridTemplateColumns.split(" ").length,
      );
  assert.equal(await columnas(), 2);
  await escritorio();
  await capturar("panel-escritorio");
  assert.equal(await columnas(), 4);
  assert.ok(
    await page
      .locator(".student-tiles")
      .evaluate((e) => e.getBoundingClientRect().bottom <= innerHeight),
  );
  const propio = await page.evaluate(
    async () =>
      (
        await (
          await fetch("/api/estudiantes/mios", {
            headers: {
              Authorization: "Bearer " + sessionStorage.getItem("sagab_token"),
            },
          })
        ).json()
      )[0].id,
  );
  assert.notEqual(propio, otro);
  assert.equal(
    await estadoApi("/api/calificaciones/estudiante/" + propio),
    200,
  );
  assert.equal(await estadoApi("/api/calificaciones/estudiante/" + otro), 403);
  assert.equal(
    await estadoApi("/api/calificaciones/" + otro + "/papeleta"),
    403,
  );
  assert.equal(await estadoApi("/api/tareas/estudiante/" + otro), 403);
  assert.equal(await estadoApi("/api/super-admin/usuarios"), 403);
  for (const [nombre, ruta] of [
    ["Mis materias", "/materias"],
    ["Tareas", "/tareas"],
    ["Calificaciones", "/grades"],
    ["Calendario", "/calendar"],
  ]) {
    await page
      .locator(".student-tiles")
      .getByRole("link", { name: nombre })
      .click();
    await esperar(ruta);
    await page.reload();
    await page.locator(".student-bar").waitFor();
    await esperar(ruta);
    await page
      .getByRole("link", { name: "SAGAB, inicio del estudiante" })
      .click();
    await esperar("/parent");
  }
  await ir("/gestion-cuentas");
  await esperar("/parent");
  await ir("/login");
  await esperar("/parent");
  await page.getByLabel("Menú del estudiante").click();
  await page.getByRole("button", { name: "Cerrar sesión" }).click();
  await esperar("/login");
  await page.goBack();
  await esperar("/login");
  assert.equal(
    await page.evaluate(() => sessionStorage.getItem("sagab_token")),
    null,
  );
  console.log(
    "OK estudiante, cuatro módulos, imágenes, ambos tamaños, recarga, permisos de notas, cierre y Atrás.",
  );

  for (const [usuario, inicio] of [
    ["ci_admin", "/dashboard"],
    ["ci_teacher", "/dashboard"],
    ["ci_super", "/dashboard"],
    ["ci_parent", "/parent"],
    ...(process.env.SAGAB_TEST_EXTENDED_ROLES === "1"
      ? [
          ["ci_dece", "/deceSeguimiento"],
          ["ci_auditor", "/dashboard"],
        ]
      : []),
  ]) {
    await entrar(usuario, inicio);
    await page.getByRole("button", { name: "Cerrar sesión" }).first().waitFor();
    if (usuario === "ci_super") {
      await ir("/gestion-cuentas");
      await esperar("/gestion-cuentas");
      assert.equal(await estadoApi("/api/super-admin/usuarios"), 200);
    } else {
      await ir("/gestion-cuentas");
      await esperar(inicio);
      assert.equal(await estadoApi("/api/super-admin/usuarios"), 403);
    }
    await page.getByRole("button", { name: "Cerrar sesión" }).first().click();
    await esperar("/login");
    console.log(
      "OK " + usuario + ", panel " + inicio + " y permisos de administración.",
    );
  }
  await entrar("ci_student", "/parent");
  await page.locator(".student-tile").first().waitFor();
  await page.evaluate(async () => {
    const token = sessionStorage.getItem("sagab_token");
    const r = await fetch("/api/auth/logout", {
      method: "POST",
      headers: { Authorization: "Bearer " + token },
    });
    if (!r.ok) throw Error("Falló la revocación de la sesión de prueba");
  });
  await page
    .locator(".student-tiles")
    .getByRole("link", { name: "Mis materias" })
    .click();
  await esperar("/login");
  assert.equal(
    await page.evaluate(() => sessionStorage.getItem("sagab_token")),
    null,
  );
  await page.goBack();
  await esperar("/login");
  if (process.env.SAGAB_TEST_EXPIRY === "1") {
    await entrar("ci_student", "/parent");
    const sesion = await page.evaluate(() => {
      const token = sessionStorage.getItem("sagab_token");
      const payload = JSON.parse(
        atob(token.split(".")[1].replace(/-/g, "+").replace(/_/g, "/")),
      );
      return { token, caduca: payload.exp * 1000 };
    });
    assert.ok(
      sesion.caduca - Date.now() < 90000,
      "Use un JWT de un minuto en la instancia de prueba.",
    );
    await page.waitForURL(url("/login"), { timeout: 95000 });
    assert.equal(
      await page.evaluate(() => sessionStorage.getItem("sagab_token")),
      null,
    );
    // JwtService permite un desfase de reloj de 30 s entre máquinas.
    let estado;
    for (let i = 0; i <= 20; i++) {
      estado = (
        await page.request.get(new URL("/api/auth/me", origin).href, {
          headers: { Authorization: "Bearer " + sesion.token },
        })
      ).status();
      if (estado === 401) break;
      assert.equal(estado, 200);
      await new Promise((resolve) => setTimeout(resolve, 2000));
    }
    assert.equal(estado, 401);
    await page.goBack();
    await esperar("/login");
    console.log(
      "OK vencimiento real del JWT, limpieza automática, 401 del servidor y Atrás.",
    );
  }
  assert.deepEqual(errores, []);
  console.log(
    "OK sesión revocada, estado limpio y regreso al login sin excepciones de JavaScript.",
  );
} finally {
  await browser.close();
}
