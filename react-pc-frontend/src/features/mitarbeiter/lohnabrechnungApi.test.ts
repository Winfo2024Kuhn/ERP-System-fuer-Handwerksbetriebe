import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ladeDarfLohnSehen, nimmKeinLohnZurueck, trageLohnabrechnungNach, vermerkeKeinLohn } from './lohnabrechnungApi';

type Aufruf = { url: string; init?: RequestInit };
let aufrufe: Aufruf[];
let antwort: { status: number; body?: unknown };

beforeEach(() => {
    aufrufe = [];
    antwort = { status: 204 };
    global.fetch = vi.fn((url: string, init?: RequestInit) => {
        aufrufe.push({ url, init });
        const { status, body } = antwort;
        return Promise.resolve(new Response(body === undefined ? null : JSON.stringify(body), { status }));
    }) as unknown as typeof fetch;
});
afterEach(() => vi.restoreAllMocks());

const EINTRAG = { mitarbeiterId: 4, jahr: 2026, monat: 3 };

describe('trageLohnabrechnungNach', () => {
    it('schickt die Angaben als multipart, Betrag mit Punkt, PDF nur wenn gewählt', async () => {
        antwort = { status: 201, body: { id: 9 } };
        const datei = new File(['%PDF'], 'lohn.pdf', { type: 'application/pdf' });

        await trageLohnabrechnungNach({ ...EINTRAG, bruttolohn: 2879.8, datei });
        await trageLohnabrechnungNach({ ...EINTRAG, bruttolohn: 100, datei: null });

        expect(aufrufe[0].url).toBe('/api/lohnabrechnungen');
        expect(aufrufe[0].init?.method).toBe('POST');
        const form = aufrufe[0].init?.body as FormData;
        expect(Object.fromEntries([...form.entries()].filter(([k]) => k !== 'datei'))).toEqual({
            mitarbeiterId: '4', jahr: '2026', monat: '3', bruttolohn: '2879.80',
        });
        expect((form.get('datei') as File).name).toBe('lohn.pdf');
        expect((aufrufe[1].init?.body as FormData).has('datei')).toBe(false);
    });

    it('gibt die Meldung des Servers weiter', async () => {
        antwort = { status: 409, body: { message: 'Für März 2026 gibt es schon eine Lohnabrechnung.' } };
        await expect(trageLohnabrechnungNach({ ...EINTRAG, bruttolohn: 1, datei: null }))
            .rejects.toThrow('Für März 2026 gibt es schon eine Lohnabrechnung.');
    });
});

describe('kein Lohn in diesem Monat', () => {
    it('vermerkt per PUT mit JSON', async () => {
        await vermerkeKeinLohn(EINTRAG);
        expect(aufrufe[0].url).toBe('/api/lohnabrechnungen/kein-lohn');
        expect(aufrufe[0].init?.method).toBe('PUT');
        expect(JSON.parse(aufrufe[0].init?.body as string)).toEqual(EINTRAG);
        expect(new Headers(aufrufe[0].init?.headers).get('Content-Type')).toBe('application/json');
    });

    it('nimmt den Vermerk per DELETE zurück', async () => {
        await nimmKeinLohnZurueck(EINTRAG);
        expect(aufrufe[0].url).toBe('/api/lohnabrechnungen/kein-lohn?mitarbeiterId=4&jahr=2026&monat=3');
        expect(aufrufe[0].init?.method).toBe('DELETE');
    });

    it('meldet einen Fehler mit verständlichem Text', async () => {
        antwort = { status: 500 };
        await expect(vermerkeKeinLohn(EINTRAG)).rejects.toThrow('Der Vermerk „Kein Lohn“ konnte nicht gespeichert werden.');
    });
});

describe('ladeDarfLohnSehen', () => {
    it('liest das Recht', async () => {
        antwort = { status: 200, body: { darfLohnSehen: true } };
        await expect(ladeDarfLohnSehen()).resolves.toBe(true);
        expect(aufrufe[0].url).toBe('/api/lohnabrechnungen/berechtigung');
    });
    it('wertet eine unklare Antwort als „nein“', async () => {
        antwort = { status: 200, body: {} };
        await expect(ladeDarfLohnSehen()).resolves.toBe(false);
    });
});
