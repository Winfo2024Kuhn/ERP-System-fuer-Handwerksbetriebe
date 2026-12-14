import { describe, expect, it } from 'vitest';
import { geburtstagAnzeige, GEBURTSTAG_IN_ZUKUNFT, pruefeGeburtstag } from './kundenGeburtstag';

describe('pruefeGeburtstag', () => {
    const heute = '2026-12-14';

    it('lässt ein leeres Feld zu (Geburtstag ist freiwillig)', () => {
        expect(pruefeGeburtstag('', heute)).toBeNull();
        expect(pruefeGeburtstag(null, heute)).toBeNull();
        expect(pruefeGeburtstag(undefined, heute)).toBeNull();
    });

    it('lässt heute und Tage in der Vergangenheit zu', () => {
        expect(pruefeGeburtstag('2026-12-14', heute)).toBeNull();
        expect(pruefeGeburtstag('1967-09-09', heute)).toBeNull();
    });

    it('lehnt ein Datum in der Zukunft mit der Meldung des Servers ab', () => {
        expect(pruefeGeburtstag('2026-12-15', heute)).toBe(GEBURTSTAG_IN_ZUKUNFT);
        expect(GEBURTSTAG_IN_ZUKUNFT).toBe('Der Geburtstag darf nicht in der Zukunft liegen.');
    });

    it('lehnt ein kaputtes Datum ab', () => {
        expect(pruefeGeburtstag('2026-02-30', heute)).toBe('Bitte ein gültiges Datum für den Geburtstag wählen.');
        expect(pruefeGeburtstag('irgendwas', heute)).toBe('Bitte ein gültiges Datum für den Geburtstag wählen.');
    });
});

describe('geburtstagAnzeige', () => {
    it('zeigt nur Tag und Monat, ohne Jahr und ohne Alter', () => {
        expect(geburtstagAnzeige('1980-12-17')).toBe('17.12.');
        expect(geburtstagAnzeige('1975-03-02')).toBe('02.03.');
    });

    it('zeigt nichts bei fehlendem oder kaputtem Wert', () => {
        expect(geburtstagAnzeige(null)).toBe('');
        expect(geburtstagAnzeige(undefined)).toBe('');
        expect(geburtstagAnzeige('kaputt')).toBe('');
    });
});
