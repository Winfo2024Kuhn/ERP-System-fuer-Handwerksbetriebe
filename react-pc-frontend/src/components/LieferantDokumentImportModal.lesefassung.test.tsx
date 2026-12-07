import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider } from '../auth/AuthContext';
import { ToastProvider } from './ui/toast';
import { LieferantDokumentImportModal } from './LieferantDokumentImportModal';
import { antwort, aufrufe, stubbeFetch } from '../features/telefon/telefonTestdaten';
import { benutzer } from '../features/ki/kiTestdaten';

/** Import-Dialog: Eine XML ohne PDF zeigt vor dem Speichern die Lesefassung. Nur Dummy-Daten. */

const GELESEN = [{
    pageRange: 'alle',
    splitPdfBase64: null,
    analyzeResponse: { dokumentTyp: 'RECHNUNG', dokumentNummer: 'RE-4711', dokumentDatum: '2026-11-01', aiConfidence: 1, analyseQuelle: 'XML' },
}];

function zeige(lesefassung: () => Response) {
    vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:http://localhost/lesefassung');
    vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => undefined);
    const mock = stubbeFetch(
        (url) => (url.pathname === '/api/auth/me' ? antwort(benutzer({ kiAktiv: false })) : undefined),
        (url) => (url.pathname === '/api/lieferanten/7/dokumente/analyze' ? antwort(GELESEN) : undefined),
        (url) => (url.pathname === '/api/lieferanten/7/dokumente/lesefassung' ? lesefassung() : undefined),
    );
    render(
        <ToastProvider>
            <AuthProvider>
                <LieferantDokumentImportModal isOpen onClose={vi.fn()} onSuccess={vi.fn()} lieferantId={7} />
            </AuthProvider>
        </ToastProvider>,
    );
    return mock;
}

function waehle(datei: File) {
    fireEvent.change(screen.getByLabelText('Dokumentdatei auswählen'), { target: { files: [datei] } });
}

afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
});

describe('LieferantDokumentImportModal – Lesefassung einer XML', () => {
    it('zeigt nach der Wahl einer XML die Lesefassung mit Erklärung', async () => {
        const mock = zeige(() => new Response('%PDF-1.4', { status: 200, headers: { 'Content-Type': 'application/pdf' } }));
        waehle(new File(['<Invoice />'], 'rechnung-musterlieferant.xml', { type: 'text/xml' }));

        const vorschau = await screen.findByTitle('PDF Vorschau');
        expect(vorschau).toHaveAttribute('src', 'blob:http://localhost/lesefassung');
        expect(screen.getByText('E-Rechnung · Lesefassung')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: /Vorschau einer E-Rechnung/ })).toBeInTheDocument();
        expect(aufrufe(mock, '/api/lieferanten/7/dokumente/lesefassung', 'POST')).toHaveLength(1);
        // Ausblenden und wieder einblenden fragt nicht noch einmal.
        fireEvent.click(screen.getByRole('button', { name: /Vorschau ausblenden/ }));
        expect(screen.queryByTitle('PDF Vorschau')).not.toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: /Vorschau/ }));
        expect(screen.getByTitle('PDF Vorschau')).toBeInTheDocument();
        expect(aufrufe(mock, '/api/lieferanten/7/dokumente/lesefassung', 'POST')).toHaveLength(1);
    });

    it('sagt bei einer nicht lesbaren XML, dass es keine Vorschau gibt, und meldet den Grund', async () => {
        zeige(() => antwort({ message: 'Die Datei ist keine lesbare E-Rechnung.' }, 400));
        waehle(new File(['<kaputt'], 'kaputt.xml', { type: 'text/xml' }));

        expect(await screen.findByText('Für diese Datei gibt es keine Vorschau.')).toBeInTheDocument();
        expect(screen.getByText('Die Datei ist keine lesbare E-Rechnung.')).toBeInTheDocument();
        // Von Hand eintragen und speichern bleibt möglich.
        expect(screen.getByRole('button', { name: /Importieren|Speichern/ })).toBeInTheDocument();
    });

    it('fragt bei einem PDF keine Lesefassung an', async () => {
        const mock = zeige(() => antwort({}, 500));
        waehle(new File(['%PDF-1.4'], 'rechnung.pdf', { type: 'application/pdf' }));
        await screen.findByRole('button', { name: /^Vorschau$|Vorschau$/ });
        await waitFor(() => expect(aufrufe(mock, '/api/lieferanten/7/dokumente/analyze', 'POST')).toHaveLength(1));
        expect(aufrufe(mock, '/api/lieferanten/7/dokumente/lesefassung')).toHaveLength(0);
        expect(screen.queryByText('E-Rechnung · Lesefassung')).not.toBeInTheDocument();
    });
});
