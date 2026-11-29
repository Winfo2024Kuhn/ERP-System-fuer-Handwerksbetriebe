import { afterEach, describe, expect, it, vi } from 'vitest';
import {
    aendereBwaKopf, aendereBwaZeile, ladeBwa, legeBwaVonHandAn, legeBwaZeileAn, loescheBwa, loescheBwaZeile, ladeBwaHoch, leseBwaNeu,
} from './bwaApi';
import { testBwa } from './bwaTestdaten';

function antwort(body: unknown, status = 200): Response {
    return { ok: status < 400, status, json: () => Promise.resolve(body) } as Response;
}

afterEach(() => vi.unstubAllGlobals());

const pdf = () => new File(['%PDF-1.4'], 'BWA 09-2026.pdf', { type: 'application/pdf' });

describe('ladeBwaHoch', () => {
    it('schickt die Datei als „datei“ und liefert die gelesene BWA', async () => {
        const fetchMock = vi.fn().mockResolvedValue(antwort(testBwa(), 201));
        vi.stubGlobal('fetch', fetchMock);
        await expect(ladeBwaHoch(pdf())).resolves.toEqual({ art: 'ok', bwa: testBwa() });
        const [url, init] = fetchMock.mock.calls[0];
        expect(url).toBe('/api/bwa/hochladen');
        expect(init.method).toBe('POST');
        const body = init.body as FormData;
        expect((body.get('datei') as File).name).toBe('BWA 09-2026.pdf');
        expect(body.has('jahr')).toBe(false);
    });

    it('meldet fehlenden Monat und Jahr gesondert und schickt sie beim zweiten Versuch mit', async () => {
        const meldung = 'Monat und Jahr ließen sich nicht erkennen. Bitte von Hand angeben.';
        const fetchMock = vi.fn()
            .mockResolvedValueOnce(antwort({ status: 422, message: meldung }, 422))
            .mockResolvedValueOnce(antwort(testBwa(), 201));
        vi.stubGlobal('fetch', fetchMock);
        await expect(ladeBwaHoch(pdf())).resolves.toEqual({ art: 'monatJahrFehlt', meldung });
        await ladeBwaHoch(pdf(), { jahr: 2026, monat: null });
        const body = fetchMock.mock.calls[1][1].body as FormData;
        expect(body.get('jahr')).toBe('2026');
        expect(body.has('monat')).toBe(false);
    });

    it('wirft andere Ablehnungen mit dem Satz des Servers', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(antwort({ status: 400, message: 'Bitte eine PDF-Datei hochladen.' }, 400)));
        await expect(ladeBwaHoch(pdf())).rejects.toThrow('Bitte eine PDF-Datei hochladen.');
    });
});

describe('BWA bearbeiten', () => {
    it('ruft die Endpunkte aus dem Vertrag auf', async () => {
        const fetchMock = vi.fn().mockImplementation(async () => antwort(testBwa()));
        vi.stubGlobal('fetch', fetchMock);
        const zeile = { kontonummer: '4360', bezeichnung: 'Versicherungen', betragMonat: 350, betragKumuliert: null, kostengruppe: 'VERSICHERUNG_BEITRAG' as const };
        await ladeBwa(7);
        await legeBwaVonHandAn(2026, 9);
        await aendereBwaKopf(7, { jahr: 2026, monat: 9, dokumentArt: 'AUSWERTUNG' });
        await leseBwaNeu(7);
        await legeBwaZeileAn(7, zeile);
        await aendereBwaZeile(7, 11, zeile);
        fetchMock.mockResolvedValueOnce({ ok: true, status: 204, json: () => Promise.reject(new Error('leer')) } as Response);
        await loescheBwaZeile(7, 11);
        fetchMock.mockResolvedValueOnce({ ok: true, status: 204, json: () => Promise.reject(new Error('leer')) } as Response);
        await loescheBwa(7);
        expect(fetchMock.mock.calls.map(([url, init]) => `${init?.method ?? 'GET'} ${url}`)).toEqual([
            'GET /api/bwa/7',
            'POST /api/bwa/hand',
            'PUT /api/bwa/7',
            'POST /api/bwa/7/neu-lesen',
            'POST /api/bwa/7/positionen',
            'PUT /api/bwa/7/positionen/11',
            'DELETE /api/bwa/7/positionen/11',
            'DELETE /api/bwa/7',
        ]);
        expect(JSON.parse(fetchMock.mock.calls[1][1].body)).toEqual({ jahr: 2026, monat: 9 });
    });
});
