import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import type { ReactNode } from 'react';
import OffenePostenEditor from './OffenePostenEditor';
import { ConfirmProvider } from '../components/ui/confirm-dialog';
import { ToastProvider } from '../components/ui/toast';
import { druckePdfUndWarte } from '../lib/pdfDrucken';
import type { OffenerPosten } from '../types';

/**
 * Mahnung ohne E-Mail-Adresse: Das Programm legt sie nur an, gedruckt und
 * verschickt wird von Hand. Nur Dummy-Daten (DSGVO).
 */
vi.mock('../components/layout/PageLayout', () => ({ PageLayout: ({ children }: { children: ReactNode }) => <div>{children}</div> }));
vi.mock('../lib/pdfDrucken', async (original) => ({ ...await original<typeof import('../lib/pdfDrucken')>(), druckePdfUndWarte: vi.fn() }));

const rechnung: OffenerPosten = {
    id: 7, rechnungsnummer: 'RE-2026-001', rechnungsdatum: '2026-11-01', rechnungsbetrag: 1190,
    bezahlt: false, mahnung: false, projektKunde: 'Max Mustermann',
};
const erinnerung: OffenerPosten = {
    id: 70, rechnungsnummer: 'RE-2026-001-Z', rechnungsdatum: '2026-12-01', faelligkeitsdatum: '2026-12-08', rechnungsbetrag: 1190,
    bezahlt: false, mahnung: true, mahnstufe: 'ZAHLUNGSERINNERUNG', referenzDokumentId: 7, perPost: true, gedrucktAm: null,
};
/** Ungedruckter Brief, den jemand von Hand gemailt hat: Die Frist läuft ab der Mail. */
const gemailt: OffenerPosten = { ...erinnerung, emailVersandDatum: '2026-12-03', faelligkeitsdatum: '2026-12-10' };
const PDF_URL = '/api/dokumente/RE-2026-001-Z.pdf';

type Fehler = { status: number; message: string };

function stubServer(start: OffenerPosten = erinnerung, fehler: { vorbereiten?: Fehler; gedruckt?: Fehler } = {}) {
    let mahnung = start;
    const antwort = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status });
    const daten = () => ({ id: 70, url: PDF_URL, rechnungsdatum: '2026-12-28', faelligkeitsdatum: mahnung.gedrucktAm ? '2027-01-04' : null, gedrucktAm: mahnung.gedrucktAm ?? null });
    const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
        if (init?.method === 'POST' && url.endsWith('/70/druck-vorbereiten')) {
            if (fehler.vorbereiten) return antwort({ message: fehler.vorbereiten.message }, fehler.vorbereiten.status);
            if (!mahnung.gedrucktAm) mahnung = { ...mahnung, rechnungsdatum: '2026-12-28', faelligkeitsdatum: mahnung.emailVersandDatum ? mahnung.faelligkeitsdatum : null };
            return antwort(daten());
        }
        if (init?.method === 'POST' && url.endsWith('/70/gedruckt')) {
            if (fehler.gedruckt) return antwort({ message: fehler.gedruckt.message }, fehler.gedruckt.status);
            mahnung = { ...mahnung, gedrucktAm: '2026-12-28', faelligkeitsdatum: '2027-01-04' };
            return antwort(daten());
        }
        return antwort(url === '/api/projekte/offene-posten' ? [rechnung, mahnung] : []);
    });
    vi.stubGlobal('fetch', fetchMock);
    const posts = () => fetchMock.mock.calls.filter(([, init]) => init?.method === 'POST').map(([url]) => url);
    return { posts };
}

const zeige = () => render(
    <ToastProvider><ConfirmProvider><MemoryRouter><OffenePostenEditor /></MemoryRouter></ConfirmProvider></ToastProvider>,
);
const mahnZeile = async () => (await screen.findByText('RE-2026-001-Z')).closest('tr')!;
const druckKnopf = async () => within(await mahnZeile()).getByRole('button', { name: 'RE-2026-001-Z drucken' });
const FRAGE = { name: 'Wurde die Zahlungserinnerung gedruckt?' };

beforeEach(() => { vi.mocked(druckePdfUndWarte).mockReset().mockResolvedValue(undefined); });
afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

describe('Anzeige', () => {
    it('zeigt „Nicht versendet“ mit Hinweis und Drucken-Knopf, auch an der Rechnung erkennbar', async () => {
        stubServer();
        zeige();
        const zeile = await mahnZeile();
        expect(within(zeile).getByText('Nicht versendet')).toBeInTheDocument();
        expect(within(zeile).getByText('Keine E-Mail-Adresse hinterlegt. Bitte drucken und per Post verschicken.')).toBeInTheDocument();
        expect(await druckKnopf()).toHaveTextContent('Drucken');
        const rechnungsZeile = screen.getByText('RE-2026-001').closest('tr')!;
        expect(within(rechnungsZeile).getByText('Noch nicht gedruckt')).toBeInTheDocument();
    });

    it.each([['einem alten Datum', '2026-12-08'], ['null', null]])('zeigt ungedruckt bei %s vom Server „ab Druck“ ohne Tage', async (_was, faelligkeitsdatum) => {
        stubServer({ ...erinnerung, faelligkeitsdatum });
        zeige();
        const zellen = within(await mahnZeile()).getAllByRole('cell');
        expect(zellen[4]).toHaveTextContent(/^ab Druck$/);
        expect(zellen[5]).toHaveTextContent(/^–$/);
        expect(zellen[5]).not.toHaveAttribute('title');
    });

    it('kennzeichnet das PDF vor dem Druck als Vorschau, danach nicht mehr', async () => {
        stubServer({ ...erinnerung, url: PDF_URL });
        zeige();
        expect(within(await mahnZeile()).getByRole('button', { name: 'Vorschau öffnen. Datum und Frist setzt erst „Drucken“.' })).toBeInTheDocument();
        cleanup();
        stubServer({ ...erinnerung, url: PDF_URL, gedrucktAm: '2026-12-05' });
        zeige();
        expect(within(await mahnZeile()).getByRole('button', { name: 'Mahnung öffnen' })).toBeInTheDocument();
    });

    it('erklärt den Druck einmal über der Tabelle', async () => {
        stubServer();
        zeige();
        expect(await screen.findByText('1 Mahnung zum Drucken')).toBeInTheDocument();
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Nicht versendet' }));
        const info = screen.getByRole('dialog', { name: 'Nicht versendet' });
        expect(info).toHaveTextContent('Das Programm legt die Mahnung deshalb nur an und verschickt nichts.');
        expect(info).toHaveTextContent('Bis du ihn als gedruckt bestätigst, bekommt der Brief bei jedem Drucken das heutige Datum und die aktuelle Anschrift.');
        expect(info).toHaveTextContent('Die Zahlungsfrist beginnt erst mit dem Druck.');
    });

    it('zeigt nach dem Druck das Druckdatum und „Per Post“', async () => {
        stubServer({ ...erinnerung, gedrucktAm: '2026-12-05' });
        zeige();
        const zeile = await mahnZeile();
        expect(within(zeile).getByText('Gedruckt am 05.12.2026')).toBeInTheDocument();
        expect(within(zeile).getByText('Per Post')).toBeInTheDocument();
        expect(within(zeile).getAllByRole('cell')[4]).toHaveTextContent('8.12.2026');
        expect(within(zeile).getAllByRole('cell')[5]).toHaveTextContent(/\d/);
        expect(within(zeile).queryByText('Nicht versendet')).not.toBeInTheDocument();
        expect(screen.queryByText('Noch nicht gedruckt')).not.toBeInTheDocument();
        expect(screen.queryByText(/zum Drucken/)).not.toBeInTheDocument();
    });

    it('zeigt beim von Hand gemailten Brief Maildatum und Frist, ohne Druck-Hinweise', async () => {
        stubServer({ ...gemailt, url: PDF_URL });
        zeige();
        const zeile = await mahnZeile();
        const zellen = within(zeile).getAllByRole('cell');
        expect(zellen[3]).toHaveTextContent(/^3\.12\.2026$/);
        expect(zellen[4]).toHaveTextContent(/^10\.12\.2026$/);
        expect(zellen[5]).toHaveTextContent(/\d/);
        expect(within(zeile).getByRole('button', { name: 'Mahnung öffnen' })).toBeInTheDocument();
        expect(await druckKnopf()).toBeEnabled();
        expect(await druckKnopf()).not.toHaveAttribute('title');
        expect(screen.queryByText(/Keine E-Mail-Adresse hinterlegt/)).not.toBeInTheDocument();
        expect(screen.queryByText('Noch nicht gedruckt')).not.toBeInTheDocument();
        expect(screen.queryByText(/zum Drucken/)).not.toBeInTheDocument();
    });

    it('zeigt „Gedruckt am …“, wenn der Brief gemailt und gedruckt ist', async () => {
        stubServer({ ...gemailt, gedrucktAm: '2026-12-05' });
        zeige();
        expect(within(await mahnZeile()).getByText('Gedruckt am 05.12.2026')).toBeInTheDocument();
        expect(await druckKnopf()).toHaveAttribute('title', 'Noch einmal drucken, das Druckdatum bleibt');
    });

    it('lässt Mahnungen per E-Mail unverändert', async () => {
        stubServer({ ...erinnerung, perPost: false, emailVersandDatum: '2026-12-01' });
        zeige();
        const zeile = await mahnZeile();
        expect(within(zeile).queryByText('Nicht versendet')).not.toBeInTheDocument();
        expect(within(zeile).queryByText('Per Post')).not.toBeInTheDocument();
        expect(within(zeile).queryByRole('button', { name: /drucken/ })).not.toBeInTheDocument();
        expect(within(zeile).getAllByText('1.12.2026')).toHaveLength(2);
    });
});

describe('Drucken', () => {
    it('druckt das vorbereitete PDF und trägt nach der Rückfrage das Druckdatum ein', async () => {
        const { posts } = stubServer();
        let druckFertig = () => {};
        vi.mocked(druckePdfUndWarte).mockReturnValue(new Promise<void>(resolve => { druckFertig = resolve; }));
        zeige();
        await userEvent.click(await druckKnopf());

        await waitFor(() => expect(druckePdfUndWarte).toHaveBeenCalledWith(PDF_URL));
        expect(await druckKnopf()).toBeDisabled();
        // Solange der Druckdialog offen ist, kommt keine Rückfrage.
        expect(screen.queryByRole('dialog', FRAGE)).not.toBeInTheDocument();

        druckFertig();
        const frage = await screen.findByRole('dialog', FRAGE);
        expect(frage).toHaveTextContent('Ab heute läuft dann die Zahlungsfrist.');
        await userEvent.click(within(frage).getByRole('button', { name: 'Ja, gedruckt' }));

        expect(await screen.findByText('Gedruckt am 28.12.2026')).toBeInTheDocument();
        expect(within(await mahnZeile()).getByText('4.1.2027')).toBeInTheDocument();
        expect(posts()).toEqual(['/api/mahnwesen/mahnungen/70/druck-vorbereiten', '/api/mahnwesen/mahnungen/70/gedruckt']);
        expect(screen.getByText('Druckdatum für RE-2026-001-Z gespeichert. Bitte per Post verschicken.')).toBeInTheDocument();
    });

    it('lässt bei „Noch nicht“ alles auf „Nicht versendet“, zeigt aber das neue Datum', async () => {
        const { posts } = stubServer();
        zeige();
        await userEvent.click(await druckKnopf());
        await userEvent.click(within(await screen.findByRole('dialog', FRAGE)).getByRole('button', { name: 'Noch nicht' }));

        await waitFor(async () => expect(within(await mahnZeile()).getByText('28.12.2026')).toBeInTheDocument());
        expect(within(await mahnZeile()).getByText('Nicht versendet')).toBeInTheDocument();
        expect(posts()).toEqual(['/api/mahnwesen/mahnungen/70/druck-vorbereiten']);
        await waitFor(async () => expect(await druckKnopf()).toBeEnabled());
    });

    it('fragt auch beim gemailten Brief nach und speichert das Druckdatum', async () => {
        const { posts } = stubServer(gemailt);
        zeige();
        await userEvent.click(await druckKnopf());
        await userEvent.click(within(await screen.findByRole('dialog', FRAGE)).getByRole('button', { name: 'Ja, gedruckt' }));
        expect(await screen.findByText('Gedruckt am 28.12.2026')).toBeInTheDocument();
        expect(posts()).toEqual(['/api/mahnwesen/mahnungen/70/druck-vorbereiten', '/api/mahnwesen/mahnungen/70/gedruckt']);
    });

    it('fragt beim Nachdruck nicht nach', async () => {
        const { posts } = stubServer({ ...erinnerung, gedrucktAm: '2026-12-05' });
        zeige();
        await userEvent.click(await druckKnopf());
        await waitFor(async () => expect(await druckKnopf()).toBeEnabled());
        expect(druckePdfUndWarte).toHaveBeenCalledWith(PDF_URL);
        expect(screen.queryByRole('dialog', FRAGE)).not.toBeInTheDocument();
        expect(posts()).toEqual(['/api/mahnwesen/mahnungen/70/druck-vorbereiten']);
    });

    it('zeigt die Meldung vom Server, wenn das Vorbereiten nicht geht', async () => {
        stubServer(erinnerung, { vorbereiten: { status: 400, message: 'Die Rechnung ist schon bezahlt.' } });
        zeige();
        await userEvent.click(await druckKnopf());
        expect(await screen.findByText('Die Rechnung ist schon bezahlt.')).toBeInTheDocument();
        expect(druckePdfUndWarte).not.toHaveBeenCalled();
    });

    it('fragt nicht nach, wenn das Drucken scheitert', async () => {
        const { posts } = stubServer();
        vi.mocked(druckePdfUndWarte).mockRejectedValue(new Error('Das Dokument konnte nicht geladen werden.'));
        zeige();
        await userEvent.click(await druckKnopf());
        expect(await screen.findByText('Das Dokument konnte nicht geladen werden.')).toBeInTheDocument();
        expect(screen.queryByRole('dialog', FRAGE)).not.toBeInTheDocument();
        expect(posts()).toHaveLength(1);
    });

    it('meldet, wenn das Druckdatum nicht gespeichert werden kann', async () => {
        stubServer(erinnerung, { gedruckt: { status: 404, message: 'Die Mahnung gibt es nicht mehr.' } });
        zeige();
        await userEvent.click(await druckKnopf());
        await userEvent.click(within(await screen.findByRole('dialog', FRAGE)).getByRole('button', { name: 'Ja, gedruckt' }));
        expect(await screen.findByText('Die Mahnung gibt es nicht mehr.')).toBeInTheDocument();
        expect(within(await mahnZeile()).getByText('Nicht versendet')).toBeInTheDocument();
    });
});
