import { act, renderHook } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { useAnhangVorschau } from './useAnhangVorschau';

const pdf = new File(['%PDF'], 'plan.pdf', { type: 'application/pdf' });
const bild = new File(['x'], 'foto.png', { type: 'image/png' });

const original = { erzeugen: URL.createObjectURL, freigeben: URL.revokeObjectURL };

function stubbeBlobAdressen() {
    let nummer = 0;
    const erzeugt = vi.fn(() => `blob:http://localhost/${++nummer}`);
    const freigegeben = vi.fn();
    URL.createObjectURL = erzeugt;
    URL.revokeObjectURL = freigegeben;
    return { erzeugt, freigegeben };
}

afterEach(() => {
    URL.createObjectURL = original.erzeugen;
    URL.revokeObjectURL = original.freigeben;
});

describe('useAnhangVorschau', () => {
    it('öffnet Bild und PDF mit Dateinamen und gibt die Blob-Adresse beim Schließen frei', () => {
        const { freigegeben } = stubbeBlobAdressen();
        const { result } = renderHook(() => useAnhangVorschau());
        act(() => result.current.zeigeDatei(pdf));
        expect(result.current.vorschau).toEqual({ url: 'blob:http://localhost/1', type: 'pdf', name: 'plan.pdf' });
        act(() => result.current.schliessen());
        expect(result.current.vorschau).toBeNull();
        expect(freigegeben).toHaveBeenCalledWith('blob:http://localhost/1');
        act(() => result.current.zeigeDatei(bild));
        expect(result.current.vorschau).toEqual({ url: 'blob:http://localhost/2', type: 'image', name: 'foto.png' });
    });

    it('gibt beim Wechsel die alte und beim Abbauen die offene Adresse frei', () => {
        const { freigegeben } = stubbeBlobAdressen();
        const { result, unmount } = renderHook(() => useAnhangVorschau());
        act(() => result.current.zeigeDatei(pdf));
        act(() => result.current.zeigeDatei(bild));
        expect(freigegeben.mock.calls).toEqual([['blob:http://localhost/1']]);
        unmount();
        expect(freigegeben.mock.calls).toEqual([['blob:http://localhost/1'], ['blob:http://localhost/2']]);
    });

    it('öffnet für andere Dateien keine Vorschau und legt keine Blob-Adresse an', () => {
        const { erzeugt } = stubbeBlobAdressen();
        const { result } = renderHook(() => useAnhangVorschau());
        act(() => result.current.zeigeDatei(new File(['x'], 'liste.html', { type: 'text/html' })));
        expect(result.current.vorschau).toBeNull();
        expect(erzeugt).not.toHaveBeenCalled();
    });

    it('gibt ein Bild mit dem Typ seiner Endung aus und öffnet SVG nicht', () => {
        const { erzeugt } = stubbeBlobAdressen();
        const { result } = renderHook(() => useAnhangVorschau());
        act(() => result.current.zeigeDatei(new File(['<svg>'], 'logo.svg', { type: 'image/svg+xml' })));
        expect(result.current.vorschau).toBeNull();
        expect(erzeugt).not.toHaveBeenCalled();
        act(() => result.current.zeigeDatei(new File(['<script>'], 'x.png', { type: 'text/html' })));
        expect(result.current.vorschau).toMatchObject({ type: 'image', name: 'x.png' });
        expect((erzeugt.mock.calls[0] as unknown as [Blob])[0].type).toBe('image/png');
    });

    it('gibt ein PDF immer als application/pdf aus, auch wenn die Datei sich als Webseite ausgibt', () => {
        const { erzeugt } = stubbeBlobAdressen();
        const { result } = renderHook(() => useAnhangVorschau());
        act(() => result.current.zeigeDatei(new File(['<script>'], 'plan.pdf', { type: 'text/html' })));
        expect(result.current.vorschau?.type).toBe('pdf');
        expect((erzeugt.mock.calls[0] as unknown as [Blob])[0].type).toBe('application/pdf');
    });
});
