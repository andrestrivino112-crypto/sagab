import assert from "node:assert/strict";
import { test } from "node:test";
import worker, { proxyApi } from "./worker.mjs";

const env = { SAGAB_API_ORIGIN: "https://origen.colegio.invalid", SAGAB_ACCESS_CLIENT_ID: "test-id", SAGAB_ACCESS_CLIENT_SECRET: "test-secret" };
test("el proxy rechaza un origen sin configurar o una conexión privada incompleta", async () => {
  for (const config of [{}, { SAGAB_API_ORIGIN: "http://servidor.invalid" }, { SAGAB_API_ORIGIN: "https://origen.colegio.invalid" }, { ...env, SAGAB_API_ORIGIN: "https://user:pass@origen.colegio.invalid" }]) {
    let llamado = false;
    const response = await proxyApi(new Request("https://sagab.invalid/api/auth/me"), config, async () => { llamado = true; });
    assert.equal(response.status, 503); assert.equal(llamado, false);
  }
});
test("el destino está fijado por configuración y no acepta cabeceras falsas del navegador", async () => {
  const request = new Request("https://sagab.invalid/api/estudiantes?pagina=2", { headers: {
    Authorization: "Bearer test-only", Cookie: "session=untrusted", "CF-Access-Client-Secret": "forged", "X-Forwarded-For": "1.2.3.4",
  } });
  const response = await proxyApi(request, env, async upstream => {
    assert.equal(upstream.url, "https://origen.colegio.invalid/api/estudiantes?pagina=2");
    assert.equal(upstream.headers.get("Authorization"), "Bearer test-only");
    assert.equal(upstream.headers.get("Cookie"), null);
    assert.equal(upstream.headers.get("X-Forwarded-For"), null);
    assert.equal(upstream.headers.get("CF-Access-Client-Secret"), "test-secret");
    return new Response('{"ok":true}', { headers: { "Content-Type": "application/json", "Set-Cookie": "secret", Server: "internal" } });
  });
  assert.equal(response.headers.get("Set-Cookie"), null); assert.equal(response.headers.get("Server"), null);
  assert.equal(response.headers.get("Cache-Control"), "no-store");
  assert.deepEqual(await response.json(), { ok: true });
});
test("conserva multipart/binarios y no sigue redirecciones que pudieran filtrar secretos", async () => {
  const body = new FormData(); body.set("archivo", new Blob(["test-only"]), "prueba.txt");
  const response = await proxyApi(new Request("https://sagab.invalid/api/evaluaciones/1/imagenes", { method: "POST", body }), env, async upstream => {
    assert.equal(upstream.method, "POST"); assert.equal(upstream.redirect, "manual");
    assert.equal((await upstream.formData()).get("archivo").name, "prueba.txt");
    return new Response(null, { status: 302, headers: { Location: "https://otro.invalid" } });
  });
  assert.equal(response.status, 502); assert.equal(response.headers.get("Location"), null);
});
test("no sirve HTML de SPA cuando la API está caída", async () => {
  const response = await proxyApi(new Request("https://sagab.invalid/api/auth/me"), env, async () => { throw new Error("secret internal details"); });
  assert.equal(response.status, 502);
  assert.match(response.headers.get("Content-Type"), /application\/json/);
  assert.doesNotMatch(await response.text(), /secret/);
});
test("navegación SPA y health usan sus manejadores sin acceder a la API", async () => {
  const health = await worker.fetch(new Request("https://sagab.invalid/healthz"), {});
  assert.equal(await health.text(), "healthy\n");
  const html = await worker.fetch(new Request("https://sagab.invalid/evaluaciones"), { ASSETS: { fetch: async () => new Response("SPA") } });
  assert.equal(await html.text(), "SPA");
});
