import type { ReactNode } from 'react';
import { act, renderHook, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../../ui/confirm-dialog';
import { ToastProvider } from '../../ui/toast';
import type { VersandKontext } from './versandTypen';
import { useExportVersand } from './useExportVersand';

/** Zweite Sicherung: E-Rechnung nur für Rechnungen. Nur Dummy-Daten (DSGVO). */

const Huelle = ({ children }: { children: ReactNode }) => <ConfirmProvider><ToastProvider>{children}</ToastProvider></ConfirmProvider>;

beforeEach(() => { vi.stubGlobal('fetch', vi.fn()); });

describe('useExportVersand', () => {
    it('fordert für ein Angebot keine E-Rechnung an, auch wenn das Format hereingereicht wird', async () => {
        const k = {
            dokument: { id: 1 }, dokumentTyp: 'ANGEBOT', istRechnung: false, kontextDaten: {}, sichern: vi.fn(),
            versandDatum: { uebernehmen: vi.fn() },
        } as unknown as VersandKontext;
        const { result } = renderHook(() => useExportVersand(k), { wrapper: Huelle });
        await act(() => result.current.formatGewaehlt('zugferd'));

        expect(fetch).not.toHaveBeenCalled();
        expect(k.sichern).not.toHaveBeenCalled();
        expect(await screen.findByText(/Eine E-Rechnung gibt es nur für Rechnungen, Gutschriften und Stornos\./)).toBeInTheDocument();
    });
});
