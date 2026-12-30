import { klemmeInFlaeche } from './blatt';
import type { Punkt, Rechteck } from './typen';

export function ueberlappt(a: Rechteck, b: Rechteck, luft = 0): boolean {
  const rest = 0.02;
  return a.x < b.x + b.breite + luft - rest && b.x < a.x + a.breite + luft - rest
    && a.y < b.y + b.hoehe + luft - rest && b.y < a.y + a.hoehe + luft - rest;
}

/** Nächster freier Platz rund um die Wunschlage; ist alles voll, die Wunschlage selbst. */
export function freierPlatz(wunsch: Rechteck, belegt: readonly Rechteck[], flaeche: Rechteck, luft: number): Punkt {
  const start = klemmeInFlaeche(wunsch, flaeche);
  const passt = (r: Rechteck) => !belegt.some((b) => ueberlappt(r, b, luft));
  if (passt(start)) return start;
  const schritt = Math.max(2, Math.min(start.breite, start.hoehe) / 3);
  const ringe = Math.ceil(Math.max(flaeche.breite, flaeche.hoehe) / schritt);
  const gesehen = new Set<string>();
  for (let ring = 1; ring <= ringe; ring++) {
    let bester: Punkt | null = null;
    let besterAbstand = Infinity;
    for (let i = -ring; i <= ring; i++) {
      for (let j = -ring; j <= ring; j++) {
        if (Math.max(Math.abs(i), Math.abs(j)) !== ring) continue;
        const versuch = klemmeInFlaeche({ ...start, x: start.x + i * schritt, y: start.y + j * schritt }, flaeche);
        const schluessel = `${versuch.x}|${versuch.y}`;
        if (gesehen.has(schluessel)) continue;
        gesehen.add(schluessel);
        const abstand = Math.hypot(versuch.x - start.x, versuch.y - start.y);
        if (abstand < besterAbstand && passt(versuch)) {
          bester = versuch;
          besterAbstand = abstand;
        }
      }
    }
    if (bester) return bester;
  }
  return start;
}
