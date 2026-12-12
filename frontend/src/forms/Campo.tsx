import { AlertCircle } from "lucide-react";
import { cloneElement, isValidElement, useId, type ReactElement, type ReactNode } from "react";

export const CONTROL =
  "mt-1 block w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm outline-none "
  + "focus:border-[#2E75B6] focus:ring-2 focus:ring-[#2E75B6]/20 aria-[invalid=true]:border-red-600 aria-[invalid=true]:bg-red-50";

export function MensajeError({ id, children }: { id?: string; children?: ReactNode }) {
  if (!children) return null;
  return (
    <p id={id} role="alert" className="mt-1 flex items-start gap-1 text-xs font-medium text-red-700">
      <AlertCircle size={12} className="mt-0.5 shrink-0" aria-hidden="true" />{children}
    </p>
  );
}

/** Etiqueta + control + mensaje del campo, con las relaciones ARIA correspondientes. */
export function Campo({ label, error, hint, className = "", children }: {
  label: ReactNode; error?: string; hint?: ReactNode; className?: string; children: ReactElement;
}) {
  const id = `campo-${useId()}`;
  const control = isValidElement(children)
    ? cloneElement(children as ReactElement<Record<string, unknown>>, {
        id,
        "aria-invalid": error ? true : undefined,
        "aria-describedby": error ? `${id}-error` : undefined,
      })
    : children;
  return (
    <div className={className}>
      <label htmlFor={id} className="block text-sm font-medium text-slate-700">{label}</label>
      {control}
      <MensajeError id={`${id}-error`}>{error}</MensajeError>
      {!error && hint && <p className="mt-1 text-xs text-slate-500">{hint}</p>}
    </div>
  );
}
