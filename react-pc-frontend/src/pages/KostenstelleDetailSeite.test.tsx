import { beforeEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import { ConfirmProvider } from '../components/ui/confirm-dialog';
import { ToastProvider } from '../components/ui/toast';
import KostenstelleDetailSeite from './KostenstelleDetailSeite';
import { jsonAntwort, testBuchung, testKennzahlen, testSeite } from '../features/kostenstellen/testDaten';
import type { Kennzahlen } from '../features/kostenstellen/auswertungApi';

/** Detailseite einer Kostenstelle: Kopf, Kennzahlen, Filter in der Adresse, Zustände. Nur Dummy-Daten. */

vi.mock('react-chartjs-2', () => ({ Bar: () => <div data-testid="balken" /> }));
vi.mock('../lib/herunterladen', () => ({ starteDownload: vi.fn() }));

interface Stand {
    darf?: boolean;
    kennzahlen?: Partial<Kennzahlen>;
    kennzahlenStatus?: number;
    exportAntwort?: Response;
    /** Treffer der Buchungsliste insgesamt. */
    gesamt?: number;
    /** Meldung, mit der die Buchungsliste als 400 antwortet. */
    buchungenMeldung?: string;
}

function stubbe(stand: Stand = {}) {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input);
        const pfad = url.split('?')[0];
        const params = new URLSearchParams(url.split('?')[1] ?? '');
        if (pfad === '/api/firma/kostenstellen/berechtigung') return jsonAntwort({ darfAendern: stand.darf ?? false });
        if (pfad === '/api/kostenstellen-auswertung/12/kennzahlen') {
            if (stand.kennzahlenStatus === 404) return jsonAntwort({ message: 'Diese Kostenstelle gibt es nicht mehr.' }, 404);
            if (stand.kennzahlenStatus) return jsonAntwort({ message: 'Der Server ist gerade beschäftigt.' }, stand.kennzahlenStatus);
            if (!params.has('jahr')) {
                return jsonAntwort(testKennzahlen({ jahr: null, summe: null, summeVorjahr: null, anzahl: null, monate: [], lieferanten: [], ...stand.kennzahlen }));
            }
            return jsonAntwort(testKennzahlen({ jahr: Number(params.get('jahr')), monat: params.has('monat') ? Number(params.get('monat')) : null, ...stand.kennzahlen }));
        }
        if (pfad === '/api/kostenstellen-auswertung/12/buchungen') {
            if (stand.buchungenMeldung) return jsonAntwort({ message: stand.buchungenMeldung }, 400);
            return jsonAntwort(testSeite([testBuchung()], { gesamt: stand.gesamt ?? 140, summe: 12345.67, lieferantName: params.has('lieferantId') ? 'Muster GmbH' : null }));
        }
        if (pfad === '/api/kostenstellen-auswertung/12/buchungen/export') {
            return stand.exportAntwort ?? new Response('Datum;Betrag', { headers: { 'Content-Disposition': 'attachment; filename="Kostenstelle-Fuhrpark-2025.csv"' } });
        }
        return jsonAntwort([]);
    });
    vi.stubGlobal('fetch', fetchMock);
    return fetchMock;
}

function Adresse() {
    const ort = useLocation();
    return <output data-testid="adresse">{ort.pathname}{ort.search}</output>;
}

function zeige(start = '/kostenstellen/12?jahr=2025') {
    render(
        <MemoryRouter initialEntries={[start]}>
            <ToastProvider><ConfirmProvider>
                <Routes><Route path="/kostenstellen/:id" element={<KostenstelleDetailSeite />} /></Routes>
                <Adresse />
            </ConfirmProvider></ToastProvider>
        </MemoryRouter>,
    );
}

const aufrufe = (fetchMock: ReturnType<typeof stubbe>, pfad: string) =>
    fetchMock.mock.calls.map(([url]) => String(url)).filter(url => url.split('?')[0] === pfad);
const KENNZAHLEN = '/api/kostenstellen-auswertung/12/kennzahlen';
const BUCHUNGEN = '/api/kostenstellen-auswertung/12/buchungen';
const adresse = () => screen.getByTestId('adresse').textContent;

beforeEach(() => {
    vi.unstubAllGlobals();
    vi.useRealTimers();
    URL.createObjectURL = vi.fn(() => 'blob:test');
    URL.revokeObjectURL = vi.fn();
});

describe('KostenstelleDetailSeite: Kopf und Kennzahlen', () => {
    it('zeigt Name, Beschreibung, Art und die Kennzahlen des Jahres', async () => {
        stubbe();
        zeige();

        expect(await screen.findByRole('heading', { level: 1, name: 'Fuhrpark' })).toBeInTheDocument();
        expect(screen.getByText('Autos, Reifen und Sprit')).toBeInTheDocument();
        expect(screen.getByText('Gemeinkosten (Fixkosten)')).toBeInTheDocument();
        expect(screen.getByText('Kosten 2025')).toBeInTheDocument();
        expect(screen.getByText('1.234,50 €')).toBeInTheDocument();
        expect(screen.getByText('980,00 €')).toBeInTheDocument();
        expect(screen.getByText('+254,50 € zum Vorjahr (+26 %)')).toBeInTheDocument();
        expect(screen.getByText('14')).toBeInTheDocument();
        expect(screen.getByText('102,88 €')).toBeInTheDocument(); // 1.234,50 € / 12
        expect(screen.getByTestId('balken')).toBeInTheDocument();
        expect(await screen.findByText('140 Buchungen · 12.345,67 €')).toBeInTheDocument();
        expect(screen.queryByText('gelöscht')).not.toBeInTheDocument();
    });

    it('führt mit „Zurück zu Kostenstellen“ mit demselben Jahr und Monat zurück', async () => {
        stubbe();
        zeige('/kostenstellen/12?jahr=2025&monat=3');
        expect(await screen.findByRole('link', { name: /Zurück zu Kostenstellen/ })).toHaveAttribute('href', '/kostenstellen?jahr=2025&monat=3');
    });

    it('kennzeichnet eine gelöschte Kostenstelle und bietet kein Bearbeiten an', async () => {
        stubbe({ darf: true, kennzahlen: { kostenstelle: { id: 12, bezeichnung: 'Fuhrpark', typ: 'GEMEINKOSTEN', beschreibung: null, aktiv: false } } });
        zeige();
        expect(await screen.findByText('gelöscht')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Bearbeiten' })).not.toBeInTheDocument();
    });

    it('zeigt „Bearbeiten“ nur mit dem Recht und öffnet den Dialog mit den Werten', async () => {
        stubbe({ darf: true });
        zeige();
        fireEvent.click(await screen.findByRole('button', { name: 'Bearbeiten' }));
        const dialog = screen.getByRole('dialog', { name: 'Kostenstelle bearbeiten' });
        expect(within(dialog).getByLabelText('Bezeichnung *')).toHaveValue('Fuhrpark');
    });

    it('zeigt ohne Recht kein „Bearbeiten“', async () => {
        stubbe({ darf: false });
        zeige();
        await screen.findByRole('heading', { level: 1, name: 'Fuhrpark' });
        expect(screen.queryByRole('button', { name: 'Bearbeiten' })).not.toBeInTheDocument();
    });
});

describe('KostenstelleDetailSeite: Filter', () => {
    it('setzt den Monat über die Monats-Knöpfe, lädt Kennzahlen und Buchungen neu und hebt ihn wieder auf', async () => {
        const fetchMock = stubbe();
        zeige();
        fireEvent.click(await screen.findByRole('button', { name: /^März 2025/ }));

        expect(adresse()).toBe('/kostenstellen/12?jahr=2025&monat=3');
        await waitFor(() => expect(aufrufe(fetchMock, KENNZAHLEN)).toContain(`${KENNZAHLEN}?jahr=2025&monat=3`));
        await waitFor(() => expect(aufrufe(fetchMock, BUCHUNGEN).some(u => u.includes('jahr=2025&monat=3'))).toBe(true));
        expect(await screen.findByText('Kosten März 2025')).toBeInTheDocument();
        expect(screen.queryByText('Durchschnitt je Monat')).not.toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', { name: /^März 2025/ }));
        expect(adresse()).toBe('/kostenstellen/12?jahr=2025');
    });

    it('filtert mit Klick auf einen Lieferanten und zeigt den Filter als entfernbaren Chip', async () => {
        const fetchMock = stubbe();
        zeige();
        fireEvent.click(await screen.findByRole('button', { name: /^Muster GmbH/ }));

        expect(adresse()).toBe('/kostenstellen/12?jahr=2025&lieferant=5');
        await waitFor(() => expect(aufrufe(fetchMock, BUCHUNGEN).some(u => u.includes('lieferantId=5'))).toBe(true));
        fireEvent.click(await screen.findByRole('button', { name: 'Filter „Lieferant: Muster GmbH“ entfernen' }));
        expect(adresse()).toBe('/kostenstellen/12?jahr=2025');
        // „Ohne Lieferant“ steht in der Liste, lässt sich aber nicht als Filter wählen.
        expect(screen.getAllByText('Ohne Lieferant').length).toBeGreaterThan(0);
        expect(screen.queryByRole('button', { name: /^Ohne Lieferant/ })).not.toBeInTheDocument();
    });

    it('sucht erst nach 400 ms beim Server und schreibt die Suche in die Adresse', async () => {
        vi.useFakeTimers({ shouldAdvanceTime: true });
        const fetchMock = stubbe();
        zeige();
        const feld = await screen.findByLabelText('Buchungen durchsuchen');
        fireEvent.change(feld, { target: { value: 'Rei' } });
        fireEvent.change(feld, { target: { value: 'Reifen' } });
        expect(aufrufe(fetchMock, BUCHUNGEN).some(u => u.includes('suche='))).toBe(false);

        await act(async () => { vi.advanceTimersByTime(400); });
        expect(adresse()).toBe('/kostenstellen/12?jahr=2025&suche=Reifen');
        await waitFor(() => expect(aufrufe(fetchMock, BUCHUNGEN).filter(u => u.includes('suche=')).map(u => new URL(u, 'http://x').searchParams.get('suche'))).toEqual(['Reifen']));

        fireEvent.click(screen.getByRole('button', { name: 'Filter zurücksetzen' }));
        expect(adresse()).toBe('/kostenstellen/12?jahr=2025');
        expect(screen.getByLabelText('Buchungen durchsuchen')).toHaveValue('');
    });

    it('filtert nach Art und sortiert beim Server', async () => {
        const fetchMock = stubbe();
        zeige();
        fireEvent.click(await screen.findByRole('radio', { name: 'Beleg & Kasse' }));
        expect(adresse()).toBe('/kostenstellen/12?jahr=2025&quelle=BELEG');
        fireEvent.click(screen.getByLabelText('Sortierung'));
        fireEvent.click(await screen.findByRole('option', { name: 'Höchster Betrag' }));
        expect(adresse()).toBe('/kostenstellen/12?jahr=2025&quelle=BELEG&sortierung=BETRAG_AB');
        await waitFor(() => expect(aufrufe(fetchMock, BUCHUNGEN).some(u => u.includes('quelle=BELEG&sortierung=BETRAG_AB'))).toBe(true));
    });

    it('zeigt bei „Alle Jahre“ nur Kopf und Liste, fragt Kennzahlen ohne Jahr ab und sperrt den Monat mit Grund', async () => {
        const fetchMock = stubbe();
        zeige('/kostenstellen/12?jahr=alle');

        expect(await screen.findByRole('heading', { level: 1, name: 'Fuhrpark' })).toBeInTheDocument();
        expect(aufrufe(fetchMock, KENNZAHLEN)).toEqual([KENNZAHLEN]);
        expect(screen.queryByTestId('balken')).not.toBeInTheDocument();
        expect(screen.queryByText(/^Vorjahr/)).not.toBeInTheDocument();
        expect(screen.getByLabelText('Monat')).toBeDisabled();
        expect(screen.getByText('Bei „Alle Jahre“ gibt es keinen Monat. Erst ein Jahr wählen.')).toBeInTheDocument();
        expect(await screen.findByText('140 Buchungen · 12.345,67 €')).toBeInTheDocument();
        expect(aufrufe(fetchMock, BUCHUNGEN)[0]).not.toContain('jahr=');
    });

    it('weist auf Buchungen ohne Datum hin und wechselt per Knopf zu „Alle Jahre“', async () => {
        stubbe({ kennzahlen: { anzahlOhneDatum: 2 } });
        zeige();
        expect(await screen.findByText('2 Buchungen haben kein Datum und fehlen deshalb in der Jahresansicht.')).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Alle Jahre anzeigen' }));
        expect(adresse()).toBe('/kostenstellen/12?jahr=alle');
        await waitFor(() => expect(screen.queryByText(/haben kein Datum/)).not.toBeInTheDocument());
    });
});

describe('KostenstelleDetailSeite: Zustände und Export', () => {
    it('sagt bei 404, dass es die Kostenstelle nicht mehr gibt, und führt zurück', async () => {
        const fetchMock = stubbe({ kennzahlenStatus: 404 });
        zeige();
        expect(await screen.findByText('Diese Kostenstelle gibt es nicht mehr.')).toBeInTheDocument();
        expect(screen.getByRole('link', { name: /Zurück zu Kostenstellen/ })).toHaveAttribute('href', '/kostenstellen?jahr=2025');
        expect(screen.queryByRole('button', { name: /Für Excel herunterladen/ })).not.toBeInTheDocument();
        expect(aufrufe(fetchMock, BUCHUNGEN)).toEqual([]);
    });

    it('behandelt eine Adresse ohne gültige Nummer wie eine fehlende Kostenstelle, ohne den Server zu fragen', async () => {
        const fetchMock = stubbe();
        zeige('/kostenstellen/abc');
        expect(await screen.findByText('Diese Kostenstelle gibt es nicht mehr.')).toBeInTheDocument();
        expect(fetchMock.mock.calls.filter(([url]) => String(url).includes('kostenstellen-auswertung'))).toEqual([]);
    });

    it('zeigt bei einem Ladefehler Toast und Zustand mit „Erneut versuchen“', async () => {
        const stand: Stand = { kennzahlenStatus: 503 };
        stubbe(stand);
        zeige();
        await waitFor(() => expect(screen.getAllByText('Der Server ist gerade beschäftigt.')).toHaveLength(2));
        stand.kennzahlenStatus = undefined;
        fireEvent.click(screen.getByRole('button', { name: 'Erneut versuchen' }));
        expect(await screen.findByRole('heading', { level: 1, name: 'Fuhrpark' })).toBeInTheDocument();
    });

    it('lädt die Liste für Excel mit den aktuellen Filtern herunter', async () => {
        const { starteDownload } = await import('../lib/herunterladen');
        const fetchMock = stubbe();
        zeige('/kostenstellen/12?jahr=2025&monat=3&quelle=BELEG');
        const knopf = await screen.findByRole('button', { name: 'Für Excel herunterladen' });
        expect(knopf).toHaveAttribute('title', 'Lädt die Liste so herunter, wie sie gerade gefiltert ist.');
        fireEvent.click(knopf);
        await waitFor(() => expect(starteDownload).toHaveBeenCalledWith('blob:test', 'Kostenstelle-Fuhrpark-2025.csv'));
        expect(aufrufe(fetchMock, `${BUCHUNGEN}/export`)).toEqual([`${BUCHUNGEN}/export?jahr=2025&monat=3&quelle=BELEG&sortierung=DATUM_AB`]);
    });

    it('sagt am Download-Knopf nur bei mehr als 10.000 Buchungen, dass gekürzt wird', async () => {
        stubbe({ gesamt: 10_000 });
        zeige();
        await screen.findByText(/^10000 Buchungen/);
        expect(screen.getByRole('button', { name: 'Für Excel herunterladen' }).title).not.toMatch(/ersten 10\.000/);
    });

    it('sagt am Download-Knopf ab 10.001 Buchungen, dass nur die ersten 10.000 heruntergeladen werden', async () => {
        stubbe({ gesamt: 10_001 });
        zeige();
        await waitFor(() => expect(screen.getByRole('button', { name: 'Für Excel herunterladen' }).title)
            .toBe('Lädt die Liste so herunter, wie sie gerade gefiltert ist. Es werden die ersten 10.000 Buchungen heruntergeladen.'));
    });

    it('zeigt die Meldung des Servers als Toast, wenn er eine Auswahl ablehnt', async () => {
        stubbe({ buchungenMeldung: 'Diesen Lieferanten gibt es nicht.' });
        zeige('/kostenstellen/12?jahr=2025&lieferant=999');
        expect((await screen.findAllByText('Diesen Lieferanten gibt es nicht.')).length).toBeGreaterThan(0);
    });

    it('meldet einen Fehler beim Herunterladen als Toast', async () => {
        stubbe({ exportAntwort: jsonAntwort({ message: 'Zu viele Zeilen für den Export.' }, 400) });
        zeige();
        fireEvent.click(await screen.findByRole('button', { name: 'Für Excel herunterladen' }));
        expect(await screen.findByText('Zu viele Zeilen für den Export.')).toBeInTheDocument();
    });
});
