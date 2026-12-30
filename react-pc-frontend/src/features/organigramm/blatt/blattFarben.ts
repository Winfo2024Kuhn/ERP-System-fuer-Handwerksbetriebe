import type { CSSProperties } from 'react';
import { pruefeHexFarbe, schriftFarbeAuf, titelFarbe, toenung } from '../farben';

/** Firmenfarbe als CSS-Variablen, nur für das Blatt. Der Hex-Wert ist vorher geprüft. */
export function blattFarben(firmenfarbe: string): CSSProperties {
  const farbe = pruefeHexFarbe(firmenfarbe);
  return {
    '--org-farbe': farbe,
    '--org-schrift': schriftFarbeAuf(farbe),
    '--org-titel': titelFarbe(farbe),
    '--org-hell': toenung(farbe, 0.08),
  } as CSSProperties;
}
