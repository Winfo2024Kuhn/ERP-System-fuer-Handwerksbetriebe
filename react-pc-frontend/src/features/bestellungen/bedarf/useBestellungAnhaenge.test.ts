/**
 * Zusätzliche Anhänge im Bestell-Dialog: gleiche Größengrenze wie das
 * E-Mail-Formular, Vorschau-Adressen nur für Bilder und PDFs.
 * DSGVO: nur Dummy-Daten.
 */
import { act, renderHook } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ANHANG_ZU_GROSS, MAX_ATTACHMENT_BYTES } from '../../email/compose/anhangGrenze';
import { useBestellungAnhaenge } from './useBestellungAnhaenge';

const toast = vi.hoisted(() => ({ error: vi.fn(), success: vi.fn(), warning: vi.fn(), info: vi.fn() }));
vi.mock('../../../components/ui/toast', () => ({ useToast: () => toast }));

let zaehler = 0;
beforeEach(() => {
    zaehler = 0;
    vi.spyOn(URL, 'createObjectURL').mockImplementation(() => `blob:test-${++zaehler}`);
    vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {});
});
afterEach(() => vi.restoreAllMocks());

const datei = (name: string, groesse = 1) => {
    const f = new File(['x'], name);
    Object.defineProperty(f, 'size', { value: groesse });
    return f;
};

describe('useBestellungAnhaenge', () => {
    it('hängt Dateien an, meldet die Zahl und baut Vorschau-Adressen nur für Bilder und PDFs', () => {
        const { result } = renderHook(() => useBestellungAnhaenge());
        let angenommen = 0;
        act(() => { angenommen = result.current.anhaengen([datei('Plan.pdf'), datei('Foto.png'), datei('Liste.xlsx')]); });

        expect(angenommen).toBe(3);
        expect(result.current.dateien.map(d => [d.file.name, d.previewUrl])).toEqual([
            ['Plan.pdf', 'blob:test-1'], ['Foto.png', 'blob:test-2'], ['Liste.xlsx', undefined],
        ]);
    });

    it('vergibt jedem Anhang eine eigene ID, auch bei gleichem Dateinamen', () => {
        const { result } = renderHook(() => useBestellungAnhaenge());
        act(() => { result.current.anhaengen([datei('Plan.pdf'), datei('Plan.pdf')]); });
        act(() => { result.current.anhaengen([datei('Plan.pdf')]); });

        const ids = result.current.dateien.map(d => d.id);
        expect(new Set(ids).size).toBe(3);
    });

    it('lässt zu große Dateien weg, zählt Bisheriges mit und meldet die Grenze', () => {
        const { result } = renderHook(() => useBestellungAnhaenge());
        act(() => { result.current.anhaengen([datei('Gross.pdf', MAX_ATTACHMENT_BYTES - 10)]); });
        let angenommen = -1;
        act(() => { angenommen = result.current.anhaengen([datei('Noch.pdf', 20)]); });

        expect(angenommen).toBe(0);
        expect(toast.error).toHaveBeenCalledWith(ANHANG_ZU_GROSS);
        expect(result.current.dateien.map(d => d.file.name)).toEqual(['Gross.pdf']);
    });

    it('übernimmt die Auswahl aus dem Dateifeld und leert das Feld danach', () => {
        const { result } = renderHook(() => useBestellungAnhaenge());
        const feld = { files: [datei('Aufmass.pdf')], value: 'C:\\fakepath\\Aufmass.pdf' };
        act(() => { result.current.ausAuswahl({ target: feld } as unknown as React.ChangeEvent<HTMLInputElement>); });

        expect(result.current.dateien.map(d => d.file.name)).toEqual(['Aufmass.pdf']);
        expect(feld.value).toBe('');
    });

    it('entfernt eine Datei und gibt ihre Vorschau-Adresse frei', () => {
        const { result } = renderHook(() => useBestellungAnhaenge());
        act(() => { result.current.anhaengen([datei('A.pdf'), datei('B.pdf')]); });
        act(() => { result.current.entfernen(0); });

        expect(result.current.dateien.map(d => d.file.name)).toEqual(['B.pdf']);
        expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:test-1');
    });

    it('öffnet und schließt die Vorschau, Zurücksetzen leert alles', () => {
        const { result } = renderHook(() => useBestellungAnhaenge());
        act(() => { result.current.anhaengen([datei('A.pdf')]); });
        act(() => { result.current.zeigeVorschau(result.current.dateien[0]); });
        expect(result.current.vorschau?.file.name).toBe('A.pdf');

        act(() => { result.current.schliesseVorschau(); });
        expect(result.current.vorschau).toBeNull();

        act(() => { result.current.zeigeVorschau(result.current.dateien[0]); });
        act(() => { result.current.zuruecksetzen(); });
        expect(result.current.dateien).toEqual([]);
        expect(result.current.vorschau).toBeNull();
    });

    it('gibt beim Abbauen alle Vorschau-Adressen frei', () => {
        const { result, unmount } = renderHook(() => useBestellungAnhaenge());
        act(() => { result.current.anhaengen([datei('A.pdf'), datei('B.png')]); });
        unmount();

        expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:test-1');
        expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:test-2');
    });
});
