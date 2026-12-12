import { zodResolver } from "@hookform/resolvers/zod";
import { useForm, type DefaultValues, type FieldValues, type Path, type UseFormProps, type UseFormReturn } from "react-hook-form";
import type { z } from "zod";
import { ApiError } from "../api/client";

/**
 * Formulario reactivo con las mismas convenciones en todo SAGAB: valida mientras se escribe,
 * de modo que `formState.isValid` sirve para deshabilitar el botón de guardar.
 */
export function useFormulario<T extends FieldValues>(
  esquema: z.ZodType<unknown, T>,
  valoresIniciales: DefaultValues<T>,
  opciones: Omit<UseFormProps<T>, "resolver" | "defaultValues"> = {},
): UseFormReturn<T> {
  return useForm<T>({
    mode: "onChange",
    ...opciones,
    // raw: onSubmit recibe lo que escribió el usuario; zod solo valida.
    resolver: zodResolver(esquema, undefined, { raw: true }),
    defaultValues: valoresIniciales,
  });
}

/** Pinta en cada campo los errores que devolvió el back. Devuelve el mensaje general. */
export function aplicarErroresApi<T extends FieldValues>(
  form: UseFormReturn<T>,
  error: unknown,
  alias: Record<string, Path<T>> = {},
  porDefecto = "No se pudo completar la operación. Intente nuevamente.",
): string {
  if (!(error instanceof ApiError)) return porDefecto;
  const campos = form.getValues();
  Object.entries(error.errores).forEach(([campo, mensaje], i) => {
    const destino = alias[campo] ?? (campo in campos ? (campo as Path<T>) : undefined);
    if (destino) form.setError(destino, { type: "server", message: mensaje }, { shouldFocus: i === 0 });
  });
  return error.message;
}
