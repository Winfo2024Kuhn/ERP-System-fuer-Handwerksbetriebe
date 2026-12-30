import type { Punkt } from './typen';

const z = (wert: number) => String(Math.round(wert * 100) / 100);

function richtung(von: Punkt, nach: Punkt, laenge: number): Punkt {
  const anteil = laenge / Math.hypot(nach.x - von.x, nach.y - von.y);
  return { x: von.x + (nach.x - von.x) * anteil, y: von.y + (nach.y - von.y) * anteil };
}

/** SVG-Pfad aus den gespeicherten Punkten, Ecken gerundet wie in `LinienZeichner.java`. */
export function linienPfad(punkte: readonly Punkt[], rundung: number, faktor = 1): string {
  const p = punkte
    .filter((punkt, i) => i === 0 || punkt.x !== punkte[i - 1].x || punkt.y !== punkte[i - 1].y)
    .map((punkt) => ({ x: punkt.x * faktor, y: punkt.y * faktor }));
  if (p.length < 2) return '';
  let pfad = `M${z(p[0].x)} ${z(p[0].y)}`;
  for (let i = 1; i < p.length - 1; i++) {
    const [davor, ecke, danach] = [p[i - 1], p[i], p[i + 1]];
    const radius = Math.min(
      rundung * faktor, Math.hypot(davor.x - ecke.x, davor.y - ecke.y) / 2, Math.hypot(danach.x - ecke.x, danach.y - ecke.y) / 2,
    );
    const rein = richtung(ecke, davor, radius);
    const raus = richtung(ecke, danach, radius);
    pfad += `L${z(rein.x)} ${z(rein.y)}C${z(ecke.x)} ${z(ecke.y)} ${z(ecke.x)} ${z(ecke.y)} ${z(raus.x)} ${z(raus.y)}`;
  }
  const ende = p[p.length - 1];
  return `${pfad}L${z(ende.x)} ${z(ende.y)}`;
}
