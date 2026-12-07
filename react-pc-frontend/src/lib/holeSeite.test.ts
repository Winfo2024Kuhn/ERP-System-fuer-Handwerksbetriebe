import { afterEach, describe, expect, it, vi } from 'vitest';
import { KEINE_VERBINDUNG } from './apiFehler';
import { holeSeite, SeitenFehler, seitenAdresse } from './holeSeite';

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

afterEach(() => vi.unstubAllGlobals());

describe('seitenAdresse', () => {
    it('hängt nur gesetzte Filter an und immer seite und groesse', () => {
        expect(seitenAdresse('/api/liste', { suche: ' Max Mustermann ', nurNeue: true, leer: '', aus: false, nichts: null, fehlt: undefined, kundeId: 7 }, 2, 25))
            .toBe('/api/liste?suche=Max+Mustermann&nurNeue=true&kundeId=7&seite=2&groesse=25');
    });

    it('nimmt die Zahl 0 als Filterwert mit (z. B. Anrufbeantworter 0)', () => {
        expect(seitenAdresse('/api/liste', { anrufbeantworter: 0 }, 0, 50)).toBe('/api/liste?anrufbeantworter=0&seite=0&groesse=50');
    });

    it('kodiert Sonderzeichen in der Suche', () => {
        expect(seitenAdresse('/api/liste', { suche: 'a&b=c' }, 0, 10)).toBe('/api/liste?suche=a%26b%3Dc&seite=0&groesse=10');
    });
});

describe('holeSeite', () => {
    it('liefert Einträge und Gesamtzahl der einheitlichen Antwort', async () => {
        const fetchMock = vi.fn(async () => json({ eintraege: [{ id: 1 }, { id: 2 }], gesamt: 60, seite: 0, seitenGroesse: 25 }));
        vi.stubGlobal('fetch', fetchMock);
        const abbruch = new AbortController();
        await expect(holeSeite<{ id: number }>('/api/liste?seite=0&groesse=25', 'Liste fehlt.', abbruch.signal))
            .resolves.toEqual({ eintraege: [{ id: 1 }, { id: 2 }], gesamt: 60 });
        expect(fetchMock).toHaveBeenCalledWith('/api/liste?seite=0&groesse=25', { signal: abbruch.signal });
    });

    it('wirft die Meldung des Servers mit Status (400)', async () => {
        vi.stubGlobal('fetch', vi.fn(async () => json({ message: 'Suche zu lang.' }, 400)));
        const fehler = await holeSeite('/api/liste', 'Liste fehlt.').catch((e: unknown) => e);
        expect(fehler).toBeInstanceOf(SeitenFehler);
        expect((fehler as SeitenFehler).message).toBe('Suche zu lang.');
        expect((fehler as SeitenFehler).status).toBe(400);
    });

    it('nimmt den Ersatztext ohne lesbare Meldung und behält den Status (403)', async () => {
        vi.stubGlobal('fetch', vi.fn(async () => new Response('', { status: 403 })));
        const fehler = await holeSeite('/api/liste', 'Liste fehlt.').catch((e: unknown) => e) as SeitenFehler;
        expect(fehler.message).toBe('Liste fehlt.');
        expect(fehler.status).toBe(403);
    });

    it('meldet fehlende Verbindung verständlich', async () => {
        vi.stubGlobal('fetch', vi.fn(async () => { throw new TypeError('Failed to fetch'); }));
        await expect(holeSeite('/api/liste', 'Liste fehlt.')).rejects.toThrow(KEINE_VERBINDUNG);
    });

    it('reicht einen Abbruch unverändert weiter', async () => {
        const abbruch = new DOMException('abgebrochen', 'AbortError');
        vi.stubGlobal('fetch', vi.fn(async () => { throw abbruch; }));
        await expect(holeSeite('/api/liste', 'Liste fehlt.')).rejects.toBe(abbruch);
    });

    it.each([
        ['eine nackte Liste (alte Form)', [{ id: 1 }]],
        ['Springs Seitenform', { content: [{ id: 1 }], totalElements: 1 }],
        ['eine Gesamtzahl, die keine Zahl ist', { eintraege: [], gesamt: '3' }],
        ['null', null],
    ])('lehnt %s mit dem Ersatztext ab', async (_name, body) => {
        vi.stubGlobal('fetch', vi.fn(async () => json(body)));
        await expect(holeSeite('/api/liste', 'Liste fehlt.')).rejects.toThrow('Liste fehlt.');
    });

    it('lehnt unlesbares JSON mit dem Ersatztext ab', async () => {
        vi.stubGlobal('fetch', vi.fn(async () => new Response('<html>', { status: 200 })));
        await expect(holeSeite('/api/liste', 'Liste fehlt.')).rejects.toThrow('Liste fehlt.');
    });
});
