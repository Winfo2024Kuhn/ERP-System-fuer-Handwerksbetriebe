/**
 * Bringt Name und Rolle auf einer Karte unter, mit denselben Regeln wie `KartenText.java` fürs PDF:
 * erst auf zwei Zeilen umbrechen, dann bis 70 % verkleinern, dann mit „…“ kürzen. Maße in Punkt.
 */

export const ROLLE_ANTEIL = 0.8;
export const ZEILENHOEHE = 1.2;
const ZEILEN = 2;
const KLEINSTE_PROZENT = 70;
const SCHRITT_PROZENT = 5;
const VERSUCHE = [[2, 2], [2, 1], [1, 1], [2, 0], [1, 0]] as const;

export interface TextZeile {
  text: string;
  groesse: number;
  fett: boolean;
}

/** Breite eines Textes im Verhältnis zur Schriftgröße. */
export type TextMesser = (text: string, fett: boolean) => number;

export function setzeKartenText(
  name: string, rolle: string | null, groesse: number, breite: number, hoehe: number, messen: TextMesser,
): TextZeile[] {
  const breiteVon = (z: TextZeile) => messen(z.text, z.fett) * z.groesse;
  const gesamtHoehe = (zeilen: TextZeile[]) => zeilen.reduce((summe, z) => summe + z.groesse * ZEILENHOEHE, 0);

  const umbrochen = (text: string | null, fett: boolean, pt: number): TextZeile[] => {
    const woerter = text?.trim().split(/\s+/).filter(Boolean) ?? [];
    const zeilen: TextZeile[] = [];
    for (const wort of woerter) {
      const letzte = zeilen[zeilen.length - 1];
      const verlaengert = letzte && { ...letzte, text: `${letzte.text} ${wort}` };
      if (verlaengert && breiteVon(verlaengert) <= breite) zeilen[zeilen.length - 1] = verlaengert;
      else zeilen.push({ text: wort, groesse: pt, fett });
    }
    return zeilen;
  };

  const kuerze = (zeile: TextZeile, faelltWeg: boolean): TextZeile => {
    if (!faelltWeg && breiteVon(zeile) <= breite) return zeile;
    let rest = zeile.text;
    while (rest && breiteVon({ ...zeile, text: `${rest}…` }) > breite) rest = rest.slice(0, -1).trimEnd();
    return { ...zeile, text: `${rest}…` };
  };
  const hoechstens = (anzahl: number, zeilen: TextZeile[]) => zeilen
    .slice(0, anzahl)
    .map((z, i) => kuerze(z, i === anzahl - 1 && zeilen.length > anzahl));

  for (let prozent = 100; prozent >= KLEINSTE_PROZENT; prozent -= SCHRITT_PROZENT) {
    const pt = groesse * prozent / 100;
    const oben = umbrochen(name, true, pt);
    const unten = umbrochen(rolle, false, pt * ROLLE_ANTEIL);
    const alle = [...oben, ...unten];
    if (oben.length <= ZEILEN && unten.length <= ZEILEN && alle.every((z) => breiteVon(z) <= breite) && gesamtHoehe(alle) <= hoehe) return alle;
  }
  const pt = groesse * KLEINSTE_PROZENT / 100;
  let ergebnis: TextZeile[] = [];
  for (const [nameZeilen, rollenZeilen] of VERSUCHE) {
    const oben = hoechstens(nameZeilen, umbrochen(name, true, pt));
    ergebnis = [...oben, ...hoechstens(oben.length ? rollenZeilen : 1, umbrochen(rolle, false, pt * ROLLE_ANTEIL))];
    if (gesamtHoehe(ergebnis) <= hoehe) break;
  }
  return ergebnis;
}

/** Schriftgröße in Pixeln, in der gemessen und gezeichnet wird (siehe `BlattText`). */
export const MESS_GROESSE = 100;

/** Schriften des PDFs, geladen von `useBlattSchrift`. */
export const SCHRIFTEN = {
  normal: { familie: "'Open Sans', sans-serif", gewicht: 400 },
  fett: { familie: "'Open Sans', sans-serif", gewicht: 700 },
  titel: { familie: "'Montserrat', sans-serif", gewicht: 600 },
} as const;
export type Schnitt = keyof typeof SCHRIFTEN;

const breiten = new Map<string, number>();
let leinwand: CanvasRenderingContext2D | null | undefined;

/** Nach dem Laden der Schriften gelten die mit der Ersatzschrift gemessenen Breiten nicht mehr. */
export const vergissBreiten = () => breiten.clear();

/** Breite in der Schrift des Blatts, wie im PDF ohne Unterschneidung; ohne Canvas (Tests) mit einem Mittelwert. */
export function messeText(text: string, schnitt: Schnitt): number {
  const schluessel = `${schnitt}|${text}`;
  const bekannt = breiten.get(schluessel);
  if (bekannt !== undefined) return bekannt;
  if (leinwand === undefined) {
    leinwand = typeof CanvasRenderingContext2D === 'undefined' ? null : document.createElement('canvas').getContext('2d');
  }
  let breite = text.length * 0.55;
  if (leinwand) {
    leinwand.font = `${SCHRIFTEN[schnitt].gewicht} ${MESS_GROESSE}px ${SCHRIFTEN[schnitt].familie}`;
    leinwand.fontKerning = 'none';
    breite = leinwand.measureText(text).width / MESS_GROESSE;
  }
  if (breiten.size > 5000) breiten.clear();
  breiten.set(schluessel, breite);
  return breite;
}

/** Messer für Karten: der Name fett, die Rolle normal. */
export const messeKarte: TextMesser = (text, fett) => messeText(text, fett ? 'fett' : 'normal');
