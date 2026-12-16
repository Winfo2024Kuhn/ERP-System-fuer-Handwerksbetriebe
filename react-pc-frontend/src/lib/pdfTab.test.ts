import { afterEach, describe, expect, it, vi } from 'vitest';
import { ladePdfInTab, PDF_FREIGABE_MS } from './pdfTab';
import { KEINE_VERBINDUNG } from './apiFehler';

function pdf(inhalt = '%PDF-1.7 Inhalt'): Blob {
    return new Blob([inhalt], { type: 'application/pdf' });
}

function tab(): Window {
    return { location: { href: 'about:blank' } } as unknown as Window;
}

function jsonAntwort(status: number, daten: unknown) {
    return { ok: false, status, json: async () => daten };
}

afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
});

describe('ladePdfInTab', () => {
    it('lädt das PDF und zeigt es im übergebenen Tab, die Blob-Adresse wird später freigegeben', async () => {
        vi.useFakeTimers();
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: true, blob: async () => pdf() }));
        vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:http://localhost/blatt');
        const freigeben = vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {});
        const ziel = tab();

        await ladePdfInTab(ziel, '/api/projekte/7/baustellenblatt.pdf', 'Ersatz');

        expect(fetch).toHaveBeenCalledWith('/api/projekte/7/baustellenblatt.pdf', undefined);
        expect(ziel.location.href).toBe('blob:http://localhost/blatt');
        expect(freigeben).not.toHaveBeenCalled();
        vi.advanceTimersByTime(PDF_FREIGABE_MS);
        expect(freigeben).toHaveBeenCalledWith('blob:http://localhost/blatt');
    });

    it('wirft die Meldung des Servers', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonAntwort(404, { message: 'Projekt nicht gefunden.' })));
        await expect(ladePdfInTab(tab(), '/x', 'Ersatz')).rejects.toThrow('Projekt nicht gefunden.');
    });

    it('wirft den Ersatztext, wenn der Server keine Meldung schickt', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: false, status: 500, json: async () => { throw new Error('kein JSON'); } }));
        await expect(ladePdfInTab(tab(), '/x', 'Ersatz')).rejects.toThrow('Ersatz');
    });

    it('meldet fehlende Verbindung', async () => {
        vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('offline')));
        await expect(ladePdfInTab(tab(), '/x', 'Ersatz')).rejects.toThrow(KEINE_VERBINDUNG);
    });

    it('lehnt eine Antwort ab, die kein PDF ist, und zeigt nichts an', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: true, blob: async () => pdf('<html>Login</html>') }));
        const erzeugen = vi.spyOn(URL, 'createObjectURL');
        const ziel = tab();
        await expect(ladePdfInTab(ziel, '/x', 'Ersatz')).rejects.toThrow('Ersatz');
        expect(erzeugen).not.toHaveBeenCalled();
        expect(ziel.location.href).toBe('about:blank');
    });
});
