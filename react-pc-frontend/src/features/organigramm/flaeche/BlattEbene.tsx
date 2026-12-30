import { ViewportPortal } from '@xyflow/react';
import { memo } from 'react';
import { blattMasse, zeichenflaeche } from '../blatt';
import { BlattPapier } from '../blatt/BlattPapier';
import type { BlattLogo } from '../blatt/useBlattLogo';
import { PX_JE_MM, type Hilfslinie } from '../einrasten';
import type { OrganigrammFirma, OrganigrammInhalt } from '../typen';

interface BlattEbeneProps {
  blatt: Pick<OrganigrammInhalt, 'format' | 'ausrichtung' | 'titel'>;
  firma: OrganigrammFirma;
  logo: BlattLogo | null;
  /** Rasterweite in mm, null = kein Raster zeigen. */
  raster: number | null;
}

/** Das weiße Papier unter den Karten, mit Kopf, Fußzeile und Raster. */
export const BlattEbene = memo(function BlattEbene({ blatt, firma, logo, raster }: BlattEbeneProps) {
  const { breite, hoehe } = blattMasse(blatt.format, blatt.ausrichtung);
  const flaeche = zeichenflaeche(blatt.format, blatt.ausrichtung);
  return (
    <ViewportPortal>
      <svg
        data-testid="blatt" viewBox={`0 0 ${breite} ${hoehe}`} width={breite * PX_JE_MM} height={hoehe * PX_JE_MM}
        className="org-blatt" role="img" aria-label={`Blatt ${blatt.format} ${blatt.ausrichtung === 'QUER' ? 'quer' : 'hoch'}`}
      >
        <BlattPapier format={blatt.format} ausrichtung={blatt.ausrichtung} titel={blatt.titel} firmenName={firma.name} logo={logo} />
        {raster && (
          <>
            <defs>
              <pattern id="org-raster" width={raster} height={raster} patternUnits="userSpaceOnUse">
                <circle cx={0} cy={0} r={raster * 0.07} fill="#94a3b8" />
                <circle cx={raster} cy={0} r={raster * 0.07} fill="#94a3b8" />
                <circle cx={0} cy={raster} r={raster * 0.07} fill="#94a3b8" />
                <circle cx={raster} cy={raster} r={raster * 0.07} fill="#94a3b8" />
              </pattern>
            </defs>
            <rect x={flaeche.x} y={flaeche.y} width={flaeche.breite} height={flaeche.hoehe} fill="url(#org-raster)" opacity={0.7} />
          </>
        )}
      </svg>
    </ViewportPortal>
  );
});

/** Rote Hilfslinien, solange eine Karte einrastet. */
export function Hilfslinien({ linien }: { linien: readonly Hilfslinie[] }) {
  if (linien.length === 0) return null;
  return (
    <ViewportPortal>
      <svg className="org-hilfslinien" width={1} height={1} overflow="visible" data-testid="hilfslinien" aria-hidden="true">
        {linien.map((l, i) => (
          <line
            key={i} data-art={l.art} x1={l.x1 * PX_JE_MM} y1={l.y1 * PX_JE_MM} x2={l.x2 * PX_JE_MM} y2={l.y2 * PX_JE_MM}
            vectorEffect="non-scaling-stroke"
          />
        ))}
      </svg>
    </ViewportPortal>
  );
}
