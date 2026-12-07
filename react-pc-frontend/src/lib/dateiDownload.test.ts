import { afterEach, describe, expect, it, vi } from 'vitest';
import { dateinameAusKopf, ladeDateiHerunter } from './dateiDownload';
import { starteDownload } from './herunterladen';

vi.mock('./herunterladen', () => ({ starteDownload: vi.fn() }));

afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
    vi.useRealTimers();
    vi.mocked(starteDownload).mockClear();
});

describe('dateinameAusKopf', () => {
    it('liest den Namen aus Content-Disposition', () => {
        expect(dateinameAusKopf('attachment; filename="Kostenstelle-Fuhrpark-2026.csv"', 'x.csv')).toBe('Kostenstelle-Fuhrpark-2026.csv');
        expect(dateinameAusKopf("attachment; filename*=UTF-8''Kostenstelle-B%C3%BCro-alle.csv", 'x.csv')).toBe('Kostenstelle-Büro-alle.csv');
    });

    it('nimmt den Ersatznamen, wenn der Kopf fehlt oder kaputt ist', () => {
        expect(dateinameAusKopf(null, 'x.csv')).toBe('x.csv');
        expect(dateinameAusKopf('attachment', 'x.csv')).toBe('x.csv');
        expect(dateinameAusKopf("attachment; filename*=UTF-8''%E0%A4%A", 'x.csv')).toBe('x.csv');
    });
});

describe('ladeDateiHerunter', () => {
    it('holt die Datei, startet den Download mit dem Namen des Servers und gibt die Adresse später frei', async () => {
        vi.useFakeTimers();
        const erzeugt = vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:test');
        const freigegeben = vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => undefined);
        const fetchMock = vi.fn(async () => new Response('<Invoice />', {
            status: 200,
            headers: { 'Content-Type': 'application/xml', 'Content-Disposition': 'attachment; filename="RE-4711.xml"' },
        }));
        vi.stubGlobal('fetch', fetchMock);

        await ladeDateiHerunter('/api/lieferanten/7/dokumente/42/original-xml', 'ersatz.xml', 'Ging nicht.');

        expect(fetchMock).toHaveBeenCalledWith('/api/lieferanten/7/dokumente/42/original-xml', undefined);
        expect(erzeugt).toHaveBeenCalledTimes(1);
        expect(starteDownload).toHaveBeenCalledWith('blob:test', 'RE-4711.xml');
        expect(freigegeben).not.toHaveBeenCalled();
        vi.advanceTimersByTime(60_000);
        expect(freigegeben).toHaveBeenCalledWith('blob:test');
    });

    it('nimmt ohne Namen des Servers den Ersatznamen', async () => {
        vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:test');
        vi.stubGlobal('fetch', vi.fn(async () => new Response('x', { status: 200 })));
        await ladeDateiHerunter('/api/x', 'ersatz.xml', 'Ging nicht.');
        expect(starteDownload).toHaveBeenCalledWith('blob:test', 'ersatz.xml');
    });

    it('wirft bei einem Fehler des Servers dessen Meldung, sonst den Ersatztext, und lädt nichts herunter', async () => {
        vi.stubGlobal('fetch', vi.fn(async () => new Response('', { status: 404 })));
        await expect(ladeDateiHerunter('/api/x', 'ersatz.xml', 'Ging nicht.')).rejects.toThrow('Ging nicht.');
        vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify({ message: 'Kein Recht.' }), { status: 403 })));
        await expect(ladeDateiHerunter('/api/x', 'ersatz.xml', 'Ging nicht.')).rejects.toThrow('Kein Recht.');
        expect(starteDownload).not.toHaveBeenCalled();
    });
});
