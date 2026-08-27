import { useEffect, useState } from "react";

/**
 * Fondo decorativo global inspirado en las ondas de PSP Vita y Frutiger Aero.
 * Son capas CSS estáticas movidas únicamente con transform: no descarga imágenes,
 * no usa canvas y no participa en el árbol de accesibilidad.
 */
export function AeroBackdrop() {
  const [movimientoActivo, setMovimientoActivo] = useState(false);

  useEffect(() => {
    if (window.matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    const activar = () => setMovimientoActivo(true);
    window.addEventListener("pointerdown", activar, { once: true, passive: true });
    window.addEventListener("keydown", activar, { once: true });
    return () => {
      window.removeEventListener("pointerdown", activar);
      window.removeEventListener("keydown", activar);
    };
  }, []);

  return (
    <div className={`sagab-aero-backdrop${movimientoActivo ? " sagab-aero-backdrop--motion" : ""}`} aria-hidden="true">
      <span className="sagab-aero-glow" />
      <span className="sagab-aero-bubbles" />
      <span className="sagab-aero-wave sagab-aero-wave--back" />
      <span className="sagab-aero-wave sagab-aero-wave--front" />
    </div>
  );
}
