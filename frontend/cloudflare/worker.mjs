const SAFE_REQUEST_HEADERS = ["Accept", "Authorization", "Content-Type", "If-None-Match"];

function secureHeaders(headers = new Headers()) {
  headers.set("Cache-Control", "no-store");
  headers.set("Pragma", "no-cache");
  headers.set("X-Content-Type-Options", "nosniff");
  headers.set("Referrer-Policy", "no-referrer");
  headers.set("X-Frame-Options", "DENY");
  headers.set("Strict-Transport-Security", "max-age=31536000; includeSubDomains");
  return headers;
}

function error(status, mensaje) {
  const headers = secureHeaders();
  headers.set("Content-Type", "application/json; charset=utf-8");
  return new Response(JSON.stringify({ mensaje }), { status, headers });
}

/** Only a configured origin is reachable; incoming URL/headers cannot select another server. */
export async function proxyApi(request, env, fetcher = fetch) {
  let origin;
  try {
    origin = new URL(env.SAGAB_API_ORIGIN);
    const local = env.SAGAB_ALLOW_LOCAL_ORIGIN === "true"
      && origin.protocol === "http:" && ["127.0.0.1", "localhost", "[::1]"].includes(origin.hostname);
    if ((origin.protocol !== "https:" && !local) || origin.username || origin.password
      || origin.pathname !== "/" || origin.search || origin.hash
      || (!local && /(?:^|\.)(?:ejemplo|example)\./i.test(origin.hostname))) {
      return error(503, "El origen de la API no está configurado.");
    }
    if (!local && (!env.SAGAB_ACCESS_CLIENT_ID || !env.SAGAB_ACCESS_CLIENT_SECRET)) {
      return error(503, "La conexión privada con la API no está configurada.");
    }
  } catch {
    return error(503, "El origen de la API no está configurado.");
  }
  const incoming = new URL(request.url);
  if (incoming.pathname !== "/api" && !incoming.pathname.startsWith("/api/")) {
    return error(404, "Ruta no encontrada.");
  }
  origin.pathname = incoming.pathname;
  origin.search = incoming.search;
  const headers = new Headers();
  for (const name of SAFE_REQUEST_HEADERS) {
    const value = request.headers.get(name);
    if (value !== null) headers.set(name, value);
  }
  // Browser cookies, spoofed proxy headers and Access credentials are never copied from callers.
  if (env.SAGAB_ACCESS_CLIENT_ID && env.SAGAB_ACCESS_CLIENT_SECRET) {
    headers.set("CF-Access-Client-Id", env.SAGAB_ACCESS_CLIENT_ID);
    headers.set("CF-Access-Client-Secret", env.SAGAB_ACCESS_CLIENT_SECRET);
  }
  try {
    const init = { method: request.method, headers, redirect: "manual" };
    if (!["GET", "HEAD"].includes(request.method)) {
      init.body = request.body;
      // Node's local tests require duplex for streams; Workers ignores this extra option.
      init.duplex = "half";
    }
    const upstream = await fetcher(new Request(origin, init));
    if (upstream.status >= 300 && upstream.status < 400 && upstream.status !== 304) {
      return error(502, "No se pudo conectar de forma privada con la API.");
    }
    const responseHeaders = secureHeaders(new Headers(upstream.headers));
    for (const name of ["Set-Cookie", "Server", "CF-Access-Client-Id", "CF-Access-Client-Secret"]) {
      responseHeaders.delete(name);
    }
    return new Response(upstream.body, { status: upstream.status, statusText: upstream.statusText,
      headers: responseHeaders });
  } catch {
    return error(502, "La API no está disponible. Intente nuevamente.");
  }
}

export default {
  async fetch(request, env) {
    const path = new URL(request.url).pathname;
    if (path === "/api" || path.startsWith("/api/")) return proxyApi(request, env);
    if (path === "/healthz") {
      return new Response("healthy\n", { headers: secureHeaders(new Headers({ "Content-Type": "text/plain" })) });
    }
    return env.ASSETS.fetch(request);
  },
};
