import type { ReactNode } from 'react';
import { act, renderHook, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../../../components/ui/confirm-dialog';
import { ToastProvider } from '../../../components/ui/toast';
import type { LieferantDokument } from '../../../types';
import { testFormular } from './testFormular';
import { useDokumentSpeichern } from './useDokumentSpeichern';

const wrapper = ({ children }: { children: ReactNode }) => <ToastProvider><ConfirmProvider>{children}</ConfirmProvider></ToastProvider>;

const dokument: LieferantDokument = {
    id: 42, typ: 'RECHNUNG', originalDateiname: 'rechnung.pdf', uploadDatum: '2026-09-03T10:00:00',
    projektAnteile: [], verknuepfteDokumente: [],
};

const FREIGEGEBEN = 'Diese Rechnung ist schon freigegeben. Ändern dürfen sie nur Mitarbeiter, die Rechnungen genehmigen dürfen.';

async function speichere(antwort: Response) {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(antwort));
    const onGespeichert = vi.fn();
    const schliessen = vi.fn();
    const { result } = renderHook(() => useDokumentSpeichern({
        dokument, formular: testFormular({ dokumentNummer: 'RE-2026-101', betragNetto: 100, betragBrutto: 119, mwstSatz: 0.19 }),
        sicht: { betraege: true, zahlung: true }, zuordnung: null, setFehler: vi.fn(), onGespeichert, schliessen,
    }), { wrapper });
    await act(() => result.current.speichern());
    return { result, onGespeichert, schliessen };
}

afterEach(() => vi.unstubAllGlobals());

describe('useDokumentSpeichern', () => {
    it('zeigt bei einer schon freigegebenen Rechnung (403) die Meldung des Servers und lässt den Dialog offen', async () => {
        const { result, onGespeichert, schliessen } = await speichere(new Response(JSON.stringify({ message: FREIGEGEBEN }), { status: 403 }));

        expect(screen.getByText(FREIGEGEBEN)).toBeInTheDocument();
        expect(result.current.fehlerText).toBe(FREIGEGEBEN);
        expect(screen.queryByText('Dokument gespeichert.')).not.toBeInTheDocument();
        expect(onGespeichert).not.toHaveBeenCalled();
        expect(schliessen).not.toHaveBeenCalled();
    });

    it('zeigt bei 403 ohne Meldung den allgemeinen Text', async () => {
        const { result } = await speichere(new Response(null, { status: 403 }));
        expect(result.current.fehlerText).toBe('Das Dokument konnte nicht gespeichert werden.');
    });
});
