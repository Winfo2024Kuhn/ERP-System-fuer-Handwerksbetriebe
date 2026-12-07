import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
    aendereLohnabrechnung, ladeDarfLohnSehen, ladeLohnVorschlag, nimmKeinLohnZurueck, trageLohnabrechnungNach, vermerkeKeinLohn,
} from './lohnabrechnungApi';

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

    it('schickt die Seiten nur mit einer PDF und nur, wenn welche angegeben sind', async () => {
        antwort = { status: 201, body: { id: 9 } };
        const datei = new File(['%PDF'], 'sammel.pdf', { type: 'application/pdf' });
        await trageLohnabrechnungNach({ ...EINTRAG, bruttolohn: 1, datei, seiten: '3-4' });
        await trageLohnabrechnungNach({ ...EINTRAG, bruttolohn: 1, datei, seiten: '' });
        await trageLohnabrechnungNach({ ...EINTRAG, bruttolohn: 1, datei: null, seiten: '3' });
        expect((aufrufe[0].init?.body as FormData).get('seiten')).toBe('3-4');
        expect((aufrufe[1].init?.body as FormData).has('seiten')).toBe(false);
        expect((aufrufe[2].init?.body as FormData).has('seiten')).toBe(false);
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

describe('ladeLohnVorschlag', () => {
    it('schickt PDF, Mitarbeiter und Zeitraum und liefert den Vorschlag', async () => {
        const vorschlag = { kiVerfuegbar: true, seitenGesamt: 12, seiten: '3-4', bruttolohn: 2879.8, monat: 11, jahr: 2026,
            gefundenerName: 'Max Mustermann', hinweis: null };
        antwort = { status: 200, body: vorschlag };
        const datei = new File(['%PDF'], 'sammel.pdf', { type: 'application/pdf' });
        const abbruch = new AbortController();

        await expect(ladeLohnVorschlag({ datei, ...EINTRAG }, abbruch.signal)).resolves.toEqual(vorschlag);

        expect(aufrufe[0].url).toBe('/api/lohnabrechnungen/vorschlag');
        expect(aufrufe[0].init?.method).toBe('POST');
        expect(aufrufe[0].init?.signal).toBe(abbruch.signal);
        const form = aufrufe[0].init?.body as FormData;
        expect(form.get('mitarbeiterId')).toBe('4');
        expect(form.get('jahr')).toBe('2026');
        expect(form.get('monat')).toBe('3');
        expect((form.get('datei') as File).name).toBe('sammel.pdf');
    });

    it('gibt die Meldung des Servers weiter', async () => {
        antwort = { status: 400, body: { message: 'Die PDF ist mit einem Passwort geschützt. Bitte eine PDF ohne Passwort ablegen.' } };
        const datei = new File(['%PDF'], 'sammel.pdf', { type: 'application/pdf' });
        await expect(ladeLohnVorschlag({ datei, ...EINTRAG })).rejects.toThrow('Die PDF ist mit einem Passwort geschützt.');
    });
});

describe('aendereLohnabrechnung', () => {
    it('schickt den Bruttolohn per PUT, PDF und Seiten nur, wenn ersetzt', async () => {
        antwort = { status: 200, body: { id: 5 } };
        const datei = new File(['%PDF'], 'neu.pdf', { type: 'application/pdf' });

        await aendereLohnabrechnung(5, { bruttolohn: 3100, datei: null, seiten: '2' });
        await aendereLohnabrechnung(5, { bruttolohn: 3100.5, datei, seiten: '2' });

        expect(aufrufe[0].url).toBe('/api/lohnabrechnungen/5');
        expect(aufrufe[0].init?.method).toBe('PUT');
        const ohne = aufrufe[0].init?.body as FormData;
        expect([...ohne.keys()]).toEqual(['bruttolohn']);
        expect(ohne.get('bruttolohn')).toBe('3100.00');
        const mit = aufrufe[1].init?.body as FormData;
        expect((mit.get('datei') as File).name).toBe('neu.pdf');
        expect(mit.get('seiten')).toBe('2');
        expect(mit.get('bruttolohn')).toBe('3100.50');
    });

    it('meldet „nicht gefunden“ mit dem Text des Servers', async () => {
        antwort = { status: 404, body: { message: 'Lohnabrechnung nicht gefunden.' } };
        await expect(aendereLohnabrechnung(5, { bruttolohn: 1, datei: null, seiten: '' })).rejects.toThrow('Lohnabrechnung nicht gefunden.');
    });
});
