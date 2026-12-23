import { describe, expect, it } from 'vitest';
import type { NaechsteAuftragsnummerResponse } from './auftragsnummerHinweis';
import { aufManuell, mitVorschlag, nummerAus, startStand } from './auftragsnummerStand';

const vorschlag = (teil: Partial<NaechsteAuftragsnummerResponse>): NaechsteAuftragsnummerResponse => ({
    auftragsnummer: '2026/10/00101', prefix: '2026/10/', zaehler: 101, kundenLogik: false,
    neuerKundeImJahr: false, kundenSlot: 0, auftragImJahr: 0, ...teil,
});
const EIGEN = vorschlag({ auftragsnummer: '2026-0043', prefix: '', zaehler: 0, eigenesMuster: true });

describe('startStand', () => {
    it('zerlegt nur Nummern im bisherigen Format, alle anderen bleiben ganz', () => {
        expect(startStand('2026/11/09600')).toMatchObject({ art: 'bisher', prefix: '2026/11/', zaehler: '09600' });
        expect(startStand('2026/11/123')).toMatchObject({ art: 'ganz', ganzeNummer: '2026/11/123' });
        expect(startStand('A-2026-1042-2')).toMatchObject({ art: 'ganz', ganzeNummer: 'A-2026-1042-2' });
    });

    it.each(['2026/11/09600', '2026/11/123', '43', 'A-2026-1042-2'])('gibt %s unverändert wieder her', (nummer) => {
        expect(nummerAus(startStand(nummer))).toBe(nummer);
    });
});

describe('mitVorschlag', () => {
    it('setzt im bisherigen Format Jahr/Monat und Zahl', () => {
        expect(nummerAus(mitVorschlag(startStand(''), vorschlag({})))).toBe('2026/10/00101');
    });

    it('zeigt bei eigenem Muster die ganze Nummer', () => {
        expect(mitVorschlag(startStand(''), EIGEN)).toMatchObject({ art: 'ganz', ganzeNummer: '2026-0043' });
    });

    it('lässt bei manueller Vergabe alles stehen, egal welcher Vorschlag kommt', () => {
        const getippt = { ...aufManuell(startStand('')), zaehler: '00777' };
        expect(mitVorschlag(getippt, vorschlag({}))).toBe(getippt);
        expect(mitVorschlag(getippt, EIGEN)).toBe(getippt);
    });
});

describe('aufManuell', () => {
    it('füllt Monat und Zahl in Teilen auf', () => {
        const stand = aufManuell(startStand('2026/11/09600'));
        expect(nummerAus({ ...stand, monat: '3', zaehler: '7' })).toBe('2026/03/00007');
    });

    it('ohne Eingabe ist die Nummer leer', () => {
        expect(nummerAus({ ...aufManuell(startStand('43')), eingabe: '  ' })).toBe('');
    });
});
