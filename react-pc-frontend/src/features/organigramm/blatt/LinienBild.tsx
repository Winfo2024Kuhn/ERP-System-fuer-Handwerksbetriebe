import { memo } from 'react';
import { linienPfad } from '../linienPfad';
import type { Verbindung } from '../typen';
import { LINIEN_FARBE, LINIEN_RUNDUNG, LINIEN_STAERKE, strichMuster } from './linienStil';

/** Eine Linie in Millimetern für die Ansicht ohne Editor. */
export const LinienBild = memo(function LinienBild({ verbindung, f }: { verbindung: Verbindung; f: number }) {
  return (
    <path
      d={linienPfad(verbindung.punkte, LINIEN_RUNDUNG * f)} fill="none" stroke={LINIEN_FARBE}
      strokeWidth={LINIEN_STAERKE * f} strokeDasharray={strichMuster(verbindung.linie, f)}
    />
  );
});
