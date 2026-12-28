import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { druckePdfAusUrl, druckePdfUndWarte, istPdfBlob, oeffneDruckFenster } from './pdfDrucken';

const pdf = (inhalt = '%PDF-1.7 Inhalt') => new Blob([inhalt], { type: 'application/pdf' });

function druckFrame(): HTMLIFrameElement | null {
    return document.body.querySelector('iframe[aria-hidden="true"]');
}

/** Löst das `load` des Druck-iframes aus und gibt die gestubbte print-Funktion zurück. */
function laden(frame: HTMLIFrameElement, print: () => void = () => {}) {
    const win = frame.contentWindow as Window;
    const druck = vi.spyOn(win, 'print').mockImplementation(print);
    vi.spyOn(win, 'focus').mockImplementation(() => {});
    frame.onload?.(new Event('load'));
    return { win, druck };
}

describe('istPdfBlob', () => {
    it('erkennt PDFs am Dateianfang', async () => {
        expect(await istPdfBlob(pdf())).toBe(true);
        expect(await istPdfBlob(pdf('<html><script>alert(1)</script></html>'))).toBe(false);
        expect(await istPdfBlob(pdf('%PD'))).toBe(false);
    });

    it('gibt bei einem kaputten Blob false zurück', async () => {
        const kaputt = { size: 10, slice: () => { throw new Error('kaputt'); } } as unknown as Blob;
        expect(await istPdfBlob(kaputt)).toBe(false);
    });
});

describe('oeffneDruckFenster', () => {
    let revoke: ReturnType<typeof vi.spyOn>;

    beforeEach(() => {
        revoke = vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {});
    });

    afterEach(() => {
        vi.useRealTimers();
        vi.restoreAllMocks();
        document.body.querySelectorAll('iframe').forEach((f) => f.remove());
    });

    it('druckt beim Laden und räumt nach afterprint samt Object-URL auf', () => {
        oeffneDruckFenster('blob:http://localhost/abc', true);
        const frame = druckFrame() as HTMLIFrameElement;
        expect(frame.src).toBe('blob:http://localhost/abc');
        const { win, druck } = laden(frame);
        expect(druck).toHaveBeenCalledTimes(1);
        win.dispatchEvent(new Event('afterprint'));
        expect(druckFrame()).toBeNull();
        expect(revoke).toHaveBeenCalledWith('blob:http://localhost/abc');
    });

    it('gibt fremde URLs nicht frei', () => {
        oeffneDruckFenster('/api/firmendokumente/7/datei', false);
        const frame = druckFrame() as HTMLIFrameElement;
        const { win } = laden(frame);
        win.dispatchEvent(new Event('afterprint'));
        expect(druckFrame()).toBeNull();
        expect(revoke).not.toHaveBeenCalled();
    });

    it('räumt auf, wenn der Browser das Drucken verweigert', () => {
        const warn = vi.spyOn(console, 'warn').mockImplementation(() => {});
        oeffneDruckFenster('blob:http://localhost/x', true);
        laden(druckFrame() as HTMLIFrameElement, () => { throw new Error('blockiert'); });
        expect(warn).toHaveBeenCalled();
        expect(druckFrame()).toBeNull();
    });

    it('räumt auf, wenn das iframe kein Fenster hat', () => {
        oeffneDruckFenster('blob:http://localhost/y', true);
        const frame = druckFrame() as HTMLIFrameElement;
        Object.defineProperty(frame, 'contentWindow', { value: null });
        frame.onload?.(new Event('load'));
        expect(druckFrame()).toBeNull();
    });

    it('räumt spätestens nach der Frist auf, auch ohne load und afterprint', () => {
        vi.useFakeTimers();
        oeffneDruckFenster('blob:http://localhost/z', true);
        expect(druckFrame()).not.toBeNull();
        vi.advanceTimersByTime(10 * 60 * 1000);
        expect(druckFrame()).toBeNull();
        expect(revoke).toHaveBeenCalledTimes(1);
    });

    it('räumt nur einmal auf, auch wenn Druckende und Fehler zusammenfallen', () => {
        vi.spyOn(console, 'warn').mockImplementation(() => {});
        oeffneDruckFenster('blob:http://localhost/v', true);
        const frame = druckFrame() as HTMLIFrameElement;
        const win = frame.contentWindow as Window;
        laden(frame, () => { win.dispatchEvent(new Event('afterprint')); throw new Error('abgebrochen'); });
        expect(druckFrame()).toBeNull();
        expect(revoke).toHaveBeenCalledTimes(1);
    });

    it('stellt die Frist nach dem Laden neu und räumt nur einmal auf', () => {
        vi.useFakeTimers();
        oeffneDruckFenster('blob:http://localhost/w', true);
        const { win } = laden(druckFrame() as HTMLIFrameElement);
        vi.advanceTimersByTime(10 * 60 * 1000);
        expect(druckFrame()).toBeNull();
        win.dispatchEvent(new Event('afterprint'));
        expect(revoke).toHaveBeenCalledTimes(1);
    });

    it('hängt bei unsicherer URL kein iframe an', () => {
        oeffneDruckFenster('javascript:alert(1)', true);
        expect(druckFrame()).toBeNull();
        expect(revoke).toHaveBeenCalledWith('javascript:alert(1)');
    });
});

describe('druckePdfAusUrl', () => {
    afterEach(() => {
        vi.restoreAllMocks();
        vi.unstubAllGlobals();
        document.body.querySelectorAll('iframe').forEach((f) => f.remove());
    });

    it('lädt das PDF und öffnet den Druck aus einer eigenen Object-URL', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: true, blob: async () => pdf() }));
        const erzeugen = vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:http://localhost/neu');
        await druckePdfAusUrl('/api/firmendokumente/7/datei');
        expect(fetch).toHaveBeenCalledWith('/api/firmendokumente/7/datei');
        expect(erzeugen).toHaveBeenCalled();
        expect(druckFrame()?.src).toBe('blob:http://localhost/neu');
    });

    it('meldet fehlende Verbindung', async () => {
        vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('offline')));
        await expect(druckePdfAusUrl('/x')).rejects.toThrow('Keine Verbindung zum Server. Das Dokument konnte nicht gedruckt werden.');
    });

    it('meldet einen Serverfehler', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: false, status: 404 }));
        await expect(druckePdfAusUrl('/x')).rejects.toThrow('Das Dokument konnte nicht geladen werden.');
    });

    it('druckt keine Nicht-PDFs', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: true, blob: async () => pdf('<html></html>') }));
        await expect(druckePdfAusUrl('/x')).rejects.toThrow('Die Datei ist kein lesbares PDF und kann nicht gedruckt werden.');
        expect(druckFrame()).toBeNull();
    });
});

describe('druckePdfUndWarte', () => {
    beforeEach(() => {
        vi.useFakeTimers();
        vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:http://localhost/warte');
        vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {});
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: true, blob: async () => pdf() }));
    });

    afterEach(() => {
        vi.useRealTimers();
        vi.restoreAllMocks();
        vi.unstubAllGlobals();
        document.body.querySelectorAll('iframe').forEach((f) => f.remove());
    });

    /** Startet den Druck und wartet, bis das iframe da ist. */
    async function starte() {
        const stand = { fertig: false, fehler: '' };
        void druckePdfUndWarte('/api/mahnung.pdf').then(() => { stand.fertig = true; }, (err: Error) => { stand.fehler = err.message; });
        await vi.waitFor(() => expect(druckFrame()).not.toBeNull());
        return stand;
    }

    it('ist erst fertig, wenn der Druckdialog zu ist und das Fenster den Fokus zurückhat', async () => {
        const fokus = vi.spyOn(document, 'hasFocus').mockReturnValue(false);
        const stand = await starte();
        await vi.advanceTimersByTimeAsync(1000);
        expect(stand.fertig).toBe(false);

        laden(druckFrame() as HTMLIFrameElement);
        await vi.advanceTimersByTimeAsync(1000);
        expect(stand.fertig).toBe(false);

        fokus.mockReturnValue(true);
        window.dispatchEvent(new Event('focus'));
        await vi.advanceTimersByTimeAsync(0);
        expect(stand.fertig).toBe(true);
    });

    it('merkt auch ohne focus-Ereignis, dass der Dialog zu ist (Fokus bleibt im Druckfenster)', async () => {
        const fokus = vi.spyOn(document, 'hasFocus').mockReturnValue(false);
        const stand = await starte();
        laden(druckFrame() as HTMLIFrameElement);
        await vi.advanceTimersByTimeAsync(5000);
        expect(stand.fertig).toBe(false);

        fokus.mockReturnValue(true);
        await vi.advanceTimersByTimeAsync(500);
        expect(stand.fertig).toBe(true);
        expect(vi.getTimerCount()).toBe(1); // Nur noch die Aufräumfrist des Druckfensters.
    });

    it('ist nach afterprint fertig, auch wenn das schon während print() kam', async () => {
        vi.spyOn(document, 'hasFocus').mockReturnValue(false);
        const stand = await starte();
        const frame = druckFrame() as HTMLIFrameElement;
        const win = frame.contentWindow as Window;
        laden(frame, () => { win.dispatchEvent(new Event('afterprint')); });
        await vi.advanceTimersByTimeAsync(500);
        expect(stand).toEqual({ fertig: true, fehler: '' });
        expect(vi.getTimerCount()).toBe(0);
    });

    it('wartet höchstens eine Minute, wenn der Fokus nie zurückkommt, und räumt Listener und Timer auf', async () => {
        vi.spyOn(document, 'hasFocus').mockReturnValue(false);
        const dazu = vi.spyOn(window, 'addEventListener');
        const stand = await starte();
        laden(druckFrame() as HTMLIFrameElement);
        await vi.advanceTimersByTimeAsync(55_000);
        expect(stand.fertig).toBe(false);

        await vi.advanceTimersByTimeAsync(6_000);
        expect(stand.fertig).toBe(true);
        expect(vi.getTimerCount()).toBe(1); // Nur noch die Aufräumfrist des Druckfensters.
        const optionen = dazu.mock.calls.find(([name]) => name === 'focus')?.[2] as AddEventListenerOptions;
        expect(optionen.signal?.aborted).toBe(true);
    });

    it('meldet, wenn der Browser das Drucken verweigert', async () => {
        vi.spyOn(console, 'warn').mockImplementation(() => {});
        const stand = await starte();
        laden(druckFrame() as HTMLIFrameElement, () => { throw new Error('blockiert'); });
        await vi.advanceTimersByTimeAsync(0);
        expect(stand.fehler).toBe('Der Druckdialog konnte nicht geöffnet werden.');
    });

    it('wartet nicht ewig, wenn das PDF im Druckfenster nie lädt', async () => {
        const stand = await starte();
        await vi.advanceTimersByTimeAsync(20_000);
        expect(stand.fehler).toBe('Der Druckdialog konnte nicht geöffnet werden.');
    });
});
