import type { Rechteck } from './typen';

/** Magnetisches Einrasten als reine Rechnung in Millimetern. */

/** Bildschirmpixel je Millimeter bei 100 % Zoom. */
export const PX_JE_MM = 96 / 25.4;
/** Fangbereich am Bildschirm, unabhängig vom Zoom. */
const FANG_PX = 6;

export function fangbereichMm(zoom: number): number {
  return FANG_PX / (PX_JE_MM * zoom);
}

export interface Hilfslinie {
  art: 'AUSRICHTUNG' | 'ABSTAND';
  x1: number;
  y1: number;
  x2: number;
  y2: number;
}

export interface EinrastUmgebung {
  flaeche: Rechteck;
  blattMitteX: number;
  /** Rasterweite in mm, null = Raster aus. */
  raster: number | null;
  fang: number;
}

/** Eine Achse; die Rechnung ist für waagerecht und senkrecht dieselbe. */
interface Spanne {
  von: number;
  bis: number;
  querVon: number;
  querBis: number;
}

const spanneX = (r: Rechteck): Spanne => ({ von: r.x, bis: r.x + r.breite, querVon: r.y, querBis: r.y + r.hoehe });
const spanneY = (r: Rechteck): Spanne => ({ von: r.y, bis: r.y + r.hoehe, querVon: r.x, querBis: r.x + r.breite });
const mitte = (s: Spanne) => (s.von + s.bis) / 2;
const marken = (s: Spanne) => [s.von, mitte(s), s.bis];

const GLEICH = 0.02;

/** Kleinste Verschiebung, die eine Marke der bewegten Karte auf eine Marke einer anderen legt. */
function anKarten(bewegt: number[], andere: readonly Spanne[], fang: number): number | null {
  let beste: number | null = null;
  for (const spanne of andere) {
    for (const ziel of marken(spanne)) {
      for (const marke of bewegt) {
        const d = ziel - marke;
        if (Math.abs(d) <= fang && (beste === null || Math.abs(d) < Math.abs(beste))) beste = d;
      }
    }
  }
  return beste;
}

interface AbstandsTreffer {
  d: number;
  luecken: [number, number][];
}

/** Gleiche Abstände zu den Nachbarn in derselben Reihe bzw. Spalte. */
function gleicherAbstand(bewegt: Spanne, andere: readonly Spanne[], fang: number): AbstandsTreffer | null {
  const reihe = andere
    .filter((s) => s.querVon < bewegt.querBis && s.querBis > bewegt.querVon)
    .sort((a, b) => a.von - b.von);
  const groesse = bewegt.bis - bewegt.von;
  const treffer: AbstandsTreffer[] = [];
  const pruefe = (von: number, luecken: [number, number][]) => {
    const d = von - bewegt.von;
    if (Math.abs(d) <= fang) treffer.push({ d, luecken });
  };
  for (let i = 0; i < reihe.length - 1; i++) {
    const [a, b] = [reihe[i], reihe[i + 1]];
    const luecke = b.von - a.bis;
    if (luecke <= 0) continue;
    pruefe(b.bis + luecke, [[a.bis, b.von], [b.bis, b.bis + luecke]]);
    pruefe(a.von - luecke - groesse, [[a.von - luecke, a.von], [a.bis, b.von]]);
    const rest = luecke - groesse;
    if (rest > 0) {
      const von = a.bis + rest / 2;
      pruefe(von, [[a.bis, von], [von + groesse, b.von]]);
    }
  }
  return treffer.sort((a, b) => Math.abs(a.d) - Math.abs(b.d))[0] ?? null;
}

interface AchsenErgebnis {
  d: number;
  abstand: AbstandsTreffer | null;
}

function rasteAchse(bewegt: Spanne, andere: readonly Spanne[], blattMitte: number | null, raster: number | null, fang: number): AchsenErgebnis {
  const karte = anKarten(marken(bewegt), andere, fang);
  if (karte !== null) return { d: karte, abstand: null };
  const abstand = gleicherAbstand(bewegt, andere, fang);
  if (abstand) return { d: abstand.d, abstand };
  if (blattMitte !== null) {
    const d = blattMitte - mitte(bewegt);
    if (Math.abs(d) <= fang) return { d, abstand: null };
  }
  if (raster) {
    const d = Math.round(bewegt.von / raster) * raster - bewegt.von;
    if (Math.abs(d) <= fang) return { d, abstand: null };
  }
  return { d: 0, abstand: null };
}

function schiebe(s: Spanne, d: number, quer: number): Spanne {
  return { von: s.von + d, bis: s.bis + d, querVon: s.querVon + quer, querBis: s.querBis + quer };
}

/** Sichtbare Linien für alles, was nach dem Einrasten wirklich fluchtet. */
function ausrichtungen(
  bewegt: Spanne, pruefMarken: readonly number[], andere: readonly Spanne[], blattMitte: number | null, blatt: [number, number],
): [number, number, number][] {
  const linien = new Map<number, [number, number]>();
  for (const s of andere) {
    for (const ziel of marken(s)) {
      if (!pruefMarken.some((m) => Math.abs(m - ziel) < GLEICH)) continue;
      const schluessel = Math.round(ziel * 50) / 50;
      const bisher = linien.get(schluessel) ?? [bewegt.querVon, bewegt.querBis];
      linien.set(schluessel, [Math.min(bisher[0], s.querVon), Math.max(bisher[1], s.querBis)]);
    }
  }
  if (blattMitte !== null && Math.abs(mitte(bewegt) - blattMitte) < GLEICH) linien.set(blattMitte, blatt);
  return [...linien].map(([wert, [a, b]]) => [wert, a, b]);
}

export interface EinrastErgebnis {
  dx: number;
  dy: number;
  hilfslinien: Hilfslinie[];
}

/** Rückt ein bewegtes Rechteck (eine Karte oder die ganze Auswahl) an die nächste Führung. */
export function rasteEin(bewegt: Rechteck, andere: readonly Rechteck[], umgebung: EinrastUmgebung): EinrastErgebnis {
  const { flaeche, blattMitteX, raster, fang } = umgebung;
  const xs = andere.map(spanneX);
  const ys = andere.map(spanneY);
  const x = rasteAchse(spanneX(bewegt), xs, blattMitteX, raster, fang);
  const y = rasteAchse(spanneY(bewegt), ys, null, raster, fang);
  const nx = schiebe(spanneX(bewegt), x.d, y.d);
  const ny = schiebe(spanneY(bewegt), y.d, x.d);

  const hilfslinien: Hilfslinie[] = [];
  for (const [wert, a, b] of ausrichtungen(nx, marken(nx), xs, blattMitteX, [flaeche.y, flaeche.y + flaeche.hoehe])) {
    hilfslinien.push({ art: 'AUSRICHTUNG', x1: wert, x2: wert, y1: a, y2: b });
  }
  for (const [wert, a, b] of ausrichtungen(ny, marken(ny), ys, null, [0, 0])) {
    hilfslinien.push({ art: 'AUSRICHTUNG', x1: a, x2: b, y1: wert, y2: wert });
  }
  for (const [a, b] of x.abstand?.luecken ?? []) hilfslinien.push({ art: 'ABSTAND', x1: a, x2: b, y1: mitte(ny), y2: mitte(ny) });
  for (const [a, b] of y.abstand?.luecken ?? []) hilfslinien.push({ art: 'ABSTAND', x1: mitte(nx), x2: mitte(nx), y1: a, y2: b });
  return { dx: x.d, dy: y.d, hilfslinien };
}

export interface BewegteKanten {
  links?: boolean;
  rechts?: boolean;
  oben?: boolean;
  unten?: boolean;
}

function rasteKante(kante: number, andere: readonly Spanne[], blattMitte: number | null, raster: number | null, fang: number): number {
  const karte = anKarten([kante], andere, fang);
  if (karte !== null) return kante + karte;
  if (blattMitte !== null && Math.abs(blattMitte - kante) <= fang) return blattMitte;
  if (raster) {
    const ziel = Math.round(kante / raster) * raster;
    if (Math.abs(ziel - kante) <= fang) return ziel;
  }
  return kante;
}

/** Einrasten beim Ändern der Größe: nur die gezogenen Kanten bewegen sich. */
export function rasteGroesseEin(
  rechteck: Rechteck, kanten: BewegteKanten, andere: readonly Rechteck[], umgebung: EinrastUmgebung,
): { rechteck: Rechteck; hilfslinien: Hilfslinie[] } {
  const { blattMitteX, raster, fang, flaeche } = umgebung;
  const xs = andere.map(spanneX);
  const ys = andere.map(spanneY);
  let { x, y } = rechteck;
  let rechts = x + rechteck.breite;
  let unten = y + rechteck.hoehe;
  if (kanten.links) x = rasteKante(x, xs, blattMitteX, raster, fang);
  if (kanten.rechts) rechts = rasteKante(rechts, xs, blattMitteX, raster, fang);
  if (kanten.oben) y = rasteKante(y, ys, null, raster, fang);
  if (kanten.unten) unten = rasteKante(unten, ys, null, raster, fang);
  const neu = { x, y, breite: rechts - x, hoehe: unten - y };
  const hilfslinien: Hilfslinie[] = [];
  const kantenX = [...(kanten.links ? [x] : []), ...(kanten.rechts ? [rechts] : [])];
  const kantenY = [...(kanten.oben ? [y] : []), ...(kanten.unten ? [unten] : [])];
  for (const [wert, a, b] of ausrichtungen(spanneX(neu), kantenX, xs, null, [flaeche.y, 0])) hilfslinien.push({ art: 'AUSRICHTUNG', x1: wert, x2: wert, y1: a, y2: b });
  for (const [wert, a, b] of ausrichtungen(spanneY(neu), kantenY, ys, null, [0, 0])) hilfslinien.push({ art: 'AUSRICHTUNG', x1: a, x2: b, y1: wert, y2: wert });
  return { rechteck: neu, hilfslinien };
}
