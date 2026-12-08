import { describe, expect, it } from 'vitest';
import {
    SCHNELLKNOEPFE, entwurfAusDto, istGeaendert, monatsOptionen, neuerEntwurf, pruefeEntwurf, vorschlagAlsEingabe,
} from './festeKostenRegeln';
import type { FesteKostenDto } from './festeKostenTypen';

const DTO: FesteKostenDto = {
    id: 7, bezeichnung: 'Miete Werkstatt', betrag: 1250.5, rhythmus: 'MONATLICH', kostengruppe: 'RAUM',
    kostengruppeName: 'Miete, Strom & Werkstatt', abMonat: '2026-01-01', bisMonat: null, bwaKontonummer: null,
    betragJeMonat: 1250.5, version: 3,
};

const heute = new Date(2026, 11, 8);

describe('Schnellknöpfe', () => {
    it('legen die passende Kostengruppe vor', () => {
        const gruppe = (name: string) => SCHNELLKNOEPFE.find(k => k.name === name)?.kostengruppe;
        expect(gruppe('Miete')).toBe('RAUM');
        expect(gruppe('Versicherungen')).toBe('VERSICHERUNG_BEITRAG');
        expect(gruppe('Kfz-Steuer')).toBe('FAHRZEUG');
        expect(gruppe('Bankgebühren')).toBe('ZINSEN_BANK');
        expect(gruppe('Leasing')).toBe('INSTANDHALTUNG_WERKZEUG');
        expect(gruppe('Kammer & Innung')).toBe('VERSICHERUNG_BEITRAG');
        expect(SCHNELLKNOEPFE.at(-1)).toMatchObject({ name: 'Eigene …', bezeichnung: '', kostengruppe: 'SONSTIGES' });
        expect(SCHNELLKNOEPFE).toHaveLength(11);
    });
});

describe('neuerEntwurf', () => {
    it('beginnt im Januar des laufenden Jahres, monatlich, ohne Betrag', () => {
        const e = neuerEntwurf({ bezeichnung: 'Miete', kostengruppe: 'RAUM' }, 1, heute);
        expect(e).toMatchObject({ schluessel: 'neu:1', id: null, bezeichnung: 'Miete', betrag: '', rhythmus: 'MONATLICH', abMonat: '2026-01', bisMonat: null });
    });
});

describe('entwurfAusDto / istGeaendert', () => {
    it('übernimmt den Monat ohne Tag und den Betrag mit Komma', () => {
        const e = entwurfAusDto(DTO);
        expect(e).toMatchObject({ schluessel: 'id:7', abMonat: '2026-01', betrag: '1250,50', version: 3 });
        expect(istGeaendert(e, DTO)).toBe(false);
        expect(istGeaendert({ ...e, betrag: '1300' }, DTO)).toBe(true);
        expect(istGeaendert({ ...e, betrag: '1.250,5' }, DTO)).toBe(false);
    });
});

describe('pruefeEntwurf', () => {
    const gut = { ...neuerEntwurf({ bezeichnung: '  Miete ', kostengruppe: 'RAUM' }, 1, heute), betrag: '1.200,00' };

    it('baut die Eingabe für den Server mit getrimmtem Namen', () => {
        expect(pruefeEntwurf(gut)).toEqual({
            eingabe: { bezeichnung: 'Miete', betrag: 1200, rhythmus: 'MONATLICH', kostengruppe: 'RAUM', abMonat: '2026-01', bisMonat: null, bwaKontonummer: null },
        });
        expect(pruefeEntwurf({ ...entwurfAusDto(DTO) })).toMatchObject({ eingabe: { version: 3 } });
    });

    it('meldet fehlende Angaben mit den Sätzen des Servers', () => {
        expect(pruefeEntwurf({ ...gut, bezeichnung: ' ' })).toEqual({ fehler: 'Bitte angeben, wofür die Kosten sind.' });
        expect(pruefeEntwurf({ ...gut, betrag: '' })).toEqual({ fehler: 'Der Betrag muss größer als 0 sein.' });
        expect(pruefeEntwurf({ ...gut, betrag: '0' })).toEqual({ fehler: 'Der Betrag muss größer als 0 sein.' });
        expect(pruefeEntwurf({ ...gut, betrag: '12,345' })).toEqual({ fehler: 'Bitte den Betrag mit höchstens zwei Stellen nach dem Komma eingeben.' });
        expect(pruefeEntwurf({ ...gut, betrag: '10000000' })).toEqual({ fehler: 'Der Betrag darf höchstens 9.999.999,99 € sein.' });
        expect(pruefeEntwurf({ ...gut, bezeichnung: 'x'.repeat(121) })).toEqual({ fehler: 'Bitte höchstens 120 Zeichen für „Wofür“.' });
        expect(pruefeEntwurf({ ...gut, bisMonat: '2025-12' })).toEqual({ fehler: 'Das Ende darf nicht vor dem Beginn liegen.' });
    });
});

describe('monatsOptionen', () => {
    it('bietet zwei Jahre zurück bis ein Jahr voraus und ergänzt fremde Werte', () => {
        const optionen = monatsOptionen(heute, ['2019-05']);
        expect(optionen[0]).toEqual({ value: '2019-05', label: 'Mai 2019' });
        expect(optionen[1]).toEqual({ value: '2024-01', label: 'Januar 2024' });
        expect(optionen.at(-1)).toEqual({ value: '2027-12', label: 'Dezember 2027' });
        expect(optionen).toHaveLength(49);
    });
});

describe('vorschlagAlsEingabe', () => {
    it('legt den Vorschlag monatlich ab Januar des Auswertungsjahres an', () => {
        expect(vorschlagAlsEingabe({
            kontonummer: '4360', bezeichnung: 'Versicherungen', kostengruppe: 'VERSICHERUNG_BEITRAG',
            betragBisher: 5_500, monate: 11, betragJeMonat: 500, meistMitRechnung: false,
        }, 2026)).toEqual({
            bezeichnung: 'Versicherungen', betrag: 500, rhythmus: 'MONATLICH', kostengruppe: 'VERSICHERUNG_BEITRAG',
            abMonat: '2026-01', bisMonat: null, bwaKontonummer: '4360',
        });
    });
});
