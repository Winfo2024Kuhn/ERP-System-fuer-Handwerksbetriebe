import { describe, expect, it } from 'vitest';
import { lohnAnzeige, lohnartOderStandard, minijobGrenzeSperrgrund, pruefeLohnart } from './lohnartEntwurf';

describe('lohnartOderStandard', () => {
    it('nimmt Stundenlohn, wenn nichts oder Unbekanntes gespeichert ist', () => {
        expect(lohnartOderStandard(undefined)).toBe('STUNDENLOHN');
        expect(lohnartOderStandard(null)).toBe('STUNDENLOHN');
        expect(lohnartOderStandard('QUATSCH')).toBe('STUNDENLOHN');
        expect(lohnartOderStandard('MINIJOB_GRENZE')).toBe('MINIJOB_GRENZE');
    });
});

describe('minijobGrenzeSperrgrund', () => {
    it('sperrt die Minijob-Grenze außer bei Anstellungsart Minijob', () => {
        expect(minijobGrenzeSperrgrund('MINIJOB')).toBeNull();
        expect(minijobGrenzeSperrgrund('REGULAER')).toBe('Die Minijob-Grenze geht nur bei Anstellungsart Minijob.');
        expect(minijobGrenzeSperrgrund(null)).toBe('Die Minijob-Grenze geht nur bei Anstellungsart Minijob.');
    });
});

describe('pruefeLohnart', () => {
    const basis = { lohnart: 'STUNDENLOHN' as const, festerMonatslohn: '', beschaeftigungsart: 'REGULAER' as const, istGeschaeftsfuehrer: false };

    it('schickt beim Stundenlohn keinen Monatslohn mit', () => {
        expect(pruefeLohnart({ ...basis, festerMonatslohn: '2500' })).toEqual({ ok: true, werte: { lohnart: 'STUNDENLOHN', festerMonatslohn: null } });
    });

    it('verlangt beim festen Monatslohn einen Betrag über 0 €', () => {
        const meldung = 'Bitte einen festen Monatslohn über 0 € eintragen.';
        expect(pruefeLohnart({ ...basis, lohnart: 'MONATSLOHN', festerMonatslohn: '' })).toEqual({ ok: false, meldung });
        expect(pruefeLohnart({ ...basis, lohnart: 'MONATSLOHN', festerMonatslohn: '0' })).toEqual({ ok: false, meldung });
        expect(pruefeLohnart({ ...basis, lohnart: 'MONATSLOHN', festerMonatslohn: '2500,5' })).toEqual({ ok: true, werte: { lohnart: 'MONATSLOHN', festerMonatslohn: 2500.5 } });
    });

    it('lehnt unvollständige Zahlen und zu viele Nachkommastellen ab', () => {
        expect(pruefeLohnart({ ...basis, lohnart: 'MONATSLOHN', festerMonatslohn: '25,' }).ok).toBe(false);
        expect(pruefeLohnart({ ...basis, lohnart: 'MONATSLOHN', festerMonatslohn: '25,123' })).toEqual({ ok: false, meldung: 'Bitte den Monatslohn mit höchstens zwei Nachkommastellen eingeben.' });
    });

    it('erlaubt die Minijob-Grenze nur bei Anstellungsart Minijob', () => {
        expect(pruefeLohnart({ ...basis, lohnart: 'MINIJOB_GRENZE' })).toEqual({ ok: false, meldung: 'Die Minijob-Grenze geht nur bei Anstellungsart Minijob.' });
        expect(pruefeLohnart({ ...basis, lohnart: 'MINIJOB_GRENZE', beschaeftigungsart: 'MINIJOB', festerMonatslohn: '603' }))
            .toEqual({ ok: true, werte: { lohnart: 'MINIJOB_GRENZE', festerMonatslohn: null } });
    });

    it('setzt bei Geschäftsführern immer Stundenlohn, dort zählt der Wunschlohn', () => {
        expect(pruefeLohnart({ ...basis, istGeschaeftsfuehrer: true, lohnart: 'MONATSLOHN', festerMonatslohn: '' }))
            .toEqual({ ok: true, werte: { lohnart: 'STUNDENLOHN', festerMonatslohn: null } });
    });
});

describe('lohnAnzeige', () => {
    it('zeigt bei festem Monatslohn und Minijob-Grenze den Monatsbetrag', () => {
        expect(lohnAnzeige({ lohnart: 'MONATSLOHN', stundenlohn: 15, monatslohnAktuell: 2500 })).toEqual({ beschriftung: 'Fester Monatslohn', wert: expect.stringMatching(/^2\.500,00\s€ im Monat$/) });
        expect(lohnAnzeige({ lohnart: 'MINIJOB_GRENZE', stundenlohn: null, monatslohnAktuell: 603 })).toEqual({ beschriftung: 'Lohn: Minijob-Grenze', wert: expect.stringMatching(/^603,00\s€ im Monat$/) });
    });

    it('sagt, wenn für die Minijob-Grenze kein Betrag eingetragen ist', () => {
        expect(lohnAnzeige({ lohnart: 'MINIJOB_GRENZE', stundenlohn: null, monatslohnAktuell: null }).wert).toBe('keine Grenze eingetragen');
    });

    it('zeigt sonst den Stundenlohn wie bisher', () => {
        expect(lohnAnzeige({ lohnart: null, stundenlohn: 18.5, monatslohnAktuell: null })).toEqual({ beschriftung: 'Stundenlohn', wert: expect.stringMatching(/^18,50\s€$/) });
        expect(lohnAnzeige({ lohnart: 'STUNDENLOHN', stundenlohn: null, monatslohnAktuell: null }).wert).toBe('-');
    });
});
