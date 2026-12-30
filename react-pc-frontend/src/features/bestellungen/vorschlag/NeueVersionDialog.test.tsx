import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../../components/ui/toast';
import { beleg } from '../ketteBeispiele.testdaten';
import { NeueVersionDialog } from './NeueVersionDialog';
import { AB_ALT, AB_NEU, mitFassung } from './vorschlaege.testdaten';

const PFAD = '/api/bestellungen-uebersicht/fassung-kandidaten/';
const kandidat = (id: number, nummer: string, unterschiede: string[] = []) => ({ dokument: beleg(id, 'AUFTRAGSBESTAETIGUNG', nummer, '2026-09-01', { betragBrutto: 100 + id }), unterschiede });
let antwort: (url: URL) => unknown;

beforeEach(() => {
    antwort = () => ({ eintraege: [{ dokument: AB_ALT, unterschiede: ['gleiche Artikel', '2 % günstiger'] }, kandidat(7, '1100', ['2 Artikel neu'])], gesamt: 2 });
    vi.stubGlobal('fetch', vi.fn(async (url: string) => new Response(JSON.stringify(antwort(new URL(url, 'http://localhost'))))));
});
afterEach(() => vi.unstubAllGlobals());

const adressen = () => vi.mocked(fetch).mock.calls.map(c => String(c[0]));
const zeige = (kette = mitFassung, speichern = vi.fn(async () => true)) => {
    const onClose = vi.fn();
    render(<ToastProvider><NeueVersionDialog kette={kette} speichern={speichern} onClose={onClose} /></ToastProvider>);
    return { speichern, onClose };
};
const sichern = () => screen.getByRole('button', { name: 'Speichern' });

describe('NeueVersionDialog', () => {
    it('listet die ABs mit Unterschieden, speichert die gewählte und schließt', async () => {
        const { speichern, onClose } = zeige();
        expect(screen.getByRole('dialog', { name: 'Neue Version festlegen' })).toHaveTextContent('Welche AB ist durch AB 1201 überholt?');
        const erste = await screen.findByRole('radio', { name: /1184/ });
        expect(adressen()[0]).toBe(`${PFAD}2?seite=0&groesse=20`);
        expect(erste).not.toBeChecked();
        expect(within(erste.closest('li')!).getByText('In AB 1201: gleiche Artikel, 2 % günstiger')).toBeInTheDocument();
        expect(sichern()).toBeDisabled();

        await userEvent.click(erste);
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
        const { onClose } = zeige(mitFassung, vi.fn(async () => false));
        await userEvent.click(await screen.findByRole('radio', { name: /1184/ }));
        await userEvent.click(sichern());
        await waitFor(() => expect(sichern()).toBeEnabled());
        expect(screen.getByRole('radio', { name: /1184/ })).toBeChecked();
        expect(onClose).not.toHaveBeenCalled();
    });

    it.each([
        ['Abbrechen', () => userEvent.click(screen.getByRole('button', { name: 'Abbrechen' }))],
        ['X', () => userEvent.click(screen.getByRole('button', { name: 'Fenster schließen' }))],
        ['Escape', () => userEvent.keyboard('{Escape}')],
    ])('%s schließt nicht, solange gespeichert wird; Auswahl, Suche und Blättern sind gesperrt', async (_, schliesse) => {
        antwort = () => ({ eintraege: [{ dokument: AB_ALT, unterschiede: [] }], gesamt: 2 });
        let fertig: (geklappt: boolean) => void = () => {};
        const { onClose } = zeige({ ...mitFassung, dokumente: [AB_NEU, beleg(4, 'AUFTRAGSBESTAETIGUNG', '1300', '2026-09-20')] }, vi.fn(() => new Promise<boolean>(r => { fertig = r; })));
        await userEvent.click(screen.getByRole('radio', { name: /1201/ }));
        await userEvent.click(await screen.findByRole('radio', { name: /1184/ }));
        await userEvent.click(sichern());
        await schliesse();
        expect(onClose).not.toHaveBeenCalled();
        const bedienbar = [...screen.getAllByRole('radio'), screen.getByRole('searchbox'), screen.getByRole('button', { name: 'Mehr laden' }), screen.getByRole('button', { name: 'Abbrechen' })];
        bedienbar.forEach(element => expect(element).toBeDisabled());

        // Nicht geklappt: wieder bedienbar, und jetzt geht der Dialog zu
        fertig(false);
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

    it('mehrere geltende ABs: erst wählen, welche die neue ist; ein Wechsel lädt neu und verwirft die Auswahl', async () => {
        const andere = beleg(4, 'AUFTRAGSBESTAETIGUNG', '1300', '2026-09-20');
        zeige({ ...mitFassung, dokumente: [AB_NEU, andere] });
        expect(screen.getByText('Welche AB ist die neue?')).toBeInTheDocument();
        expect(fetch).not.toHaveBeenCalled();
        await userEvent.click(screen.getByRole('radio', { name: /1201/ }));
        await userEvent.click(await screen.findByRole('radio', { name: /1184/ }));
        expect(sichern()).toBeEnabled();
        await userEvent.click(screen.getByRole('radio', { name: /1300/ }));
        await waitFor(() => expect(adressen().at(-1)).toContain(`${PFAD}4?`));
        expect(sichern()).toBeDisabled();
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
