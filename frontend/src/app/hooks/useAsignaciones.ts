import { useCallback, useEffect, useRef, useState } from "react";
import { ApiError } from "../../api/client";
import { asignaciones as asignacionesApi, type AsignacionOpcion } from "../../api/sagab";
import { EVENTO_CLASE_ACTIVA, guardarClaseActiva, leerClaseActiva } from "../contextoDocente";

/**
 * Carga las asignaciones (materia+paralelo+período) del docente autenticado y preselecciona
 * la del período activo (o la primera si no hay ninguna activa).
 */
export function useAsignaciones() {
  const [opciones, setOpciones] = useState<AsignacionOpcion[]>([]);
  const [idAsignacion, setIdAsignacionInterna] = useState<number | "">(() => leerClaseActiva() ?? "");
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const solicitudActual = useRef(0);

  const invalidarSolicitud = useCallback(() => {
    solicitudActual.current++;
  }, []);

  const recargar = useCallback(async () => {
    const solicitud = ++solicitudActual.current;
    setLoading(true);
    setError(null);
    try {
      const lista = await asignacionesApi.mias();
      if (solicitud !== solicitudActual.current) return;
      setOpciones(lista);
      const guardada = leerClaseActiva();
      const resuelta: number | "" = guardada != null && lista.some(a => a.idAsignacion === guardada)
        ? guardada
        : lista.find(a => a.periodoActivo)?.idAsignacion ?? lista[0]?.idAsignacion ?? "";
      setIdAsignacionInterna(resuelta);
      const resueltaNumero = typeof resuelta === "number" ? resuelta : null;
      if (resueltaNumero !== guardada) guardarClaseActiva(resueltaNumero);
    } catch (e) {
      if (solicitud !== solicitudActual.current) return;
      setOpciones([]);
      setIdAsignacionInterna("");
      setError(e instanceof ApiError ? e.message : "No se pudieron cargar sus asignaciones.");
    } finally {
      if (solicitud === solicitudActual.current) setLoading(false);
    }
  }, []);

  useEffect(() => {
    void recargar();
    return invalidarSolicitud;
  }, [invalidarSolicitud, recargar]);

  useEffect(() => {
    const sincronizar = (evento: Event) => {
      const id = (evento as CustomEvent<number | null>).detail;
      setIdAsignacionInterna(id ?? "");
    };
    window.addEventListener(EVENTO_CLASE_ACTIVA, sincronizar);
    return () => window.removeEventListener(EVENTO_CLASE_ACTIVA, sincronizar);
  }, []);

  const setIdAsignacion = useCallback((id: number | "") => {
    setIdAsignacionInterna(id);
    guardarClaseActiva(id === "" ? null : id);
  }, []);

  const asignacion = opciones.find(a => a.idAsignacion === idAsignacion);

  return { opciones, idAsignacion, setIdAsignacion, asignacion, error, loading, recargar };
}
