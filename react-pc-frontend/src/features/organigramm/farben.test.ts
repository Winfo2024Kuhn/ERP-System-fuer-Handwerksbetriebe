import { describe, expect, it } from 'vitest';
import { kontrast, pruefeHexFarbe, schriftFarbeAuf, titelFarbe, toenung } from './farben';

describe('Firmenfarbe auf dem Blatt', () => {
  it('nimmt nur echte Hex-Werte an', () => {
    expect(pruefeHexFarbe('#500010')).toBe('#500010');
    expect(pruefeHexFarbe('#ABC')).toBe('#aabbcc');
    expect(pruefeHexFarbe('red;background:url(x)')).toBe('#334155');
    expect(pruefeHexFarbe(null)).toBe('#334155');
  });
  it('nimmt weiße Schrift auf dunkler und dunkle auf heller Farbe', () => {
    expect(schriftFarbeAuf('#500010')).toBe('#ffffff');
    expect(schriftFarbeAuf('#ffe100')).toBe('#1e293b');
  });
  it('hält für jede Farbe mindestens 4,5 : 1', () => {
    for (let i = 0; i < 4096; i += 7) {
      const hex = `#${i.toString(16).padStart(3, '0').split('').map((z) => z + z).join('')}`;
      expect(kontrast(hex, schriftFarbeAuf(hex))).toBeGreaterThanOrEqual(4.5);
    }
  });
  it('setzt den Titel in Firmenfarbe, solange sie auf Weiß lesbar ist', () => {
    expect(titelFarbe('#500010')).toBe('#500010');
    expect(titelFarbe('#767676')).toBe('#767676');
    expect(titelFarbe('#777777')).toBe('#1e293b');
    expect(titelFarbe('#ffe100')).toBe('#1e293b');
  });
  it('tönt Richtung Weiß', () => {
    expect(toenung('#000000', 0.1)).toBe('#e6e6e6');
  });
});
