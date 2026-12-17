import { describe, expect, it } from 'vitest';
import { anredeNachArtwechsel, KUNDEN_ANREDE_AUSWAHL } from './kundenArt';

describe('anredeNachArtwechsel', () => {
    it('belegt bei Firma und Behörde „Firma“ vor, wenn noch nichts gewählt ist', () => {
        expect(anredeNachArtwechsel('', 'FIRMA')).toBe('FIRMA');
        expect(anredeNachArtwechsel(undefined, 'OEFFENTLICH')).toBe('FIRMA');
    });

    it('lässt eine gewählte Anrede stehen', () => {
        expect(anredeNachArtwechsel('HERR', 'FIRMA')).toBe('HERR');
        expect(anredeNachArtwechsel('FRAU', 'PRIVAT')).toBe('FRAU');
    });

    it('nimmt die vorbelegte „Firma“ beim Wechsel zu Privat wieder weg', () => {
        expect(anredeNachArtwechsel('FIRMA', 'PRIVAT')).toBe('');
        expect(anredeNachArtwechsel(null, 'PRIVAT')).toBe('');
    });
});

describe('KUNDEN_ANREDE_AUSWAHL', () => {
    it('bietet zusätzlich „Firma“ an', () => {
        expect(KUNDEN_ANREDE_AUSWAHL.map(o => o.value)).toEqual(['HERR', 'FRAU', 'DAMEN_HERREN', 'FAMILIE', 'FIRMA']);
    });
});
