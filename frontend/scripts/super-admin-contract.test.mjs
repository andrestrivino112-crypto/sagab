import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";

const leer = ruta => readFileSync(new URL(`../${ruta}`, import.meta.url), "utf8");
const auth = leer("src/api/auth.ts");
const rootApp = leer("src/app/App.tsx");
const api = leer("src/api/sagab.ts");
const app = leer("src/app/AuthenticatedApp.tsx");
const sidebar = leer("src/app/components/Sidebar.tsx");
const vista = leer("src/app/views/GestionCuentasView.tsx");
const matricula = leer("src/app/views/MatriculaView.tsx");
const cambiarClave = leer("src/app/views/CambiarClaveScreen.tsx");
const completarCredencial = leer("src/app/views/CompletarCredencialScreen.tsx");
const passwordPolicy = leer("src/app/passwordPolicy.ts");
const nginx = leer("nginx.conf");
const viteConfig = leer("vite.config.ts");

test("SUPER_ADMIN forma parte del contrato de sesión", () => {
  assert.match(auth, /RolSistema\s*=\s*"SUPER_ADMIN"/);
  assert.match(auth, /rol === "ADMIN" \|\| rol === "SUPER_ADMIN"/);
});

test("rota el token después del cambio obligatorio", () => {
  assert.match(auth, /api<\{ accessToken: string \}>\("\/api\/auth\/cambiar-clave"/);
  assert.match(auth, /tokenStore\.set\(respuesta\.accessToken\)/);
});

test("toda contraseña nueva comparte el límite de 8 a 64 caracteres", () => {
  assert.match(passwordPolicy, /PASSWORD_MIN_LENGTH = 8/);
  assert.match(passwordPolicy, /PASSWORD_MAX_LENGTH = 64/);
  assert.match(cambiarClave, /passwordLengthIsValid\(claveNueva\)/);
  assert.match(completarCredencial, /passwordLengthIsValid\(clave\)/);
  assert.match(cambiarClave, /minLength=\{PASSWORD_MIN_LENGTH\}/);
  assert.match(completarCredencial, /minLength=\{PASSWORD_MIN_LENGTH\}/);
  assert.doesNotMatch(cambiarClave, /15 a 64|15 y 64/);
  assert.doesNotMatch(completarCredencial, /15 a 64|15 y 64/);
});

test("el menú exclusivo existe solo en SUPER_ADMIN", () => {
  const lineaSuper = sidebar.match(/SUPER_ADMIN:\s*\[[^\]]+\]/)?.[0] ?? "";
  const lineaAdmin = sidebar.match(/\n\s*ADMIN:\s*\[[^\]]+\]/)?.[0] ?? "";
  assert.match(lineaSuper, /"gestion-cuentas"/);
  assert.doesNotMatch(lineaAdmin, /"gestion-cuentas"/);
  assert.doesNotMatch(lineaSuper, /"tareas"|"parent"/);
});

test("reutiliza el dashboard administrativo y protege la ruta", () => {
  assert.match(app, /esRolAdministrativo\(rolPrincipal\) \? <AdminDashboard/);
  assert.match(app, /path="\/gestion-cuentas" element=\{conPermiso\("gestion-cuentas"/);
});

test("la API usa página segura y endpoints de escritura acotados", () => {
  assert.match(api, /interface PaginaUsuariosSistema/);
  assert.match(api, /\/api\/super-admin\/usuarios\?\$\{q\}/);
  assert.match(api, /restablecer-clave`, \{ method: "POST" \}/);
  assert.match(api, /\/estado`, \{\s*method: "PATCH"/);
});

test("la recuperación usa debounce, límite y selección manual", () => {
  assert.match(vista, /LIMITE_BUSQUEDA = 10/);
  assert.match(vista, /window\.setTimeout\(\(\) => \{/);
  assert.match(vista, /onRestablecer\(usuario\)/);
});

test("el listado ofrece filtros, paginación y actualización", () => {
  assert.match(vista, /filtro-rol/);
  assert.match(vista, /filtro-estado/);
  assert.match(vista, />Anterior</);
  assert.match(vista, />Siguiente/);
  assert.match(vista, />Actualizar</);
});

test("las acciones requieren modal y confirman antes del toast", () => {
  assert.match(vista, /<Modal title=\{titulo\}/);
  assert.match(vista, /await superAdminApi\.restablecerClave/);
  assert.match(vista, /await superAdminApi\.cambiarEstado/);
  assert.match(vista, /Confirmar restablecimiento/);
});

test("las cuentas SUPER_ADMIN permanentes no ofrecen baja, borrado ni reset cruzado", () => {
  assert.match(vista, /usuario\.esCuentaActual \|\| esSuperAdmin/);
  assert.match(vista, /disabled=\{usuario\.esCuentaActual \|\| esSuperAdmin\}/);
  assert.match(vista, /usuario\.esCuentaActual \|\| usuario\.roles\.includes\("SUPER_ADMIN"\)/);
  assert.match(vista, /no pueden deshabilitarse/);
  assert.match(vista, /no pueden eliminarse/);
});

test("la vista incluye carga, error, vacío y regreso interno", () => {
  assert.match(vista, /role="status"/);
  assert.match(vista, /role="alert"/);
  assert.match(vista, /<EmptyState/);
  assert.match(vista, /navigate\("\/dashboard"\)/);
});

test("ningún contrato frontend devuelve una clave temporal", () => {
  assert.doesNotMatch(api, /claveTemporal/);
  assert.doesNotMatch(leer("src/app/views/PersonalView.tsx"), /\.claveTemporal/);
  assert.doesNotMatch(leer("src/app/views/MatriculaView.tsx"), /\.claveTemporal/);
});

test("activación y recuperación usan enlaces opacos y rutas públicas dedicadas", () => {
  assert.match(auth, /\/api\/auth\/recuperacion\/solicitar/);
  assert.match(auth, /\/api\/auth\/activacion\/completar/);
  assert.match(auth, /\/api\/auth\/recuperacion\/completar/);
  assert.match(rootApp, /pathname === "\/activar-cuenta"/);
  assert.match(rootApp, /pathname === "\/restablecer-clave"/);
  assert.match(rootApp, /onOcultarToken/);
});

test("matrícula y gestión muestran el enlace de un solo uso en modo administrativo", () => {
  assert.match(api, /canalActivacion: "EMAIL" \| "ADMIN_LINK" \| "BOTH"/);
  assert.match(api, /enlaceActivacion: string \| null/);
  assert.match(matricula, /Copiar enlace de activación/);
  assert.match(matricula, /saved\.enlaceActivacion/);
  assert.match(vista, /resultado\.enlaceCredencial/);
  assert.match(vista, /Copiar enlace/);
});

test("la interfaz no presenta la cédula como contraseña", () => {
  for (const ruta of [
    "src/app/views/PersonalView.tsx",
    "src/app/views/MatriculaView.tsx",
    "src/app/views/GestionCuentasView.tsx",
  ]) {
    const contenido = leer(ruta);
    assert.doesNotMatch(contenido, /contrase(?:ña|na)[^\n]{0,100}c[eé]dula|c[eé]dula[^\n]{0,100}contrase(?:ña|na)/i);
  }
});

test("Personal agrupa materias automáticamente por docente y pagina listas grandes", () => {
  const personal = leer("src/app/views/PersonalView.tsx");
  assert.match(personal, /DOCENTES_POR_PAGINA = 6/);
  assert.match(personal, /const gruposDocentes = useMemo/);
  assert.match(personal, /materiasUnicas: grupo\.idsMateria\.size/);
  assert.match(personal, /aria-expanded=\{abierto\}/);
  assert.match(personal, /Conteo automático por materia/);
});

test("Nginx solo acepta la identidad Cloudflare del conector dedicado", () => {
  assert.match(nginx, /set_real_ip_from 172\.30\.20\.3;/);
  assert.match(nginx, /real_ip_header CF-Connecting-IP;/);
  assert.match(nginx, /proxy_set_header X-Forwarded-For \$remote_addr;/);
  assert.match(nginx, /proxy_set_header CF-Connecting-IP "";/);
  assert.doesNotMatch(nginx, /map \$http_cf_connecting_ip/);
});

test("el build conserva todo CSS referenciado por los módulos diferidos", () => {
  assert.doesNotMatch(viteConfig, /delete context\.bundle\[fileName\]/);
  assert.match(viteConfig, /function validateBundleReferences/);
  assert.match(viteConfig, /El bundle referencia assets ausentes/);
});
