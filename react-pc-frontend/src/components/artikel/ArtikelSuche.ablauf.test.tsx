import { createRef } from 'react';
import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { ArtikelSuche, type ArtikelSucheHandle } from './ArtikelSuche';

/*
 * Charakterisierung der Suche (Issue #547): Blaettern, Sortieren, Filter,
 * Zuruecksetzen, Lade-/Leer-/Fehlerzustand und Startwerte aus der Adresse.
 * Entstanden vor dem Aufteilen der Datei und muss danach unveraendert gruen sein.
 */

// DSGVO: ausschliesslich Dummy-Daten in Tests.
const TREFFER = [{ id: 7, produktname: 'T-Stahl', abmessung: '40 x 40 x 5' }];

let gesamt = 1;
let listenAntwort: () => unknown = () => ({ ok: true, json: async () => ({ artikel: TREFFER, gesamt }) });

const nebenAntwort = () => ({ ok: true, json: async () => ({ herstellverfahren: [], fertigungszustand: [] }) });

function listenRequests(): URLSearchParams[] {
    return (fetch as unknown as ReturnType<typeof vi.fn>).mock.calls
        .map((call: unknown[]) => call[0])
        .filter((url: unknown): url is string => typeof url === 'string' && url.startsWith('/api/artikel?'))
        .map((url) => new URLSearchParams(url.substring(url.indexOf('?') + 1)));
}

const letzterRequest = () => listenRequests().at(-1)!;

function zeige(element: React.ReactNode, adresse = '/') {
    return render(<MemoryRouter initialEntries={[adresse]}>{element}</MemoryRouter>);
}

describe('ArtikelSuche – Ablauf', () => {
    beforeEach(() => {
        gesamt = 1;
        listenAntwort = () => ({ ok: true, json: async () => ({ artikel: TREFFER, gesamt }) });
        vi.stubGlobal('fetch', vi.fn(async (url: string) => {
            if (url.includes('/filteroptionen') || url.includes('/werkstoffe')) return nebenAntwort();
            return listenAntwort();
        }));
        vi.spyOn(console, 'error').mockImplementation(() => {});
    });

    afterEach(() => {
        vi.unstubAllGlobals();
        vi.restoreAllMocks();
    });

    it('zeigt den Zaehler und blaettert mit Weiter und zurück', async () => {
        gesamt = 30;
        zeige(<ArtikelSuche />);

        expect(await screen.findByText('Zeige 1-1 von 30 Artikeln')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'zurück' })).toBeDisabled();

        await userEvent.click(screen.getByRole('button', { name: 'Weiter' }));
        await waitFor(() => expect(letzterRequest().get('page')).toBe('1'));
        expect(await screen.findByText('Zeige 13-13 von 30 Artikeln')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', { name: 'zurück' }));
        await waitFor(() => expect(letzterRequest().get('page')).toBe('0'));
    });

    it('sperrt Weiter auf der letzten Seite', async () => {
        zeige(<ArtikelSuche />);
        await screen.findByText('T-Stahl');
        expect(screen.getByRole('button', { name: 'Weiter' })).toBeDisabled();
    });

    it('dreht die Richtung beim zweiten Klick auf dieselbe Spalte um', async () => {
        zeige(<ArtikelSuche />);
        await screen.findByText('T-Stahl');

        await userEvent.click(screen.getByRole('columnheader', { name: /Bezeichnung/ }));
        await waitFor(() => expect(letzterRequest().get('dir')).toBe('desc'));
        expect(letzterRequest().get('sort')).toBe('produktname');
        expect(screen.getByRole('columnheader', { name: /Bezeichnung/ })).toHaveTextContent('▼');

        await userEvent.click(screen.getByRole('columnheader', { name: /Bester Preis/ }));
        await waitFor(() => expect(letzterRequest().get('sort')).toBe('preis'));
        expect(letzterRequest().get('dir')).toBe('asc');
    });

    it('schaltet die Oberflaechen-Filter an und wieder aus', async () => {
        zeige(<ArtikelSuche />);
        await screen.findByText('T-Stahl');
        const verzinkbar = screen.getByRole('button', { name: 'verzinkbar' });

        await userEvent.click(verzinkbar);
        expect(verzinkbar).toHaveAttribute('aria-pressed', 'true');
        await waitFor(() => expect(letzterRequest().get('verzinkbar')).toBe('true'));

        await userEvent.click(verzinkbar);
        expect(verzinkbar).toHaveAttribute('aria-pressed', 'false');
        await waitFor(() => expect(letzterRequest().get('verzinkbar')).toBeNull());
    });

    it('springt bei einer Filteraenderung auf die erste Seite zurueck', async () => {
        gesamt = 30;
        zeige(<ArtikelSuche />);
        await screen.findByText('Zeige 1-1 von 30 Artikeln');
        await userEvent.click(screen.getByRole('button', { name: 'Weiter' }));
        await waitFor(() => expect(letzterRequest().get('page')).toBe('1'));

        await userEvent.type(screen.getByLabelText('Produktlinie'), 'X');
        await waitFor(() => expect(letzterRequest().get('produktlinie')).toBe('X'));
        expect(letzterRequest().get('page')).toBe('0');
    });

    it('setzt alle Filter zurueck', async () => {
        zeige(<ArtikelSuche />);
        await screen.findByText('T-Stahl');
        await userEvent.type(screen.getByLabelText('Freitext'), 'Rohr');
        await userEvent.click(screen.getByRole('button', { name: 'pulverbeschichtbar' }));
        await waitFor(() => expect(letzterRequest().get('pulverbeschichtbar')).toBe('true'));

        await userEvent.click(screen.getByRole('button', { name: 'Filter zurücksetzen' }));

        expect(screen.getByLabelText('Freitext')).toHaveValue('');
        expect(screen.getByRole('button', { name: 'pulverbeschichtbar' })).toHaveAttribute('aria-pressed', 'false');
        await waitFor(() => expect(letzterRequest().get('q')).toBeNull());
        expect(letzterRequest().get('pulverbeschichtbar')).toBeNull();
    });

    it('zeigt waehrend des Ladens den Ladehinweis', async () => {
        let aufloesen: () => void = () => {};
        listenAntwort = () => new Promise((fertig) => {
            aufloesen = () => fertig({ ok: true, json: async () => ({ artikel: TREFFER, gesamt: 1 }) });
        });
        zeige(<ArtikelSuche />);

        expect(screen.getAllByText('Artikel werden geladen...')).toHaveLength(2);
        await act(async () => aufloesen());
        expect(await screen.findByText('T-Stahl')).toBeInTheDocument();
    });

    it('zeigt ohne Treffer den Leer-Zustand', async () => {
        listenAntwort = () => ({ ok: true, json: async () => ({ artikel: [], gesamt: 0 }) });
        zeige(<ArtikelSuche />);

        expect(await screen.findAllByText('Keine Artikel gefunden.')).toHaveLength(2);
        expect(screen.queryByRole('table')).not.toBeInTheDocument();
    });

    it('zeigt bei einem Fehler des Servers eine leere Liste', async () => {
        listenAntwort = () => ({ ok: false, json: async () => ({}) });
        zeige(<ArtikelSuche />);

        expect(await screen.findAllByText('Keine Artikel gefunden.')).toHaveLength(2);
    });

    it('uebernimmt Filter, Seite und Sortierung aus der Adresse, wenn urlSync an ist', async () => {
        gesamt = 30;
        zeige(<ArtikelSuche urlSync />, '/?q=Rohr&lieferant=Muster%20GmbH&page=1&sort=preis&dir=desc&verzinkbar=true');

        await waitFor(() => expect(listenRequests().length).toBeGreaterThan(0));
        const erster = listenRequests()[0];
        expect(erster.get('q')).toBe('Rohr');
        expect(erster.get('lieferant')).toBe('Muster GmbH');
        expect(erster.get('page')).toBe('1');
        expect(erster.get('sort')).toBe('preis');
        expect(erster.get('dir')).toBe('desc');
        expect(erster.get('verzinkbar')).toBe('true');
        expect(await screen.findByLabelText('Freitext')).toHaveValue('Rohr');
        expect(screen.getByText('Muster GmbH')).toBeInTheDocument();
    });

    it('ignoriert die Adresse, wenn urlSync aus ist', async () => {
        zeige(<ArtikelSuche />, '/?q=Rohr&page=3');

        await waitFor(() => expect(listenRequests().length).toBeGreaterThan(0));
        expect(listenRequests()[0].get('q')).toBeNull();
        expect(listenRequests()[0].get('page')).toBe('0');
    });

    it('springt auf die letzte gueltige Seite, wenn die Seite hinter dem Ergebnis liegt', async () => {
        gesamt = 1;
        zeige(<ArtikelSuche urlSync />, '/?page=4');

        await waitFor(() => expect(letzterRequest().get('page')).toBe('0'));
        expect(listenRequests()[0].get('page')).toBe('4');
    });

    it('nennt die Seitengroesse nur ausserhalb fester Fensterhoehe', async () => {
        const { unmount } = zeige(<ArtikelSuche />);
        expect(await screen.findByText('Für Performance werden immer nur 12 Einträge auf einmal geladen.')).toBeInTheDocument();
        unmount();

        zeige(<ArtikelSuche seitenGroesseAusHoehe />);
        await screen.findByText('T-Stahl');
        expect(screen.queryByText(/Für Performance/)).not.toBeInTheDocument();
    });

    it('laedt ueber die Fernbedienung neu und meldet den Ladezustand', async () => {
        const ref = createRef<ArtikelSucheHandle>();
        const onLadezustand = vi.fn();
        zeige(<ArtikelSuche ref={ref} onLadezustand={onLadezustand} />);
        await screen.findByText('T-Stahl');
        await waitFor(() => expect(onLadezustand).toHaveBeenLastCalledWith(false));
        const vorher = listenRequests().length;

        act(() => ref.current!.neuLaden());

        expect(onLadezustand).toHaveBeenLastCalledWith(true);
        await waitFor(() => expect(onLadezustand).toHaveBeenLastCalledWith(false));
        expect(listenRequests().length).toBe(vorher + 1);
    });

    it('entfernt den Lieferanten-Filter ueber das Kreuz', async () => {
        zeige(<ArtikelSuche urlSync />, '/?lieferant=Muster%20GmbH');
        const anzeige = await screen.findByText('Muster GmbH');
        const kreuz = anzeige.parentElement!.parentElement!.querySelector('button')!;

        await userEvent.click(kreuz);

        expect(await screen.findByText('Alle Lieferanten')).toBeInTheDocument();
        await waitFor(() => expect(letzterRequest().get('lieferant')).toBeNull());
    });
});
