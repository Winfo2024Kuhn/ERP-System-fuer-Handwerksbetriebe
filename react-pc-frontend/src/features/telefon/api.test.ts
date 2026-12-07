import { afterEach, describe, expect, it, vi } from 'vitest';
import { ladeAnrufe, ladeSprachnachrichten } from './api';
import { anruf, antwort, nachricht, seitenAntwort, stubbeFetch } from './telefonTestdaten';

afterEach(() => vi.unstubAllGlobals());

const parameter = (mock: ReturnType<typeof stubbeFetch>) => new URL(String(mock.mock.calls[0][0]), 'http://localhost').searchParams;

describe('ladeSprachnachrichten', () => {
    it('fragt eine Seite mit Filtern ab und liefert Einträge und Gesamtzahl', async () => {
        const fetchMock = stubbeFetch(() => seitenAntwort([nachricht({ id: 11 })], 60));
        const seite = await ladeSprachnachrichten({ anrufbeantworter: 0, tag: '2026-09-29', kundeId: 7 }, 2, 25);
        expect(seite.gesamt).toBe(60);
        expect(seite.eintraege.map((n) => n.id)).toEqual([11]);
        const p = parameter(fetchMock);
        expect(p.get('anrufbeantworter')).toBe('0');
        expect(p.get('tag')).toBe('2026-09-29');
        expect(p.get('kundeId')).toBe('7');
        expect(p.get('seite')).toBe('2');
        expect(p.get('groesse')).toBe('25');
        expect(p.has('nurNeue')).toBe(false);
    });

    it('meldet fehlendes Recht in Handwerker-Sprache', async () => {
        stubbeFetch(() => antwort({ message: 'Forbidden' }, 403));
        await expect(ladeSprachnachrichten({}, 0, 25)).rejects.toThrow('Dafür fehlt Ihnen das Recht „Anrufe & Anrufbeantworter“.');
    });

    it('zeigt die Meldung des Servers bei 400', async () => {
        stubbeFetch(() => antwort({ message: 'Ungültiger Tag.' }, 400));
        await expect(ladeSprachnachrichten({ tag: 'x' }, 0, 25)).rejects.toThrow('Ungültiger Tag.');
    });
});

describe('ladeAnrufe', () => {
    it('liest die einheitliche Seitenform und schickt die Filter mit', async () => {
        const fetchMock = stubbeFetch(() => seitenAntwort([anruf({ id: 3 })], 140));
        const seite = await ladeAnrufe({ art: 'VERPASST', suche: ' Max ', lieferantId: 3 }, 1, 50);
        expect(seite).toEqual({ eintraege: [expect.objectContaining({ id: 3 })], gesamt: 140 });
        const p = parameter(fetchMock);
        expect(p.get('art')).toBe('VERPASST');
        expect(p.get('suche')).toBe('Max');
        expect(p.get('lieferantId')).toBe('3');
        expect(p.get('seite')).toBe('1');
        expect(p.get('groesse')).toBe('50');
        expect(p.has('nurOffen')).toBe(false);
    });
});
