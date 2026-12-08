import { afterEach, describe, expect, it, vi } from 'vitest';
import { anmeldeCodeZustand, erstelleAnmeldeCode, ladeAnmeldeCode, qrBildAdresse } from './anmeldeCode';

const CODE = '00000000-0000-4000-8000-000000000001';

afterEach(() => { vi.restoreAllMocks(); });

describe('anmeldeCodeZustand', () => {
    it('unterscheidet kein Code, anzeigbar, nicht anzeigbar und einmalig sichtbar', () => {
        expect(anmeldeCodeZustand({ vorhanden: false, anzeigbar: false, code: null })).toBe('keiner');
        expect(anmeldeCodeZustand({ vorhanden: true, anzeigbar: true, code: CODE })).toBe('anzeigbar');
        expect(anmeldeCodeZustand({ vorhanden: true, anzeigbar: false, code: null })).toBe('verborgen');
        expect(anmeldeCodeZustand({ vorhanden: true, anzeigbar: false, code: CODE })).toBe('einmalig');
    });

    it('zeigt ohne Code nie einen QR-Code, auch wenn der Server anzeigbar meldet', () => {
        expect(anmeldeCodeZustand({ vorhanden: true, anzeigbar: true, code: null })).toBe('verborgen');
        expect(anmeldeCodeZustand({ vorhanden: true, anzeigbar: true, code: '  ' })).toBe('verborgen');
    });
});

describe('Anmelde-Code beim Server', () => {
    it('lädt den Code des Mitarbeiters', async () => {
        const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify({ vorhanden: true, anzeigbar: true, code: CODE })));
        vi.stubGlobal('fetch', fetchMock);
        const abbruch = new AbortController();
        await expect(ladeAnmeldeCode(42, abbruch.signal)).resolves.toEqual({ vorhanden: true, anzeigbar: true, code: CODE });
        expect(fetchMock).toHaveBeenCalledWith('/api/mitarbeiter/42/anmelde-code', expect.objectContaining({ signal: abbruch.signal }));
    });

    it('reicht die Meldung des Servers weiter (z. B. kein Recht)', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify({ message: 'Keine Berechtigung.' }), { status: 403 })));
        await expect(ladeAnmeldeCode(42, new AbortController().signal)).rejects.toThrow('Keine Berechtigung.');
    });

    it('erstellt einen neuen Code per POST', async () => {
        const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify({ vorhanden: true, anzeigbar: false, code: CODE })));
        vi.stubGlobal('fetch', fetchMock);
        await expect(erstelleAnmeldeCode(42)).resolves.toEqual({ vorhanden: true, anzeigbar: false, code: CODE });
        expect(fetchMock).toHaveBeenCalledWith('/api/mitarbeiter/42/anmelde-code', expect.objectContaining({ method: 'POST' }));
    });

    it('meldet einen Fehler beim Erstellen verständlich', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('kaputt', { status: 500 })));
        await expect(erstelleAnmeldeCode(42)).rejects.toThrow('Neuer Code konnte nicht erstellt werden.');
    });

    it('hängt nach einem neuen Code eine Fassungsnummer an die Bildadresse, nie den Code', () => {
        expect(qrBildAdresse(42, 250)).toBe('/api/mitarbeiter/42/qr-code?width=250&height=250');
        expect(qrBildAdresse(42, 250, 0)).toBe('/api/mitarbeiter/42/qr-code?width=250&height=250');
        expect(qrBildAdresse(42, 250, 2)).toBe('/api/mitarbeiter/42/qr-code?width=250&height=250&v=2');
    });
});
