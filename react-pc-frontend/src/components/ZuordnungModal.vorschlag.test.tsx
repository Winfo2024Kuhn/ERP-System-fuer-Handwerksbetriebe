import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from './ui/toast';
import { ZuordnungModal } from './ZuordnungModal';

vi.mock('./ui/PdfCanvasViewer', () => ({ PdfCanvasViewer: ({ herunterladenVorhanden }: { herunterladenVorhanden?: boolean }) => <div data-testid="vorschau">{herunterladenVorhanden ? 'mit Download' : ''}</div> }));
vi.mock('./ProjektSearchModal', () => ({ ProjektSearchModal: () => null }));
vi.mock('./KostenstelleSelectModal', () => ({ KostenstelleSelectModal: () => null }));

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status });
const daten = {
    id: 1, dokumentNummer: 'B-1', dokumentDatum: '2026-09-12', betragNetto: 100, betragBrutto: 119, lieferantName: null,
    vorschlagKostenstelle: { id: 4, bezeichnung: 'Fuhrpark', quelle: 'KI', begruendung: 'Diesel getankt' },
};

afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

function zeige(ziel: { belegId: number } | { geschaeftsdokumentId: number }, antworten: { daten?: Response; speichern?: Response | Error } = {}) {
    const fetchMock = vi.fn(async (eingabe: RequestInfo | URL, init?: RequestInit) => {
        const pfad = String(eingabe);
        if (init?.method === 'POST') {
            if (antworten.speichern instanceof Error) throw antworten.speichern;
            return antworten.speichern ?? json({ success: true });
        }
        if (/\/(belegdaten|geschaeftsdaten)\//.test(pfad)) return antworten.daten ?? json(daten);
        if (/\/positionen\//.test(pfad)) return json({}, 404);
        return json([]);
    });
    vi.stubGlobal('fetch', fetchMock);
    const onSuccess = vi.fn();
    render(<ToastProvider><ZuordnungModal {...ziel} onClose={vi.fn()} onSuccess={onSuccess} /></ToastProvider>);
    const gesendet = () => fetchMock.mock.calls.filter(([, init]) => init?.method === 'POST');
    return { gesendet, onSuccess };
}

describe('ZuordnungModal: KI-Vorschlag für die Kostenstelle', () => {
    it.each([
        ['Beleg ohne Lieferant', { belegId: 1 }, '/api/bestellungen-uebersicht/beleg-zuordnen'],
        ['gescannter Beleg in der Kette', { geschaeftsdokumentId: 1 }, '/api/bestellungen-uebersicht/zuordnen'],
    ])('setzt ihn beim Klick nur ins Formular, gespeichert wird erst mit „Speichern“ (%s)', async (_name, ziel, pfad) => {
        const { gesendet, onSuccess } = zeige(ziel);
        const klick = await screen.findByRole('button', { name: 'Kostenstelle übernehmen' });
        expect(screen.getByText('Diesel getankt')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Speichern' })).toBeDisabled();
        fireEvent.click(klick);
        expect(screen.getByRole('button', { name: 'Fuhrpark entfernen' })).toBeInTheDocument();
        expect(screen.getByText('übernommen')).toBeInTheDocument();
        expect(gesendet()).toHaveLength(0);

        fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(onSuccess).toHaveBeenCalledOnce());
        expect(gesendet()[0][0]).toBe(pfad);
        expect(JSON.parse(String(gesendet()[0][1]?.body)).projektAnteile[0]).toMatchObject({ kostenstelleId: 4 });
    });

    it('bietet den Vorschlag wieder an, wenn die Kostenstelle entfernt wird', async () => {
        zeige({ belegId: 1 });
        fireEvent.click(await screen.findByRole('button', { name: 'Kostenstelle übernehmen' }));
        fireEvent.click(screen.getByRole('button', { name: 'Fuhrpark entfernen' }));
        expect(screen.getByRole('button', { name: 'Kostenstelle übernehmen' })).toBeInTheDocument();
    });

    it('zeigt ohne Vorschlag nichts', async () => {
        zeige({ belegId: 1 }, { daten: json({ ...daten, vorschlagKostenstelle: null }) });
        await screen.findByText('Belegdaten');
        expect(screen.queryByText(/schlägt vor|übernehmen/)).not.toBeInTheDocument();
    });
});

describe('ZuordnungModal: Vorschau', () => {
    it.each([['image/heic', true], ['image/jpeg', false]])('zeigt %s ohne kaputtes Bild', async (mime, ueberVorschau) => {
        vi.stubGlobal('fetch', vi.fn(async () => json([])));
        render(<ToastProvider><ZuordnungModal belegId={1} pdfUrl="/api/foto" dokumentNummer="B-1" previewMimeType={mime} onClose={vi.fn()} onSuccess={vi.fn()} /></ToastProvider>);
        expect(screen.queryByTestId('vorschau') !== null).toBe(ueberVorschau);
        expect(screen.queryByRole('img', { name: 'B-1' }) !== null).toBe(!ueberVorschau);
        if (ueberVorschau) expect(screen.getByTestId('vorschau')).toHaveTextContent('mit Download');
    });
});

describe('ZuordnungModal: Fehler sagen, was los ist', () => {
    it('meldet, wenn die Daten nicht geladen werden konnten', async () => {
        zeige({ belegId: 1 }, { daten: json({ message: 'Beleg nicht gefunden.' }, 404) });
        expect(await screen.findByRole('alert')).toHaveTextContent('Beleg nicht gefunden.');
    });

    it.each([
        ['Servermeldung', json({ message: 'Der Beleg hat inzwischen einen Lieferanten.' }, 409), 'Der Beleg hat inzwischen einen Lieferanten.'],
        ['keine Verbindung', new TypeError('Failed to fetch'), 'Keine Verbindung zum Server.'],
    ])('meldet beim Speichern: %s', async (_name, speichern, text) => {
        const { onSuccess } = zeige({ belegId: 1 }, { speichern });
        fireEvent.click(await screen.findByRole('button', { name: 'Kostenstelle übernehmen' }));
        fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
        expect(await screen.findByRole('alert')).toHaveTextContent(text);
        expect(onSuccess).not.toHaveBeenCalled();
    });
});
