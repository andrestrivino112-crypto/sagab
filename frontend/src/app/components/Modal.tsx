import { useEffect, useId, useRef } from "react";
import { X } from "lucide-react";

/**
 * Overlay de diálogo compartido — mismo patrón que ya se repetía a mano en TareasView
 * ("Calificar entrega") y FinancialView ("Nueva obligación"): fixed inset-0 + fondo oscuro +
 * panel blanco centrado. Nuevos modales deberían usar este componente en vez de duplicarlo.
 */
export function Modal({ title, onClose, size = "md", children }: {
  title: string; onClose: () => void; size?: "sm" | "md" | "lg" | "xl"; children: React.ReactNode;
}) {
  const titleId = useId();
  const dialog = useRef<HTMLDivElement>(null);
  const close = useRef(onClose);
  useEffect(() => { close.current = onClose; }, [onClose]);
  const maxWidth = { sm: "max-w-sm", md: "max-w-md", lg: "max-w-2xl", xl: "max-w-5xl" }[size];

  useEffect(() => {
    const anterior = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    const overflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    const controles = () => Array.from(dialog.current?.querySelectorAll<HTMLElement>(
      'button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), a[href], [tabindex="0"]',
    ) ?? []).filter(element => element.getClientRects().length > 0);
    (controles()[0] ?? dialog.current)?.focus();
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") close.current();
      if (e.key !== "Tab") return;
      const opciones = controles();
      if (!opciones.length) { e.preventDefault(); dialog.current?.focus(); return; }
      const primero = opciones[0]; const ultimo = opciones[opciones.length - 1];
      if (e.shiftKey && (document.activeElement === primero || !dialog.current?.contains(document.activeElement))) { e.preventDefault(); ultimo.focus(); }
      else if (!e.shiftKey && (document.activeElement === ultimo || !dialog.current?.contains(document.activeElement))) { e.preventDefault(); primero.focus(); }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => { window.removeEventListener("keydown", onKeyDown); document.body.style.overflow = overflow; if (anterior?.isConnected) anterior.focus(); };
  }, []);

  return (
    <div ref={dialog} tabIndex={-1} className="fixed inset-0 z-50 flex items-end justify-center bg-black/45 p-0 backdrop-blur-[1px] sm:items-center sm:p-4" role="dialog" aria-modal="true" aria-labelledby={titleId}>
      <div className={`flex max-h-[94dvh] w-full flex-col rounded-t-2xl bg-white shadow-2xl sm:max-h-[90vh] sm:rounded-xl ${maxWidth}`}>
        <div className="flex flex-shrink-0 items-center justify-between border-b border-gray-200 px-4 py-3.5 sm:px-5 sm:py-4">
          <h2 id={titleId} className="text-sm font-semibold text-[#1A1A1A]">{title}</h2>
          <button type="button" onClick={onClose} aria-label="Cerrar"
            className="flex h-9 w-9 items-center justify-center rounded-lg text-gray-400 hover:bg-gray-100 hover:text-gray-600 focus:outline-none">
            <X size={18} aria-hidden="true" />
          </button>
        </div>
        <div className="overflow-y-auto p-4 sm:p-5">{children}</div>
      </div>
    </div>
  );
}
