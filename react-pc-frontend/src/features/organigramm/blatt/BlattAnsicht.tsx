import { cn } from '../../../lib/utils';
import { blattMasse } from '../blatt';
import type { OrganigrammFirma, OrganigrammInhalt } from '../typen';
import { blattFarben } from './blattFarben';
import { BlattPapier } from './BlattPapier';
import { KartenBild } from './KartenBild';
import { LinienBild } from './LinienBild';
import { useBlattLogo } from './useBlattLogo';

interface BlattAnsichtProps {
  inhalt: OrganigrammInhalt;
  firma: OrganigrammFirma;
  /** Datum in der Fußzeile, z. B. bei einem festgehaltenen Stand. */
  datum?: string;
  beschriftung: string;
  className?: string;
}

/** Das Blatt als reines Bild: passt sich der Breite an und lässt sich nicht bearbeiten. */
export function BlattAnsicht({ inhalt, firma, datum, beschriftung, className }: BlattAnsichtProps) {
  const { breite, hoehe, f } = blattMasse(inhalt.format, inhalt.ausrichtung);
  const logo = useBlattLogo(firma.logoVorhanden);
  return (
    <svg
      viewBox={`0 0 ${breite} ${hoehe}`} role="img" aria-label={beschriftung} style={blattFarben(firma.farbe)}
      className={cn('block h-auto w-full rounded-sm bg-white shadow-sm ring-1 ring-slate-200', className)}
    >
      <BlattPapier format={inhalt.format} ausrichtung={inhalt.ausrichtung} titel={inhalt.titel} firmenName={firma.name} logo={logo} datum={datum} />
      {inhalt.verbindungen.map((v) => <LinienBild key={v.id} verbindung={v} f={f} />)}
      {inhalt.karten.map((k) => (
        <g key={k.id} transform={`translate(${k.x} ${k.y})`}>
          <KartenBild karte={k} schriftPt={inhalt.schriftPt} f={f} />
        </g>
      ))}
    </svg>
  );
}
