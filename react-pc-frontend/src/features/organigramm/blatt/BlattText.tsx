import { MESS_GROESSE, SCHRIFTEN, type Schnitt } from '../kartenText';

interface BlattTextProps {
  x: number;
  y: number;
  /** Schriftgröße in Millimetern. */
  groesse: number;
  schnitt?: Schnitt;
  anker?: 'start' | 'middle' | 'end';
  farbe: string;
  children: string;
}

/** Text auf dem Blatt: gezeichnet in der Größe, in der `messeText` misst, und dann verkleinert, damit beides gleich breit läuft. */
export function BlattText({ x, y, groesse, schnitt = 'normal', anker = 'start', farbe, children }: BlattTextProps) {
  const { familie, gewicht } = SCHRIFTEN[schnitt];
  return (
    <text
      transform={`translate(${x} ${y}) scale(${groesse / MESS_GROESSE})`} fontSize={MESS_GROESSE} textAnchor={anker}
      style={{ fill: farbe, fontFamily: familie, fontWeight: gewicht, fontKerning: 'none', fontVariantLigatures: 'none' }}
    >
      {children}
    </text>
  );
}
