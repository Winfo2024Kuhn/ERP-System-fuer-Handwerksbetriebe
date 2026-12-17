import { afterEach, describe, expect, it, vi } from 'vitest';
import { fehlermeldungAusAntwort, LEITWEG_HINWEIS, leitwegHinweisFuerKunde, pruefeFirmendatenFuerERechnung, pruefeVorERechnung } from './eRechnungPruefung';

const json = (body: unknown, status: number) =>
    new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

describe('fehlermeldungAusAntwort', () => {
    it('übernimmt die Meldung des Servers', async () => {
        const meldung = 'Für die E-Rechnung fehlen Angaben zu Ihrem Betrieb: Straße, Ort.';
        expect(await fehlermeldungAusAntwort(json({ status: 422, message: meldung }), 'Ersatz')).toBe(meldung);
    });

    it('nimmt den Ersatztext, wenn keine Meldung da ist', async () => {
        expect(await fehlermeldungAusAntwort(json({ status: 500 }), 'Ersatz')).toBe('Ersatz');
        expect(await fehlermeldungAusAntwort(json({ message: '  ' }), 'Ersatz')).toBe('Ersatz');
        expect(await fehlermeldungAusAntwort(json({ message: 42 }), 'Ersatz')).toBe('Ersatz');
        expect(await fehlermeldungAusAntwort(json(null, 500), 'Ersatz')).toBe('Ersatz');
    });

    it('nimmt den Ersatztext, wenn der Körper kein JSON ist', async () => {
        expect(await fehlermeldungAusAntwort(new Response('<html>', { status: 500 }), 'Ersatz')).toBe('Ersatz');
    });
});

describe('pruefeFirmendatenFuerERechnung', () => {
    afterEach(() => vi.unstubAllGlobals());

    it('geht durch, wenn der Server 204 liefert', async () => {
        const fetchMock = vi.fn().mockResolvedValue(new Response(null, { status: 204 }));
        vi.stubGlobal('fetch', fetchMock);
        await expect(pruefeFirmendatenFuerERechnung()).resolves.toBeUndefined();
        expect(fetchMock).toHaveBeenCalledWith('/api/dokument-generator/zugferd-pruefung');
    });

    it('wirft mit der Meldung des Servers bei fehlenden Firmendaten', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(json({ status: 422, message: 'Es fehlt der Ort.' }, 422)));
        await expect(pruefeFirmendatenFuerERechnung()).rejects.toThrow('Es fehlt der Ort.');
    });

    it('wirft mit Ersatztext, wenn der Server nichts Lesbares liefert', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('boom', { status: 500 })));
        await expect(pruefeFirmendatenFuerERechnung()).rejects.toThrow(/Firmendaten reichen/);
    });
});

describe('leitwegHinweisFuerKunde', () => {
    afterEach(() => vi.unstubAllGlobals());

    it('fragt ohne Kunden nichts ab', async () => {
        const fetchMock = vi.fn();
        vi.stubGlobal('fetch', fetchMock);
        expect(await leitwegHinweisFuerKunde(undefined)).toBeNull();
        expect(fetchMock).not.toHaveBeenCalled();
    });

    it('weist auf die fehlende Leitweg-ID eines öffentlichen Auftraggebers hin', async () => {
        const fetchMock = vi.fn().mockResolvedValue(json({ id: 5, kundenart: 'OEFFENTLICH', leitwegId: null }, 200));
        vi.stubGlobal('fetch', fetchMock);
        expect(await leitwegHinweisFuerKunde(5)).toBe(LEITWEG_HINWEIS);
        expect(fetchMock).toHaveBeenCalledWith('/api/kunden/5');
        expect(LEITWEG_HINWEIS).toBe('Öffentlicher Auftraggeber ohne Leitweg-ID. Das Rechnungsportal der Behörde lehnt die Rechnung dann wahrscheinlich ab. Trag die Leitweg-ID beim Kunden nach.');
    });

    it('schweigt bei eingetragener Leitweg-ID und bei Firmen oder Privatkunden', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(json({ kundenart: 'OEFFENTLICH', leitwegId: '04011000-1234512345-06' }, 200)));
        expect(await leitwegHinweisFuerKunde(5)).toBeNull();
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(json({ kundenart: 'FIRMA', leitwegId: null }, 200)));
        expect(await leitwegHinweisFuerKunde(5)).toBeNull();
    });

    it('hält den Versand nicht auf, wenn der Kunde nicht geladen werden kann', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(json({}, 500)));
        expect(await leitwegHinweisFuerKunde(5)).toBeNull();
        vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new Error('offline')));
        expect(await leitwegHinweisFuerKunde(5)).toBeNull();
    });
});

describe('pruefeVorERechnung', () => {
    afterEach(() => vi.unstubAllGlobals());

    const mitBehoerdeOhneLeitweg = () => vi.stubGlobal('fetch', vi.fn((url: string) => Promise.resolve(url === '/api/dokument-generator/zugferd-pruefung'
        ? new Response(null, { status: 204 })
        : json({ kundenart: 'OEFFENTLICH', leitwegId: null }, 200))));

    it('meldet die fehlende Leitweg-ID und geht weiter, wenn der Hinweis es erlaubt (Mailweg)', async () => {
        mitBehoerdeOhneLeitweg();
        const beiHinweis = vi.fn().mockReturnValue(true);
        await expect(pruefeVorERechnung(5, beiHinweis)).resolves.toBe(true);
        expect(beiHinweis).toHaveBeenCalledWith(LEITWEG_HINWEIS);
    });

    it('bricht ab, wenn die Rückfrage verneint wird (Exportweg)', async () => {
        mitBehoerdeOhneLeitweg();
        await expect(pruefeVorERechnung(5, () => Promise.resolve(false))).resolves.toBe(false);
    });

    it('fragt nicht nach, wenn alles da ist', async () => {
        vi.stubGlobal('fetch', vi.fn((url: string) => Promise.resolve(url === '/api/dokument-generator/zugferd-pruefung'
            ? new Response(null, { status: 204 })
            : json({ kundenart: 'OEFFENTLICH', leitwegId: '04011000-1234512345-06' }, 200))));
        const beiHinweis = vi.fn();
        await expect(pruefeVorERechnung(5, beiHinweis)).resolves.toBe(true);
        expect(beiHinweis).not.toHaveBeenCalled();
    });

    it('bricht bei fehlenden Firmendaten ab, bevor der Kunde geladen wird', async () => {
        const fetchMock = vi.fn().mockResolvedValue(json({ message: 'Es fehlt der Ort.' }, 422));
        vi.stubGlobal('fetch', fetchMock);
        const beiHinweis = vi.fn();
        await expect(pruefeVorERechnung(5, beiHinweis)).rejects.toThrow('Es fehlt der Ort.');
        expect(fetchMock).toHaveBeenCalledTimes(1);
        expect(beiHinweis).not.toHaveBeenCalled();
    });
});
