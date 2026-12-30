import { describe, expect, it } from 'vitest';
import { setzeKartenText } from './kartenText';

/** Jedes Zeichen ist halb so breit wie die Schrift hoch. */
const messen = (text: string) => text.length * 0.5;
const setze = (name: string, rolle: string | null, breitePt: number, hoehePt: number) => setzeKartenText(name, rolle, 10, breitePt, hoehePt, messen);

describe('setzeKartenText', () => {
  it('setzt Name und Rolle in voller Größe, die Rolle mit 80 %', () => {
    expect(setze('Max Mustermann', 'Bauleiter', 100, 50)).toEqual([
      { text: 'Max Mustermann', groesse: 10, fett: true }, { text: 'Bauleiter', groesse: 8, fett: false },
    ]);
  });
  it('bricht zuerst um', () => {
    expect(setze('Maximilian Mustermann', null, 60, 50).map((z) => [z.text, z.groesse])).toEqual([['Maximilian', 10], ['Mustermann', 10]]);
  });
  it('verkleinert danach bis 70 %', () => {
    const zeilen = setze('Mustermannhausen', null, 60, 50);
    expect(zeilen).toHaveLength(1);
    expect(zeilen[0].groesse).toBe(7.5);
  });
  it('kürzt zuletzt mit Auslassung', () => {
    const [zeile] = setze('Mustermannhausenerstraßenbau', null, 60, 50);
    expect(zeile.groesse).toBe(7);
    expect(zeile.text.endsWith('…')).toBe(true);
    expect(messen(zeile.text) * 7).toBeLessThanOrEqual(60);
  });
  it('lässt bei zu wenig Höhe die Rolle weg, nie den Namen', () => {
    expect(setze('Max Mustermann', 'Bauleiter', 100, 9).map((z) => z.text)).toEqual(['Max Mustermann']);
  });
});
