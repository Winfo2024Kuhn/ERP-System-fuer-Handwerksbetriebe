import { act, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { useBelegHochladen } from './useBelegHochladen';

afterEach(() => vi.unstubAllGlobals());

function Probe({ nachErfolg }: { nachErfolg: () => void }) {
    const { dateiFeld, laedtHoch, beiDatei } = useBelegHochladen(nachErfolg);
    return (
        <>
            <input ref={dateiFeld} type="file" aria-label="Datei" onChange={beiDatei} />
            {laedtHoch && <span>lädt hoch</span>}
        </>
    );
}

const datei = () => new File(['x'], 'quittung-mustermann.jpg', { type: 'image/jpeg' });

describe('useBelegHochladen', () => {
    it('schickt die Datei und lädt danach die Liste neu', async () => {
        const fetchMock = vi.fn(async () => new Response('{}', { status: 200 }));
        vi.stubGlobal('fetch', fetchMock);
        const nachErfolg = vi.fn();
        render(<ToastProvider><Probe nachErfolg={nachErfolg} /></ToastProvider>);
        const feld = screen.getByLabelText('Datei');
        await act(async () => { await userWaehlt(feld, datei()); });
        await waitFor(() => expect(nachErfolg).toHaveBeenCalled());
        expect(fetchMock.mock.calls[0][0]).toBe('/api/buchhaltung/belege');
        expect((fetchMock.mock.calls[0][1] as RequestInit).method).toBe('POST');
        expect(screen.queryByText('lädt hoch')).not.toBeInTheDocument();
    });

    it('meldet einen abgelehnten Upload als Toast und lädt nicht neu', async () => {
        vi.stubGlobal('fetch', vi.fn(async () => new Response('Datei zu groß', { status: 413 })));
        const nachErfolg = vi.fn();
        render(<ToastProvider><Probe nachErfolg={nachErfolg} /></ToastProvider>);
        await act(async () => { await userWaehlt(screen.getByLabelText('Datei'), datei()); });
        expect(await screen.findByText('Upload fehlgeschlagen: Datei zu groß')).toBeInTheDocument();
        expect(nachErfolg).not.toHaveBeenCalled();
    });
});

async function userWaehlt(feld: HTMLElement, f: File) {
    Object.defineProperty(feld, 'files', { value: [f], configurable: true });
    feld.dispatchEvent(new Event('change', { bubbles: true }));
}
