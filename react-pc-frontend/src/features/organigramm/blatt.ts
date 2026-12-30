import type { BlattAusrichtung, BlattFormat, OrganigrammInhalt, Punkt, Rechteck } from './typen';

const QUER: Record<BlattFormat, readonly [number, number]> = {
  A4: [297, 210], A3: [420, 297], A2: [594, 420], A1: [841, 594],
};

export const BLATT_FORMATE: readonly BlattFormat[] = ['A4', 'A3', 'A2', 'A1'];

export const SCHRIFT_MIN = 4;
export const SCHRIFT_MAX = 60;
/** Darunter liest man den Namen auf dem gedruckten Blatt kaum noch. */
export const LESBAR_AB_PT = 6;
export const KARTE_BREITE_MIN = 5;
export const KARTE_BREITE_MAX = 400;
export const KARTE_HOEHE_MIN = 3;
export const KARTE_HOEHE_MAX = 200;

export interface BlattMasse {
  breite: number;
  hoehe: number;
  /** Blattfaktor: kurze Seite im Verhältnis zu A4. */
  f: number;
  rand: number;
  kopf: number;
  fuss: number;
}

/** Zwei Nachkommastellen, wie der Vertrag sie vorsieht. */
export function runde(wert: number): number {
  return Math.round(wert * 100) / 100;
}

export function begrenze(wert: number, min: number, max: number): number {
  return Math.min(Math.max(wert, min), Math.max(min, max));
}

export function blattMasse(format: BlattFormat, ausrichtung: BlattAusrichtung): BlattMasse {
  const [lang, kurz] = QUER[format];
  const f = kurz / 210;
  return {
    breite: ausrichtung === 'QUER' ? lang : kurz,
    hoehe: ausrichtung === 'QUER' ? kurz : lang,
    f, rand: 10 * f, kopf: 28 * f, fuss: 14 * f,
  };
}

/** Der Bereich zwischen Kopf und Fußzeile, in dem Karten liegen dürfen. */
export function zeichenflaeche(format: BlattFormat, ausrichtung: BlattAusrichtung): Rechteck {
  const m = blattMasse(format, ausrichtung);
  return { x: m.rand, y: m.kopf, breite: m.breite - 2 * m.rand, hoehe: m.hoehe - m.kopf - m.fuss };
}

export function klemmeInFlaeche<T extends Rechteck>(karte: T, flaeche: Rechteck): T {
  const breite = Math.min(karte.breite, flaeche.breite);
  const hoehe = Math.min(karte.hoehe, flaeche.hoehe);
  return {
    ...karte, breite, hoehe,
    x: runde(begrenze(karte.x, flaeche.x, flaeche.x + flaeche.breite - breite)),
    y: runde(begrenze(karte.y, flaeche.y, flaeche.y + flaeche.hoehe - hoehe)),
  };
}

/** Das kleinste Rechteck um alle übergebenen. */
export function umfang(rechtecke: readonly Rechteck[]): Rechteck | null {
  if (rechtecke.length === 0) return null;
  let links = Infinity, oben = Infinity, rechts = -Infinity, unten = -Infinity;
  for (const r of rechtecke) {
    links = Math.min(links, r.x);
    oben = Math.min(oben, r.y);
    rechts = Math.max(rechts, r.x + r.breite);
    unten = Math.max(unten, r.y + r.hoehe);
  }
  return { x: links, y: oben, breite: rechts - links, hoehe: unten - oben };
}

/**
 * Rechnet den Inhalt auf ein anderes Blatt um: Positionen, Größen, Schrift und Linien
 * mit demselben Faktor. Passt die Zeichnung im neuen Blatt nicht (Quer → Hoch), wird sie
 * so weit verkleinert, dass sie hineinpasst.
 */
export function umrechnen(inhalt: OrganigrammInhalt, format: BlattFormat, ausrichtung: BlattAusrichtung): OrganigrammInhalt {
  if (inhalt.format === format && inhalt.ausrichtung === ausrichtung) return inhalt;
  const vorher = zeichenflaeche(inhalt.format, inhalt.ausrichtung);
  const nachher = zeichenflaeche(format, ausrichtung);
  const zeichnung = umfang(inhalt.karten);
  let faktor = blattMasse(format, ausrichtung).f / blattMasse(inhalt.format, inhalt.ausrichtung).f;
  if (zeichnung) faktor = Math.min(faktor, nachher.breite / zeichnung.breite, nachher.hoehe / zeichnung.hoehe);

  // Der Abstand der Zeichnung zur Mitte und nach oben bleibt im selben Verhältnis.
  const mitteVorher = vorher.x + vorher.breite / 2;
  const mitteNachher = nachher.x + nachher.breite / 2;
  let vx = mitteNachher - mitteVorher * faktor;
  let vy = nachher.y - vorher.y * faktor;
  if (zeichnung) {
    const x = zeichnung.x * faktor + vx;
    const y = zeichnung.y * faktor + vy;
    vx += begrenze(x, nachher.x, nachher.x + nachher.breite - zeichnung.breite * faktor) - x;
    vy += begrenze(y, nachher.y, nachher.y + nachher.hoehe - zeichnung.hoehe * faktor) - y;
  }
  const punkt = (p: Punkt): Punkt => ({ x: runde(p.x * faktor + vx), y: runde(p.y * faktor + vy) });
  return {
    ...inhalt, format, ausrichtung,
    schriftPt: Math.round(begrenze(inhalt.schriftPt * faktor, SCHRIFT_MIN, SCHRIFT_MAX) * 10) / 10,
    karten: inhalt.karten.map((k) => klemmeInFlaeche({
      ...k, ...punkt(k),
      breite: runde(begrenze(k.breite * faktor, KARTE_BREITE_MIN, KARTE_BREITE_MAX)),
      hoehe: runde(begrenze(k.hoehe * faktor, KARTE_HOEHE_MIN, KARTE_HOEHE_MAX)),
    }, nachher)),
    verbindungen: inhalt.verbindungen.map((v) => ({ ...v, punkte: v.punkte.map(punkt) })),
  };
}

/** Hinweis, wenn der Name auf dem gewählten Blatt zu klein gedruckt würde. */
export function lesbarkeitsHinweis(inhalt: Pick<OrganigrammInhalt, 'format' | 'schriftPt'>): string | null {
  if (inhalt.schriftPt >= LESBAR_AB_PT) return null;
  const f = blattMasse(inhalt.format, 'QUER').f;
  const besser = BLATT_FORMATE
    .slice(BLATT_FORMATE.indexOf(inhalt.format) + 1)
    .find((format) => inhalt.schriftPt * blattMasse(format, 'QUER').f / f >= LESBAR_AB_PT);
  return besser
    ? `Auf ${inhalt.format} schlecht lesbar, nimm ${besser}.`
    : `Auf ${inhalt.format} schlecht lesbar, stell die Schrift größer.`;
}
