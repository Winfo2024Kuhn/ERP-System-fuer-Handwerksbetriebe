import { memo, useMemo } from 'react';
import { anzeigeName, anzeigeRolle, istUnbesetzt } from '../karten';
import { messeKarte, setzeKartenText, ZEILENHOEHE } from '../kartenText';
import type { Karte, KartenStil } from '../typen';
import { useBlattSchrift } from './blattSchrift';
import { BlattText } from './BlattText';

const PT_JE_MM = 72 / 25.4;
/** Grundlinie innerhalb einer Zeile, gemessen von oben (wie im PDF). */
const GRUNDLINIE = 0.88;

interface Aussehen {
  flaeche: string;
  rand: string;
  name: string;
  rolle: string;
}

const AUSSEHEN: Record<KartenStil | 'OFFEN', Aussehen> = {
  KRAEFTIG: { flaeche: 'var(--org-farbe)', rand: 'var(--org-farbe)', name: 'var(--org-schrift)', rolle: 'var(--org-schrift)' },
  HELL: { flaeche: 'var(--org-hell)', rand: 'var(--org-farbe)', name: '#1e293b', rolle: '#475569' },
  SCHLICHT: { flaeche: '#ffffff', rand: '#94a3b8', name: '#1e293b', rolle: '#475569' },
  OFFEN: { flaeche: '#ffffff', rand: '#64748b', name: '#475569', rolle: '#475569' },
};

interface KartenBildProps {
  karte: Karte;
  schriftPt: number;
  f: number;
  /** Beim Umbenennen steht dort das Eingabefeld. */
  ohneText?: boolean;
}

/** Eine Karte als SVG in Millimetern, Maße und Farben wie `KartenZeichner.java`. */
export const KartenBild = memo(function KartenBild({ karte, schriftPt, f, ohneText }: KartenBildProps) {
  const { breite, hoehe } = karte;
  const offen = istUnbesetzt(karte);
  const aussehen = AUSSEHEN[offen ? 'OFFEN' : karte.stil];
  const innen = Math.min(1.5 * f, Math.min(breite, hoehe) / 6);
  const textBreite = breite - 2 * innen;
  const name = anzeigeName(karte);
  const rolle = anzeigeRolle(karte);
  const schriftDa = useBlattSchrift();
  const zeilen = useMemo(() => {
    void schriftDa; // Neu setzen, sobald die Schrift geladen ist.
    const gesetzt = setzeKartenText(name, rolle, schriftPt, textBreite * PT_JE_MM, (hoehe - 2 * innen) * PT_JE_MM, messeKarte)
      .map((z) => ({ ...z, groesse: z.groesse / PT_JE_MM }));
    let oben = (hoehe - gesetzt.reduce((summe, z) => summe + z.groesse * ZEILENHOEHE, 0)) / 2;
    return gesetzt.map((z) => {
      const y = oben + z.groesse * ZEILENHOEHE * GRUNDLINIE;
      oben += z.groesse * ZEILENHOEHE;
      return { ...z, y };
    });
  }, [name, rolle, schriftPt, textBreite, hoehe, innen, schriftDa]);
  const ecke = Math.min(1.5 * f, breite / 2, hoehe / 2);

  return (
    <g>
      <rect width={breite} height={hoehe} rx={ecke} style={{ fill: aussehen.flaeche }} />
      <rect
        width={breite} height={hoehe} rx={ecke} fill="none" strokeWidth={0.35 * f}
        strokeDasharray={offen ? `${1.6 * f} ${1.1 * f}` : undefined} style={{ stroke: aussehen.rand }}
      />
      {!ohneText && zeilen.map((z, i) => (
        <BlattText key={i} x={breite / 2} y={z.y} groesse={z.groesse} anker="middle" schnitt={z.fett ? 'fett' : 'normal'} farbe={z.fett ? aussehen.name : aussehen.rolle}>
          {z.text}
        </BlattText>
      ))}
    </g>
  );
});
