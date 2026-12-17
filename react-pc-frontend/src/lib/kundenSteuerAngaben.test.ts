import { describe, expect, it } from 'vitest';
import {
    alsKundenArt,
    angabenFuerArt,
    fehlenSteuerAngaben,
    LEITWEG_FEHLER,
    leitwegPruefzifferStimmt,
    normalisiereLeitwegId,
    normalisiereUstIdNr,
    pruefeLeitwegId,
    pruefeSteuerAngaben,
    pruefeUstIdNr,
    USTID_FEHLER,
} from './kundenSteuerAngaben';

describe('normalisiereUstIdNr', () => {
    it('entfernt Leerraum und schreibt groß', () => {
        expect(normalisiereUstIdNr(' de 123 456\t789 ')).toBe('DE123456789');
    });

    it('macht aus leer oder fehlend null', () => {
        expect(normalisiereUstIdNr('   ')).toBeNull();
        expect(normalisiereUstIdNr('')).toBeNull();
        expect(normalisiereUstIdNr(null)).toBeNull();
        expect(normalisiereUstIdNr(undefined)).toBeNull();
    });
});

describe('pruefeUstIdNr', () => {
    it('nimmt leer an (freiwillig)', () => {
        expect(pruefeUstIdNr('')).toBeNull();
        expect(pruefeUstIdNr(null)).toBeNull();
    });

    it('nimmt deutsche Nummern mit genau 9 Ziffern an, auch mit Leerzeichen und klein', () => {
        expect(pruefeUstIdNr('DE123456789')).toBeNull();
        expect(pruefeUstIdNr('de 123 456 789')).toBeNull();
    });

    it('lehnt deutsche Nummern mit falscher Länge oder Buchstaben ab', () => {
        expect(pruefeUstIdNr('DE12345678')).toBe(USTID_FEHLER);
        expect(pruefeUstIdNr('DE1234567890')).toBe(USTID_FEHLER);
        expect(pruefeUstIdNr('DE12345678A')).toBe(USTID_FEHLER);
    });

    it('nimmt ausländische Nummern nach dem allgemeinen Muster an', () => {
        expect(pruefeUstIdNr('ATU12345678')).toBeNull();
        expect(pruefeUstIdNr('FRXX123456789')).toBeNull();
        expect(pruefeUstIdNr('NL12')).toBeNull();
    });

    it('lehnt Nummern ohne Länderkürzel oder mit falscher Länge ab', () => {
        expect(pruefeUstIdNr('123456789')).toBe(USTID_FEHLER);
        expect(pruefeUstIdNr('AT1')).toBe(USTID_FEHLER);
        expect(pruefeUstIdNr('AT1234567890123')).toBe(USTID_FEHLER);
        expect(pruefeUstIdNr('AT-123456')).toBe(USTID_FEHLER);
    });

    it('nennt den Wortlaut des Servers', () => {
        expect(USTID_FEHLER).toBe('Die USt-IdNr. stimmt nicht. Sie beginnt mit dem Länderkürzel, z. B. DE123456789.');
    });
});

describe('normalisiereLeitwegId', () => {
    it('trimmt und schreibt groß', () => {
        expect(normalisiereLeitwegId('  991-33333test-33 ')).toBe('991-33333TEST-33');
    });

    it('macht aus leer null', () => {
        expect(normalisiereLeitwegId(' ')).toBeNull();
        expect(normalisiereLeitwegId(null)).toBeNull();
    });
});

describe('leitwegPruefzifferStimmt', () => {
    it('rechnet Mod 97-10 über Ziffern und Buchstaben ohne Bindestriche', () => {
        expect(leitwegPruefzifferStimmt('04011000-1234512345-06')).toBe(true);
        expect(leitwegPruefzifferStimmt('991-33333TEST-33')).toBe(true);
        expect(leitwegPruefzifferStimmt('09162000-0-74')).toBe(true);
        expect(leitwegPruefzifferStimmt('04011000-1234512345-07')).toBe(false);
    });
});

describe('pruefeLeitwegId', () => {
    it('nimmt leer an (freiwillig)', () => {
        expect(pruefeLeitwegId('')).toBeNull();
        expect(pruefeLeitwegId(undefined)).toBeNull();
    });

    it('nimmt gültige Leitweg-IDs an, auch klein geschrieben', () => {
        expect(pruefeLeitwegId('04011000-1234512345-06')).toBeNull();
        expect(pruefeLeitwegId('991-33333test-33')).toBeNull();
        expect(pruefeLeitwegId('09162000-0-74')).toBeNull();
    });

    it('lehnt eine falsche Prüfziffer ab', () => {
        expect(pruefeLeitwegId('04011000-1234512345-07')).toBe(LEITWEG_FEHLER);
    });

    it('lehnt ein falsches Format ab', () => {
        expect(pruefeLeitwegId('04011000')).toBe(LEITWEG_FEHLER);
        expect(pruefeLeitwegId('0-06')).toBe(LEITWEG_FEHLER);
        expect(pruefeLeitwegId('1234567890123-06')).toBe(LEITWEG_FEHLER);
        expect(pruefeLeitwegId('04011000-1234512345-6')).toBe(LEITWEG_FEHLER);
        expect(pruefeLeitwegId('04011000-12345 12345-06')).toBe(LEITWEG_FEHLER);
        expect(pruefeLeitwegId('04011000--06')).toBe(LEITWEG_FEHLER);
    });

    it('nennt den Wortlaut des Servers', () => {
        expect(LEITWEG_FEHLER).toBe('Die Leitweg-ID stimmt nicht. Sie steht im Auftrag der Behörde, z. B. 04011000-1234512345-06.');
    });
});

describe('angabenFuerArt', () => {
    const eingabe = { ustIdNr: ' de123456789 ', leitwegId: '04011000-1234512345-06' };

    it('Privatkunde schickt weder USt-IdNr. noch Leitweg-ID', () => {
        expect(angabenFuerArt('PRIVAT', eingabe)).toEqual({ kundenart: 'PRIVAT', ustIdNr: null, leitwegId: null });
    });

    it('Firma schickt nur die USt-IdNr., normalisiert', () => {
        expect(angabenFuerArt('FIRMA', eingabe)).toEqual({ kundenart: 'FIRMA', ustIdNr: 'DE123456789', leitwegId: null });
    });

    it('Öffentlicher Auftraggeber schickt beides, normalisiert', () => {
        expect(angabenFuerArt('OEFFENTLICH', { ustIdNr: '', leitwegId: ' 991-33333test-33' }))
            .toEqual({ kundenart: 'OEFFENTLICH', ustIdNr: null, leitwegId: '991-33333TEST-33' });
    });
});

describe('pruefeSteuerAngaben', () => {
    it('prüft nur die Felder, die zur Art gehören', () => {
        const falsch = { ustIdNr: 'XX', leitwegId: 'falsch' };
        expect(pruefeSteuerAngaben('PRIVAT', falsch)).toEqual({ ustIdNr: null, leitwegId: null });
        expect(pruefeSteuerAngaben('FIRMA', falsch)).toEqual({ ustIdNr: USTID_FEHLER, leitwegId: null });
        expect(pruefeSteuerAngaben('OEFFENTLICH', falsch)).toEqual({ ustIdNr: USTID_FEHLER, leitwegId: LEITWEG_FEHLER });
    });

    it('meldet nichts bei gültigen oder leeren Angaben', () => {
        expect(pruefeSteuerAngaben('OEFFENTLICH', { ustIdNr: null, leitwegId: '04011000-1234512345-06' }))
            .toEqual({ ustIdNr: null, leitwegId: null });
    });
});

describe('alsKundenArt', () => {
    it('übernimmt bekannte Arten und macht aus Unbekanntem PRIVAT', () => {
        expect(alsKundenArt('FIRMA')).toBe('FIRMA');
        expect(alsKundenArt('OEFFENTLICH')).toBe('OEFFENTLICH');
        expect(alsKundenArt('firma')).toBe('PRIVAT');
        expect(alsKundenArt(undefined)).toBe('PRIVAT');
    });
});

describe('fehlenSteuerAngaben', () => {
    it('meldet Firmen ohne USt-IdNr. und Behörden ohne Leitweg-ID', () => {
        expect(fehlenSteuerAngaben({ kundenart: 'FIRMA', ustIdNr: ' ' })).toBe(true);
        expect(fehlenSteuerAngaben({ kundenart: 'FIRMA', ustIdNr: 'DE123456789' })).toBe(false);
        expect(fehlenSteuerAngaben({ kundenart: 'OEFFENTLICH', ustIdNr: 'DE123456789', leitwegId: null })).toBe(true);
        expect(fehlenSteuerAngaben({ kundenart: 'OEFFENTLICH', leitwegId: '04011000-1234512345-06' })).toBe(false);
        expect(fehlenSteuerAngaben({ kundenart: 'PRIVAT' })).toBe(false);
        expect(fehlenSteuerAngaben({})).toBe(false);
    });
});
