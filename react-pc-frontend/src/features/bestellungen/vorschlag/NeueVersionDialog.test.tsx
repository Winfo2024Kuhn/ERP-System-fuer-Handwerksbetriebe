import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../../components/ui/toast';
import { beleg } from '../ketteBeispiele.testdaten';
import type { SpeicherErgebnis } from '../useKartenSperre';
import { NeueVersionDialog } from './NeueVersionDialog';
import { AB_ALT, AB_NEU, mitFassung } from './vorschlaege.testdaten';

vi.mock('../../../components/ui/PdfCanvasViewer', () => ({
    PdfCanvasViewer: ({ url }: { url: string }) => <div data-testid="pdf">{url}</div>,
}));

const PFAD = '/api/bestellungen-uebersicht/fassung-kandidaten/';
const kandidat = (id: number, nummer: string, unterschiede: string[] = []) => ({ dokument: beleg(id, 'AUFTRAGSBESTAETIGUNG', nummer, '2026-09-01', { betragBrutto: 100 + id }), unterschiede });
let antwort: (url: URL) => unknown;

beforeEach(() => {
    antwort = () => ({ eintraege: [{ dokument: AB_ALT, unterschiede: ['gleiche Artikel', '2 % günstiger'] }, kandidat(7, '1100', ['2 Artikel neu'])], gesamt: 2 });
    vi.stubGlobal('fetch', vi.fn(async (url: string) => new Response(JSON.stringify(antwort(new URL(url, 'http://localhost'))))));
});
afterEach(() => vi.unstubAllGlobals());

const adressen = () => vi.mocked(fetch).mock.calls.map(c => String(c[0]));
const zeige = (kette = mitFassung, speichern = vi.fn(async (): Promise<SpeicherErgebnis> => 'ok')) => {
    const onClose = vi.fn();
    render(<ToastProvider><NeueVersionDialog kette={kette} speichern={speichern} onClose={onClose} /></ToastProvider>);
    return { speichern, onClose };
};
const sichern = () => screen.getByRole('button', { name: 'Speichern' });
const links = () => screen.getByRole('region', { name: 'Neue AB' });
const rechts = () => screen.getByRole('region', { name: 'Alte AB' });
const JUENGERE = beleg(4, 'AUFTRAGSBESTAETIGUNG', '1300', '2026-09-20');

describe('NeueVersionDialog', () => {
    it('zeigt links die neue AB und rechts sofort die angeklickte alte', async () => {
        zeige();
        expect(within(links()).getByTestId('pdf')).toHaveTextContent('/pdf/2');
        expect(links()).toHaveTextContent('AB 1201');
        expect(links()).toHaveTextContent('08.09.2026 · 1.166,20 €');
        expect(within(links()).queryByRole('tab')).toBeNull();
        expect(within(rechts()).queryByTestId('pdf')).toBeNull();
        expect(rechts()).toHaveTextContent('Klick in der Mitte eine AB an, dann steht sie hier.');

        // Die ganze Zeile ist anklickbar, auch der Betrag
        await userEvent.click(await screen.findByText('1.190,00 €'));
        expect(within(rechts()).getByTestId('pdf')).toHaveTextContent('/pdf/1');
        expect(rechts()).toHaveTextContent('AB 1184');
        await userEvent.click(screen.getByRole('radio', { name: /1100/ }));
        expect(within(rechts()).getByTestId('pdf')).toHaveTextContent('/pdf/7');
        expect(within(links()).getByTestId('pdf')).toHaveTextContent('/pdf/2');
        expect(screen.queryByRole('button', { name: /öffnen/ })).toBeNull();
    });

    it('ohne PDF sagt die Spalte es', async () => {
        antwort = () => ({ eintraege: [{ dokument: { ...AB_ALT, pdfUrl: null }, unterschiede: [] }], gesamt: 1 });
        zeige({ ...mitFassung, dokumente: [{ ...AB_NEU, pdfUrl: null }] });
        expect(links()).toHaveTextContent('Zu diesem Dokument gibt es keine Vorschau.');
        await userEvent.click(await screen.findByRole('radio', { name: /1184/ }));
        expect(rechts()).toHaveTextContent('Zu diesem Dokument gibt es keine Vorschau.');
        expect(sichern()).toBeEnabled();
    });

    it('listet die ABs mit Unterschieden, sagt was gespeichert wird, speichert und schließt', async () => {
        const { speichern, onClose } = zeige();
        expect(screen.getByRole('dialog', { name: 'Neue Version festlegen' })).toHaveTextContent('Welche AB ist überholt?');
        expect(screen.getByText('Noch keine alte AB gewählt.')).toBeInTheDocument();
        expect(screen.getByTitle('Wähl zuerst die alte AB.')).toContainElement(sichern());
        const erste = await screen.findByRole('radio', { name: /1184/ });
        expect(adressen()[0]).toBe(`${PFAD}2?seite=0&groesse=20`);
        expect(erste).not.toBeChecked();
        expect(within(erste.closest('li')!).getByText('In AB 1201: gleiche Artikel, 2 % günstiger')).toBeInTheDocument();
        expect(sichern()).toBeDisabled();

        await userEvent.click(erste);
        expect(screen.getByText('AB 1201 ersetzt AB 1184')).toBeInTheDocument();
        expect(screen.queryByTitle('Wähl zuerst die alte AB.')).toBeNull();
        await userEvent.click(sichern());
        expect(speichern).toHaveBeenCalledWith(AB_NEU, AB_ALT);
        await waitFor(() => expect(onClose).toHaveBeenCalled());
    });

    it('nennt immer die AB, für die gesucht wird: ein älterer Kandidat ohne Unterschiede behauptet nichts', async () => {
        antwort = () => ({ eintraege: [{ dokument: AB_ALT, unterschiede: ['2 % günstiger'] }, kandidat(7, '1100')], gesamt: 2 });
        zeige();
        const zeile = (await screen.findByRole('radio', { name: /1184/ })).closest('li')!;
        expect(zeile).toHaveTextContent('In AB 1201: 2 % günstiger');
        expect(screen.getByRole('radio', { name: /1100/ }).closest('li')).not.toHaveTextContent('In AB');
    });

    it('scheitert das Speichern, bleibt der Dialog mit der Auswahl offen', async () => {
        const { onClose } = zeige(mitFassung, vi.fn(async (): Promise<SpeicherErgebnis> => 'fehler'));
        await userEvent.click(await screen.findByRole('radio', { name: /1184/ }));
        await userEvent.click(sichern());
        await waitFor(() => expect(sichern()).toBeEnabled());
        expect(screen.getByRole('radio', { name: /1184/ })).toBeChecked();
        expect(onClose).not.toHaveBeenCalled();
        expect(adressen()).toHaveLength(1);
    });

    it('ist die alte AB inzwischen ersetzt, lädt die Liste neu und die Auswahl ist leer; die Suche bleibt', async () => {
        const { onClose } = zeige(mitFassung, vi.fn(async (): Promise<SpeicherErgebnis> => 'ueberholt'));
        await userEvent.type(screen.getByRole('searchbox'), '11');
        await waitFor(() => expect(adressen()).toHaveLength(2));
        await userEvent.click(await screen.findByRole('radio', { name: /1184/ }));
        antwort = () => ({ eintraege: [kandidat(7, '1100')], gesamt: 1 });
        await userEvent.click(sichern());
        await waitFor(() => expect(screen.queryByRole('radio', { name: /1184/ })).toBeNull());
        expect(await screen.findByRole('radio', { name: /1100/ })).toBeEnabled();
        expect(adressen()).toEqual([`${PFAD}2?seite=0&groesse=20`, `${PFAD}2?suche=11&seite=0&groesse=20`, `${PFAD}2?suche=11&seite=0&groesse=20`]);
        expect(within(rechts()).queryByTestId('pdf')).toBeNull();
        expect(sichern()).toBeDisabled();
        expect(onClose).not.toHaveBeenCalled();
    });

    it('eine verspätete Suche leert die Auswahl nicht, solange gespeichert wird', async () => {
        let fertig: (ergebnis: SpeicherErgebnis) => void = () => {};
        zeige(mitFassung, vi.fn(() => new Promise<SpeicherErgebnis>(r => { fertig = r; })));
        await userEvent.click(await screen.findByRole('radio', { name: /1184/ }));
        // Ohne Pause dazwischen, sonst käme die Suche auf einem langsamen Rechner vor dem Klick an
        fireEvent.change(screen.getByRole('searchbox'), { target: { value: '1' } });
        fireEvent.click(sichern());
        // Die Suche geht erst jetzt raus, das Speichern läuft noch
        await waitFor(() => expect(adressen()).toHaveLength(2));
        expect(screen.getByText('AB 1201 ersetzt AB 1184')).toBeInTheDocument();
        fertig('fehler');
        await waitFor(() => expect(sichern()).toBeEnabled());
        expect(within(rechts()).getByTestId('pdf')).toHaveTextContent('/pdf/1');
    });

    it.each([
        ['Abbrechen', () => userEvent.click(screen.getByRole('button', { name: 'Abbrechen' }))],
        ['X', () => userEvent.click(screen.getByRole('button', { name: 'Fenster schließen' }))],
        ['Escape', () => userEvent.keyboard('{Escape}')],
    ])('%s schließt nicht, solange gespeichert wird; Auswahl, Suche und Blättern sind gesperrt', async (_, schliesse) => {
        antwort = () => ({ eintraege: [{ dokument: AB_ALT, unterschiede: [] }], gesamt: 2 });
        let fertig: (ergebnis: SpeicherErgebnis) => void = () => {};
        const { onClose } = zeige({ ...mitFassung, dokumente: [AB_NEU, JUENGERE] }, vi.fn(() => new Promise<SpeicherErgebnis>(r => { fertig = r; })));
        await userEvent.click(await screen.findByRole('radio', { name: /1184/ }));
        await userEvent.click(sichern());
        await schliesse();
        expect(onClose).not.toHaveBeenCalled();
        const bedienbar = [...screen.getAllByRole('radio'), ...screen.getAllByRole('tab'), screen.getByRole('searchbox'), screen.getByRole('button', { name: 'Mehr laden' }), screen.getByRole('button', { name: 'Abbrechen' })];
        bedienbar.forEach(element => expect(element).toBeDisabled());

        // Nicht geklappt: wieder bedienbar, und jetzt geht der Dialog zu
        fertig('fehler');
        await waitFor(() => bedienbar.forEach(element => expect(element).toBeEnabled()));
        await schliesse();
        expect(onClose).toHaveBeenCalledOnce();
    });

    it('sucht entprellt beim Server und lädt weitere Seiten', async () => {
        antwort = url => (url.searchParams.get('suche') ? { eintraege: [], gesamt: 0 }
            : url.searchParams.get('seite') === '0' ? { eintraege: [kandidat(7, '1100')], gesamt: 2 } : { eintraege: [kandidat(8, '1090')], gesamt: 2 });
        zeige();
        await userEvent.click(await screen.findByRole('button', { name: 'Mehr laden' }));
        expect(await screen.findByRole('radio', { name: /1090/ })).toBeInTheDocument();
        await userEvent.type(screen.getByRole('searchbox', { name: 'Auftragsbestätigung suchen' }), 'A&B 1');
        expect(await screen.findByText('Keine Auftragsbestätigung mit „A&B 1“ gefunden.')).toBeInTheDocument();
        expect(adressen().at(-1)).toBe(`${PFAD}2?suche=A%26B+1&seite=0&groesse=20`);
        expect(adressen()).toHaveLength(3);
    });

    it('mehrere geltende ABs: die jüngste ist vorgewählt, ein Reiterwechsel lädt neu und verwirft die Auswahl', async () => {
        const { speichern } = zeige({ ...mitFassung, dokumente: [AB_NEU, JUENGERE] });
        expect(screen.getByRole('tab', { name: 'AB 1300' })).toHaveAttribute('aria-selected', 'true');
        expect(within(links()).getByTestId('pdf')).toHaveTextContent('/pdf/4');
        await userEvent.click(await screen.findByRole('radio', { name: /1184/ }));
        expect(adressen()[0]).toContain(`${PFAD}4?`);
        expect(screen.getByText('AB 1300 ersetzt AB 1184')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('tab', { name: 'AB 1201' }));
        expect(within(links()).getByTestId('pdf')).toHaveTextContent('/pdf/2');
        await waitFor(() => expect(adressen().at(-1)).toContain(`${PFAD}2?`));
        expect(sichern()).toBeDisabled();
        expect(within(rechts()).queryByTestId('pdf')).toBeNull();
        await userEvent.click(await screen.findByRole('radio', { name: /1184/ }));
        await userEvent.click(sichern());
        expect(speichern).toHaveBeenCalledWith(AB_NEU, AB_ALT);
    });

    it('leer und Fehler sehen verschieden aus', async () => {
        antwort = () => ({ eintraege: [], gesamt: 0 });
        zeige();
        expect(await screen.findByText('Von diesem Lieferanten gibt es keine andere Auftragsbestätigung.')).toBeInTheDocument();
    });

    it('Ladefehler lässt sich wiederholen', async () => {
        vi.mocked(fetch).mockResolvedValueOnce(new Response(JSON.stringify({ message: 'Server macht Pause.' }), { status: 500 }));
        zeige();
        await userEvent.click(await screen.findByRole('button', { name: 'Neu laden' }));
        expect(await screen.findByRole('radio', { name: /1184/ })).toBeInTheDocument();
    });
});
