import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../../components/ui/confirm-dialog';
import { ToastProvider } from '../../components/ui/toast';
import { teil, zeile, zeugnis } from './zeugnisTestdaten';
import type { Zeugnis } from './zeugnisTypen';
import { ZeugnisAnsicht } from './ZeugnisAnsicht';

/** Zeugnis nicht gelesen: Hinweis mit nächstem Schritt und Material von Hand. Nur Dummy-Daten. */

vi.mock('../../components/DocumentPreviewModal', () => ({ default: () => null }));
vi.mock('../../components/ui/PdfCanvasViewer', () => ({ PdfCanvasViewer: ({ url }: { url: string }) => <div data-testid="pdf">{url}</div> }));
vi.mock('./SeitenWahl', () => ({ SeitenWahl: () => null }));

const json = (body: unknown, status = 200) => new Response(status === 204 ? null : JSON.stringify(body), { status });

/** `staende`: Antworten auf das Laden der Reihe nach, die letzte bleibt. */
function zeige(staende: Zeugnis[], schreibe: () => Response = () => json(zeile(), 201), gesperrt = false) {
    let nr = 0;
    const mock = vi.fn(async (_url: string, init?: RequestInit) => (init?.method ? schreibe() : json(staende[Math.min(nr++, staende.length - 1)])));
    vi.stubGlobal('fetch', mock);
    render(<ToastProvider><ConfirmProvider><ZeugnisAnsicht dokumentId={42} gesperrt={gesperrt} /></ConfirmProvider></ToastProvider>);
    return () => mock.mock.calls.filter(([, init]) => init?.method).map(([url, init]) => [init!.method, url, init!.body ? JSON.parse(init!.body as string) : null]);
}
const nichtGelesen = (extra: Partial<Zeugnis> = {}) => zeugnis({ stand: 'NICHT_GELESEN', teile: [teil({ seiten: null, zeilen: [] })], ...extra });
const vonHand = () => zeugnis({ teile: [teil({ zeilen: [zeile({ vonHand: true })] })] });
const tippe = (dialog: HTMLElement, feld: string, wert: string) => fireEvent.change(within(dialog).getByRole('textbox', { name: feld }), { target: { value: wert } });

afterEach(() => { vi.unstubAllGlobals(); });

describe('Zeugnis nicht gelesen', () => {
    it.each([
        ['alles möglich', nichtGelesen(), 'Du kannst es von Hand aufteilen und das Material eintragen.', ['Aufteilung bearbeiten', 'Material hinzufügen']],
        ['nicht aufteilbar', nichtGelesen({ aufteilbar: false }), 'Du kannst das Material von Hand eintragen.', ['Material hinzufügen']],
        ['kein Recht', nichtGelesen({ darfBearbeiten: false }), 'Es bleibt als ganze Datei erhalten.', []],
    ])('nennt nur, was geht: %s', async (_fall, stand, satz, knoepfe) => {
        zeige([stand]);
        const hinweis = await screen.findByRole('note');
        expect(hinweis).toHaveTextContent('Das Zeugnis konnte nicht gelesen werden.');
        expect(hinweis).toHaveTextContent(satz);
        expect(within(hinweis).queryAllByRole('button').map(b => b.textContent)).toEqual(knoepfe);
        for (const name of ['Aufteilung bearbeiten', 'Material hinzufügen']) expect(screen.queryAllByRole('button', { name })).toHaveLength(knoepfe.includes(name) ? 1 : 0);
    });
});

describe('Material von Hand', () => {
    it('fügt Material hinzu und lädt danach samt Zuordnung und version neu', async () => {
        const schreibzugriffe = zeige([nichtGelesen(), vonHand()]);
        fireEvent.click(await screen.findByRole('button', { name: 'Material hinzufügen' }));
        const dialog = await screen.findByRole('dialog', { name: 'Material hinzufügen' });
        expect(within(dialog).getAllByRole('textbox').map(f => f.getAttribute('aria-label') ?? (f as HTMLInputElement).labels?.[0]?.textContent))
            .toEqual(['Bezeichnung', 'Werkstoff', 'Abmessung', 'Charge', 'Artikelnummer', 'Menge', 'Einheit']);
        // Das Zeugnis steht daneben, damit man die Werte abschreiben kann.
        expect(within(dialog).getByTestId('pdf')).toHaveTextContent('/api/werkstoffzeugnisse/teile/1/pdf');
        const speichern = within(dialog).getByRole('button', { name: 'Speichern' });
        expect(speichern).toBeDisabled();
        tippe(dialog, 'Bezeichnung', 'Flachstahl');
        tippe(dialog, 'Menge', '2,5');
        tippe(dialog, 'Einheit', 'm');
        fireEvent.click(speichern);
        expect(await screen.findByText('Material „Flachstahl“ gespeichert.')).toBeInTheDocument();
        expect(await screen.findByRole('group', { name: 'Flachstahl 50x5' })).toBeInTheDocument();
        expect(screen.queryByRole('dialog', { name: 'Material hinzufügen' })).toBeNull();
        expect(schreibzugriffe()).toEqual([['POST', '/api/werkstoffzeugnisse/teile/1/zeilen', {
            bezeichnung: 'Flachstahl', werkstoff: null, abmessung: null, charge: null, artikelnummer: null, menge: 2.5, einheit: 'm',
        }]]);
    });

    it('zeigt den Fehler des Servers im Fenster, die Eingaben bleiben; Schließen fragt nach', async () => {
        zeige([zeugnis()], () => json({ message: 'Mehr als 300 Zeilen gehen nicht.' }, 422));
        fireEvent.click((await screen.findAllByRole('button', { name: 'Material hinzufügen' }))[1]);
        const dialog = await screen.findByRole('dialog', { name: 'Material hinzufügen' });
        tippe(dialog, 'Bezeichnung', 'Rohr');
        fireEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        expect(await within(dialog).findByRole('alert')).toHaveTextContent('Mehr als 300 Zeilen gehen nicht.');
        expect(within(dialog).getByRole('textbox', { name: 'Bezeichnung' })).toHaveValue('Rohr');
        fireEvent.keyDown(dialog, { key: 'Escape' });
        const frage = await screen.findByRole('dialog', { name: 'Änderungen verwerfen?' });
        fireEvent.click(within(frage).getByRole('button', { name: 'Verwerfen' }));
        await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Material hinzufügen' })).toBeNull());
    });

    it('bearbeitet und löscht nur, was von Hand eingetragen ist', async () => {
        const schreibzugriffe = zeige([zeugnis({ teile: [teil({ zeilen: [zeile({ vonHand: true }), zeile({ id: 102, bezeichnung: 'Rundstahl 20' })] })] })], () => json(null, 204));
        const eigene = await screen.findByRole('group', { name: 'Flachstahl 50x5' });
        expect(within(screen.getByRole('group', { name: 'Rundstahl 20' })).queryByRole('button', { name: /bearbeiten|löschen/i })).toBeNull();
        fireEvent.click(within(eigene).getByRole('button', { name: 'Material „Flachstahl 50x5“ löschen' }));
        const frage = await screen.findByRole('dialog', { name: 'Material löschen?' });
        expect(schreibzugriffe()).toEqual([]);
        fireEvent.click(within(frage).getByRole('button', { name: 'Löschen' }));
        await waitFor(() => expect(schreibzugriffe()).toEqual([['DELETE', '/api/werkstoffzeugnisse/zeilen/101', null]]));
        expect(await screen.findByText('Material „Flachstahl 50x5“ gelöscht.')).toBeInTheDocument();
    });

    it('ändert eine eigene Zeile per PUT', async () => {
        const schreibzugriffe = zeige([vonHand()], () => json(zeile({ vonHand: true })));
        fireEvent.click(await screen.findByRole('button', { name: 'Material „Flachstahl 50x5“ bearbeiten' }));
        const dialog = await screen.findByRole('dialog', { name: 'Material bearbeiten' });
        tippe(dialog, 'Charge', '998877');
        fireEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(schreibzugriffe()).toHaveLength(1));
        expect(schreibzugriffe()[0]).toMatchObject(['PUT', '/api/werkstoffzeugnisse/zeilen/101', { charge: '998877', menge: 12 }]);
    });

    it.each([['kein Recht', zeugnis({ darfBearbeiten: false }), false], ['fremde Sperre', vonHand(), true], ['wird gelesen', { ...vonHand(), stand: 'WIRD_GELESEN' as const }, false]])(
        'bietet nichts an: %s', async (_fall, stand, gesperrt) => {
            zeige([stand], undefined, gesperrt);
            await screen.findAllByRole('article');
            expect(screen.queryByRole('button', { name: 'Material hinzufügen' })).toBeNull();
            expect(screen.queryByRole('button', { name: /^Material .* löschen$/ })).toBeNull();
        });

    it('zeigt statt eines Platzhalters, dass noch Material fehlt; zuordnen geht trotzdem', async () => {
        const schreibzugriffe = zeige([zeugnis({ teile: [teil({ zeilen: [zeile({ bezeichnung: 'Ohne Namen', platzhalter: true })] })] })]);
        const karte = await screen.findByRole('article');
        expect(within(karte).getByText('Noch kein Material eingetragen.')).toBeInTheDocument();
        expect(within(karte).queryByText('Ohne Namen')).toBeNull();
        expect(within(karte).queryByText('Noch keine passende Position gefunden')).toBeNull();
        expect(within(karte).getByRole('button', { name: 'Position auswählen' })).toBeEnabled();
        fireEvent.click(within(karte).getByRole('button', { name: 'Material hinzufügen' }));
        expect(await screen.findByRole('dialog', { name: 'Material hinzufügen' })).toBeInTheDocument();
        expect(schreibzugriffe()).toEqual([]);
    });
});
