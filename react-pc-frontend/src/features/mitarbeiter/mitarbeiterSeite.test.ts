import { afterEach, describe, expect, it, vi } from 'vitest';
import {
    MITARBEITER_JE_SEITE, STANDARD_STAND, filterBeschreibung, filterGesetzt, ladeEinenMitarbeiter, ladeMitarbeiterSeite,
    leseUebersichtAdresse, mitarbeiterSeiteUrl, uebersichtParameter, type UebersichtStand,
} from './mitarbeiterSeite';

const stand = (teil: Partial<UebersichtStand> = {}): UebersichtStand => ({ ...STANDARD_STAND, ...teil });

afterEach(() => vi.restoreAllMocks());

describe('Adresse der Mitarbeiter-Übersicht', () => {
    it('liest Seite (ab 1 in der Adresse) und Suche', () => {
        expect(leseUebersichtAdresse(new URLSearchParams('seite=3&suche=%20Max%20'))).toEqual(stand({ seite: 2, suche: 'Max' }));
        expect(leseUebersichtAdresse(new URLSearchParams(''))).toEqual({ seite: 0, suche: '', abteilungId: null, status: 'aktiv' });
    });

    it('liest Abteilung und Status; Standard ist „alle Abteilungen“ und „Aktiv“', () => {
        expect(leseUebersichtAdresse(new URLSearchParams('abteilung=3&status=nicht-aktiv')))
            .toEqual(stand({ abteilungId: 3, status: 'nicht-aktiv' }));
        expect(leseUebersichtAdresse(new URLSearchParams('status=alle')).status).toBe('alle');
    });

    it('fällt bei ungültiger Abteilung oder ungültigem Status still auf den Standard zurück', () => {
        for (const roh of ['abc', '0', '-2', '1.5', '99999999999']) {
            expect(leseUebersichtAdresse(new URLSearchParams(`abteilung=${roh}`)).abteilungId).toBeNull();
        }
        expect(leseUebersichtAdresse(new URLSearchParams('status=xyz')).status).toBe('aktiv');
        expect(leseUebersichtAdresse(new URLSearchParams('status=aktiv')).status).toBe('aktiv');
    });

    it('nimmt bei Unsinn die erste Seite', () => {
        expect(leseUebersichtAdresse(new URLSearchParams('seite=0')).seite).toBe(0);
        expect(leseUebersichtAdresse(new URLSearchParams('seite=-4')).seite).toBe(0);
        expect(leseUebersichtAdresse(new URLSearchParams('seite=abc')).seite).toBe(0);
        expect(leseUebersichtAdresse(new URLSearchParams('seite=2.5')).seite).toBe(0);
    });

    it('schreibt nur, was vom Standard abweicht, und lässt andere Parameter stehen', () => {
        expect(uebersichtParameter(new URLSearchParams(), stand()).toString()).toBe('');
        expect(uebersichtParameter(new URLSearchParams('mitarbeiterId=3'), stand({ seite: 1, suche: 'Max M' })).toString())
            .toBe('mitarbeiterId=3&seite=2&suche=Max+M');
    });

    it('schreibt Abteilung und Status, lässt den Standard „Aktiv“ weg und entfernt alte Werte', () => {
        expect(uebersichtParameter(new URLSearchParams(), stand({ abteilungId: 2, status: 'nicht-aktiv' })).toString())
            .toBe('abteilung=2&status=nicht-aktiv');
        expect(uebersichtParameter(new URLSearchParams('abteilung=2&status=alle'), stand()).toString()).toBe('');
        expect(uebersichtParameter(new URLSearchParams(), stand({ status: 'alle' })).toString()).toBe('status=alle');
    });
});

describe('Filter erkennen und beschreiben', () => {
    const abteilungen = [{ id: 2, name: 'Werkstatt' }];

    it('erkennt, ob vom Standard abweichend gefiltert wird', () => {
        expect(filterGesetzt(stand())).toBe(false);
        expect(filterGesetzt(stand({ seite: 3 }))).toBe(false);
        expect(filterGesetzt(stand({ suche: 'must' }))).toBe(true);
        expect(filterGesetzt(stand({ abteilungId: 2 }))).toBe(true);
        expect(filterGesetzt(stand({ status: 'alle' }))).toBe(true);
    });

    it('beschreibt Abteilung, Status und Suche in einem Satz', () => {
        expect(filterBeschreibung(stand({ abteilungId: 2, suche: 'must' }), abteilungen))
            .toBe('Gefiltert nach: Abteilung „Werkstatt“, nur aktive, Suche „must“.');
        expect(filterBeschreibung(stand({ status: 'nicht-aktiv' }), abteilungen)).toBe('Gefiltert nach: nur nicht aktive.');
        expect(filterBeschreibung(stand({ status: 'alle', suche: 'Max' }), abteilungen)).toBe('Gefiltert nach: Suche „Max“.');
        expect(filterBeschreibung(stand({ abteilungId: 9, status: 'alle' }), abteilungen)).toBe('Gefiltert nach: gewählte Abteilung.');
    });
});

describe('Server-Aufrufe', () => {
    it('baut die Adresse der Seite mit 24 Einträgen', () => {
        expect(MITARBEITER_JE_SEITE).toBe(24);
        expect(mitarbeiterSeiteUrl(stand())).toBe('/api/mitarbeiter/seite?aktiv=true&seite=0&groesse=24');
        expect(mitarbeiterSeiteUrl(stand({ seite: 2, suche: 'Müller & Co' })))
            .toBe('/api/mitarbeiter/seite?suche=M%C3%BCller+%26+Co&aktiv=true&seite=2&groesse=24');
    });

    it('schickt Abteilung und Status an den Server: Aktiv → aktiv=true, Nicht aktiv → aktiv=false, Alle → ohne', () => {
        expect(mitarbeiterSeiteUrl(stand({ abteilungId: 3, status: 'nicht-aktiv' })))
            .toBe('/api/mitarbeiter/seite?abteilungId=3&aktiv=false&seite=0&groesse=24');
        expect(mitarbeiterSeiteUrl(stand({ status: 'alle' }))).toBe('/api/mitarbeiter/seite?seite=0&groesse=24');
    });

    it('lädt eine Seite', async () => {
        const seite = { eintraege: [{ id: 4 }], gesamt: 57, seite: 1, seitenGroesse: 24 };
        global.fetch = vi.fn(() => Promise.resolve(new Response(JSON.stringify(seite), { status: 200 }))) as unknown as typeof fetch;
        const abbruch = new AbortController();
        await expect(ladeMitarbeiterSeite(stand({ seite: 1 }), abbruch.signal)).resolves.toEqual({ eintraege: [{ id: 4 }], gesamt: 57 });
        expect(global.fetch).toHaveBeenCalledWith('/api/mitarbeiter/seite?aktiv=true&seite=1&groesse=24', { signal: abbruch.signal });
    });

    it('meldet eine Antwort ohne Seitenform als Fehler statt leerer Liste', async () => {
        global.fetch = vi.fn(() => Promise.resolve(new Response(JSON.stringify({ content: [] }), { status: 200 }))) as unknown as typeof fetch;
        await expect(ladeMitarbeiterSeite(stand())).rejects.toThrow('Mitarbeiter konnten nicht geladen werden.');
    });

    it('lädt einen einzelnen Mitarbeiter und meldet „gibt es nicht mehr“ bei 404', async () => {
        global.fetch = vi.fn((url: string) => Promise.resolve(url.endsWith('/4')
            ? new Response(JSON.stringify({ id: 4, vorname: 'Max' }), { status: 200 })
            : new Response(null, { status: 404 }))) as unknown as typeof fetch;
        await expect(ladeEinenMitarbeiter('4')).resolves.toMatchObject({ id: 4 });
        expect(global.fetch).toHaveBeenCalledWith('/api/mitarbeiter/4', { signal: undefined });
        await expect(ladeEinenMitarbeiter('9')).rejects.toThrow('Diesen Mitarbeiter gibt es nicht mehr.');
    });
});
