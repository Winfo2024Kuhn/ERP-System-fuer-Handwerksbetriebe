import { afterEach, describe, expect, it, vi } from 'vitest';
import {
    aendereZusatzkosten, ladeErgebnis, legeZusatzkostenAn, loescheZusatzkosten,
    speichereEinstellungen, speichereGemeinkosten, uebernehmeStundensatz,
} from './stundensatzApi';
import { testErgebnis } from './stundensatzTestdaten';

function antwort(body: unknown, status = 200): Response {
    return { ok: status < 400, status, json: () => Promise.resolve(body) } as Response;
}

afterEach(() => vi.unstubAllGlobals());

describe('stundensatzApi', () => {
    it('lädt das Ergebnis eines Jahres und reicht das Abbruch-Signal weiter', async () => {
        const fetchMock = vi.fn().mockResolvedValue(antwort(testErgebnis()));
        vi.stubGlobal('fetch', fetchMock);
        const abbruch = new AbortController();
        await expect(ladeErgebnis(2026, abbruch.signal)).resolves.toMatchObject({ jahr: 2026 });
        expect(fetchMock).toHaveBeenCalledWith('/api/verrechnungslohn?jahr=2026', { signal: abbruch.signal });
    });

    it('schickt die Einstellungen vollständig per PUT', async () => {
        const fetchMock = vi.fn().mockResolvedValue(antwort(testErgebnis()));
        vi.stubGlobal('fetch', fetchMock);
        const anfrage = { interneQuoteProzent: 5, gewinnProzent: 20, wagnisProzent: 3, abteilungAufschlaege: [] };
        await speichereEinstellungen(2026, anfrage);
        const [url, init] = fetchMock.mock.calls[0];
        expect(url).toBe('/api/verrechnungslohn/2026/einstellungen');
        expect(init.method).toBe('PUT');
        expect(JSON.parse(init.body)).toEqual(anfrage);
    });

    it('kodiert den Schlüssel einer Kostenzeile und schickt null für „automatisch“', async () => {
        const fetchMock = vi.fn().mockResolvedValue(antwort(testErgebnis()));
        vi.stubGlobal('fetch', fetchMock);
        await speichereGemeinkosten(2026, 'BWA:FAHRZEUG', null);
        expect(fetchMock.mock.calls[0][0]).toBe('/api/verrechnungslohn/2026/gemeinkosten/BWA%3AFAHRZEUG');
        expect(JSON.parse(fetchMock.mock.calls[0][1].body)).toEqual({ betragJahr: null });
    });

    it('legt Zusatzkosten an, ändert und löscht sie', async () => {
        const fetchMock = vi.fn().mockResolvedValue(antwort(testErgebnis()));
        vi.stubGlobal('fetch', fetchMock);
        await legeZusatzkostenAn(2026, { bezeichnung: 'Rundfunkbeitrag', betragJahr: 220.32 });
        await aendereZusatzkosten(2026, 1, { bezeichnung: 'Rundfunk', betragJahr: 220 });
        await loescheZusatzkosten(2026, 1);
        expect(fetchMock.mock.calls.map(([url, init]) => `${init.method} ${url}`)).toEqual([
            'POST /api/verrechnungslohn/2026/zusatzkosten',
            'PUT /api/verrechnungslohn/2026/zusatzkosten/1',
            'DELETE /api/verrechnungslohn/2026/zusatzkosten/1',
        ]);
    });

    it('übernimmt den Satz und zeigt bei Ablehnung die Meldung des Servers', async () => {
        const fetchMock = vi.fn()
            .mockResolvedValueOnce(antwort({ aktualisierteArbeitsgaenge: 14, jahr: 2026, satz: 79.13 }))
            .mockResolvedValueOnce(antwort({ status: 400, message: 'Es gibt noch keine verkaufbaren Stunden für 2026.' }, 400));
        vi.stubGlobal('fetch', fetchMock);
        await expect(uebernehmeStundensatz(2026)).resolves.toEqual({ aktualisierteArbeitsgaenge: 14, jahr: 2026, satz: 79.13 });
        expect(JSON.parse(fetchMock.mock.calls[0][1].body)).toEqual({ jahr: 2026 });
        await expect(uebernehmeStundensatz(2026)).rejects.toThrow('Es gibt noch keine verkaufbaren Stunden für 2026.');
    });

    it('schickt „nur erhöhen“ nur mit, wenn gewünscht', async () => {
        const fetchMock = vi.fn().mockResolvedValue(antwort({ aktualisierteArbeitsgaenge: 3, jahr: 2026, satz: 79.13 }));
        vi.stubGlobal('fetch', fetchMock);
        await uebernehmeStundensatz(2026, true);
        expect(JSON.parse(fetchMock.mock.calls[0][1].body)).toEqual({ jahr: 2026, nurErhoehen: true });
    });
});
