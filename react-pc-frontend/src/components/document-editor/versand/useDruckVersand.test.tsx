import type { ReactNode } from 'react';
import { act, renderHook, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../ui/toast';
import { halteStandFest } from '../../dokument/staende/staendeApi';
import { druckePdf, erzeugePdf } from './pdfAblage';
import type { VersandKontext } from './versandTypen';
import { useDruckVersand } from './useDruckVersand';

/** Welcher Stand nach dem Drucken im Verlauf steht. Nur Dummy-Daten (DSGVO). */

vi.mock('../../dokument/staende/staendeApi', () => ({ halteStandFest: vi.fn(() => Promise.resolve()) }));
vi.mock('./pdfAblage', () => ({
    druckePdf: vi.fn(), legePdfAb: vi.fn(), erzeugePdf: vi.fn(() => Promise.resolve(new Blob(['%PDF-1.4']))),
}));

async function drucke(abweichung: Partial<VersandKontext>) {
    const k = {
        dokument: { id: 1 }, istRechnung: false, lage: 'gespeichert', sichern: vi.fn(() => Promise.resolve({ ok: true, dokument: null })),
        createPdfRequest: () => Promise.resolve({ layoutBlocks: [], backgroundImagePage1: null, backgroundImagePage2: null }),
        bucheDokument: vi.fn(), verlaufLeeren: vi.fn(), versandDatum: { uebernehmen: vi.fn() }, ...abweichung,
    } as unknown as VersandKontext;
    const { result } = renderHook(() => useDruckVersand(k), {
        wrapper: ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>,
    });
    await act(() => result.current.drucken({ withBackground: true, isFinal: false }));
    return k;
}

beforeEach(() => { vi.mocked(halteStandFest).mockClear(); vi.mocked(druckePdf).mockClear(); });

describe('useDruckVersand', () => {
    it('hält den gedruckten Stand fest', async () => {
        await drucke({});
        expect(halteStandFest).toHaveBeenCalledWith(1, expect.any(Function));
    });

    it('sagt, dass der Ausdruck nicht im Verlauf steht, wenn sich Änderungen nicht speichern lassen', async () => {
        await drucke({ lage: 'nichtSpeicherbar' });
        expect(halteStandFest).not.toHaveBeenCalled();
        expect(await screen.findByText(/^Der Ausdruck steht nicht im Verlauf/)).toBeInTheDocument();
    });

    it('zeigt den Satz des Servers und druckt nichts, wenn er das PDF ablehnt', async () => {
        vi.mocked(erzeugePdf).mockRejectedValueOnce(new Error('Beim Kunden fehlt die USt-IdNr. Trag sie beim Kunden ein.'));
        await drucke({});
        expect(await screen.findByText(/Beim Kunden fehlt die USt-IdNr\. Trag sie beim Kunden ein\./)).toBeInTheDocument();
        expect(druckePdf).not.toHaveBeenCalled();
    });

    it('bucht eine Rechnung nicht, wenn das Speichern scheitert', async () => {
        const k = await drucke({ istRechnung: true, sichern: () => Promise.resolve({ ok: false }) });
        expect(k.bucheDokument).not.toHaveBeenCalled();
    });

    it('druckt auch ein Angebot nicht, wenn das Speichern scheitert', async () => {
        await drucke({ sichern: () => Promise.resolve({ ok: false }) });
        expect(druckePdf).not.toHaveBeenCalled();
        expect(halteStandFest).not.toHaveBeenCalled();
    });

    it('öffnet den Druck eines neuen Dokuments nicht, wenn das Anlegen scheitert', async () => {
        const k = { dokument: null, istRechnung: false, handleSave: () => Promise.resolve(null), versandDatum: { beginne: vi.fn() } } as unknown as VersandKontext;
        const { result } = renderHook(() => useDruckVersand(k), { wrapper: ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider> });
        await act(() => result.current.oeffnen());
        expect(result.current.offen).toBe(false);
    });
});
