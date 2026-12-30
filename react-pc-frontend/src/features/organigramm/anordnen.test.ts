import { describe, expect, it } from 'vitest';
import { neuOrdnen, vorschlagErstellen } from './anordnen';
import { zeichenflaeche } from './blatt';
import { testInhalt, testKarte, testVerbindung } from './testDaten';
import type { BausteinMitarbeiter, OrganigrammBausteine, OrganigrammInhalt, Rechteck } from './typen';

function ueberschneiden(a: Rechteck, b: Rechteck): boolean {
  return a.x < b.x + b.breite - 0.02 && b.x < a.x + a.breite - 0.02 && a.y < b.y + b.hoehe - 0.02 && b.y < a.y + a.hoehe - 0.02;
}
function pruefeBlatt(inhalt: OrganigrammInhalt) {
  const fl = zeichenflaeche(inhalt.format, inhalt.ausrichtung);
  inhalt.karten.forEach((a, i) => {
    expect(a.x).toBeGreaterThanOrEqual(fl.x - 0.02);
    expect(a.y).toBeGreaterThanOrEqual(fl.y - 0.02);
    expect(a.x + a.breite).toBeLessThanOrEqual(fl.x + fl.breite + 0.02);
    expect(a.y + a.hoehe).toBeLessThanOrEqual(fl.y + fl.hoehe + 0.02);
    inhalt.karten.slice(i + 1).forEach((b) => expect(ueberschneiden(a, b), `${a.id} auf ${b.id}`).toBe(false));
  });
}
function betrieb(anzahl: number, abteilungen: number, gf = 1): OrganigrammBausteine {
  const abt = Array.from({ length: abteilungen }, (_, i) => ({ id: i + 1, name: `Abteilung ${i + 1}` }));
  const mitarbeiter: BausteinMitarbeiter[] = Array.from({ length: anzahl }, (_, i) => ({
    id: i + 1, name: `Max Mustermann ${i + 1}`, positionId: null, positionName: null,
    abteilungen: abteilungen ? [abt[i % abteilungen], abt[(i + 1) % abteilungen]] : [], geschaeftsfuehrung: i < gf,
  }));
  return { mitarbeiter, abteilungen: abt, positionen: [] };
}

describe('vorschlagErstellen', () => {
  it('setzt Geschäftsführung, Abteilungen und Mitarbeiter in drei Ebenen', () => {
    const inhalt = vorschlagErstellen(betrieb(9, 2), 'Muster GmbH', testInhalt());
    pruefeBlatt(inhalt);
    const chef = inhalt.karten.find((k) => k.mitarbeiterId === 1)!;
    const abt = inhalt.karten.filter((k) => k.art === 'ABTEILUNG');
    expect(chef.y).toBeLessThan(abt[0].y);
    expect(abt[0].y).toBe(abt[1].y);
    expect(inhalt.verbindungen.filter((v) => v.von === chef.id)).toHaveLength(2);
    // Mitarbeiter mit mehreren Abteilungen stehen nur in der ersten.
    expect(inhalt.karten.filter((k) => k.art === 'MITARBEITER')).toHaveLength(9);
    expect(inhalt.verbindungen.every((v) => v.punkte.length >= 2)).toBe(true);
  });
  it('nimmt ohne Geschäftsführung den Betrieb als oberste Karte', () => {
    const inhalt = vorschlagErstellen(betrieb(3, 1, 0), 'Muster GmbH', testInhalt());
    expect(inhalt.karten[0]).toMatchObject({ art: 'FREI', titel: 'Muster GmbH' });
  });
  it('stellt mehrere Geschäftsführer nebeneinander nach oben', () => {
    const inhalt = vorschlagErstellen(betrieb(8, 2, 2), 'Muster GmbH', testInhalt());
    pruefeBlatt(inhalt);
    const [a, b] = inhalt.karten.filter((k) => k.mitarbeiterId! <= 2);
    expect(a.y).toBe(b.y);
    expect(neuOrdnen(inhalt).karten.find((k) => k.id === b.id)!.y).toBe(neuOrdnen(inhalt).karten.find((k) => k.id === a.id)!.y);
  });
  it.each([[30, 4], [80, 6], [200, 9], [12, 0], [40, 1]])('passt %i Leute in %i Abteilungen ohne Überschneidung auf A1', (leute, abteilungen) => {
    pruefeBlatt(vorschlagErstellen(betrieb(leute, abteilungen), 'Muster GmbH', testInhalt({ format: 'A1' })));
  });
  it('stellt große Gruppen untereinander statt endlos nebeneinander', () => {
    const inhalt = vorschlagErstellen(betrieb(13, 2), 'Muster GmbH', testInhalt());
    const leute = inhalt.karten.filter((k) => k.art === 'MITARBEITER' && k.mitarbeiterId !== 1);
    expect(new Set(leute.map((k) => k.x)).size).toBeLessThanOrEqual(4);
    pruefeBlatt(inhalt);
  });
});

describe('neuOrdnen', () => {
  const karten = [testKarte('chef', 200, 200), testKarte('a', 20, 60), testKarte('b', 25, 62), testKarte('allein', 30, 64)];
  const verbindungen = [testVerbindung('chef', 'a'), testVerbindung('chef', 'b')];
  it('ordnet nach den Verbindungen und lässt Lose auf freiem Platz', () => {
    const neu = neuOrdnen(testInhalt({ karten, verbindungen }));
    pruefeBlatt(neu);
    const y = (id: string) => neu.karten.find((k) => k.id === id)!.y;
    expect(y('chef')).toBeLessThan(y('a'));
    expect(y('a')).toBe(y('b'));
    expect(neu.schriftPt).toBe(10);
  });
  it('bleibt beim zweiten Mal gleich', () => {
    const einmal = neuOrdnen(testInhalt({ karten, verbindungen }));
    expect(neuOrdnen(einmal).karten.map(({ x, y, breite }) => [x, y, breite])).toEqual(einmal.karten.map(({ x, y, breite }) => [x, y, breite]));
  });
  it('lässt festgesetzte Karten stehen und nichts auf ihnen liegen', () => {
    const fest = karten.map((k) => (k.id === 'chef' ? { ...k, x: 180, y: 60, gesperrt: true } : k));
    const neu = neuOrdnen(testInhalt({ karten: fest, verbindungen }));
    expect(neu.karten.find((k) => k.id === 'chef')).toMatchObject({ x: 180, y: 60, breite: 40 });
    pruefeBlatt(neu);
  });
  it('kommt mit Kreisen und mehreren Vorgesetzten zurecht', () => {
    const kreis = [testVerbindung('chef', 'a'), testVerbindung('a', 'b'), testVerbindung('b', 'chef'), testVerbindung('chef', 'b')];
    pruefeBlatt(neuOrdnen(testInhalt({ karten, verbindungen: kreis })));
  });
});
