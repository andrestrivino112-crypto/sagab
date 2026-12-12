import { useState, type FormEvent } from "react";
import { ApiError } from "../../api/client";
import { matriculas } from "../../api/sagab";

type Resultado = Awaited<ReturnType<typeof matriculas.importar>>;

/** Matrícula masiva por CSV. El servidor guarda todo el archivo o nada. */
export function ImportarMatriculas() {
  const [archivo, setArchivo] = useState<File | null>(null);
  const [cargando, setCargando] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [resultado, setResultado] = useState<Resultado | null>(null);

  const enviar = async (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    if (!archivo) return;
    const formulario = e.currentTarget;
    setCargando(true);
    setError(null);
    setResultado(null);
    try {
      setResultado(await matriculas.importar(archivo));
      setArchivo(null);
      formulario.reset();
    } catch (err) {
      setError(err instanceof ApiError ? err.message : "No se pudo importar el archivo. Revise la nómina antes de reintentar.");
    } finally {
      setCargando(false);
    }
  };

  return (
    <div className="card shadow-sm mb-3">
      <h2 className="card-header bg-white h6 mb-0">Matrícula masiva (CSV)</h2>
      <form className="card-body d-flex flex-column gap-2" onSubmit={enviar}>
        <p className="small mb-0">
          Hasta 100 estudiantes por archivo, en UTF-8. Si una fila tiene errores no se guarda ninguna.{" "}
          <a href="/ejemplo-matriculas.csv" download>Descargar CSV de ejemplo</a>
        </p>
        <label className="form-label small mb-0" htmlFor="csv-matriculas">Archivo CSV</label>
        <input id="csv-matriculas" type="file" accept=".csv,text/csv" className="form-control" disabled={cargando}
          onChange={e => { setArchivo(e.target.files?.[0] ?? null); setError(null); }} />
        <button type="submit" className="btn btn-primary align-self-start" disabled={!archivo || cargando}>
          {cargando ? "Importando…" : "Importar matrículas"}
        </button>
        {error && <div role="alert" className="alert alert-danger small mb-0">{error}</div>}
        {resultado && (
          <div role="status" className="alert alert-success small mb-0">
            <strong>{resultado.total} matrícula(s) registrada(s).</strong>
            <ul className="mb-0 mt-1">
              {resultado.matriculas.map(m => (
                <li key={m.idEstudiante}>
                  {m.codigo} · {m.usuarioEstudiante}
                  {m.enlaceActivacion && (
                    <> · <a href={m.enlaceActivacion} target="_blank" rel="noopener noreferrer">enlace de activación</a></>
                  )}
                </li>
              ))}
            </ul>
          </div>
        )}
      </form>
    </div>
  );
}
