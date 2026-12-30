import { begrenze, runde } from './blatt';
import type { Karte, KartenSeite, Punkt, Rechteck, Verbindung } from './typen';

/**
 * Rechtwinklige Linienführung als reine Rechnung. Bildschirm und PDF zeichnen genau diese
 * Punkte, deshalb wird hier und nirgends sonst entschieden, wie eine Linie läuft.
 */

const RICHTUNG: Record<KartenSeite, Punkt> = {
  OBEN: { x: 0, y: -1 }, RECHTS: { x: 1, y: 0 }, UNTEN: { x: 0, y: 1 }, LINKS: { x: -1, y: 0 },
};
/** So weit läuft eine Linie gerade aus der Karte, auf A4 gerechnet. */
const STUMMEL = 4;

export const GEGENSEITE: Record<KartenSeite, KartenSeite> = { OBEN: 'UNTEN', UNTEN: 'OBEN', LINKS: 'RECHTS', RECHTS: 'LINKS' };

export function anker(r: Rechteck, seite: KartenSeite): Punkt {
  const richtung = RICHTUNG[seite];
  return {
    x: runde(r.x + (r.breite / 2) * (1 + richtung.x)),
    y: runde(r.y + (r.hoehe / 2) * (1 + richtung.y)),
  };
}

function weiter(p: Punkt, seite: KartenSeite, weg: number): Punkt {
  const richtung = RICHTUNG[seite];
  return { x: runde(p.x + richtung.x * weg), y: runde(p.y + richtung.y * weg) };
}

/** Wie weit liegt `ziel` in Richtung der Seite vor `start`? Negativ heißt dahinter. */
function voraus(start: Punkt, seite: KartenSeite, ziel: Punkt): number {
  const richtung = RICHTUNG[seite];
  return (ziel.x - start.x) * richtung.x + (ziel.y - start.y) * richtung.y;
}

/** Entfernt doppelte Punkte und Punkte auf gerader Strecke; null, wenn die Linie auf sich selbst zurückläuft. */
function vereinfache(punkte: readonly Punkt[]): Punkt[] | null {
  const ergebnis: Punkt[] = [];
  for (const p of punkte) {
    const letzter = ergebnis[ergebnis.length - 1];
    if (letzter && letzter.x === p.x && letzter.y === p.y) continue;
    const davor = ergebnis[ergebnis.length - 2];
    if (davor && letzter) {
      const gerade = (davor.x === letzter.x && letzter.x === p.x) || (davor.y === letzter.y && letzter.y === p.y);
      if (gerade) {
        const zurueck = (letzter.x - davor.x) * (p.x - letzter.x) + (letzter.y - davor.y) * (p.y - letzter.y) < 0;
        if (zurueck) return null;
        ergebnis.pop();
      }
    }
    ergebnis.push(p);
  }
  return ergebnis;
}

function schneidet(a: Punkt, b: Punkt, r: Rechteck): boolean {
  const luft = 0.05;
  return Math.min(a.x, b.x) < r.x + r.breite - luft && Math.max(a.x, b.x) > r.x + luft
    && Math.min(a.y, b.y) < r.y + r.hoehe - luft && Math.max(a.y, b.y) > r.y + luft;
}

function bewerte(punkte: readonly Punkt[], von: Rechteck, nach: Rechteck): number {
  let laenge = 0;
  let treffer = 0;
  for (let i = 1; i < punkte.length; i++) {
    const [a, b] = [punkte[i - 1], punkte[i]];
    laenge += Math.abs(a.x - b.x) + Math.abs(a.y - b.y);
    if (schneidet(a, b, von)) treffer++;
    if (schneidet(a, b, nach)) treffer++;
  }
  return laenge + punkte.length * 3 + treffer * 100_000;
}

/** Kürzester sinnvoller Weg zwischen zwei Karten mit möglichst wenig Knicken. */
export function linienZug(
  von: Rechteck, vonSeite: KartenSeite, nach: Rechteck, nachSeite: KartenSeite, stummel: number, ersterStummel?: number,
): Punkt[] {
  const start = anker(von, vonSeite);
  const ende = anker(nach, nachSeite);
  const zugewandt = GEGENSEITE[vonSeite] === nachSeite;
  const abstand = voraus(start, vonSeite, ende);

  // Der häufigste Fall: Karten sehen einander an. Eine Stufe, sonst eine gerade Linie.
  if (zugewandt && abstand > 0) {
    const knick = weiter(start, vonSeite, ersterStummel ?? abstand / 2);
    const senkrecht = vonSeite === 'UNTEN' || vonSeite === 'OBEN';
    const zug = vereinfache(senkrecht
      ? [start, knick, { x: ende.x, y: knick.y }, ende]
      : [start, knick, { x: knick.x, y: ende.y }, ende]);
    if (zug) return zug;
  }

  const a = weiter(start, vonSeite, ersterStummel ?? stummel);
  const b = weiter(ende, nachSeite, stummel);
  const xs = [a.x, b.x, runde((a.x + b.x) / 2), runde(Math.min(von.x, nach.x) - stummel), runde(Math.max(von.x + von.breite, nach.x + nach.breite) + stummel)];
  const ys = [a.y, b.y, runde((a.y + b.y) / 2), runde(Math.min(von.y, nach.y) - stummel), runde(Math.max(von.y + von.hoehe, nach.y + nach.hoehe) + stummel)];
  const wege: Punkt[][] = [];
  for (const x of xs) wege.push([{ x, y: a.y }, { x, y: b.y }]);
  for (const y of ys) wege.push([{ x: a.x, y }, { x: b.x, y }]);
  for (const x of xs) {
    for (const y of ys) {
      wege.push([{ x, y: a.y }, { x, y }, { x: b.x, y }]);
      wege.push([{ x: a.x, y }, { x, y }, { x, y: b.y }]);
    }
  }
  let bester: Punkt[] | null = null;
  let besteWertung = Infinity;
  for (const weg of wege) {
    const zug = vereinfache([start, a, ...weg, b, ende]);
    if (!zug || zug.length < 2) continue;
    const wertung = bewerte(zug, von, nach);
    if (wertung < besteWertung) {
      besteWertung = wertung;
      bester = zug;
    }
  }
  return bester ?? vereinfache([start, { x: start.x, y: ende.y }, ende]) ?? [start, ende];
}

const gruppenSchluessel = (v: Verbindung) => `${v.von}|${v.vonSeite}|${v.nachSeite}`;

/** Wo der gemeinsame Querbalken einer Geschwistergruppe liegt, als Weg ab der oberen Karte. */
function gemeinsamerWeg(von: Rechteck, gruppe: readonly Verbindung[], ziele: ReadonlyMap<string, Rechteck>, stummel: number): number | undefined {
  const { vonSeite, nachSeite } = gruppe[0];
  const start = anker(von, vonSeite);
  if (vonSeite === nachSeite) {
    // Schiene neben einem Stapel: vor der am weitesten vorstehenden Kante.
    let weg = stummel;
    for (const v of gruppe) {
      const ziel = ziele.get(v.nach);
      if (ziel) weg = Math.max(weg, voraus(start, vonSeite, anker(ziel, nachSeite)) + stummel);
    }
    return weg;
  }
  let naechstes = Infinity;
  for (const v of gruppe) {
    const ziel = ziele.get(v.nach);
    if (!ziel) continue;
    const weg = voraus(start, vonSeite, anker(ziel, GEGENSEITE[vonSeite]));
    if (weg > 0) naechstes = Math.min(naechstes, weg);
  }
  if (!Number.isFinite(naechstes)) return undefined;
  return GEGENSEITE[vonSeite] === nachSeite ? naechstes / 2 : begrenze(naechstes / 2, 0.5, naechstes);
}

/**
 * Rechnet Linienzüge neu. Mit `bewegt` nur die Linien an diesen Karten samt Geschwistern;
 * alle anderen behalten ihr Objekt, damit der Bildschirm sie nicht neu zeichnet.
 */
export function linienNachziehen(
  karten: readonly Karte[], verbindungen: Verbindung[], f: number, bewegt?: ReadonlySet<string>,
): Verbindung[] {
  const betroffen = new Set<string>();
  for (const v of verbindungen) {
    if (!bewegt || bewegt.has(v.von) || bewegt.has(v.nach) || v.punkte.length < 2) betroffen.add(gruppenSchluessel(v));
  }
  if (betroffen.size === 0) return verbindungen;

  const jeId = new Map<string, Rechteck>(karten.map((k) => [k.id, k]));
  const gruppen = new Map<string, Verbindung[]>();
  for (const v of verbindungen) {
    const schluessel = gruppenSchluessel(v);
    if (!betroffen.has(schluessel)) continue;
    const gruppe = gruppen.get(schluessel);
    if (gruppe) gruppe.push(v); else gruppen.set(schluessel, [v]);
  }
  const stummel = STUMMEL * f;
  const wege = new Map<string, number | undefined>();
  for (const [schluessel, gruppe] of gruppen) {
    const von = jeId.get(gruppe[0].von);
    if (von) wege.set(schluessel, gemeinsamerWeg(von, gruppe, jeId, stummel));
  }
  return verbindungen.map((v) => {
    const schluessel = gruppenSchluessel(v);
    const von = jeId.get(v.von);
    const nach = jeId.get(v.nach);
    if (!betroffen.has(schluessel) || !von || !nach) return v;
    return { ...v, punkte: linienZug(von, v.vonSeite, nach, v.nachSeite, stummel, wege.get(schluessel)) };
  });
}

/** Die einander zugewandten Seiten, wenn der Nutzer keine Seite vorgegeben hat. */
export function besteSeiten(von: Rechteck, nach: Rechteck): [KartenSeite, KartenSeite] {
  const dx = nach.x + nach.breite / 2 - (von.x + von.breite / 2);
  const dy = nach.y + nach.hoehe / 2 - (von.y + von.hoehe / 2);
  const untereinander = nach.y >= von.y + von.hoehe || von.y >= nach.y + nach.hoehe;
  if (untereinander) return dy >= 0 ? ['UNTEN', 'OBEN'] : ['OBEN', 'UNTEN'];
  return dx >= 0 ? ['RECHTS', 'LINKS'] : ['LINKS', 'RECHTS'];
}
