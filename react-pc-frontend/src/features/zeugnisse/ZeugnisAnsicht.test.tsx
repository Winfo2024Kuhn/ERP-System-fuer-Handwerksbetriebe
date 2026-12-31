import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../../components/ui/confirm-dialog';
import { ToastProvider } from '../../components/ui/toast';
import { positionRef, teil, zeile, zeugnis, zuordnung } from './zeugnisTestdaten';
import type { Zeugnis } from './zeugnisTypen';
import { ZeugnisAnsicht } from './ZeugnisAnsicht';

vi.mock('../../components/DocumentPreviewModal', () => ({
    default: ({ doc }: { doc: { url: string; title: string } }) => <div role="dialog" aria-label={doc.title} data-url={doc.url} />,
}));
vi.mock('./SeitenWahl', () => ({
    SeitenWahl: ({ onSeite }: { onSeite: (seite: number) => void }) => <button type="button" onClick={() => onSeite(4)}>Seite 4 anklicken</button>,
}));

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status });
type Antwort = (url: string, init?: RequestInit) => Response | undefined;

function stubbe(stand: Zeugnis | (() => Zeugnis), weitere: Antwort = () => undefined) {
    const mock = vi.fn(async (url: string, init?: RequestInit) => weitere(url, init)
        ?? json(url === '/api/werkstoffzeugnisse/42' ? (typeof stand === 'function' ? stand() : stand) : { eintraege: [], gesamt: 0 }));
    vi.stubGlobal('fetch', mock);
    return mock;
}
const koerper = (mock: ReturnType<typeof stubbe>, methode: string) => mock.mock.calls
    .filter(([, init]) => init?.method === methode).map(([url, init]) => [url, init?.body ? JSON.parse(init.body as string) : null]);
const zeige = (gesperrt = false) => render(<ToastProvider><ConfirmProvider><ZeugnisAnsicht dokumentId={42} gesperrt={gesperrt} /></ConfirmProvider></ToastProvider>);
const eineZeile = (z: Parameters<typeof zuordnung>[0]) => zeugnis({ teile: [teil({ zeilen: [zeile({ zuordnung: zuordnung(z) })] })] });

/** Lässt die Zeit in kleinen Schritten laufen, damit nach jeder Antwort neu gezeichnet wird. */
async function warte(minuten: number) {
    for (let s = 0; s < minuten * 60; s += 2) await act(() => vi.advanceTimersByTimeAsync(2000));
}

afterEach(() => { vi.useRealTimers(); vi.unstubAllGlobals(); });

describe('Zeugnis-Ansicht', () => {
    it('zeigt je Teil Seiten, Art und Zeilen und nennt offene Seiten', async () => {
        stubbe(zeugnis({ offeneSeiten: [4] }));
        zeige();
        const teile = await screen.findAllByRole('article');
        expect(teile).toHaveLength(2);
        expect(teile[0]).toHaveTextContent('Seite 1');
        expect(teile[0]).toHaveTextContent('Zeugnis 3.1');
        expect(teile[1]).toHaveTextContent('Seiten 2-3');
        expect(teile[1]).toHaveTextContent('Charge 777');
        expect(screen.getByText('Seite 4 gehört zu keinem Zeugnis.')).toBeInTheDocument();
        fireEvent.click(within(teile[1]).getByRole('button', { name: 'Zeugnis „Rundstahl S355J2“ öffnen' }));
        expect(screen.getByRole('dialog', { name: 'Werkstoffzeugnis Rundstahl S355J2' })).toHaveAttribute('data-url', '/api/werkstoffzeugnisse/teile/2/pdf');
    });

    it('lässt bei mehreren Vorschlägen auswählen und speichert erst danach', async () => {
        const mock = stubbe(
            eineZeile({ stand: 'VORSCHLAG', vorschlaege: [positionRef(), positionRef({ positionId: 32, positionNr: 2 })] }),
            (_url, init) => (init?.method === 'PUT' ? json(zeile({ zuordnung: zuordnung({ stand: 'ZUGEORDNET', herkunft: 'HAND', von: 'Max Mustermann', am: '2026-11-02T10:00:00', positionen: [positionRef({ positionId: 32, positionNr: 2 })] }) })) : undefined),
        );
        zeige();
        const speichern = await screen.findByRole('button', { name: 'Zuordnung speichern' });
        expect(speichern).toBeDisabled();
        fireEvent.click(screen.getByRole('checkbox', { name: 'Rechnung RE-2026-100, Pos. 2: Flachstahl 50x5' }));
        fireEvent.click(speichern);
        expect(await screen.findByText('Von Hand zugeordnet, Max Mustermann am 02.11.2026')).toBeInTheDocument();
        expect(koerper(mock, 'PUT')).toEqual([['/api/werkstoffzeugnisse/zeilen/101/zuordnung', { positionIds: [32] }]]);
    });

    it('löst eine automatische Zuordnung und stellt sie mit „Rückgängig“ wieder her', async () => {
        const auto = zeile({ zuordnung: zuordnung({ stand: 'ZUGEORDNET', herkunft: 'AUTOMATISCH', positionen: [positionRef()] }) });
        const mock = stubbe(zeugnis({ teile: [teil({ zeilen: [auto] })] }), (_url, init) => {
            if (init?.method === 'PUT') return json(zeile({ zuordnung: zuordnung({ stand: 'KEINE', herkunft: 'HAND' }) }));
            return init?.method === 'DELETE' ? json(auto) : undefined;
        });
        zeige();
        expect(await screen.findByText('Automatisch zugeordnet')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Automatisch zuordnen' })).toBeNull();
        fireEvent.click(screen.getByRole('button', { name: 'Entfernen' }));
        expect(await screen.findByText('Gehört zu keiner Position')).toBeInTheDocument();
        expect(koerper(mock, 'PUT')).toEqual([['/api/werkstoffzeugnisse/zeilen/101/zuordnung', { positionIds: [] }]]);
        expect(screen.getByRole('button', { name: 'Automatisch zuordnen' })).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Rückgängig' }));
        expect(await screen.findByText('Automatisch zugeordnet')).toBeInTheDocument();
        expect(koerper(mock, 'DELETE')).toHaveLength(1);
    });

    describe('Vorschlag neben schon zugeordneten Positionen', () => {
        const lieferschein = positionRef({ positionId: 21, dokumentTyp: 'LIEFERSCHEIN', dokumentNummer: 'LS-77' });
        const PUT = '/api/werkstoffzeugnisse/zeilen/101/zuordnung';
        const gemischt = (extra: Parameters<typeof zuordnung>[0] = {}) => eineZeile({ stand: 'VORSCHLAG', herkunft: 'AUTOMATISCH', positionen: [lieferschein], vorschlaege: [positionRef(), positionRef({ positionId: 32, positionNr: 2 })], ...extra });
        const antwort: Antwort = (_url, init) => {
            if (init?.method === 'PUT') return json(zeile({ zuordnung: zuordnung({ stand: 'ZUGEORDNET', herkunft: 'HAND', positionen: [lieferschein] }) }));
            return init?.method === 'DELETE' ? json(gemischt().teile[0].zeilen[0]) : undefined;
        };

        it('zeigt die sicheren und speichert sie zusammen mit den angehakten', async () => {
            const mock = stubbe(gemischt(), antwort);
            zeige();
            const sicher = await screen.findByRole('list', { name: 'Schon zugeordnet' });
            expect(within(sicher).getAllByRole('listitem')).toHaveLength(1);
            expect(sicher).toHaveTextContent('LS-77');
            fireEvent.click(screen.getByRole('checkbox', { name: /Pos. 2/ }));
            fireEvent.click(screen.getByRole('button', { name: 'Zuordnung speichern' }));
            await waitFor(() => expect(koerper(mock, 'PUT')).toEqual([[PUT, { positionIds: [21, 32] }]]));
        });

        it('lehnt mit „Keine davon“ nur die Vorschläge ab und stellt sie mit „Rückgängig“ wieder her', async () => {
            const mock = stubbe(gemischt(), antwort);
            zeige();
            fireEvent.click(await screen.findByRole('button', { name: 'Keine davon' }));
            await waitFor(() => expect(koerper(mock, 'PUT')).toEqual([[PUT, { positionIds: [21] }]]));
            fireEvent.click(await screen.findByRole('button', { name: 'Rückgängig' }));
            expect(await screen.findByRole('list', { name: 'Schon zugeordnet' })).toBeInTheDocument();
            expect(koerper(mock, 'DELETE')).toHaveLength(1);
        });

        it.each([[[lieferschein], [21]], [[], []]])('fragt nach einer Handentscheidung vorher, weil es kein Zurück gibt (%#)', async (positionen, ids) => {
            const mock = stubbe(gemischt({ herkunft: 'HAND', positionen }), antwort);
            zeige();
            fireEvent.click(await screen.findByRole('button', { name: 'Keine davon' }));
            let frage = await screen.findByRole('dialog', { name: 'Vorschläge ablehnen?' });
            fireEvent.click(within(frage).getByRole('button', { name: 'Abbrechen' }));
            await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Vorschläge ablehnen?' })).toBeNull());
            expect(koerper(mock, 'PUT')).toEqual([]);
            fireEvent.click(screen.getByRole('button', { name: 'Keine davon' }));
            frage = await screen.findByRole('dialog', { name: 'Vorschläge ablehnen?' });
            fireEvent.click(within(frage).getByRole('button', { name: 'Ablehnen' }));
            expect(await screen.findByText('Vorschläge für „Flachstahl 50x5“ abgelehnt.')).toBeInTheDocument();
            expect(koerper(mock, 'PUT')).toEqual([[PUT, { positionIds: ids }]]);
            expect(screen.queryByRole('button', { name: 'Rückgängig' })).toBeNull();
        });
    });

    it('spricht im Dokument nicht von einer fehlenden Rechnungsposition: Die Rechnung kann noch kommen', async () => {
        stubbe(eineZeile({ stand: 'ZUGEORDNET', herkunft: 'AUTOMATISCH', positionen: [positionRef({ dokumentTyp: 'LIEFERSCHEIN' })] }));
        zeige();
        expect(await screen.findByText('Automatisch zugeordnet')).toBeInTheDocument();
        expect(screen.queryByText(/Auf der Rechnung fehlt/)).toBeNull();
    });

    it('stellt eine Handzuordnung nach „Entfernen“ mit „Rückgängig“ wieder her', async () => {
        const mock = stubbe(eineZeile({ stand: 'ZUGEORDNET', herkunft: 'HAND', positionen: [positionRef()] }),
            (_url, init) => (init?.method === 'PUT' ? json(zeile({ zuordnung: zuordnung({ stand: 'KEINE', herkunft: 'HAND' }) })) : undefined));
        zeige();
        fireEvent.click(await screen.findByRole('button', { name: 'Entfernen' }));
        fireEvent.click(await screen.findByRole('button', { name: 'Rückgängig' }));
        await waitFor(() => expect(koerper(mock, 'PUT').map(([, body]) => body.positionIds)).toEqual([[], [31]]));
    });

    it('wechselt die Position über die Suche mit Mehrfachauswahl', async () => {
        const mock = stubbe(eineZeile({ stand: 'ZUGEORDNET', herkunft: 'HAND', positionen: [positionRef()] }), (url, init) => {
            if (url.includes('/positionen?')) return json({ eintraege: [positionRef(), positionRef({ positionId: 40, positionNr: 5, bezeichnung: 'Flachstahl 60x5' })], gesamt: 2 });
            return init?.method === 'PUT' ? json(zeile()) : undefined;
        });
        zeige();
        fireEvent.click(await screen.findByRole('button', { name: 'Position wechseln' }));
        const dialog = await screen.findByRole('dialog', { name: 'Position auswählen' });
        fireEvent.click(await within(dialog).findByRole('checkbox', { name: /Flachstahl 60x5/ }));
        expect(within(dialog).getByRole('checkbox', { name: /Pos. 1: Flachstahl 50x5/ })).toBeChecked();
        expect(within(dialog).getByText('2 ausgewählt')).toBeInTheDocument();
        fireEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(koerper(mock, 'PUT')).toEqual([['/api/werkstoffzeugnisse/zeilen/101/zuordnung', { positionIds: [31, 40] }]]));
        await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Position auswählen' })).toBeNull());
    });

    it('lädt ruhig nach, solange gelesen wird, und gibt irgendwann auf', async () => {
        vi.useFakeTimers();
        const mock = stubbe(zeugnis({ stand: 'WIRD_GELESEN', teile: [] }));
        zeige();
        await act(() => vi.advanceTimersByTimeAsync(0));
        expect(screen.getByText('Das Zeugnis wird gerade gelesen …')).toBeInTheDocument();
        await warte(10);
        const anzahl = mock.mock.calls.length;
        expect(anzahl).toBeGreaterThan(5);
        expect(anzahl).toBeLessThan(50);
        await warte(10);
        expect(mock.mock.calls.length).toBe(anzahl);
        expect(screen.getByRole('button', { name: 'Neu laden' })).toBeInTheDocument();
    });

    it('bittet bei unsicherem Stand freundlich ums Nachsehen und sperrt die Aufteilung mit Grund', async () => {
        stubbe(zeugnis({ stand: 'PRUEFEN', aufteilbar: false, nichtAufteilbarGrund: 'Ein Foto lässt sich nicht aufteilen.', teile: [teil({ unsicher: true })] }));
        zeige();
        expect(await screen.findByText('Bitte sieh kurz nach, ob die Seiten stimmen.')).toBeInTheDocument();
        expect(screen.getByText(/KI-Hilfe war sich/)).toBeInTheDocument();
        const knopf = screen.getByRole('button', { name: 'Aufteilung bearbeiten' });
        expect(knopf).toBeDisabled();
        expect(knopf).toHaveAccessibleDescription('Ein Foto lässt sich nicht aufteilen.');
    });

    it('bietet „Aufteilung bearbeiten“ bei alten Zeugnissen ohne Grund gar nicht an', async () => {
        stubbe(zeugnis({ aufteilbar: false, nichtAufteilbarGrund: null }));
        zeige();
        await screen.findAllByRole('article');
        expect(screen.queryByRole('button', { name: 'Aufteilung bearbeiten' })).toBeNull();
    });

    it.each([
        ['von Hand aufgeteilt, alles belegt', { vonHand: true, teile: [teil({ unsicher: true })] }, true],
        ['kein Teil unsicher, alles belegt', {}, true],
        ['kein Teil unsicher, Seite offen', { offeneSeiten: [4] }, false],
    ])('schiebt den Hinweis nicht der KI-Hilfe zu: %s', async (_fall, extra, neutral) => {
        stubbe(zeugnis({ stand: 'PRUEFEN', ...extra }));
        zeige();
        await screen.findAllByRole('article');
        expect(screen.queryByText(/KI-Hilfe war sich/)).toBeNull();
        expect(screen.queryAllByText('Bitte prüf die Aufteilung.')).toHaveLength(neutral ? 1 : 0);
        expect(screen.queryAllByText('Seite 4 gehört zu keinem Zeugnis.')).toHaveLength(neutral ? 0 : 1);
    });

    it('zeigt ohne Recht oder bei fremder Sperre keine Knöpfe zum Ändern', async () => {
        stubbe(zeugnis({ darfBearbeiten: false }));
        zeige();
        await screen.findAllByRole('article');
        expect(screen.queryByRole('button', { name: 'Aufteilung bearbeiten' })).toBeNull();
        expect(screen.queryByRole('button', { name: 'Position auswählen' })).toBeNull();
    });

    it('speichert die Aufteilung; bei fremder Änderung bleiben die Eingaben stehen', async () => {
        let version = 3;
        let versuche = 0;
        const mock = stubbe(() => zeugnis({ version }), (url, init) => {
            if (!url.endsWith('/aufteilung')) return undefined;
            versuche++;
            if (versuche > 1) return json(zeugnis({ version: 5 }));
            version = 4;
            expect(init?.method).toBe('PUT');
            return json({ message: 'Das Zeugnis wurde inzwischen geändert.' }, 409);
        });
        zeige();
        fireEvent.click(await screen.findByRole('button', { name: 'Aufteilung bearbeiten' }));
        const dialog = await screen.findByRole('dialog', { name: 'Aufteilung bearbeiten' });
        fireEvent.change(within(dialog).getByRole('textbox', { name: 'Bezeichnung von Teil 1' }), { target: { value: 'Mein Flachstahl' } });
        fireEvent.click(within(dialog).getByRole('button', { name: 'Seite 4 anklicken' }));
        expect(within(dialog).getByRole('textbox', { name: 'Seiten von Teil 1' })).toHaveValue('1,4');
        expect(within(dialog).getByRole('button', { name: 'Teil 2 löschen' })).toBeDisabled();
        fireEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));

        expect(await within(dialog).findByText('Das Zeugnis wurde inzwischen geändert.')).toBeInTheDocument();
        expect(within(dialog).getByRole('textbox', { name: 'Bezeichnung von Teil 1' })).toHaveValue('Mein Flachstahl');
        fireEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Aufteilung bearbeiten' })).toBeNull());
        expect(koerper(mock, 'PUT').map(([, body]) => [body.version, body.teile[0].bezeichnung, body.teile[0].seiten])).toEqual([[3, 'Mein Flachstahl', '1,4'], [4, 'Mein Flachstahl', '1,4']]);
    });

    it('gibt Klicks auf Seiten dem Teil, in den gerade eine Zeile verschoben wurde', async () => {
        stubbe(zeugnis({ offeneSeiten: [4] }));
        zeige();
        fireEvent.click(await screen.findByRole('button', { name: 'Aufteilung bearbeiten' }));
        const dialog = await screen.findByRole('dialog', { name: 'Aufteilung bearbeiten' });
        const feld = within(dialog).getByRole('combobox', { name: 'Teil für „Flachstahl 50x5“' });
        act(() => feld.focus());
        fireEvent.click(feld);
        fireEvent.click(await screen.findByRole('option', { name: 'Teil 2' }));
        fireEvent.click(within(dialog).getByRole('button', { name: 'Seite 4 anklicken' }));
        expect(within(dialog).getByRole('textbox', { name: 'Seiten von Teil 1' })).toHaveValue('1');
        expect(within(dialog).getByRole('textbox', { name: 'Seiten von Teil 2' })).toHaveValue('2-4');
    });

    it.each([
        [{ message: 'Das Zeugnis wird gerade gelesen. Versuch es gleich noch einmal.' }, 'Das Zeugnis wird gerade gelesen. Versuch es gleich noch einmal.'],
        [{}, /^Das Zeugnis wurde inzwischen geändert\. Deine Eingaben stehen noch da\./],
    ])('zeigt bei 409 den Satz des Servers, sonst den eigenen (%j)', async (antwort, text) => {
        stubbe(zeugnis(), url => (url.endsWith('/aufteilung') ? json(antwort, 409) : undefined));
        zeige();
        fireEvent.click(await screen.findByRole('button', { name: 'Aufteilung bearbeiten' }));
        const dialog = await screen.findByRole('dialog', { name: 'Aufteilung bearbeiten' });
        fireEvent.change(within(dialog).getByRole('textbox', { name: 'Bezeichnung von Teil 1' }), { target: { value: 'Mein Flachstahl' } });
        fireEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        expect(await within(dialog).findByText(text)).toBeInTheDocument();
        expect(within(dialog).getByRole('textbox', { name: 'Bezeichnung von Teil 1' })).toHaveValue('Mein Flachstahl');
    });

    it('zeigt den Satz des Servers auch, wenn das Neuladen danach scheitert', async () => {
        let gespeichert = false;
        stubbe(zeugnis(), url => {
            if (url.endsWith('/aufteilung')) { gespeichert = true; return json({ message: 'Das Zeugnis wird gerade gelesen.' }, 409); }
            return gespeichert ? json({}, 500) : undefined;
        });
        zeige();
        fireEvent.click(await screen.findByRole('button', { name: 'Aufteilung bearbeiten' }));
        const dialog = await screen.findByRole('dialog', { name: 'Aufteilung bearbeiten' });
        fireEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        expect(await within(dialog).findByText('Das Zeugnis wird gerade gelesen.')).toBeInTheDocument();
    });

    describe('Aufteilung schließen', () => {
        const oeffne = async () => {
            const mock = stubbe(zeugnis());
            zeige();
            fireEvent.click(await screen.findByRole('button', { name: 'Aufteilung bearbeiten' }));
            return { mock, dialog: await screen.findByRole('dialog', { name: 'Aufteilung bearbeiten' }) };
        };
        const wege: [string, (dialog: HTMLElement) => void][] = [
            ['Abbrechen', d => { fireEvent.click(within(d).getByRole('button', { name: 'Abbrechen' })); }],
            ['X', d => { fireEvent.click(within(d).getByRole('button', { name: 'Fenster schließen' })); }],
            ['Escape', d => { fireEvent.keyDown(d, { key: 'Escape' }); }],
        ];

        it.each(wege)('fragt bei geändertem Entwurf nach: %s', async (_weg, schliesse) => {
            const { dialog } = await oeffne();
            const feld = within(dialog).getByRole('textbox', { name: 'Bezeichnung von Teil 1' });
            fireEvent.change(feld, { target: { value: 'Mein Flachstahl' } });
            schliesse(dialog);
            let frage = await screen.findByRole('dialog', { name: 'Änderungen verwerfen?' });
            fireEvent.click(within(frage).getByRole('button', { name: 'Weiter bearbeiten' }));
            await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Änderungen verwerfen?' })).toBeNull());
            expect(feld).toHaveValue('Mein Flachstahl');
            schliesse(dialog);
            frage = await screen.findByRole('dialog', { name: 'Änderungen verwerfen?' });
            fireEvent.click(within(frage).getByRole('button', { name: 'Verwerfen' }));
            await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Aufteilung bearbeiten' })).toBeNull());
        });

        it.each(wege)('schließt ohne Änderung sofort: %s', async (_weg, schliesse) => {
            const { dialog } = await oeffne();
            schliesse(dialog);
            await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Aufteilung bearbeiten' })).toBeNull());
            expect(screen.queryByRole('dialog', { name: 'Änderungen verwerfen?' })).toBeNull();
        });
    });
});
