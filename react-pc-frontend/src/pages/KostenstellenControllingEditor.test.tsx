import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter, useLocation } from 'react-router-dom';
import { ConfirmProvider } from '../components/ui/confirm-dialog';
import { ToastProvider } from '../components/ui/toast';
import KostenstellenControllingEditor from './KostenstellenControllingEditor';

/** Seite Kostenstellen: Filter in der Adresse, Zustände, Knöpfe nur mit dem Recht „Kostenstellen verwalten“. Nur Dummy-Daten. */

const werkstatt = {
    id: 1, bezeichnung: 'Werkstatt', typ: 'GEMEINKOSTEN', beschreibung: 'Strom und Miete',
    istFixkosten: true, istInvestition: false, summeDiesesJahr: 1200, summeVorjahr: 1000, anzahlDiesesJahr: 3,
};
const lager = {
    id: 2, bezeichnung: 'Blechlager', typ: 'LAGER', beschreibung: null,
    istFixkosten: false, istInvestition: true, summeDiesesJahr: 300, summeVorjahr: 0, anzahlDiesesJahr: 1,
};
const musterlager = {
    id: 7, bezeichnung: 'Musterlager', typ: 'LAGER', beschreibung: 'Material auf Vorrat',
    istFixkosten: false, istInvestition: true, aktiv: false, sortierung: 2,
};

interface Stand { darf: boolean; geloescht?: typeof musterlager[]; postAntwort?: Response; auswertung?: unknown[]; auswertungFehler?: boolean }

function stubbe(stand: Stand) {
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const pfad = String(input).split('?')[0];
        const methode = init?.method ?? 'GET';
        if (pfad === '/api/firma/kostenstellen/berechtigung') return new Response(JSON.stringify({ darfAendern: stand.darf }));
        if (pfad === '/api/bestellungen-uebersicht/kostenstellen/auswertung') {
            if (stand.auswertungFehler) return new Response(JSON.stringify({ message: 'Der Server ist gerade beschäftigt.' }), { status: 503 });
            return new Response(JSON.stringify(stand.auswertung ?? [werkstatt]));
        }
        if (pfad === '/api/firma/kostenstellen/geloescht') return new Response(JSON.stringify(stand.geloescht ?? []));
        if (pfad === '/api/firma/kostenstellen/7/wiederherstellen' && methode === 'POST') {
            stand.geloescht = [];
            return new Response(JSON.stringify({ ...musterlager, aktiv: true }));
        }
        if (pfad === '/api/firma/kostenstellen' && methode === 'POST') {
            return stand.postAntwort ?? new Response(JSON.stringify({ ...musterlager, aktiv: true }));
        }
        if (pfad === '/api/firma/kostenstellen/1' && methode === 'DELETE') return new Response(null, { status: 204 });
        return new Response('[]');
    });
    vi.stubGlobal('fetch', fetchMock);
    return fetchMock;
}

function Adresse() {
    const ort = useLocation();
    return <output data-testid="adresse">{ort.pathname}{ort.search}</output>;
}

function zeige(start = '/kostenstellen') {
    render(
        <MemoryRouter initialEntries={[start]}>
            <ToastProvider><ConfirmProvider><KostenstellenControllingEditor /><Adresse /></ConfirmProvider></ToastProvider>
        </MemoryRouter>,
    );
}

const aufrufe = (fetchMock: ReturnType<typeof stubbe>, pfad: string) =>
    fetchMock.mock.calls.filter(([url]) => String(url).split('?')[0] === pfad);
const AUSWERTUNG = '/api/bestellungen-uebersicht/kostenstellen/auswertung';
const namen = () => screen.getAllByRole('heading', { level: 2 }).map(h => h.textContent);

beforeEach(() => {
    vi.unstubAllGlobals();
    vi.useRealTimers();
});

describe('Kostenstellen-Übersicht: Anzeige und Filter', () => {
    it('zeigt beim Laden Platzhalter-Karten und danach Karte, Kennzahlen und Trend als Text', async () => {
        stubbe({ darf: false, auswertung: [werkstatt, lager] });
        zeige();

        expect(screen.getAllByTestId('kostenstelle-platzhalter').length).toBeGreaterThan(0);
        const link = await screen.findByRole('link', { name: 'Werkstatt' });
        expect(screen.queryByTestId('kostenstelle-platzhalter')).not.toBeInTheDocument();
        const karte = link.closest('div.relative') as HTMLElement;
        expect(within(karte).getByText('1.200,00 €')).toBeInTheDocument();
        expect(within(karte).getByText('3 Buchungen')).toBeInTheDocument();
        expect(within(karte).getByText('80 % der Gesamtkosten')).toBeInTheDocument();
        expect(within(karte).getByText('+200,00 € zum Vorjahr (+20 %)')).toBeInTheDocument();
        expect(screen.getByText('im Vorjahr keine Kosten')).toBeInTheDocument();
        expect(screen.getByText('1.500,00 €')).toBeInTheDocument();
        expect(screen.getByText('+500,00 € zum Vorjahr (+50 %)')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /Neu laden/ })).not.toBeInTheDocument();
    });

    it('verlinkt jede Karte auf die Detailseite und nimmt Jahr und Monat mit', async () => {
        stubbe({ darf: false });
        zeige('/kostenstellen?jahr=2025&monat=3');
        expect(await screen.findByRole('link', { name: 'Werkstatt' })).toHaveAttribute('href', '/kostenstellen/1?jahr=2025&monat=3');
    });

    it('liest Jahr und Monat aus der Adresse und lädt bei geändertem Jahr selbst neu', async () => {
        const fetchMock = stubbe({ darf: false });
        zeige('/kostenstellen?jahr=2025&monat=3');
        await screen.findByRole('link', { name: 'Werkstatt' });
        expect(String(aufrufe(fetchMock, AUSWERTUNG)[0][0])).toContain('jahr=2025&monat=3');
        expect(screen.getByText('Kosten März 2025')).toBeInTheDocument();

        fireEvent.click(screen.getByLabelText('Jahr'));
        fireEvent.click(await screen.findByRole('option', { name: '2024' }));
        await waitFor(() => expect(aufrufe(fetchMock, AUSWERTUNG).some(([url]) => String(url).includes('jahr=2024&monat=3'))).toBe(true));
        expect(screen.getByTestId('adresse')).toHaveTextContent('/kostenstellen?jahr=2024&monat=3');
    });

    it('sucht, filtert nach Art und sortiert im Browser und schreibt alles in die Adresse', async () => {
        stubbe({ darf: false, auswertung: [werkstatt, lager] });
        zeige();
        await screen.findByRole('link', { name: 'Werkstatt' });
        expect(namen()).toEqual(['Werkstatt', 'Blechlager']);
        expect(screen.getByRole('radio', { name: 'Alle (2)' })).toBeChecked();
        expect(screen.queryByRole('radio', { name: /Projekt/ })).not.toBeInTheDocument();

        fireEvent.click(screen.getByLabelText('Sortierung'));
        fireEvent.click(await screen.findByRole('option', { name: 'Name' }));
        expect(namen()).toEqual(['Blechlager', 'Werkstatt']);

        fireEvent.click(screen.getByRole('radio', { name: 'Lager (1)' }));
        expect(namen()).toEqual(['Blechlager']);
        expect(screen.getByText('1 von 2')).toBeInTheDocument();
        expect(screen.getByTestId('adresse')).toHaveTextContent('/kostenstellen?art=LAGER&sortierung=name');

        fireEvent.change(screen.getByLabelText('Suche'), { target: { value: 'Reifen' } });
        expect(await screen.findByText('Keine Kostenstelle passt zu „Reifen“.')).toBeInTheDocument();
        fireEvent.click(screen.getAllByRole('button', { name: 'Filter zurücksetzen' })[0]);
        expect(namen()).toEqual(['Blechlager', 'Werkstatt']);
        expect(screen.getByTestId('adresse')).toHaveTextContent('/kostenstellen?sortierung=name');
    });

    it('zeigt einen Fehler-Zustand mit Meldung des Servers und lädt mit „Erneut versuchen“ neu', async () => {
        const stand: Stand = { darf: false, auswertungFehler: true };
        stubbe(stand);
        zeige();

        await waitFor(() => expect(screen.getAllByText('Der Server ist gerade beschäftigt.')).toHaveLength(2)); // Toast und Zustand
        expect(screen.queryByText('Noch keine Kostenstellen.')).not.toBeInTheDocument();
        stand.auswertungFehler = false;
        fireEvent.click(screen.getByRole('button', { name: 'Erneut versuchen' }));
        expect(await screen.findByRole('link', { name: 'Werkstatt' })).toBeInTheDocument();
    });

    it('bietet ohne Kostenstellen das Anlegen an, aber nur mit Recht', async () => {
        stubbe({ darf: true, auswertung: [] });
        zeige();
        expect(await screen.findByText('Noch keine Kostenstellen.')).toBeInTheDocument();
        expect(await screen.findAllByRole('button', { name: 'Neue Kostenstelle' })).toHaveLength(2);
        expect(screen.getByRole('button', { name: 'Neue Standard-Kostenstellen' })).toBeInTheDocument();
    });

    it('zeigt einen Namen mit HTML als Text und führt nichts aus', async () => {
        const boese = '<img src=x onerror=alert(1)>';
        stubbe({ darf: false, auswertung: [{ ...werkstatt, bezeichnung: boese, beschreibung: boese }] });
        zeige();
        expect(await screen.findByRole('link', { name: boese })).toBeInTheDocument();
        expect(document.querySelector('img')).toBeNull();
    });
});

describe('Kostenstellen-Übersicht: Rechte und Aktionen', () => {
    it('zeigt ohne Recht die Kosten, aber keine Knöpfe zum Ändern und fragt keine gelöschten ab', async () => {
        const fetchMock = stubbe({ darf: false, geloescht: [musterlager] });
        zeige();

        expect(await screen.findByText('Werkstatt')).toBeInTheDocument();
        await waitFor(() => expect(aufrufe(fetchMock, '/api/firma/kostenstellen/berechtigung')).toHaveLength(1));
        expect(screen.queryByRole('button', { name: /Neue Kostenstelle/ })).not.toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /Neue Standard-Kostenstellen/ })).not.toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Werkstatt bearbeiten' })).not.toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Werkstatt löschen' })).not.toBeInTheDocument();
        expect(screen.queryByText('Gelöschte Kostenstellen')).not.toBeInTheDocument();
        expect(aufrufe(fetchMock, '/api/firma/kostenstellen/geloescht')).toHaveLength(0);
    });

    it('holt mit Recht eine gelöschte Kostenstelle zurück und lädt beide Listen neu', async () => {
        const fetchMock = stubbe({ darf: true, geloescht: [musterlager] });
        zeige();

        expect(await screen.findByRole('button', { name: /Neue Kostenstelle/ })).toBeInTheDocument();
        expect(await screen.findByRole('button', { name: 'Werkstatt bearbeiten' })).toBeInTheDocument();
        const bereich = await screen.findByTestId('geloeschte-kostenstellen');
        const umschalter = within(bereich).getByRole('button', { name: /^Gelöschte Kostenstellen/ });
        expect(umschalter).toHaveAttribute('aria-expanded', 'false');
        expect(umschalter).toHaveTextContent('1');

        fireEvent.click(umschalter);
        expect(within(bereich).getByText('Musterlager')).toBeInTheDocument();
        expect(within(bereich).getByText('Material auf Vorrat')).toBeInTheDocument();

        const auswertungVorher = aufrufe(fetchMock, AUSWERTUNG).length;
        fireEvent.click(within(bereich).getByRole('button', { name: 'Musterlager wiederherstellen' }));

        expect(await screen.findByText('Kostenstelle „Musterlager“ wiederhergestellt.')).toBeInTheDocument();
        expect(aufrufe(fetchMock, '/api/firma/kostenstellen/7/wiederherstellen')[0][1]).toMatchObject({ method: 'POST' });
        await waitFor(() => expect(screen.queryByTestId('geloeschte-kostenstellen')).not.toBeInTheDocument());
        expect(aufrufe(fetchMock, AUSWERTUNG).length).toBeGreaterThan(auswertungVorher);
        expect(aufrufe(fetchMock, '/api/firma/kostenstellen/geloescht').length).toBeGreaterThanOrEqual(2);
        // Beim Neuladen nach einer Aktion bleiben die Karten stehen (kein Flackern auf Platzhalter).
        expect(screen.getByRole('link', { name: 'Werkstatt' })).toBeInTheDocument();
    });

    it('fragt vor dem Löschen mit Namen und ohne „du“ nach und meldet den Erfolg mit Namen', async () => {
        const fetchMock = stubbe({ darf: true });
        zeige();

        fireEvent.click(await screen.findByRole('button', { name: 'Werkstatt löschen' }));
        const rueckfrage = await screen.findByRole('dialog');
        expect(within(rueckfrage).getByText(
            'Die Kostenstelle „Werkstatt“ wird ausgeblendet. Bisherige Buchungen bleiben erhalten. Unter „Gelöschte Kostenstellen“ lässt sie sich wiederherstellen.',
        )).toBeInTheDocument();
        fireEvent.click(within(rueckfrage).getByRole('button', { name: 'Kostenstelle löschen' }));

        expect(await screen.findByText('Kostenstelle „Werkstatt“ gelöscht.')).toBeInTheDocument();
        expect(aufrufe(fetchMock, '/api/firma/kostenstellen/1')[0][1]).toMatchObject({ method: 'DELETE' });
    });

    it('zeigt die Meldung des Servers, wenn der Name schon vergeben ist, und lässt den Dialog offen', async () => {
        stubbe({
            darf: true,
            postAntwort: new Response(JSON.stringify({ status: 409, message: 'Eine Kostenstelle mit diesem Namen gibt es schon.' }), { status: 409 }),
        });
        zeige();

        fireEvent.click(await screen.findByRole('button', { name: /Neue Kostenstelle/ }));
        const dialog = screen.getByRole('dialog', { name: 'Neue Kostenstelle' });
        fireEvent.change(within(dialog).getByLabelText('Bezeichnung *'), { target: { value: 'Werkstatt' } });
        fireEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));

        expect(await screen.findByText('Eine Kostenstelle mit diesem Namen gibt es schon.')).toBeInTheDocument();
        expect(screen.getByRole('dialog', { name: 'Neue Kostenstelle' })).toBeInTheDocument();
    });

    it('nimmt den Ersatztext, wenn der Server keine Meldung mitschickt', async () => {
        stubbe({ darf: true, postAntwort: new Response('kaputt', { status: 500 }) });
        zeige();

        fireEvent.click(await screen.findByRole('button', { name: /Neue Kostenstelle/ }));
        fireEvent.change(screen.getByLabelText('Bezeichnung *'), { target: { value: 'Musterlager' } });
        fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));

        expect(await screen.findByText('Die Kostenstelle konnte nicht gespeichert werden.')).toBeInTheDocument();
    });

    it('sendet beim Anlegen nur die Felder der Kostenstelle und bestätigt mit Namen', async () => {
        const fetchMock = stubbe({ darf: true });
        zeige();

        fireEvent.click(await screen.findByRole('button', { name: /Neue Kostenstelle/ }));
        expect(screen.getByRole('button', { name: 'Speichern' })).toBeDisabled();
        fireEvent.change(screen.getByLabelText('Bezeichnung *'), { target: { value: '  Musterlager ' } });
        fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));

        expect(await screen.findByText('Kostenstelle „Musterlager“ gespeichert.')).toBeInTheDocument();
        const [, init] = aufrufe(fetchMock, '/api/firma/kostenstellen').find(([, i]) => i?.method === 'POST')!;
        expect(JSON.parse(String(init!.body))).toEqual({
            bezeichnung: 'Musterlager', typ: 'GEMEINKOSTEN', beschreibung: null,
            istFixkosten: true, istInvestition: false, aktiv: true, sortierung: 2,
        });
        await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    });

    it('sperrt den Dialog während des Speicherns gegen Schließen und Doppelklick', async () => {
        let antworte: (r: Response) => void = () => undefined;
        const fetchMock = stubbe({ darf: true });
        const echt = fetchMock.getMockImplementation()!;
        fetchMock.mockImplementation((input, init) => (init?.method === 'POST'
            ? new Promise<Response>((loesen) => { antworte = loesen; })
            : echt(input, init)));
        zeige();

        fireEvent.click(await screen.findByRole('button', { name: /Neue Kostenstelle/ }));
        fireEvent.change(screen.getByLabelText('Bezeichnung *'), { target: { value: 'Musterlager' } });
        fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));

        await waitFor(() => expect(screen.getByRole('button', { name: 'Speichern' })).toBeDisabled());
        expect(screen.getByRole('button', { name: 'Abbrechen' })).toBeDisabled();
        fireEvent.keyDown(document, { key: 'Escape' });
        expect(screen.getByRole('dialog', { name: 'Neue Kostenstelle' })).toBeInTheDocument();
        antworte(new Response('{}'));
        await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    });
});
