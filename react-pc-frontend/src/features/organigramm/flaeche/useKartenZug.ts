import { useMemo, useRef, useState } from 'react';
import { bewegteKarten, erlaubteVerschiebung, setzeLage, verschiebe } from '../bearbeiten';
import { blattMasse, KARTE_BREITE_MIN, KARTE_HOEHE_MIN, umfang, zeichenflaeche } from '../blatt';
import { fangbereichMm, PX_JE_MM, rasteEin, rasteGroesseEin, type Hilfslinie } from '../einrasten';
import type { OrganigrammInhalt, Rechteck } from '../typen';
import type { Ecke } from './aktionen';

export interface ZugOptionen {
  raster: number | null;
  einrasten: boolean;
  untergebeneMitnehmen: boolean;
}

type Zug =
  | { art: 'VERSCHIEBEN'; ids: ReadonlySet<string>; dx: number; dy: number; hilfslinien: Hilfslinie[] }
  | { art: 'GROESSE'; id: string; lage: Rechteck; hilfslinien: Hilfslinie[] };

interface Start {
  ids: ReadonlySet<string>;
  bezug: Rechteck;
  gruppe: Rechteck;
  andere: Rechteck[];
}

const KEINE: Hilfslinie[] = [];
/** Erst ab so vielen Bildschirmpixeln ist es ein Ziehen, darunter ein zittriger Klick. */
const ZIEHEN_AB_PX = 3;

/**
 * Verschieben und Größe ändern mit Einrasten. Während des Ziehens lebt die neue Lage nur hier;
 * erst beim Loslassen wird daraus eine Änderung (ein Schritt im Rückgängig-Verlauf).
 */
export function useKartenZug(
  inhalt: OrganigrammInhalt, optionen: ZugOptionen, zoom: () => number,
  uebernehme: (bezeichnung: string, neu: (alt: OrganigrammInhalt) => OrganigrammInhalt) => void,
) {
  const [zug, setZug] = useState<Zug | null>(null);
  const start = useRef<Start | null>(null);

  const umgebung = () => ({
    flaeche: zeichenflaeche(inhalt.format, inhalt.ausrichtung), blattMitteX: blattMasse(inhalt.format, inhalt.ausrichtung).breite / 2,
    raster: optionen.raster, fang: fangbereichMm(zoom()),
  });

  const beginneVerschieben = (id: string, gewaehlt: readonly string[], mitUntergebenen: boolean) => {
    const bezug = inhalt.karten.find((k) => k.id === id);
    const ids = bewegteKarten(inhalt, gewaehlt.includes(id) ? gewaehlt : [id], optionen.untergebeneMitnehmen || mitUntergebenen);
    const gruppe = umfang(inhalt.karten.filter((k) => ids.has(k.id)));
    start.current = bezug && gruppe ? { ids, bezug, gruppe, andere: inhalt.karten.filter((k) => !ids.has(k.id)) } : null;
  };

  /** `xPx`, `yPx`: wohin die gezogene Karte ohne Einrasten käme. */
  const ziehe = (xPx: number, yPx: number, frei: boolean) => {
    const s = start.current;
    if (!s) return;
    const [wegX, wegY] = [xPx / PX_JE_MM - s.bezug.x, yPx / PX_JE_MM - s.bezug.y];
    if (!zug && Math.hypot(wegX, wegY) * PX_JE_MM * zoom() < ZIEHEN_AB_PX) return;
    const flaeche = zeichenflaeche(inhalt.format, inhalt.ausrichtung);
    let weg = erlaubteVerschiebung(s.gruppe, flaeche, wegX, wegY);
    let hilfslinien = KEINE;
    if (optionen.einrasten && !frei) {
      const e = rasteEin({ ...s.gruppe, x: s.gruppe.x + weg.x, y: s.gruppe.y + weg.y }, s.andere, umgebung());
      const gerastet = erlaubteVerschiebung(s.gruppe, flaeche, weg.x + e.dx, weg.y + e.dy);
      // Am Blattrand gewinnt der Rand; dann stimmen die Hilfslinien nicht mehr.
      if (gerastet.x === weg.x + e.dx && gerastet.y === weg.y + e.dy) hilfslinien = e.hilfslinien;
      weg = gerastet;
    }
    setZug({ art: 'VERSCHIEBEN', ids: s.ids, dx: weg.x, dy: weg.y, hilfslinien });
  };

  const beginneGroesse = (id: string) => {
    const bezug = inhalt.karten.find((k) => k.id === id);
    start.current = bezug ? { ids: new Set([id]), bezug, gruppe: bezug, andere: inhalt.karten.filter((k) => k.id !== id) } : null;
  };

  const zieheGroesse = (ecke: Ecke, von: Rechteck, dxPx: number, dyPx: number, frei: boolean) => {
    const s = start.current;
    if (!s) return;
    const flaeche = zeichenflaeche(inhalt.format, inhalt.ausrichtung);
    const dx = dxPx / zoom() / PX_JE_MM;
    const dy = dyPx / zoom() / PX_JE_MM;
    const links = ecke === 'OL' || ecke === 'UL';
    const oben = ecke === 'OL' || ecke === 'OR';
    const rechtsX = von.x + von.breite;
    const untenY = von.y + von.hoehe;
    let x1 = links ? Math.max(flaeche.x, Math.min(von.x + dx, rechtsX - KARTE_BREITE_MIN)) : von.x;
    let y1 = oben ? Math.max(flaeche.y, Math.min(von.y + dy, untenY - KARTE_HOEHE_MIN)) : von.y;
    let x2 = links ? rechtsX : Math.min(flaeche.x + flaeche.breite, Math.max(rechtsX + dx, von.x + KARTE_BREITE_MIN));
    let y2 = oben ? untenY : Math.min(flaeche.y + flaeche.hoehe, Math.max(untenY + dy, von.y + KARTE_HOEHE_MIN));
    let hilfslinien = KEINE;
    if (optionen.einrasten && !frei) {
      const e = rasteGroesseEin({ x: x1, y: y1, breite: x2 - x1, hoehe: y2 - y1 }, { links, rechts: !links, oben, unten: !oben }, s.andere, umgebung());
      const r = e.rechteck;
      if (r.breite >= KARTE_BREITE_MIN && r.hoehe >= KARTE_HOEHE_MIN) {
        [x1, y1, x2, y2] = [r.x, r.y, r.x + r.breite, r.y + r.hoehe];
        hilfslinien = e.hilfslinien;
      }
    }
    setZug({ art: 'GROESSE', id: [...s.ids][0], lage: { x: x1, y: y1, breite: x2 - x1, hoehe: y2 - y1 }, hilfslinien });
  };

  const wende = (z: Zug) => (alt: OrganigrammInhalt) => (z.art === 'VERSCHIEBEN' ? verschiebe(alt, z.ids, z.dx, z.dy) : setzeLage(alt, z.id, z.lage));

  const beende = () => {
    start.current = null;
    if (!zug) return;
    setZug(null);
    uebernehme(zug.art === 'GROESSE' ? 'Größe geändert' : zug.ids.size > 1 ? 'Karten verschoben' : 'Karte verschoben', wende(zug));
  };

  const breche = () => {
    start.current = null;
    setZug(null);
  };

  const sicht = useMemo(() => {
    if (!zug) return inhalt;
    return zug.art === 'VERSCHIEBEN' ? verschiebe(inhalt, zug.ids, zug.dx, zug.dy) : setzeLage(inhalt, zug.id, zug.lage);
  }, [inhalt, zug]);

  return { sicht, hilfslinien: zug?.hilfslinien ?? KEINE, zieht: zug !== null, beginneVerschieben, ziehe, beginneGroesse, zieheGroesse, beende, breche };
}
