import { BRANDING } from "../branding";

export function AeroBrand() {
  return (
    <span className="aero-brand">
      <img src="/favicon.svg" alt="" width="44" height="44" />
      <span>
        <strong>SAGAB</strong>
        <small>{BRANDING.institucion}</small>
      </span>
    </span>
  );
}
