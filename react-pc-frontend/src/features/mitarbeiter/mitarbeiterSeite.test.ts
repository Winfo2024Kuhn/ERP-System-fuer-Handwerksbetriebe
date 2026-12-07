import { afterEach, describe, expect, it, vi } from 'vitest';
import {
    MITARBEITER_JE_SEITE, ladeEinenMitarbeiter, ladeMitarbeiterSeite, leseUebersichtAdresse, mitarbeiterSeiteUrl, uebersichtParameter,
} from './mitarbeiterSeite';

afterEach(() => vi.restoreAllMocks());

describe('Adresse der Mitarbeiter-Übersicht', () => {
    it('liest Seite (ab 1 in der Adresse) und Suche', () => {
        expect(leseUebersichtAdresse(new URLSearchParams('seite=3&suche=%20Max%20'))).toEqual({ seite: 2, suche: 'Max' });
        expect(leseUebersichtAdresse(new URLSearchParams(''))).toEqual({ seite: 0, suche: '' });
    });

    it('nimmt bei Unsinn die erste Seite', () => {
        expect(leseUebersichtAdresse(new URLSearchParams('seite=0')).seite).toBe(0);
        expect(leseUebersichtAdresse(new URLSearchParams('seite=-4')).seite).toBe(0);
        expect(leseUebersichtAdresse(new URLSearchParams('seite=abc')).seite).toBe(0);
        expect(leseUebersichtAdresse(new URLSearchParams('seite=2.5')).seite).toBe(0);
    });

    it('schreibt nur, was vom Standard abweicht, und lässt andere Parameter stehen', () => {
        expect(uebersichtParameter(new URLSearchParams(), { seite: 0, suche: '' }).toString()).toBe('');
        expect(uebersichtParameter(new URLSearchParams('mitarbeiterId=3'), { seite: 1, suche: 'Max M' }).toString())
            .toBe('mitarbeiterId=3&seite=2&suche=Max+M');
    });
});

describe('Server-Aufrufe', () => {
    it('baut die Adresse der Seite mit 24 Einträgen', () => {
        expect(MITARBEITER_JE_SEITE).toBe(24);
        expect(mitarbeiterSeiteUrl({ seite: 0, suche: '' })).toBe('/api/mitarbeiter/seite?seite=0&groesse=24');
        expect(mitarbeiterSeiteUrl({ seite: 2, suche: 'Müller & Co' })).toBe('/api/mitarbeiter/seite?suche=M%C3%BCller+%26+Co&seite=2&groesse=24');
    });

    it('lädt eine Seite', async () => {
        const seite = { eintraege: [{ id: 4 }], gesamt: 57, seite: 1, seitenGroesse: 24 };
        global.fetch = vi.fn(() => Promise.resolve(new Response(JSON.stringify(seite), { status: 200 }))) as unknown as typeof fetch;
        const abbruch = new AbortController();
        await expect(ladeMitarbeiterSeite({ seite: 1, suche: '' }, abbruch.signal)).resolves.toEqual({ eintraege: [{ id: 4 }], gesamt: 57 });
        expect(global.fetch).toHaveBeenCalledWith('/api/mitarbeiter/seite?seite=1&groesse=24', { signal: abbruch.signal });
    });

    it('meldet eine Antwort ohne Seitenform als Fehler statt leerer Liste', async () => {
        global.fetch = vi.fn(() => Promise.resolve(new Response(JSON.stringify({ content: [] }), { status: 200 }))) as unknown as typeof fetch;
        await expect(ladeMitarbeiterSeite({ seite: 0, suche: '' })).rejects.toThrow('Mitarbeiter konnten nicht geladen werden.');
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
