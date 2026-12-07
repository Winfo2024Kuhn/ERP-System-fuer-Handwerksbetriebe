import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
    bescheidPdfUrl, fassungPdfUrl, korrigiereBescheid, ladeBgJahr, ladeBgJahre, ladeBgSatz, ladeBgVorschlag, ladeFassungen, trageBescheidEin,
} from './bgBeitragApi';

type Aufruf = { url: string; init?: RequestInit };
let aufrufe: Aufruf[];
let antwort: { status: number; body?: unknown };

beforeEach(() => {
    aufrufe = [];
    antwort = { status: 200, body: {} };
    global.fetch = vi.fn((url: string, init?: RequestInit) => {
        aufrufe.push({ url, init });
        const { status, body } = antwort;
        return Promise.resolve(new Response(body === undefined ? null : JSON.stringify(body), { status }));
    }) as unknown as typeof fetch;
});
afterEach(() => vi.restoreAllMocks());

const pdf = new File(['%PDF'], 'BGHM-Bescheid-2025.pdf', { type: 'application/pdf' });
const formWerte = (init?: RequestInit) => Object.fromEntries([...(init?.body as FormData).entries()].filter(([k]) => k !== 'datei'));
const JAHR_2025 = { jahr: 2025, lohnsummeErp: 176900, hochgerechnetProzent: 1.85, hochgerechnetBeitrag: 3272.65, bescheid: null };
const SATZ = { prozent: 2.14, quelle: 'BESCHEID', bescheidJahr: 2025, gewerkName: null };

describe('ladeBgJahr', () => {
    it('fragt ein Jahr ab', async () => {
        const zeile = { jahr: 2024, lohnsummeErp: 160000, hochgerechnetProzent: 1.85, hochgerechnetBeitrag: 2960, bescheid: null };
        antwort = { status: 200, body: zeile };
        await expect(ladeBgJahr(2024)).resolves.toEqual(zeile);
        expect(aufrufe[0].url).toBe('/api/firma/bg-beitraege/2024');
    });
    it('reicht die Meldung des Servers weiter', async () => {
        antwort = { status: 400, body: { message: 'Bitte ein Jahr zwischen 2000 und 2027 angeben.' } };
        await expect(ladeBgJahr(1999)).rejects.toThrow('Bitte ein Jahr zwischen 2000 und 2027 angeben.');
    });
});

describe('ladeBgJahre', () => {
    it('fragt eine Seite mit seite und groesse ab', async () => {
        antwort = { status: 200, body: { eintraege: [JAHR_2025], gesamt: 11, seite: 1, seitenGroesse: 10 } };
        await expect(ladeBgJahre(1, 10)).resolves.toEqual({ eintraege: [JAHR_2025], gesamt: 11 });
        expect(aufrufe[0].url).toBe('/api/firma/bg-beitraege?seite=1&groesse=10');
    });
    it('lehnt eine unbrauchbare Antwort ab', async () => {
        antwort = { status: 200, body: [] };
        await expect(ladeBgJahre(0, 10)).rejects.toThrow('Die Beiträge je Jahr konnten nicht geladen werden.');
    });
    it('reicht die Meldung des Servers weiter', async () => {
        antwort = { status: 403, body: { message: 'Nur für Admins.' } };
        await expect(ladeBgJahre(0, 10)).rejects.toThrow('Nur für Admins.');
    });
});

describe('ladeBgSatz', () => {
    it('holt den Satz für die Kalkulation', async () => {
        antwort = { status: 200, body: SATZ };
        await expect(ladeBgSatz()).resolves.toEqual(SATZ);
        expect(aufrufe[0].url).toBe('/api/firma/bg-satz');
    });
    it('lehnt eine Antwort ohne Satz ab', async () => {
        antwort = { status: 200, body: {} };
        await expect(ladeBgSatz()).rejects.toThrow('Der Satz für die Kalkulation konnte nicht geladen werden.');
    });
});

describe('Bescheid speichern', () => {
    it('trägt mit PDF als multipart ein, Beträge mit Punkt', async () => {
        antwort = { status: 201, body: { id: 7 } };
        await trageBescheidEin({ jahr: 2025, beitrag: 3786, lohnsumme: 176900 }, pdf);
        expect(aufrufe[0].url).toBe('/api/firma/bg-bescheide');
        expect(aufrufe[0].init?.method).toBe('POST');
        expect(formWerte(aufrufe[0].init)).toEqual({ jahr: '2025', beitrag: '3786.00', lohnsumme: '176900.00' });
        expect(((aufrufe[0].init?.body as FormData).get('datei') as File).name).toBe('BGHM-Bescheid-2025.pdf');
    });
    it('korrigiert per PUT, ohne neue PDF ohne Datei', async () => {
        await korrigiereBescheid(7, { jahr: 2025, beitrag: 3800.5, lohnsumme: 176900 }, null);
        expect(aufrufe[0].url).toBe('/api/firma/bg-bescheide/7');
        expect(aufrufe[0].init?.method).toBe('PUT');
        expect(formWerte(aufrufe[0].init)).toEqual({ jahr: '2025', beitrag: '3800.50', lohnsumme: '176900.00' });
        expect((aufrufe[0].init?.body as FormData).has('datei')).toBe(false);
    });
    it('zeigt die Meldung des Servers bei 400', async () => {
        antwort = { status: 400, body: { message: 'Für 2024 ist schon ein Bescheid eingetragen. Bitte dort korrigieren.' } };
        await expect(korrigiereBescheid(7, { jahr: 2024, beitrag: 1, lohnsumme: 1 }, null))
            .rejects.toThrow('Für 2024 ist schon ein Bescheid eingetragen. Bitte dort korrigieren.');
    });
});

describe('Fassungen, Vorschlag und PDF-Adressen', () => {
    it('lädt Fassungen seitenweise', async () => {
        antwort = { status: 200, body: { eintraege: [], gesamt: 0, seite: 1, seitenGroesse: 10 } };
        await expect(ladeFassungen(7, 1, 10)).resolves.toEqual({ eintraege: [], gesamt: 0 });
        expect(aufrufe[0].url).toBe('/api/firma/bg-bescheide/7/fassungen?seite=1&groesse=10');
    });
    it('schickt nur die PDF an die KI', async () => {
        antwort = { status: 200, body: { kiVerfuegbar: true, jahr: 2025, beitrag: 3786, lohnsumme: 176900, hinweis: null } };
        await expect(ladeBgVorschlag(pdf)).resolves.toMatchObject({ beitrag: 3786 });
        expect(aufrufe[0].url).toBe('/api/firma/bg-bescheide/vorschlag');
        expect([...(aufrufe[0].init?.body as FormData).keys()]).toEqual(['datei']);
    });
    it('baut die Adressen der PDFs', () => {
        expect(bescheidPdfUrl(7)).toBe('/api/firma/bg-bescheide/7/pdf');
        expect(fassungPdfUrl(3)).toBe('/api/firma/bg-bescheide/fassungen/3/pdf');
    });
});
