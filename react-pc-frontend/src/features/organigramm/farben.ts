/** Farben auf dem Blatt. Die Bedienoberfläche selbst bleibt Rose/Slate. */

const HEX = /^#(?:[0-9a-f]{3}|[0-9a-f]{6})$/i;
/** slate-700, falls die Firmenfarbe fehlt oder kein Hex-Wert ist. */
const ERSATZ = '#334155';
/** slate-800, dieselbe dunkle Schrift wie im PDF. */
const DUNKEL = '#1e293b';

/** Lässt nur geprüfte Hex-Werte durch, denn der Wert landet in einer CSS-Variable. */
export function pruefeHexFarbe(farbe: string | null | undefined): string {
  if (!farbe || !HEX.test(farbe)) return ERSATZ;
  const hex = farbe.slice(1).toLowerCase();
  return `#${hex.length === 3 ? [...hex].map((z) => z + z).join('') : hex}`;
}

function kanaele(hex: string): [number, number, number] {
  const zahl = parseInt(hex.slice(1), 16);
  return [(zahl >> 16) & 255, (zahl >> 8) & 255, zahl & 255];
}

function helligkeit(hex: string): number {
  const [r, g, b] = kanaele(hex).map((wert) => {
    const c = wert / 255;
    return c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
  });
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}

/** Kontrastverhältnis nach WCAG, 1 bis 21. */
export function kontrast(a: string, b: string): number {
  const [hell, dunkel] = [helligkeit(a), helligkeit(b)].sort((x, y) => y - x);
  return (hell + 0.05) / (dunkel + 0.05);
}

/** Weiß, solange es mindestens 4,5 : 1 hat, sonst dunkel. */
export function schriftFarbeAuf(farbe: string): string {
  if (kontrast('#ffffff', farbe) >= 4.5) return '#ffffff';
  return kontrast(DUNKEL, farbe) >= 4.5 ? DUNKEL : '#000000';
}

/** Der Titel steht auf Weiß in der Firmenfarbe, zu helle Farben weichen der dunklen Schrift. */
export function titelFarbe(farbe: string): string {
  return kontrast('#ffffff', farbe) >= 4.5 ? farbe : DUNKEL;
}

/** Mischt die Farbe mit Weiß; `anteil` 0 bis 1 ist der Anteil der Farbe. */
export function toenung(farbe: string, anteil: number): string {
  return `#${kanaele(farbe)
    .map((wert) => Math.round(255 - (255 - wert) * anteil).toString(16).padStart(2, '0'))
    .join('')}`;
}
