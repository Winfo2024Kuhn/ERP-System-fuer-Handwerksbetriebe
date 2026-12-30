import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ZuordnungModal } from './ZuordnungModal';

/** Gutschrift zuordnen: Der Server speichert negativ, gezeigt und geschrieben wird ohne Minus. Nur Dummy-Daten. */

vi.mock('./ui/toast', () => ({ useToast: () => ({ error: vi.fn(), success: vi.fn() }) }));
vi.mock('./ui/PdfCanvasViewer', () => ({ PdfCanvasViewer: () => <div /> }));

const json = (body: unknown, status = 200) => Promise.resolve({ ok: status < 300, status, json: () => Promise.resolve(body) } as Response);
const GUTSCHRIFT = { id: 7, dokumentTyp: 'GUTSCHRIFT', dokumentNummer: 'GS-2041', dokumentDatum: '2026-10-02', betragNetto: -200, betragBrutto: -238, lieferantName: 'Muster GmbH' };
const GARAGE = { projektId: 30, projektName: 'Garage Musterweg', beschreibung: '' };
const FUHRPARK = { kostenstelleId: 3, kostenstelleName: 'Fuhrpark', beschreibung: '' };

let daten: unknown = GUTSCHRIFT;
let zuordnungen: unknown[] = [];
let positionen: unknown = null;

beforeEach(() => {
    daten = GUTSCHRIFT;
    zuordnungen = [];
    positionen = null;
    vi.stubGlobal('fetch', vi.fn((url: string, init?: RequestInit) => {
        if (url.endsWith('/vorschau')) return json({ speicherbar: true, hinweis: null, ziele: [{ projektId: 30, kostenstelleId: null, warenwert: 200, anteilProzent: 100, betragNetto: 200, betragBrutto: 238, betrag: 238 }], nichtZugeordnet: 0, warenwert: 200, nebenkosten: 0, abweichung: 0 });
        if (init?.method === 'POST') return json({ success: true });
        if (url.includes('/geschaeftsdaten/')) return json(daten);
        if (url.includes('/zuordnungen/')) return json(zuordnungen);
        return positionen ? json(positionen) : json({}, 404);
    }));
});
afterEach(() => vi.unstubAllGlobals());

const zeige = () => render(<ZuordnungModal geschaeftsdokumentId={7} dokumentNummer="GS-2041" onClose={vi.fn()} onSuccess={vi.fn()} />);
const gesendet = (pfad: string) => {
    const aufruf = vi.mocked(fetch).mock.calls.find(([url, init]) => String(url).endsWith(pfad) && init?.method === 'POST');
    return aufruf && JSON.parse(String(aufruf[1]!.body));
};
const speichern = () => userEvent.click(screen.getByRole('button', { name: 'Speichern' }));

describe('ZuordnungModal: Gutschrift', () => {
    it('heißt Gutschrift, zeigt Beträge ohne Minus und sagt, dass sie abgezogen werden', async () => {
        zeige();
        expect(await screen.findByRole('heading', { name: 'Gutschrift GS-2041' })).toBeInTheDocument();
        expect(screen.getByText('200,00 €')).toBeInTheDocument();
        expect(screen.getByText('238,00 €')).toBeInTheDocument();
        expect(screen.getByText(/von den Kosten abgezogen/)).toBeInTheDocument();
        expect(screen.queryByText(/Rechnungs/)).toBeNull();
    });

    it('Prozent: rechnet mit dem Betrag ohne Minus, auch beim Rest', async () => {
        zuordnungen = [{ ...GARAGE, prozentanteil: 60, betrag: -120 }, { ...FUHRPARK, prozentanteil: 40, betrag: -80 }];
        zeige();
        expect(await screen.findByText('120,00 €')).toBeInTheDocument();
        expect(screen.getByText('80,00 €')).toBeInTheDocument();
        fireEvent.change(screen.getAllByRole('spinbutton')[0], { target: { value: '75' } });
        expect(screen.getByText('150,00 €')).toBeInTheDocument();
        expect(screen.getByText('200,00 € (100.0 %)')).toBeInTheDocument();
        await speichern();
        await waitFor(() => expect(gesendet('/zuordnen')?.projektAnteile).toMatchObject([{ projektId: 30, prozentanteil: 75 }, { kostenstelleId: 3, prozentanteil: 25 }]));
    });

    it('Betrag: gespeicherte Minus-Beträge stehen positiv im Feld und gehen positiv an den Server', async () => {
        zuordnungen = [{ ...GARAGE, prozentanteil: null, betrag: -50 }, { ...FUHRPARK, prozentanteil: null, betrag: -150 }];
        zeige();
        await waitFor(() => expect(screen.getAllByRole('spinbutton')[0]).toHaveValue(50));
        expect(screen.getByText('25.0 %')).toBeInTheDocument();
        fireEvent.change(screen.getAllByRole('spinbutton')[0], { target: { value: '80' } });
        await speichern();
        await waitFor(() => expect(gesendet('/zuordnen')?.projektAnteile).toMatchObject([{ projektId: 30, betrag: 80 }, { kostenstelleId: 3, betrag: 120 }]));
    });

    it('ältere Gutschriften, die positiv gespeichert sind, gehen genauso', async () => {
        daten = { ...GUTSCHRIFT, betragNetto: 200, betragBrutto: 238 };
        zuordnungen = [{ ...GARAGE, prozentanteil: null, betrag: 200 }];
        zeige();
        await waitFor(() => expect(screen.getAllByRole('spinbutton')[0]).toHaveValue(200));
        expect(screen.getByText('200,00 € (100.0 %)')).toBeInTheDocument();
    });

    it('Nach Positionen: übernimmt die schon umgedrehten Beträge des Servers und spricht von der Gutschrift', async () => {
        const position = { id: 1, positionNr: 1, positionsArt: 'WARE', externeArtikelnummer: 'A-1', bezeichnung: 'Flachstahl', menge: 2, mengeneinheit: 'Stk', einzelpreis: 100, preiseinheit: null, gesamtpreisNetto: 200, projektId: null, projektName: null, kostenstelleId: null, kostenstelleName: null };
        positionen = { geschaeftsdokumentId: 7, dokumentTyp: 'GUTSCHRIFT', auslesbar: true, betragNetto: 200, betragBrutto: 238, summePositionen: 200, abweichung: 0, abweichungAuffaellig: false, nachPositionenAufgeteilt: false, positionen: [position] };
        zuordnungen = [{ ...GARAGE, prozentanteil: 100, betrag: -200 }];
        zeige();
        await userEvent.click(await screen.findByRole('button', { name: 'Nach Positionen' }));
        expect(screen.getByRole('list', { name: 'Positionen der Gutschrift' })).toBeInTheDocument();
        await waitFor(() => expect(screen.getByRole('button', { name: 'Speichern' })).toBeEnabled());
        await speichern();
        await waitFor(() => expect(gesendet('/positionen/7/zuordnen')?.positionen).toMatchObject([{ positionId: 1, projektId: 30 }]));
    });
});
