import { memo } from 'react';
import { formatDatum, heuteIso } from '../../../lib/datum';
import { blattMasse } from '../blatt';
import { messeText, setzeKartenText, type Schnitt } from '../kartenText';
import type { BlattAusrichtung, BlattFormat } from '../typen';
import { useBlattSchrift } from './blattSchrift';
import { BlattText } from './BlattText';
import type { BlattLogo } from './useBlattLogo';

const PT_JE_MM = 72 / 25.4;

/** Eine Zeile, die bei Platzmangel kleiner und dann gekürzt wird, wie im PDF. */
function einzeilig(text: string, groesse: number, breite: number, schnitt: Schnitt) {
  return setzeKartenText(text, null, groesse * PT_JE_MM, breite * PT_JE_MM, groesse * PT_JE_MM * 1.2, (t) => messeText(t, schnitt))
    .map((z) => ({ text: z.text, groesse: z.groesse / PT_JE_MM }))[0];
}

interface BlattPapierProps {
  format: BlattFormat;
  ausrichtung: BlattAusrichtung;
  titel: string;
  firmenName: string;
  logo: BlattLogo | null;
  /** Datum in der Fußzeile, Standard heute. */
  datum?: string;
}

/** Papier mit Kopf (Logo, Titel, Linie) und Fußzeile, Maße wie `KopfUndFuss.java`. */
export const BlattPapier = memo(function BlattPapier({ format, ausrichtung, titel, firmenName, logo, datum }: BlattPapierProps) {
  useBlattSchrift(); // Nach dem Laden der Schrift neu messen.
  const { breite, hoehe, f } = blattMasse(format, ausrichtung);
  const rand = 10 * f;
  const rechts = breite - rand;
  const logoMass = logo && Math.min((55 * f) / logo.breite, (14 * f) / logo.hoehe);
  const logoBreite = logo && logoMass ? logo.breite * logoMass : 0;
  const titelX = rand + (logoBreite ? logoBreite + 6 * f : 0);
  const kopf = einzeilig(titel, 18 * f / PT_JE_MM, rechts - titelX, 'titel');
  const firma = einzeilig(firmenName, 8 * f / PT_JE_MM, (rechts - rand) / 2, 'normal');
  const fussY = hoehe - 10.5 * f;
  return (
    <g>
      <rect width={breite} height={hoehe} fill="#ffffff" />
      {logo && logoMass && <image href={logo.url} x={rand} y={rand + (14 * f - logo.hoehe * logoMass) / 2} width={logoBreite} height={logo.hoehe * logoMass} />}
      {kopf && <BlattText x={titelX} y={19.2 * f} groesse={kopf.groesse} schnitt="titel" farbe="var(--org-titel)">{kopf.text}</BlattText>}
      <line x1={rand} x2={rechts} y1={26 * f} y2={26 * f} strokeWidth={0.6 * f} style={{ stroke: 'var(--org-farbe)' }} />
      {firma && <BlattText x={rand} y={fussY} groesse={firma.groesse} farbe="#64748b">{firma.text}</BlattText>}
      <BlattText x={rechts} y={fussY} groesse={8 * f / PT_JE_MM} anker="end" farbe="#64748b">{`Stand ${formatDatum(datum ?? heuteIso())}`}</BlattText>
    </g>
  );
});
