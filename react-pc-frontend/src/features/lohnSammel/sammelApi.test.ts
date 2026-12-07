import { afterEach, describe, expect, it, vi } from 'vitest';
import { ladeSammelVorschlag, speichereSammel } from './sammelApi';

let aufrufe: { url: string; init?: RequestInit }[] = [];
function stubbe(status: number, body: unknown) {
    aufrufe = [];
    global.fetch = vi.fn((url: string, init?: RequestInit) => {
        aufrufe.push({ url, init });
        return Promise.resolve(new Response(JSON.stringify(body), { status }));
    }) as unknown as typeof fetch;
}
afterEach(() => vi.restoreAllMocks());
const pdf = new File(['%PDF'], 'sammel.pdf', { type: 'application/pdf' });

describe('sammelApi', () => {
    it('schickt die PDF mit Monat und Jahr zum Vorschlag', async () => {
        stubbe(200, { kiVerfuegbar: true, seitenGesamt: 2, monat: 11, jahr: 2026, hinweis: null, zuordnungen: [] });
        const v = await ladeSammelVorschlag(pdf, { jahr: 2026, monat: 11 });
        expect(v.seitenGesamt).toBe(2);
        expect(aufrufe[0].url).toBe('/api/lohnabrechnungen/sammel/vorschlag');
        const form = aufrufe[0].init?.body as FormData;
        expect(form.get('datei')).toBe(pdf);
        expect(form.get('monat')).toBe('11');
        expect(form.get('jahr')).toBe('2026');
    });

    it('speichert alle Zuordnungen in einem Aufruf, Beträge mit Punkt', async () => {
        stubbe(201, []);
        await speichereSammel({ datei: pdf, jahr: 2026, monat: 11, zuordnungen: [{ mitarbeiterId: 7, seiten: '1', bruttolohn: 2879.8 }] });
        expect(aufrufe[0].url).toBe('/api/lohnabrechnungen/sammel');
        expect(aufrufe[0].init?.method).toBe('POST');
        const form = aufrufe[0].init?.body as FormData;
        expect(JSON.parse(form.get('zuordnungen') as string)).toEqual([{ mitarbeiterId: 7, seiten: '1', bruttolohn: 2879.8 }]);
        expect(form.get('monat')).toBe('11');
    });

    it('gibt die Meldung des Servers weiter', async () => {
        stubbe(409, { message: 'Für Max Mustermann gibt es im November 2026 schon eine Lohnabrechnung.' });
        await expect(speichereSammel({ datei: pdf, jahr: 2026, monat: 11, zuordnungen: [] }))
            .rejects.toThrow('Für Max Mustermann gibt es im November 2026 schon eine Lohnabrechnung.');
    });
});
