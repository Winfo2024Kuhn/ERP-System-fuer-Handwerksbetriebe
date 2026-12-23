import { useEffect } from 'react';
import { act, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { createMemoryRouter, Outlet, RouterProvider, useLocation } from 'react-router-dom';
import { ToastProvider } from '../components/ui/toast';
import { ConfirmProvider } from '../components/ui/confirm-dialog';
import ArtikelEditor from './ArtikelEditor';

// PAGE_SIZE im ArtikelEditor ist 12 – bei 40 Treffern also 4 Seiten.
const PAGE_SIZE = 12;
const GESAMT = 40;

// DSGVO: ausschließlich Dummy-Daten in Tests.
function dummyArtikel(anzahl: number) {
    return Array.from({ length: anzahl }, (_, i) => ({
        id: i + 1,
        artikelnummer: `A-${1000 + i}`,
        produktname: `Musterprofil ${i + 1}`,
        werkstoffName: 'S235JR',
        kgProMeter: 1.5,
        preis: 9.99,
    }));
}

let fetchMock: ReturnType<typeof vi.fn>;
// Über diese Variable lässt sich im Test simulieren, dass die Trefferzahl schrumpft.
let gesamtTreffer = GESAMT;
// Ob der angemeldete Benutzer das Recht „Aufschläge ändern“ hat
let darfAufschlaege = false;

function mockArtikelApi() {
    return vi.fn((url: string) => {
        const antwort = (daten: unknown) => Promise.resolve({ ok: true, json: () => Promise.resolve(daten) });

        if (typeof url !== 'string') return antwort({});
        if (url.startsWith('/api/artikel/werkstoffe')) return antwort(['S235JR', 'S355J2']);
        if (url === '/api/aufschlaege/berechtigung') return antwort({ darfAendern: darfAufschlaege });
        if (url === '/api/aufschlaege') return antwort({ allgemein: 20, kategorien: [] });
        if (url === '/api/werkstoffe') {
            return antwort([{ id: 1, name: 'S235JR', anzeigename: 'Baustahl', werkstattname: null, dichte: 7.85, werkstoffnorm: null, verzinkungsgeeignet: true, pulverbeschichtungsgeeignet: true, beschichtungshinweis: null, artikelAnzahl: 3 }]);
        }
        if (url.startsWith('/api/artikel/filteroptionen')) {
            return antwort({ herstellverfahren: [], fertigungszustand: [] });
        }
        if (url.startsWith('/api/artikel?')) {
            const params = new URLSearchParams(url.substring(url.indexOf('?') + 1));
            const seite = Number(params.get('page') ?? 0);
            const verbleibend = Math.max(0, gesamtTreffer - seite * PAGE_SIZE);
            return antwort({
                artikel: dummyArtikel(Math.min(PAGE_SIZE, verbleibend)),
                gesamt: gesamtTreffer,
            });
        }
        return Promise.resolve({ ok: false, status: 404, json: () => Promise.resolve({}) });
    });
}

function listenRequests(): string[] {
    return fetchMock.mock.calls
        .map((call: unknown[]) => call[0])
        .filter((url: unknown): url is string => typeof url === 'string' && url.startsWith('/api/artikel?'));
}

/** Query-Parameter des zuletzt abgesetzten Listen-Requests. */
function letzterListenRequest(): URLSearchParams {
    const alle = listenRequests();
    const letzte = alle[alle.length - 1];
    return new URLSearchParams(letzte.substring(letzte.indexOf('?') + 1));
}

/** Aktuelle Adresse und Navigations-State, damit Tests beides pruefen koennen. */
let aktuelleAdresse = '';
let aktuellerNavigationsState: unknown = null;

function AdressSpion() {
    const location = useLocation();
    // Im Effekt statt beim Rendern: Schreiben nach außen ist ein Seiteneffekt.
    // Effekte laufen vor der naechsten waitFor-Runde, die Assertions bleiben gueltig.
    useEffect(() => {
        aktuelleAdresse = location.pathname + location.search;
        aktuellerNavigationsState = location.state;
    });
    return null;
}

function renderArtikelEditor(startAdresse = '/artikel') {
    // Data-Router wie in der App: Das Fenster „Aufschläge“ hält damit Seitenwechsel an.
    const router = createMemoryRouter([{
        element: <><AdressSpion /><Outlet /></>,
        children: [
            { path: '/artikel', element: <ArtikelEditor /> },
            { path: '/artikel/:id', element: <div>Detailseite</div> },
        ],
    }], { initialEntries: [startAdresse] });
    return render(<ConfirmProvider><ToastProvider><RouterProvider router={router} /></ToastProvider></ConfirmProvider>);
}

describe('ArtikelEditor – Pagination und Filter', () => {
    beforeEach(() => {
        gesamtTreffer = GESAMT;
        aktuelleAdresse = '';
        aktuellerNavigationsState = null;
        fetchMock = mockArtikelApi();
        global.fetch = fetchMock as unknown as typeof fetch;
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('springt bei neuem Suchbegriff zurück auf die erste Seite', async () => {
        const user = userEvent.setup();
        renderArtikelEditor();

        await waitFor(() => expect(letzterListenRequest().get('page')).toBe('0'));

        await user.click(screen.getByRole('button', { name: /weiter/i }));
        await waitFor(() => expect(letzterListenRequest().get('page')).toBe('1'));

        await user.type(screen.getByPlaceholderText('Name, Nummer...'), 'm');

        await waitFor(() => {
            const request = letzterListenRequest();
            expect(request.get('q')).toBe('m');
            expect(request.get('page')).toBe('0');
        });
    });

    it('springt bei Sortierwechsel zurück auf die erste Seite', async () => {
        const user = userEvent.setup();
        renderArtikelEditor();

        await waitFor(() => expect(letzterListenRequest().get('page')).toBe('0'));

        await user.click(screen.getByRole('button', { name: /weiter/i }));
        await waitFor(() => expect(letzterListenRequest().get('page')).toBe('1'));

        await user.click(screen.getByRole('columnheader', { name: /Bester Preis/i }));

        await waitFor(() => {
            const request = letzterListenRequest();
            expect(request.get('sort')).toBe('preis');
            expect(request.get('page')).toBe('0');
        });
    });

    it('springt auf die letzte gültige Seite, wenn die Trefferzahl schrumpft', async () => {
        const user = userEvent.setup();
        renderArtikelEditor();

        await waitFor(() => expect(letzterListenRequest().get('page')).toBe('0'));

        const weiter = () => screen.getByRole('button', { name: /weiter/i });
        await user.click(weiter());
        await user.click(weiter());
        await user.click(weiter());
        await waitFor(() => expect(letzterListenRequest().get('page')).toBe('3'));

        // Ab jetzt liefert das Backend nur noch 20 Treffer – also zwei Seiten (0 und 1).
        gesamtTreffer = 20;
        await user.click(screen.getByRole('button', { name: /Neu laden/i }));

        await waitFor(() => expect(letzterListenRequest().get('page')).toBe('1'));
        expect(screen.getByText('Musterprofil 1')).toBeInTheDocument();

        // Der Guard darf sich nicht selbst nachtriggern. Erwartet sind 6 Requests
        // (Start, 3x Weiter, Aktualisieren, Korrektur-Sprung); eine Endlosschleife
        // würde hier sofort auffallen.
        await act(async () => {
            await Promise.resolve();
        });
        expect(listenRequests().length).toBeLessThanOrEqual(8);
    });

    it('zeigt keinen Filtern-Button, weil live gefiltert wird', async () => {
        renderArtikelEditor();

        await waitFor(() => expect(listenRequests()).toHaveLength(1));

        expect(screen.queryByRole('button', { name: 'Filtern' })).not.toBeInTheDocument();
    });

    it('lädt bei Enter im Suchfeld nicht die Seite neu', async () => {
        const user = userEvent.setup();
        renderArtikelEditor();

        await waitFor(() => expect(listenRequests()).toHaveLength(1));

        // Ohne abgefangenes submit würde der Browser das Formular abschicken und
        // die Seite neu laden – in jsdom ein "Not implemented: navigation"-Fehler.
        await user.type(screen.getByPlaceholderText('Name, Nummer...'), '{Enter}');
        await act(async () => {
            await Promise.resolve();
        });

        expect(listenRequests()).toHaveLength(1);
    });

    it('verwirft die verspätete Antwort auf einen veralteten Suchbegriff', async () => {
        const user = userEvent.setup();
        // Die Antwort auf "a" wird künstlich zurückgehalten, damit sie erst nach
        // der Antwort auf "ab" eintrifft – der Fall, der beim schnellen Tippen auftritt.
        const verspaeteteAntworten: Array<() => void> = [];
        const basisMock = mockArtikelApi();

        fetchMock = vi.fn((url: string) => {
            if (typeof url !== 'string' || !url.startsWith('/api/artikel?')) return basisMock(url);

            const suchbegriff = new URLSearchParams(url.substring(url.indexOf('?') + 1)).get('q');
            const antwortFuer = (artikel: ReturnType<typeof dummyArtikel>) => ({
                ok: true,
                json: () => Promise.resolve({ artikel, gesamt: artikel.length }),
            });

            if (suchbegriff === 'a') {
                const veraltet = [{ ...dummyArtikel(1)[0], id: 101, produktname: 'Alter Treffer' }];
                return new Promise(resolve => {
                    verspaeteteAntworten.push(() => resolve(antwortFuer(veraltet)));
                });
            }
            if (suchbegriff === 'ab') {
                return Promise.resolve(
                    antwortFuer([{ ...dummyArtikel(1)[0], id: 102, produktname: 'Neuer Treffer' }])
                );
            }
            return basisMock(url);
        });
        global.fetch = fetchMock as unknown as typeof fetch;

        renderArtikelEditor();
        await waitFor(() => expect(screen.getByText('Musterprofil 1')).toBeInTheDocument());

        await user.type(screen.getByPlaceholderText('Name, Nummer...'), 'ab');
        await waitFor(() => expect(screen.getByText('Neuer Treffer')).toBeInTheDocument());

        await act(async () => {
            verspaeteteAntworten.forEach(aufloesen => aufloesen());
            await Promise.resolve();
        });

        expect(screen.queryByText('Alter Treffer')).not.toBeInTheDocument();
        expect(screen.getByText('Neuer Treffer')).toBeInTheDocument();
    });
});

describe('ArtikelEditor – Suche ueberlebt die Navigation', () => {
    beforeEach(() => {
        gesamtTreffer = GESAMT;
        aktuelleAdresse = '';
        aktuellerNavigationsState = null;
        fetchMock = mockArtikelApi();
        global.fetch = fetchMock as unknown as typeof fetch;
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('uebernimmt Filter, Sortierung und Seite aus der Adresszeile', async () => {
        // Genau dieser Zustand entsteht, wenn man von der Detailseite zurueckkommt.
        renderArtikelEditor('/artikel?q=rohr&werkstoff=S235JR&page=2&sort=preis&dir=desc');

        await waitFor(() => {
            const request = letzterListenRequest();
            expect(request.get('q')).toBe('rohr');
            expect(request.get('werkstoff')).toBe('S235JR');
            expect(request.get('page')).toBe('2');
            expect(request.get('sort')).toBe('preis');
            expect(request.get('dir')).toBe('desc');
        });

        // Die Filterfelder muessen den Zustand auch anzeigen, nicht nur mitsenden.
        expect(screen.getByPlaceholderText('Name, Nummer...')).toHaveValue('rohr');
    });

    it('schreibt die eingegebene Suche in die Adresszeile', async () => {
        const user = userEvent.setup();
        renderArtikelEditor();

        await waitFor(() => expect(listenRequests()).toHaveLength(1));
        expect(aktuelleAdresse).toBe('/artikel');

        await user.type(screen.getByPlaceholderText('Name, Nummer...'), 'rohr');

        await waitFor(() => expect(aktuelleAdresse).toBe('/artikel?q=rohr'));
    });

    it('haelt die Adresszeile sauber, wenn die Filter zurueckgesetzt werden', async () => {
        const user = userEvent.setup();
        renderArtikelEditor('/artikel?q=rohr&page=1');

        await waitFor(() => expect(listenRequests()).toHaveLength(1));

        await user.click(screen.getByRole('button', { name: /Filter zurücksetzen/i }));

        await waitFor(() => expect(aktuelleAdresse).toBe('/artikel'));
    });

    it('vermerkt beim Oeffnen eines Artikels, dass man aus der Liste kommt', async () => {
        const user = userEvent.setup();
        renderArtikelEditor('/artikel?q=rohr');

        await user.click(await screen.findByRole('link', { name: /Details zu Musterprofil 1 öffnen/i }));

        await waitFor(() => expect(aktuelleAdresse).toBe('/artikel/1'));
        // Ohne diesen Vermerk wuesste die Detailseite nicht, dass ein Schritt
        // zurueck auf die gefilterte Liste fuehrt.
        expect(aktuellerNavigationsState).toEqual({ vonListe: true });
    });
});

describe('ArtikelEditor – Aufschläge nur mit Recht', () => {
    beforeEach(() => {
        gesamtTreffer = GESAMT;
        fetchMock = mockArtikelApi();
        global.fetch = fetchMock as unknown as typeof fetch;
    });

    afterEach(() => {
        darfAufschlaege = false;
        vi.restoreAllMocks();
    });

    it('zeigt ohne das Recht keinen Knopf „Aufschläge” und fragt die Aufschläge gar nicht erst ab', async () => {
        darfAufschlaege = false;
        renderArtikelEditor();
        await screen.findByRole('button', { name: /Kategorien bearbeiten/ });
        await waitFor(() => expect(fetchMock.mock.calls.some(([u]) => u === '/api/aufschlaege/berechtigung')).toBe(true));

        expect(screen.queryByRole('button', { name: /^Aufschläge/ })).toBeNull();
        expect(fetchMock.mock.calls.some(([u]) => u === '/api/aufschlaege')).toBe(false);
    });

    it('zeigt mit dem Recht den Knopf; das Fenster geht auf und mit „Abbrechen“ wieder zu, ohne die Liste neu zu laden', async () => {
        darfAufschlaege = true;
        const user = userEvent.setup();
        renderArtikelEditor();

        await user.click(await screen.findByRole('button', { name: /^Aufschläge/ }));
        const fenster = await screen.findByRole('dialog', { name: 'Aufschläge' });
        expect(await within(fenster).findByLabelText('Aufschlag in Prozent für alle Artikel')).toHaveValue('20');
        const vorher = listenRequests().length;

        await user.click(within(fenster).getByRole('button', { name: 'Abbrechen' }));
        await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Aufschläge' })).toBeNull());
        expect(listenRequests()).toHaveLength(vorher);
    });

    it('nach dem Speichern schließt das Fenster und die Liste lädt mit den neuen Preisen', async () => {
        darfAufschlaege = true;
        const user = userEvent.setup();
        renderArtikelEditor();
        await user.click(await screen.findByRole('button', { name: /^Aufschläge/ }));
        const fenster = await screen.findByRole('dialog', { name: 'Aufschläge' });
        await user.type(await within(fenster).findByLabelText('Aufschlag in Prozent für alle Artikel'), ',5');
        const vorher = listenRequests().length;

        await user.click(within(fenster).getByRole('button', { name: 'Speichern' }));

        await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Aufschläge' })).toBeNull());
        await waitFor(() => expect(listenRequests().length).toBeGreaterThan(vorher));
    });
});

describe('ArtikelEditor – Werkstoffe pflegen', () => {
    beforeEach(() => {
        gesamtTreffer = GESAMT;
        fetchMock = mockArtikelApi();
        global.fetch = fetchMock as unknown as typeof fetch;
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('öffnet über „Werkstoffe pflegen” ein Fenster mit der Werkstoffliste und schließt es wieder', async () => {
        const user = userEvent.setup();
        renderArtikelEditor();

        await user.click(await screen.findByRole('button', { name: /Werkstoffe pflegen/ }));
        const fenster = await screen.findByRole('dialog', { name: 'Werkstoffe' });
        expect(await within(fenster).findByText('Baustahl')).toBeVisible();
        expect(within(fenster).getByText('7,85 kg/dm³')).toBeVisible();

        await user.click(within(fenster).getByRole('button', { name: 'Schließen' }));
        await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Werkstoffe' })).toBeNull());
    });

    const werkstoffAufrufe = () => fetchMock.mock.calls.filter(([u]) => String(u).startsWith('/api/artikel/werkstoffe')).length;

    it('lädt nach dem Schließen nichts neu, wenn an den Werkstoffen nichts geändert wurde', async () => {
        const user = userEvent.setup();
        renderArtikelEditor();
        await user.click(await screen.findByRole('button', { name: /Werkstoffe pflegen/ }));
        await screen.findByRole('dialog', { name: 'Werkstoffe' });
        const vorher = werkstoffAufrufe();

        await user.click(screen.getByRole('button', { name: 'Schließen' }));

        await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Werkstoffe' })).toBeNull());
        expect(werkstoffAufrufe()).toBe(vorher);
    });

    it('lädt nach dem Schließen die Suche neu, wenn ein Werkstoff angelegt wurde, damit er in den Filtern erscheint', async () => {
        const user = userEvent.setup();
        renderArtikelEditor();
        await user.click(await screen.findByRole('button', { name: /Werkstoffe pflegen/ }));
        const fenster = await screen.findByRole('dialog', { name: 'Werkstoffe' });
        const vorher = werkstoffAufrufe();

        await user.click(within(fenster).getByRole('button', { name: 'Neuer Werkstoff' }));
        await user.type(within(fenster).getByLabelText('Name (technisch) *'), 'EN AW-6060');
        await user.click(within(fenster).getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(within(fenster).queryByTestId('werkstoff-formular')).toBeNull());
        await user.click(within(fenster).getByRole('button', { name: 'Schließen' }));

        await waitFor(() => expect(werkstoffAufrufe()).toBeGreaterThan(vorher));
    });
});
