import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { ToastProvider } from './ui/toast';
import { LieferantDokumentImportModal } from './LieferantDokumentImportModal';

/** Das gelesene Konto geht unverändert mit in den Import. Nur Dummy-Daten (DSGVO). */
vi.mock('../features/ki/useKiAktiv', () => ({ useKiFunktionAktiv: () => true, KI_AUS_ERKLAERUNG: '' }));

const KONTO = { iban: 'DE02120300000000202051', bic: 'BYLADEM1001', kontoinhaber: 'Max Mustermann', quelle: 'KI' };
const gelesen = (dokumentNummer: string, bankkonto?: object | null) => ({
    pageRange: '1', splitPdfBase64: btoa('%PDF-1.7'), analyzeResponse: { dokumentTyp: 'RECHNUNG', dokumentNummer, bankkonto },
});

/** jsdom kennt `Blob.text()` nicht. */
const lies = (blob: Blob) => new Promise<string>((resolve) => {
    const leser = new FileReader();
    leser.onload = () => resolve(String(leser.result));
    leser.readAsText(blob);
});

let metadaten: Record<string, unknown>[];

function starte(analyse: object[]) {
    metadaten = [];
    vi.stubGlobal('fetch', vi.fn(async (url: string, init?: RequestInit) => {
        if (url.endsWith('/analyze')) return new Response(JSON.stringify(analyse));
        const teil = (init?.body as FormData).get('metadata') as Blob;
        metadaten.push(JSON.parse(await lies(teil)));
        return new Response(JSON.stringify({ id: metadaten.length }));
    }));
    const onClose = vi.fn();
    render(<ToastProvider><LieferantDokumentImportModal isOpen onClose={onClose} onSuccess={vi.fn()} lieferantId={1} /></ToastProvider>);
    fireEvent.change(screen.getByLabelText('Dokumentdatei auswählen'), {
        target: { files: [new File(['%PDF'], 'rechnung.pdf', { type: 'application/pdf' })] },
    });
    return onClose;
}

beforeEach(() => {
    vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:test');
    vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {});
});
afterEach(() => { vi.unstubAllGlobals(); vi.restoreAllMocks(); });

it('schickt das Konto einer einzelnen Rechnung mit', async () => {
    const onClose = starte([gelesen('ER-1', KONTO)]);
    fireEvent.click(await screen.findByRole('button', { name: /Importieren|Speichern/ }));
    await waitFor(() => expect(onClose).toHaveBeenCalled());
    expect(metadaten).toEqual([expect.objectContaining({ dokumentNummer: 'ER-1', bankkonto: KONTO })]);
});

it('schickt ohne gelesenes Konto null', async () => {
    const onClose = starte([gelesen('ER-1')]);
    fireEvent.click(await screen.findByRole('button', { name: /Importieren|Speichern/ }));
    await waitFor(() => expect(onClose).toHaveBeenCalled());
    expect(metadaten).toEqual([expect.objectContaining({ bankkonto: null })]);
});

it('schickt bei mehreren Rechnungen je Rechnung ihr eigenes Konto mit', async () => {
    const onClose = starte([gelesen('ER-1', KONTO), gelesen('ER-2', null)]);
    await waitFor(() => expect(onClose).toHaveBeenCalled());
    expect(metadaten.map(m => m.bankkonto)).toEqual([KONTO, null]);
});
