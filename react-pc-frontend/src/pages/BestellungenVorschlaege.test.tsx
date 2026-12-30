import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../components/ui/confirm-dialog';
import { ToastProvider } from '../components/ui/toast';
import { AB_ALT, AB_NEU, GUTSCHRIFT, mitFassung, mitGutschrift, option } from '../features/bestellungen/vorschlag/vorschlaege.testdaten';
import BestellungenUebersicht from './BestellungenUebersicht';

vi.mock('../components/ui/PdfCanvasViewer', () => ({
    PdfCanvasViewer: ({ url }: { url: string }) => <div data-testid="pdf">{url}</div>,
}));

const PFAD = '/api/bestellungen-uebersicht';
const antwort = (laufend: unknown[], zuordnen: unknown[] = []) => ({
    offeneAnfragen: [], laufendeBestellungen: laufend, abgeschlossen: zuordnen,
    gesamt: { offeneAnfragen: 0, offeneAnfragenAktuell: 0, laufendeBestellungen: laufend.length, laufendeBestellungenAktuell: laufend.length, abgeschlossen: zuordnen.length },
});
let daten: unknown;
/** Status je Pfad, sonst 200. */
let status: Record<string, number>;

const aufrufe = (methode: string) => vi.mocked(fetch).mock.calls
    .filter(([, init]) => ((init as RequestInit | undefined)?.method ?? 'GET') === methode)
    .map(([url, init]) => ({ url: String(url), body: (init as RequestInit | undefined)?.body ? JSON.parse((init as RequestInit).body as string) : undefined }));
const geladen = () => aufrufe('GET').filter(a => new URL(a.url, 'http://localhost').pathname === PFAD).length;

beforeEach(() => {
    localStorage.clear();
    vi.useFakeTimers({ toFake: ['Date'], now: new Date('2026-10-05T10:00:00') });
    status = {};
    vi.stubGlobal('fetch', vi.fn(async (eingabe: RequestInfo | URL) => {
        const { pathname } = new URL(String(eingabe), 'http://localhost');
        const s = status[pathname] ?? 200;
        const body = s !== 200 ? { message: 'Das hat sich inzwischen geändert.' }
            : pathname === PFAD ? daten
                : pathname.startsWith(`${PFAD}/fassung-kandidaten/`) ? { eintraege: [{ dokument: AB_ALT, unterschiede: ['Betrag 2 % niedriger'] }], gesamt: 1, seite: 0, groesse: 20 }
                    : pathname === `${PFAD}/belege-offen` ? { eintraege: [], gesamt: 0, seite: 0, seitenGroesse: 25 }
                        : pathname.startsWith(`${PFAD}/geschaeftsdaten/`) ? { id: GUTSCHRIFT.id, dokumentTyp: 'GUTSCHRIFT', dokumentNummer: 'GS-2041', betragNetto: -100, betragBrutto: -119 }
                            : /zuordnungen|ketten-vorschlaege/.test(pathname) ? [] : { success: true };
        return { ok: s === 200, status: s, json: async () => body, text: async () => JSON.stringify(body) } as Response;
    }));
});
afterEach(() => { vi.useRealTimers(); vi.unstubAllGlobals(); });

const zeige = () => render(<MemoryRouter><ToastProvider><ConfirmProvider><BestellungenUebersicht /></ConfirmProvider></ToastProvider></MemoryRouter>);
const klick = async (name: string) => userEvent.click(await screen.findByRole('button', { name }));

describe('Neue Version einer Auftragsbestätigung', () => {
    beforeEach(() => { daten = antwort([mitFassung]); });

    it('„Ja“ speichert, lädt neu und lässt sich im Hinweis rückgängig machen', async () => {
        zeige();
        await klick('Ja, neue Version');
        expect(await screen.findByText('AB 1201 ist die neue Version von AB 1184.')).toBeInTheDocument();
        expect(aufrufe('POST')).toEqual([{ url: `${PFAD}/fassung`, body: { neuDokumentId: AB_NEU.id, altDokumentId: AB_ALT.id, entscheidung: 'NEUE_VERSION' } }]);
        await waitFor(() => expect(geladen()).toBe(2));

        await klick('Rückgängig');
        expect(await screen.findByText('AB 1184 gilt wieder für sich.')).toBeInTheDocument();
        expect(aufrufe('DELETE').map(a => a.url)).toEqual([`${PFAD}/fassung/${AB_ALT.id}`]);
        await waitFor(() => expect(geladen()).toBe(3));
    });

    it('„Nein“ speichert, dass beide gelten', async () => {
        zeige();
        await klick('Nein, beide gelten');
        expect(await screen.findByText('AB 1201 und AB 1184 gelten beide.')).toBeInTheDocument();
        expect(aufrufe('POST')[0].body.entscheidung).toBe('BEIDE_GELTEN');
        expect(screen.queryByRole('button', { name: 'Rückgängig' })).toBeNull();
    });

    it.each([[409, 2], [400, 1]])('Fehler %i: zeigt die Meldung, die Liste ist danach %i-mal geladen', async (code, mal) => {
        status[`${PFAD}/fassung`] = code;
        zeige();
        await klick('Ja, neue Version');
        expect(await screen.findByText('Das hat sich inzwischen geändert.')).toBeInTheDocument();
        await waitFor(() => expect(geladen()).toBe(mal));
        expect(await screen.findByRole('button', { name: 'Ja, neue Version' })).toBeEnabled();
    });

    it('„Vergleichen“ zeigt beide nebeneinander; „Ja“ speichert wie an der Karte und schließt', async () => {
        zeige();
        await klick('Vergleichen');
        const dialog = await screen.findByRole('dialog', { name: 'Neue Version?' });
        expect(within(dialog).getAllByTestId('pdf').map(e => e.textContent)).toEqual([AB_NEU.pdfUrl, AB_ALT.pdfUrl]);
        await userEvent.click(within(dialog).getByRole('button', { name: 'Ja, neue Version' }));
        await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Neue Version?' })).toBeNull());
        expect(aufrufe('POST')).toEqual([{ url: `${PFAD}/fassung`, body: { neuDokumentId: AB_NEU.id, altDokumentId: AB_ALT.id, entscheidung: 'NEUE_VERSION' } }]);
        expect(await screen.findByRole('button', { name: 'Rückgängig' })).toBeInTheDocument();
        await waitFor(() => expect(geladen()).toBe(2));
    });

    it.each([
        [409, 'geht zu, weil die Frage überholt ist', 0, 2],
        [400, 'bleibt offen', 1, 1],
    ])('„Vergleichen“ und Fehler %i: das Fenster %s', async (code, _, offen, mal) => {
        status[`${PFAD}/fassung`] = code;
        zeige();
        await klick('Vergleichen');
        const dialog = await screen.findByRole('dialog', { name: 'Neue Version?' });
        await userEvent.click(within(dialog).getByRole('button', { name: 'Ja, neue Version' }));
        expect(await screen.findByText('Das hat sich inzwischen geändert.')).toBeInTheDocument();
        await waitFor(() => expect(geladen()).toBe(mal));
        await waitFor(() => expect(screen.queryAllByRole('dialog', { name: 'Neue Version?' })).toHaveLength(offen));
        if (offen) expect(within(dialog).getByRole('button', { name: 'Ja, neue Version' })).toBeEnabled();
    });

    it('von Hand: über die drei Punkte die alte AB wählen und speichern', async () => {
        zeige();
        await userEvent.click(await screen.findByRole('button', { name: /^Weitere Aktionen für/ }));
        await userEvent.click(await screen.findByRole('menuitem', { name: 'Neue Version festlegen' }));
        const dialog = await screen.findByRole('dialog', { name: 'Neue Version festlegen' });
        await userEvent.click(await within(dialog).findByRole('radio', { name: /AB 1184/ }));
        await userEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Neue Version festlegen' })).toBeNull());
        expect(aufrufe('POST')).toHaveLength(1);
    });
});

describe('Gutschrift', () => {
    const oeffneZuordnen = async (...optionen: Parameters<typeof mitGutschrift>) => {
        daten = antwort([], [mitGutschrift(...optionen)]);
        zeige();
        await userEvent.click(await screen.findByRole('tab', { name: /Rechnung zuordnen/ }));
    };

    it('„Zuordnen“ schickt Gutschrift, Rechnung und Stand', async () => {
        const o = option();
        await oeffneZuordnen(o);
        const vorschlag = await screen.findByRole('group', { name: 'Gutschrift GS-2041 zuordnen' });
        await userEvent.click(within(vorschlag).getByRole('button', { name: 'Zuordnen' }));
        expect(await screen.findByText('Gutschrift GS-2041 zugeordnet.')).toBeInTheDocument();
        expect(aufrufe('POST')).toEqual([{ url: `${PFAD}/gutschrift-bestaetigen`, body: { gutschriftId: GUTSCHRIFT.id, rechnungId: o.rechnung.id, stand: o.stand } }]);
        await waitFor(() => expect(geladen()).toBe(2));
    });

    it('„Gehört nicht dazu“ lehnt genau diese Rechnung ab', async () => {
        await oeffneZuordnen(option());
        await klick('Gehört nicht dazu');
        expect(await screen.findByText('Gutschrift GS-2041 gehört nicht zu Rechnung RE-4711.')).toBeInTheDocument();
        expect(aufrufe('POST')[0]).toEqual({ url: `${PFAD}/gutschrift-ablehnen`, body: { gutschriftId: GUTSCHRIFT.id, rechnungId: 9 } });
    });

    it('„Selbst zuordnen“ öffnet den Dialog mit der Gutschrift, nicht mit der ersten Rechnung', async () => {
        await oeffneZuordnen(option());
        await klick('Selbst zuordnen');
        expect(await screen.findByRole('heading', { name: 'Gutschrift GS-2041' })).toBeInTheDocument();
    });

    it('ohne Treffer: „Rechnung suchen“ sucht nur für die Gutschrift', async () => {
        await oeffneZuordnen();
        await klick('Rechnung suchen');
        await waitFor(() => expect(aufrufe('GET').some(a => a.url.includes('ketten-vorschlaege') && a.url.includes(String(GUTSCHRIFT.id)))).toBe(true));
    });
});
