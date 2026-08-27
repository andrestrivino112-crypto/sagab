# Checklist de desarrollo SAGAB

## Antes de modificar SAGAB

- [ ] Ejecutar `git status`, `git branch --show-current` y revisar últimos commits.
- [ ] Crear rama/punto de restauración sin incluir cambios ajenos.
- [ ] Leer `AGENTS.md`, manual técnico, RF y flujo completo del módulo.
- [ ] Ejecutar línea base de tests/typecheck/build relevantes.
- [ ] Identificar actores, ownership, PII, transacciones, constraints e índices.
- [ ] Revisar dependencias y buscar usos con `rg` antes de borrar/agregar.
- [ ] Reproducir el problema con datos no sensibles y, si puede, un test.

## Al desarrollar

- [ ] Mantener Controller → Service → Repository; DTO, no entidades públicas.
- [ ] Validar null, tamaño, formato, rango, fecha y colección.
- [ ] Aplicar RBAC y propiedad del recurso; probar actor ajeno.
- [ ] Parametrizar SQL; evitar N+1; paginar/acotar listados.
- [ ] Usar transacción/lock cuando dos peticiones puedan competir.
- [ ] Mantener DB/JPA/API/TypeScript sincronizados.
- [ ] Mostrar carga, error, vacío, éxito, foco y comportamiento móvil.
- [ ] No registrar tokens, claves, cédulas, archivos ni cuerpos sensibles.
- [ ] Compensar o limpiar archivos si la transacción DB falla.
- [ ] Escribir pruebas y actualizar documentación/RF.

## Antes de hacer commit

- [ ] `cd backend && mvn clean test`
- [ ] `cd frontend && npm run type-check`
- [ ] `cd frontend && npm run lint`
- [ ] `cd frontend && npm run test:super-admin`
- [ ] `cd frontend && npm run build`
- [ ] `cd frontend && npm audit`
- [ ] `bash -n database/setup_db.sh deploy/docker/init-db.sh`
- [ ] `docker compose --env-file .env config --quiet`
- [ ] Revisar `git diff --check`, diff completo, nuevos binarios y lockfiles.
- [ ] Buscar secretos/datos reales y confirmar que `.env` esté ignorado.
- [ ] Confirmar que no se relajaron tests ni seguridad para obtener verde.
- [ ] Escribir `NO VERIFICADO` para cualquier comprobación no ejecutada.

## Antes de producción

- [ ] Secretos únicos desde gestor; cuentas bootstrap/demostración rotadas o inactivas.
- [ ] Migración probada sobre copia y base vacía; rollback documentado.
- [ ] Backup DB + storage y restauración completa ensayados.
- [ ] PostgreSQL privado; roles mínimos; TLS/Access/rate limit.
- [ ] Túnel Cloudflare nombrado; dominio y política Access aprobados.
- [ ] Healthcheck, logs centralizados, alertas, espacio y retención.
- [ ] Auditoría/privacidad de menores aprobadas institucionalmente.
- [ ] Smoke tests de login, rol propio/ajeno, módulos, PDFs y uploads.
- [ ] Versiones/imágenes fijadas y escaneo SCA/SAST/container ejecutado.
- [ ] Ventana, responsable, comunicación, rollback y verificación posterior acordados.
