import { act, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import FirmaEditor from './FirmaEditor';
import { ToastProvider } from '../components/ui/toast';
import { ConfirmProvider } from '../components/ui/confirm-dialog';

const FIRMA = { id: 1, firmenname: 'Testbetrieb', firmenfarbe: '#500010', mahnverfahrenAktiv: true, tageBisZahlungserinnerung: 7, tageBisErsteMahnung: 7, tageBisZweiteMahnung: 7, mahnverfahrenNeuesZahlungszielTage: 7, bgSatzOverride: 0 };

afterEach(() => vi.unstubAllGlobals());

/** Server mit Dummy-Daten: PUT /api/firma antwortet mit dem Gesendeten, alles Unbekannte mit einer leeren Liste. */
function stubbe(firma: object = FIRMA) {
    const fetcher = vi.fn(async (url: string, init?: RequestInit) => {
        const pfad = String(url);
        const body = pfad === '/api/firma' ? (init?.body ? JSON.parse(String(init.body)) : firma)
            : pfad === '/api/firma/logo' ? { ...firma, logoDateiname: 'neu.png' }
            : pfad === '/api/firma/bg-satz' ? { prozent: 0, quelle: 'KEINER', bescheidJahr: null, gewerkName: null }
            : pfad.startsWith('/api/firma/bg-beitraege') ? { eintraege: [], gesamt: 0, seite: 0, seitenGroesse: 10 } : [];
        return new Response(JSON.stringify(body), { status: 200 });
    });
    vi.stubGlobal('fetch', fetcher);
    const gespeichert = () => fetcher.mock.calls.filter(([, init]) => init?.method === 'PUT').map(([, init]) => JSON.parse(String(init!.body)));
    return { fetcher, gespeichert };
}

function zeige(adresse = '/firma') {
    const router = createMemoryRouter([{ path: '/firma', element: <FirmaEditor /> }, { path: '/weg', element: <p>Andere Seite</p> }], { initialEntries: [adresse] });
    render(<ToastProvider><ConfirmProvider><RouterProvider router={router} /></ConfirmProvider></ToastProvider>);
    return router;
}

const thema = (name: string | RegExp) => screen.getByRole('link', { name });
const reiter = (name: RegExp) => screen.getByRole('tab', { name });
const speichern = () => screen.getByRole('button', { name: 'Speichern' });

describe('Prüfen und Speichern', () => {
    it('erhält leere Tagesentwürfe und prüft ganze Tage sowie Komma-Prozente vor dem Speichern', async () => {
        const user = userEvent.setup();
        const { gespeichert } = stubbe();
        zeige('/firma?reiter=firma&unterreiter=mahnverfahren');
        const days = await screen.findByRole('textbox', { name: 'Tage nach Fälligkeit' });
        await user.clear(days);
        expect(days).toHaveValue('');
        await user.click(speichern());
        expect(gespeichert()).toHaveLength(0);
        await user.type(days, '8,5');
        await user.click(speichern());
        expect(gespeichert()).toHaveLength(0);
        await user.clear(days); await user.type(days, '8');
        await user.click(speichern());
        await waitFor(() => expect(gespeichert().at(-1)?.tageBisZahlungserinnerung).toBe(8));

        await waitFor(() => expect(screen.getByText('Alles gespeichert')).toBeVisible());
        await user.click(thema(/^Logo und Firmenfarbe/));
        await user.click(screen.getByRole('button', { name: 'Firmenfarbe wählen' }));
        expect(screen.getByRole('dialog', { name: 'Firmenfarbe wählen auswählen' })).toBeVisible();
        await user.click(screen.getByRole('button', { name: 'Rose (#e11d48)' }));
        await user.click(speichern());
        await waitFor(() => expect(gespeichert().at(-1)).toMatchObject({ firmenfarbe: '#e11d48', tageBisZahlungserinnerung: 8 }));

        await waitFor(() => expect(screen.getByText('Alles gespeichert')).toBeVisible());
        await user.click(reiter(/Unfallversicherung/));
        const bg = await screen.findByRole('textbox', { name: 'Eigener Satz, solange kein Bescheid vorliegt' });
        await user.click(bg); expect(bg).toHaveValue('');
        await user.type(bg, '8,');
        const vorher = gespeichert().length;
        await user.click(speichern());
        expect(gespeichert()).toHaveLength(vorher);
        await user.type(bg, '5'); await user.click(speichern());
        await waitFor(() => expect(gespeichert().at(-1)?.bgSatzOverride).toBe(8.5));
    });

    it('öffnet das Thema mit dem Fehler, wenn das Feld woanders steht', async () => {
        const user = userEvent.setup();
        const { gespeichert } = stubbe({ ...FIRMA, tageBisErsteMahnung: 0 });
        const router = zeige('/firma?reiter=unfallversicherung&unterreiter=gewerk');
        await user.type(await screen.findByRole('textbox', { name: 'Eigener Satz, solange kein Bescheid vorliegt' }), '2');
        await user.click(speichern());
        const feld = await screen.findByRole('textbox', { name: 'Tage nach der Zahlungserinnerung' });
        expect(screen.getByText('Tage nach der Zahlungserinnerung muss mindestens 1 sein.')).toBeVisible();
        expect(router.state.location.search).toBe('?reiter=firma&unterreiter=mahnverfahren');
        expect(screen.queryByRole('dialog')).toBeNull();
        await user.clear(feld); await user.type(feld, '5');
        await user.click(speichern());
        await waitFor(() => expect(gespeichert()).toEqual([expect.objectContaining({ tageBisErsteMahnung: 5, bgSatzOverride: 2 })]));
    });
});

describe('Ungespeichertes', () => {
    async function mitAenderung(adresse = '/firma') {
        const user = userEvent.setup();
        const server = stubbe();
        const router = zeige(adresse);
        const ort = await screen.findByRole('textbox', { name: 'Ort' });
        await user.type(ort, 'Musterstadt');
        return { user, router, ...server };
    }

    it('fragt beim Themenwechsel: Abbrechen behält die Eingabe, Verwerfen setzt sie zurück', async () => {
        const { user, router, gespeichert } = await mitAenderung();
        await user.click(thema(/^Kontakt/));
        await user.click(within(await screen.findByRole('dialog', { name: 'Änderungen verwerfen?' })).getByRole('button', { name: 'Abbrechen' }));
        expect(screen.getByRole('textbox', { name: 'Ort' })).toHaveValue('Musterstadt');

        await user.click(thema(/^Kontakt/));
        await user.click(await screen.findByRole('button', { name: 'Verwerfen' }));
        await user.type(await screen.findByRole('textbox', { name: 'Telefon' }), '0123 456');
        expect(router.state.location.search).toBe('?reiter=firma&unterreiter=kontakt');
        await user.click(speichern());
        await waitFor(() => expect(gespeichert()).toHaveLength(1));
        expect(gespeichert()[0]).toMatchObject({ telefon: '0123 456' });
        expect(gespeichert()[0].ort).toBeUndefined();
    });

    /** IBAN geändert und „Speichern“ gedrückt; die Antwort des Servers kommt erst mit `antworte`. */
    async function beimSpeichern(adresse = '/firma?reiter=firma&unterreiter=bank') {
        const user = userEvent.setup();
        const server = stubbe({ ...FIRMA, iban: 'DE-ALT' });
        zeige(adresse);
        const iban = await screen.findByRole('textbox', { name: 'IBAN' });
        await user.clear(iban);
        await user.type(iban, 'DE-NEU');
        let resolve: (r: Response) => void = () => {};
        server.fetcher.mockImplementationOnce(() => new Promise<Response>(r => { resolve = r; }));
        await user.click(speichern());
        const gesendet = () => JSON.parse(String(server.fetcher.mock.calls.find(([, init]) => init?.method === 'PUT')![1]!.body));
        return { user, ...server, antworte: (ok: boolean) => act(async () => resolve(new Response(ok ? JSON.stringify(gesendet()) : '{}', { status: ok ? 200 : 500 }))) };
    }

    it('wartet beim Themenwechsel auf das laufende Speichern und schreibt danach nie den alten Stand zurück', async () => {
        const { user, gespeichert, antworte } = await beimSpeichern();
        await user.click(thema(/^Kontakt/));
        expect(await screen.findByText('Wird noch gespeichert. Danach geht es weiter.')).toBeVisible();
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
        await antworte(true);
        await user.type(await screen.findByRole('textbox', { name: 'Telefon' }), '0123 456');
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
        await user.click(speichern());
        await waitFor(() => expect(gespeichert()).toHaveLength(2));
        expect(gespeichert()[1]).toMatchObject({ iban: 'DE-NEU', telefon: '0123 456' });
    });

    it('fragt beim Themenwechsel erst, wenn das Speichern gescheitert ist', async () => {
        const { user, antworte } = await beimSpeichern();
        await user.click(thema(/^Kontakt/));
        await antworte(false);
        await user.click(await screen.findByRole('button', { name: 'Verwerfen' }));
        expect(await screen.findByRole('textbox', { name: 'Telefon' })).toBeVisible();
        await user.click(thema(/^Bank/));
        expect(await screen.findByRole('textbox', { name: 'IBAN' })).toHaveValue('DE-ALT');
    });

    it('sperrt die Felder, solange gespeichert wird', async () => {
        const { antworte } = await beimSpeichern();
        expect(screen.getByRole('textbox', { name: 'IBAN' })).toBeDisabled();
        await antworte(true);
        await waitFor(() => expect(screen.getByRole('textbox', { name: 'IBAN' })).toBeEnabled());
    });

    it('fragt auch beim Reiter und bleibt nach „Abbrechen“ dort', async () => {
        const { user } = await mitAenderung();
        await user.click(reiter(/Steuerberater/));
        await user.click(await screen.findByRole('button', { name: 'Abbrechen' }));
        expect(reiter(/Firmendaten/)).toHaveAttribute('aria-selected', 'true');
    });

    it('fragt, wenn ein Link auf die Seite selbst ein anderes Thema öffnet', async () => {
        const { user, router } = await mitAenderung();
        await act(() => router.navigate('/firma?reiter=firma&unterreiter=bank'));
        await user.click(await screen.findByRole('button', { name: 'Abbrechen' }));
        expect(screen.getByRole('textbox', { name: 'Ort' })).toHaveValue('Musterstadt');
        await waitFor(() => expect(router.state.location.search).toBe('?reiter=firma&unterreiter=anschrift'));

        await act(() => router.navigate('/firma?reiter=firma&unterreiter=bank'));
        await user.click(await screen.findByRole('button', { name: 'Verwerfen' }));
        expect(await screen.findByRole('textbox', { name: 'IBAN' })).toBeVisible();
    });

    it('fragt beim Verlassen der Seite', async () => {
        const { user, router } = await mitAenderung();
        await act(() => router.navigate('/weg'));
        await user.click(await screen.findByRole('button', { name: 'Verwerfen' }));
        expect(await screen.findByText('Andere Seite')).toBeVisible();
    });

    it('zählt ein hochgeladenes Logo nicht als ungespeichert', async () => {
        const user = userEvent.setup();
        stubbe();
        zeige('/firma?reiter=firma&unterreiter=logo');
        await user.upload(await screen.findByLabelText('Logo-Datei auswählen'), new File(['x'], 'logo.png', { type: 'image/png' }));
        expect(await screen.findByText('Firmenlogo gespeichert.')).toBeVisible();
        expect(screen.getByText('Alles gespeichert')).toBeVisible();
        await user.click(thema(/^Kontakt/));
        expect(await screen.findByRole('textbox', { name: 'Telefon' })).toBeVisible();
        expect(thema(/^Logo und Firmenfarbe/)).toHaveTextContent('Logo hinterlegt');
    });
});

describe('Inhalte', () => {
    it('nennt zur Firmenfarbe alle PDFs, in denen sie erscheint', async () => {
        const user = userEvent.setup();
        stubbe({ id: 1, firmenname: 'Testbetrieb', firmenfarbe: '#500010' });
        zeige('/firma?reiter=firma&unterreiter=logo');
        await user.click(await screen.findByRole('button', { name: 'Mehr zu: Firmenfarbe' }));
        const hinweis = await screen.findByText(/^Akzentfarbe auf Rechnungen/);
        for (const bereich of ['Report Centre', 'Belegen', 'Kassenbuch', 'Bestellungen', 'Projekt-Auswertung', 'Projektliste', 'Stückliste']) {
            expect(hinweis).toHaveTextContent(bereich);
        }
        expect(screen.getAllByText(/bisherige Rot/)[0]).toBeVisible();
    });

    it('zeigt fehlgeschlagene Ladeanfragen im eigenen Toast und bietet „Erneut versuchen“ an', async () => {
        const user = userEvent.setup();
        vi.stubGlobal('fetch', vi.fn(async () => new Response('[]', { status: 503 })));
        zeige();
        expect(await screen.findByText('Firmendaten konnten nicht geladen werden.')).toBeVisible();
        stubbe();
        await user.click(await screen.findByRole('button', { name: 'Erneut versuchen' }));
        expect(await screen.findByRole('textbox', { name: 'Firmenname *' })).toHaveValue('Testbetrieb');
    });

    it('verweist für Postfächer auf Einstellungen → E-Mail statt eigener Absender-Liste', async () => {
        const { fetcher } = stubbe({ id: 1, firmenname: 'Testbetrieb', email: 'info@example.org' });
        zeige('/firma?reiter=firma&unterreiter=kontakt');
        const link = await screen.findByRole('link', { name: 'Einstellungen → E-Mail' });
        expect(link).toHaveAttribute('href', '/einstellungen#email');
        expect(screen.queryByRole('button', { name: /E-Mail-Absender/ })).not.toBeInTheDocument();
        expect(fetcher.mock.calls.some(([url]) => String(url).includes('/api/firma/email-absender'))).toBe(false);
    });

    it('zeigt das Bundesland im Klartext mit Info-Knopf und speichert das Kürzel', async () => {
        const user = userEvent.setup();
        const { gespeichert } = stubbe({ ...FIRMA, bundesland: 'BY' });
        zeige();
        const auswahl = await screen.findByRole('combobox', { name: 'Bundesland' });
        expect(auswahl).toHaveTextContent('Bayern');

        await user.click(screen.getByRole('button', { name: 'Mehr zu: Bundesland' }));
        expect(await screen.findByText(/holt die gesetzlichen Feiertage für dieses Bundesland aus dem Internet/)).toBeVisible();
        expect(screen.getByText(/Abgeschlossene Monate bleiben unverändert/)).toBeVisible();
        await user.keyboard('{Escape}');

        await user.click(auswahl);
        await user.click(await screen.findByRole('option', { name: 'Nordrhein-Westfalen' }));
        expect(auswahl).toHaveTextContent('Nordrhein-Westfalen');
        await user.click(speichern());
        await waitFor(() => expect(gespeichert().at(-1)?.bundesland).toBe('NW'));
    });
});

describe('Adresse', () => {
    it('öffnet Reiter und Unterreiter aus der Adresse, z. B. aus dem Stundensatz-Rechner', async () => {
        const { fetcher } = stubbe();
        zeige('/firma?reiter=steuerberater&unterreiter=lohnabrechnungen');
        await waitFor(() => expect(fetcher.mock.calls.some(([url]) => String(url).startsWith('/api/lohnabrechnungen/suche?'))).toBe(true));
    });

    it('lädt Unterlagen erst mit ihrem Thema und schreibt das Thema in die Adresse', async () => {
        const user = userEvent.setup();
        const { fetcher } = stubbe();
        const router = zeige();
        await screen.findByRole('textbox', { name: 'Firmenname *' });
        await user.click(reiter(/Steuerberater/));
        expect(router.state.location.search).toBe('?reiter=steuerberater&unterreiter=kontakte');
        const laedtLohn = () => fetcher.mock.calls.some(([url]) => String(url).startsWith('/api/lohnabrechnungen/suche?'));
        expect(laedtLohn()).toBe(false);
        await user.click(thema('Lohnabrechnungen im System'));
        await waitFor(() => expect(laedtLohn()).toBe(true));
        expect(router.state.historyAction).toBe('REPLACE');
    });
});
