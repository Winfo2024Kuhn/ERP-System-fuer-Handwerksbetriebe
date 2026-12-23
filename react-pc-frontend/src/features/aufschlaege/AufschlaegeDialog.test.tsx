import { useState } from 'react';
import { act, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../../components/ui/confirm-dialog';
import { SUCHE_ENTPRELLT_MS } from '../../components/ui/such-feld';
import { ToastProvider } from '../../components/ui/toast';
import { AufschlaegeDialog } from './AufschlaegeDialog';

/** Nur Dummy-Daten. */
const KATEGORIEN = [
    { id: 1, oberkategorieId: null, name: 'Betriebsstoffe', prozent: null as number | null },
    { id: 2, oberkategorieId: 1, name: 'Reinigungsmittel', prozent: null },
    { id: 3, oberkategorieId: 2, name: 'Korrosionsschutz', prozent: null },
    { id: 4, oberkategorieId: null, name: 'Elektrik', prozent: null },
    { id: 5, oberkategorieId: null, name: 'Stahl', prozent: 25 },
    { id: 6, oberkategorieId: 5, name: 'Rohre', prozent: null },
    { id: 7, oberkategorieId: 6, name: 'Rundrohre', prozent: 40 },
];

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
let uebersicht: { allgemein: number | null; kategorien: typeof KATEGORIEN };
let gesendet: unknown[];
let antwortAufPut: () => Promise<Response>;
const onSchliessen = vi.fn();
const onGespeichert = vi.fn();

beforeEach(() => {
    uebersicht = { allgemein: null, kategorien: KATEGORIEN };
    gesendet = [];
    antwortAufPut = async () => json(uebersicht);
    onSchliessen.mockReset();
    onGespeichert.mockReset();
    vi.stubGlobal('fetch', vi.fn(async (_url: string, init?: RequestInit) => {
        if (init?.method !== 'PUT') return json(uebersicht);
        gesendet.push(JSON.parse(String(init.body)));
        return antwortAufPut();
    }));
});
afterEach(() => { vi.unstubAllGlobals(); });

let router: ReturnType<typeof createMemoryRouter>;
/** Wie die Artikelübersicht: Nach dem Speichern ist das Fenster weg. */
function Seite() {
    const [offen, setOffen] = useState(true);
    return offen && <AufschlaegeDialog onSchliessen={onSchliessen} onGespeichert={() => { onGespeichert(); setOffen(false); }} />;
}
/** Mit Data-Router wie in der App: Die Rückfrage beim Seitenwechsel braucht ihn. */
function rendern() {
    router = createMemoryRouter([
        { path: '/projekte', element: <p>Projekte</p> },
        { path: '/artikel', element: <Seite /> },
    ], { initialEntries: ['/projekte', '/artikel'] });
    render(<ToastProvider><ConfirmProvider><RouterProvider router={router} /></ConfirmProvider></ToastProvider>);
}

async function oeffnen() {
    const user = userEvent.setup();
    rendern();
    await screen.findByTestId('aufschlag-zeile-alle');
    return user;
}
const zeile = (id: number | 'alle') => screen.getByTestId(`aufschlag-zeile-${id}`);
const feld = (id: number | 'alle') => within(zeile(id)).getByRole('textbox');
const ordner = (name: string) => screen.getByRole('button', { name });
const speichern = () => screen.getByRole('button', { name: 'Speichern' });

describe('Fenster Aufschläge: Ordnerbaum', { timeout: 30000 }, () => {
    it('zeigt „Alle Artikel“ und die Hauptordner; aufgeklappt ist nur, was zu einem eigenen Aufschlag führt', async () => {
        await oeffnen();
        const zeilen = screen.getAllByTestId(/^aufschlag-zeile-/).map((z) => z.dataset.testid?.replace('aufschlag-zeile-', ''));
        expect(zeilen).toEqual(['alle', '1', '4', '5', '6', '7']);
        expect(ordner('Betriebsstoffe')).toHaveAttribute('aria-expanded', 'false');
        expect(ordner('Stahl')).toHaveAttribute('aria-expanded', 'true');
        expect(screen.queryByRole('button', { name: 'Elektrik' })).toBeNull();
    });

    it('rechnet beim Tippen für alle Unterordner mit und warnt, wo nichts eingestellt ist', async () => {
        const user = await oeffnen();
        await user.click(ordner('Betriebsstoffe'));
        await user.click(ordner('Reinigungsmittel'));
        expect(zeile(3)).toHaveTextContent('100,00 €, ohne Aufschlag');

        await user.type(feld(1), '20');
        await user.type(feld(4), '35');

        expect(zeile(1)).toHaveTextContent('120,00 €');
        expect(zeile(1)).not.toHaveTextContent('wie');
        expect(zeile(2)).toHaveTextContent('120,00 € (wie Betriebsstoffe)');
        expect(zeile(3)).toHaveTextContent('120,00 € (wie Betriebsstoffe)');
        expect(feld(3)).toHaveAttribute('placeholder', '20');
        expect(zeile(4)).toHaveTextContent('135,00 €');

        await user.type(feld('alle'), '10');
        await user.clear(feld(4));
        expect(zeile(4)).toHaveTextContent('110,00 € (wie Alle Artikel)');
        expect(gesendet).toEqual([]);
    });

    it('nennt am zugeklappten Ordner, wie viele Unterordner beim Ändern nicht mitgehen', async () => {
        const user = await oeffnen();
        expect(zeile(5)).not.toHaveTextContent('Unterordner');
        await user.type(feld(6), '30');
        await user.click(ordner('Stahl'));
        expect(zeile(5)).toHaveTextContent('2 Unterordner mit eigenem Aufschlag');
        await user.click(ordner('Stahl'));
        await user.clear(feld(6));
        await user.click(ordner('Rohre'));
        expect(zeile(6)).toHaveTextContent('1 Unterordner mit eigenem Aufschlag');
    });

    it('klappt alle Ordner auf und wieder zu', async () => {
        const user = await oeffnen();
        await user.click(screen.getByRole('button', { name: 'Alle aufklappen' }));
        expect(zeile(3)).toBeVisible();
        await user.click(screen.getByRole('button', { name: 'Alle zuklappen' }));
        expect(screen.getAllByTestId(/^aufschlag-zeile-/)).toHaveLength(4);
    });

    it('sucht nach Ordnernamen, zeigt die Treffer mit ihren Oberordnern und sagt, wenn nichts passt', async () => {
        const user = await oeffnen();
        const suche = screen.getByRole('searchbox', { name: 'Ordner suchen' });
        await user.type(suche, 'korros');
        await waitFor(() => expect(zeile(3)).toBeVisible());
        expect(zeile(1)).toBeVisible();
        expect(screen.queryByTestId('aufschlag-zeile-5')).toBeNull();
        expect(zeile('alle')).toBeVisible();

        await user.clear(suche);
        await user.type(suche, 'xyz');
        expect(await screen.findByText('Kein Ordner heißt „xyz“.')).toBeVisible();
        await user.click(screen.getByRole('button', { name: 'Suche leeren' }));
        await waitFor(() => expect(zeile(5)).toBeVisible());
        expect(suche).toHaveValue('');
    });

    it('lange Listen: Tippen in einer Zeile fasst die übrigen Zeilen nicht an und bleibt bedienbar', async () => {
        uebersicht = { allgemein: 10, kategorien: Array.from({ length: 300 }, (_, i) => ({ id: i + 1, oberkategorieId: null, name: `Ordner ${i + 1}`, prozent: null })) };
        const user = await oeffnen();
        const andere = zeile(299).innerHTML;
        await user.type(feld(300), '7,5');
        expect(zeile(300)).toHaveTextContent('107,50 €');
        expect(zeile(299).innerHTML).toBe(andere);
    });
});

describe('Fenster Aufschläge: Speichern', { timeout: 30000 }, () => {
    it('speichert alle Änderungen auf einmal, meldet es und schließt', async () => {
        const user = await oeffnen();
        expect(speichern()).toBeDisabled();
        expect(speichern()).toHaveAttribute('title', 'Nichts geändert');

        await user.type(feld('alle'), '15,5');
        await user.type(feld(1), '20');
        await user.clear(feld(5));
        expect(screen.getByText('3 Änderungen')).toBeVisible();
        await user.click(speichern());

        expect(await screen.findByText('Aufschläge gespeichert.')).toBeVisible();
        expect(fetch).toHaveBeenLastCalledWith('/api/aufschlaege', expect.objectContaining({ method: 'PUT' }));
        expect(gesendet).toEqual([{ allgemein: { prozent: 15.5 }, kategorien: [{ id: 1, prozent: 20 }, { id: 5, prozent: null }] }]);
        expect(onGespeichert).toHaveBeenCalledTimes(1);
    });

    it('sendet nichts bei einer ungültigen Eingabe und holt die Zeile her, auch wenn sie zugeklappt und weggefiltert ist', async () => {
        const user = await oeffnen();
        await user.type(feld(1), '20');
        await user.clear(feld(7));
        await user.type(feld(7), '1000');
        expect(zeile(7)).toHaveTextContent('Trag eine Zahl von 0 bis 999,99 ein.');
        expect(feld(7)).toBeInvalid();
        await user.click(ordner('Stahl'));
        await user.type(screen.getByRole('searchbox'), 'elektrik');
        await waitFor(() => expect(screen.queryByTestId('aufschlag-zeile-5')).toBeNull());

        await user.click(speichern());

        await waitFor(() => expect(feld(7)).toHaveFocus());
        expect(gesendet).toEqual([]);
        expect(screen.getByText('Nicht gespeichert: Beim Aufschlag für „Rundrohre“ stimmt etwas nicht.')).toBeVisible();
        expect(feld(1)).toHaveValue('20');
    });

    it('zählt ausgeblendete Änderungen und zeigt sie auf Klick', async () => {
        const user = await oeffnen();
        await user.type(feld(6), '30');
        await user.click(ordner('Stahl'));
        await user.click(screen.getByRole('button', { name: '1 davon ausgeblendet, anzeigen' }));
        expect(feld(6)).toHaveFocus();
        expect(screen.queryByRole('button', { name: /ausgeblendet/ })).toBeNull();
    });

    it('Fehler des Servers: Meldung im Klartext, Fenster und Eingaben bleiben', async () => {
        antwortAufPut = async () => json({ message: 'Der Aufschlag muss zwischen 0 und 999,99 Prozent liegen.' }, 400);
        const user = await oeffnen();
        await user.type(feld(4), '35');
        await user.click(speichern());
        expect(await screen.findByText('Der Aufschlag muss zwischen 0 und 999,99 Prozent liegen.')).toBeVisible();
        expect(feld(4)).toHaveValue('35');
        expect(speichern()).toBeEnabled();
        expect(onGespeichert).not.toHaveBeenCalled();
    });

    const ORDNER_WEG = 'Einen der Ordner gibt es nicht mehr. Deine übrigen Eingaben sind noch da, speichere noch einmal.';
    const loescheElektrikBeimSpeichern = () => {
        antwortAufPut = async () => {
            uebersicht = { ...uebersicht, kategorien: KATEGORIEN.filter((k) => k.id !== 4) };
            antwortAufPut = async () => json(uebersicht);
            return json({ message: ORDNER_WEG }, 404);
        };
    };

    it('inzwischen gelöschter Ordner: lädt die Ordner neu, behält die übrigen Eingaben, und das nächste Speichern klappt', async () => {
        loescheElektrikBeimSpeichern();
        const user = await oeffnen();
        await user.type(feld(1), '20');
        await user.type(feld(4), '35');
        await user.click(speichern());

        expect(await screen.findByText(ORDNER_WEG)).toBeVisible();
        await waitFor(() => expect(screen.queryByTestId('aufschlag-zeile-4')).toBeNull());
        expect(feld(1)).toHaveValue('20');
        expect(screen.getByText('1 Änderung')).toBeVisible();

        await user.click(speichern());
        await waitFor(() => expect(onGespeichert).toHaveBeenCalledTimes(1));
        expect(gesendet[1]).toEqual({ kategorien: [{ id: 1, prozent: 20 }] });
    });

    it('war nur der gelöschte Ordner geändert, ist danach nichts mehr zu speichern', async () => {
        loescheElektrikBeimSpeichern();
        const user = await oeffnen();
        await user.type(feld(4), '35');
        await user.click(speichern());
        await waitFor(() => expect(screen.queryByTestId('aufschlag-zeile-4')).toBeNull());
        expect(speichern()).toBeDisabled();
        expect(speichern()).toHaveAttribute('title', 'Nichts geändert');
    });

    it('scheitert das Neuladen danach, bleiben Liste und Eingaben stehen', async () => {
        const user = await oeffnen();
        await user.type(feld(1), '20');
        await user.type(feld(4), '35');
        vi.stubGlobal('fetch', vi.fn(async (_url: string, init?: RequestInit) => (
            init?.method === 'PUT' ? json({ message: ORDNER_WEG }, 404) : json({ message: 'Der Server antwortet nicht.' }, 500)
        )));
        await user.click(speichern());
        expect(await screen.findByText('Der Server antwortet nicht.')).toBeVisible();
        expect(feld(1)).toHaveValue('20');
        expect(feld(4)).toHaveValue('35');
        expect(speichern()).toBeEnabled();
    });

    it('ein noch nicht angewendeter Suchtext filtert die angesprungene Zeile nicht nachträglich weg', async () => {
        const user = await oeffnen();
        await user.type(feld(7), '000');
        await user.type(screen.getByRole('searchbox'), 'elektrik');
        await user.click(speichern()); // vor Ablauf der Entprellung
        await waitFor(() => expect(feld(7)).toHaveFocus());

        await act(() => new Promise((r) => { setTimeout(r, SUCHE_ENTPRELLT_MS + 100); }));
        expect(feld(7)).toHaveFocus();
        expect(screen.getByRole('searchbox')).toHaveValue('');
    });

    it('während des Speicherns sind Knöpfe und Felder gesperrt, X und Escape schließen nicht', async () => {
        let fertig: (r: Response) => void = () => undefined;
        antwortAufPut = () => new Promise((r) => { fertig = r; });
        const user = await oeffnen();
        await user.type(feld(4), '35');
        await user.click(speichern());

        expect(screen.getByRole('button', { name: 'Speichert …' })).toBeDisabled();
        expect(screen.getByRole('button', { name: 'Abbrechen' })).toBeDisabled();
        expect(feld(4)).toHaveAttribute('readonly');
        await user.click(screen.getByRole('button', { name: 'Fenster schließen' }));
        await user.keyboard('{Escape}');
        expect(onSchliessen).not.toHaveBeenCalled();
        expect(screen.queryByText('Änderungen verwerfen?')).toBeNull();

        await act(async () => fertig(json(uebersicht)));
        await waitFor(() => expect(onGespeichert).toHaveBeenCalledTimes(1));
        expect(gesendet).toHaveLength(1);
    });
});

describe('Fenster Aufschläge: Schließen', { timeout: 30000 }, () => {
    it('schließt ohne Änderung sofort', async () => {
        const user = await oeffnen();
        await user.click(screen.getByRole('button', { name: 'Abbrechen' }));
        expect(onSchliessen).toHaveBeenCalledTimes(1);
    });

    it('fragt bei ungespeicherten Änderungen nach: X, Escape und Abbrechen', async () => {
        const user = await oeffnen();
        await user.type(feld(4), '35');
        const wege = [
            () => user.click(screen.getByRole('button', { name: 'Fenster schließen' })),
            () => user.keyboard('{Escape}'),
            () => user.click(within(screen.getByRole('dialog', { name: 'Aufschläge' })).getByRole('button', { name: 'Abbrechen' })),
        ];
        for (const weg of wege) {
            await weg();
            const frage = await screen.findByRole('dialog', { name: 'Änderungen verwerfen?' });
            await user.click(within(frage).getByRole('button', { name: 'Weiter bearbeiten' }));
            await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Änderungen verwerfen?' })).toBeNull());
            expect(onSchliessen).not.toHaveBeenCalled();
            expect(feld(4)).toHaveValue('35');
        }
        await user.keyboard('{Escape}');
        await user.click(await screen.findByRole('button', { name: 'Verwerfen' }));
        await waitFor(() => expect(onSchliessen).toHaveBeenCalledTimes(1));
    });
});

describe('Fenster Aufschläge: Seite verlassen', { timeout: 30000 }, () => {
    /** Ob der Browser beim Neuladen oder Schließen warnen würde. */
    const browserWarnt = () => {
        const ereignis = new Event('beforeunload', { cancelable: true });
        window.dispatchEvent(ereignis);
        return ereignis.defaultPrevented;
    };

    it('fragt beim Zurück im Browser wie bei „Abbrechen“ und warnt beim Neuladen', async () => {
        const user = await oeffnen();
        expect(browserWarnt()).toBe(false);
        await user.type(feld(4), '35');
        expect(browserWarnt()).toBe(true);

        await act(() => router.navigate(-1));
        const frage = await screen.findByRole('dialog', { name: 'Änderungen verwerfen?' });
        await user.click(within(frage).getByRole('button', { name: 'Weiter bearbeiten' }));
        expect(router.state.location.pathname).toBe('/artikel');
        expect(feld(4)).toHaveValue('35');

        await act(() => router.navigate(-1));
        await user.click(await screen.findByRole('button', { name: 'Verwerfen' }));
        expect(await screen.findByText('Projekte')).toBeVisible();
    });

    it('fragt nicht ohne Änderungen', async () => {
        await oeffnen();
        await act(() => router.navigate(-1));
        expect(await screen.findByText('Projekte')).toBeVisible();
    });

    it('hält die Seite während des Speicherns fest und fragt nach dem Speichern nicht mehr', async () => {
        let fertig: (r: Response) => void = () => undefined;
        antwortAufPut = () => new Promise((r) => { fertig = r; });
        const user = await oeffnen();
        await user.type(feld(4), '35');
        await user.click(speichern());
        await act(() => router.navigate(-1));
        expect(router.state.location.pathname).toBe('/artikel');
        expect(screen.queryByText('Änderungen verwerfen?')).toBeNull();

        await act(async () => fertig(json(uebersicht)));
        await waitFor(() => expect(onGespeichert).toHaveBeenCalledTimes(1));
        expect(browserWarnt()).toBe(false);
        await act(() => router.navigate(-1));
        expect(await screen.findByText('Projekte')).toBeVisible();
    });
});

describe('Fenster Aufschläge: Zustände und Hilfe', { timeout: 30000 }, () => {
    it('Ladefehler: Grund und „Neu laden“', async () => {
        const user = userEvent.setup();
        let kaputt = true;
        vi.stubGlobal('fetch', vi.fn(async () => (kaputt ? json({ message: 'Keine Berechtigung.' }, 403) : json(uebersicht))));
        rendern();
        const neuLaden = await screen.findByRole('button', { name: 'Neu laden' });
        expect(within(screen.getByRole('dialog', { name: 'Aufschläge' })).getByText('Keine Berechtigung.')).toBeVisible();
        expect(speichern()).toBeDisabled();
        kaputt = false;
        await user.click(neuLaden);
        expect(await screen.findByTestId('aufschlag-zeile-alle')).toBeVisible();
    });

    it('ohne Ordner bleibt „Alle Artikel“ nutzbar', async () => {
        uebersicht = { allgemein: 0, kategorien: [] };
        const user = await oeffnen();
        expect(feld('alle')).toHaveValue('0');
        await user.click(feld('alle'));
        expect(feld('alle')).toHaveValue('0'); // 0 ist ein eigener Wert und bleibt stehen
        expect(zeile('alle')).toHaveTextContent('100,00 €');
        expect(zeile('alle')).not.toHaveTextContent('ohne Aufschlag');
        expect(screen.getByText(/Es gibt noch keine Ordner/)).toBeVisible();
        expect(screen.queryByRole('searchbox')).toBeNull();
        await user.clear(feld('alle'));
        await user.type(feld('alle'), '12');
        await user.click(speichern());
        await waitFor(() => expect(gesendet).toEqual([{ allgemein: { prozent: 12 }, kategorien: [] }]));
    });

    it('der Info-Button erklärt Rechenweg und Wirkung', async () => {
        const user = await oeffnen();
        await user.click(screen.getByRole('button', { name: 'Mehr zu: Aufschläge' }));
        expect(await screen.findByText(/Zuerst zählt der Aufschlag am Artikel, dann der vom Ordner/)).toBeVisible();
        expect(screen.getByText(/Die Ordner sind deine Artikelkategorien\./)).toBeVisible();
        expect(screen.getByText(/Positionen, die schon in Angeboten oder Rechnungen stehen, bleiben, wie sie sind/)).toBeVisible();
    });
});
