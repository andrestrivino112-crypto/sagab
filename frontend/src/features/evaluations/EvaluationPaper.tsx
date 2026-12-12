import { useEffect, useRef, useState } from "react";
import { Printer } from "lucide-react";
import { Modal } from "../../app/components/Modal";
import { Btn } from "../../app/components/Btn";
import { evaluations, evaluationError } from "./api";

export function EvaluationPaper({ id, onClose }: { id?: number; onClose: () => void }) {
  const frame = useRef<HTMLIFrameElement>(null);
  const [html, setHtml] = useState("");
  const [lista, setLista] = useState(false);
  const [error, setError] = useState("");
  useEffect(() => {
    let vigente = true;
    const urls: string[] = [];
    const cargar = async () => {
      const blob = await evaluations.hoja(id);
      const documento = new DOMParser().parseFromString(await blob.text(), "text/html");
      // El documento se imprime también con almacenamiento privado en S3 o en disco.
      // Reutilizamos cada imagen durante esta vista y liberamos las URLs al cerrarla.
      const imagenes = new Map<number, string>();
      for (const imagen of documento.querySelectorAll<HTMLImageElement>("img[data-archivo]")) {
        if (!vigente || !id) return;
        const archivo = Number(imagen.dataset.archivo);
        let url = imagenes.get(archivo);
        if (!url) {
          const contenido = await evaluations.imagenHoja(id, archivo);
          if (!vigente) return;
          url = URL.createObjectURL(contenido);
          urls.push(url); imagenes.set(archivo, url);
        }
        imagen.src = url;
      }
      if (vigente) setHtml("<!doctype html>" + documento.documentElement.outerHTML);
    };
    void cargar().catch(e => { if (vigente) setError(evaluationError(e)); });
    return () => { vigente = false; urls.forEach(url => URL.revokeObjectURL(url)); };
  }, [id]);

  return <Modal title={id ? "Evaluación para imprimir" : "Plantilla para prueba a mano"} size="xl" onClose={onClose}>
    <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
      <p className="text-sm text-slate-600">Hoja A4 para completar a mano. Puedes imprimirla o guardarla como PDF.</p>
      <Btn type="button" disabled={!lista || !!error} onClick={() => frame.current?.contentWindow?.print()}><Printer size={16} />Imprimir</Btn>
    </div>
    {error && <p role="alert" className="rounded-lg bg-red-50 p-3 text-red-800">{error}</p>}
    {!lista && !error && <p role="status" className="text-sm text-slate-600">Preparando hoja…</p>}
    {html && <iframe title="Vista previa de la hoja A4" ref={frame} srcDoc={html} sandbox="allow-same-origin allow-modals"
      onLoad={() => {
        const imgs = frame.current?.contentDocument?.images;
        if (imgs && Array.from(imgs).some(i => !i.naturalWidth)) setError("No se pudo cargar una imagen de la evaluación.");
        else setLista(true);
      }}
      className="h-[60vh] w-full rounded-lg border border-slate-200 bg-white" />}
  </Modal>;
}
