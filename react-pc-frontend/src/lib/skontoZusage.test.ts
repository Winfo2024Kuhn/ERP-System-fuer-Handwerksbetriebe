import { expect, it } from 'vitest';
import { istSchlechter, istZusageKonflikt, rueckfrageText, wenigerAlsZugesagt, zugesagtText, type SkontoZusage } from './skontoZusage';

const ANGEBOT: SkontoZusage = { dokumentNummer: 'AN-2027-001', dokumentArt: 'Angebot', prozent: 2, tage: 10 };

it('schlechter heißt: aus, weniger Prozent oder weniger Tage', () => {
    expect(istSchlechter(null, ANGEBOT)).toBe(true);
    expect(istSchlechter({ prozent: 1.5, tage: 10 }, ANGEBOT)).toBe(true);
    expect(istSchlechter({ prozent: 3, tage: 9 }, ANGEBOT)).toBe(true);
});

it('gleich oder besser ist nicht schlechter, ohne Zusage nie', () => {
    expect(istSchlechter({ prozent: 2, tage: 10 }, ANGEBOT)).toBe(false);
    expect(istSchlechter({ prozent: 3, tage: 14 }, ANGEBOT)).toBe(false);
    expect(istSchlechter(null, null)).toBe(false);
    expect(istSchlechter(null, undefined)).toBe(false);
});

it('nennt Dokumentart und Nummer mit dem richtigen Artikel', () => {
    expect(zugesagtText(ANGEBOT)).toMatch(/^Zugesagt im Angebot AN-2027-001: 2\s%, 10\sTage$/);
    expect(wenigerAlsZugesagt(ANGEBOT)).toMatch(/^Weniger Skonto als im Angebot AN-2027-001 zugesagt \(2\s%, 10\sTage\)\.$/);
    expect(rueckfrageText(ANGEBOT)).toMatch(/^Im Angebot AN-2027-001 sind dem Kunden 2\s% Skonto bei Zahlung in 10\sTagen zugesagt\. Liegt ihm das schon vor, darf er sich darauf verlassen\.$/);
    const ab: SkontoZusage = { dokumentNummer: 'AB-7', dokumentArt: 'Auftragsbestätigung', prozent: 2.5, tage: 1 };
    expect(zugesagtText(ab)).toMatch(/^Zugesagt in der Auftragsbestätigung AB-7: 2,5\s%, 1\sTag$/);
    expect(rueckfrageText(ab)).toMatch(/^In der Auftragsbestätigung AB-7 .* in 1\sTag zugesagt/);
    expect(zugesagtText({ ...ANGEBOT, dokumentArt: 'Nachtragsangebot' })).toContain('im Nachtragsangebot AN-2027-001');
});

it('erkennt die 409 wegen der Zusage, andere Konflikte nicht', () => {
    const meldung = { message: 'Im Angebot AN-2027-001 sind dem Kunden 2 % Skonto bei Zahlung in 10 Tagen zugesagt.' };
    expect(istZusageKonflikt(meldung, null, ANGEBOT)).toBe(true);
    // Die eigene Eingabe hält die Zusage ein: Dann hat der Server aus einem anderen Grund abgelehnt.
    expect(istZusageKonflikt(meldung, { prozent: 2, tage: 10 }, ANGEBOT)).toBe(false);
    expect(istZusageKonflikt(meldung, null, null)).toBe(false);
    // Zurückgesetzter Stand, obwohl das Skonto auch schlechter ist.
    expect(istZusageKonflikt({ message: 'Das Dokument wurde inzwischen auf einen früheren Stand zurückgesetzt.' }, null, ANGEBOT)).toBe(false);
    expect(istZusageKonflikt(null, null, ANGEBOT)).toBe(false);
});
