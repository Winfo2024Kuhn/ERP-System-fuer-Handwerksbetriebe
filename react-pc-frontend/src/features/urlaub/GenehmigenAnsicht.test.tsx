import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { describe, it, expect, vi, afterEach } from 'vitest';
import { GenehmigenAnsicht } from './GenehmigenAnsicht';
import { ConfirmProvider } from '../../components/ui/confirm-dialog';
import { ToastProvider } from '../../components/ui/toast';

/**
 * Task 17 (Abschnitt 5, Langzeitkrankmeldung): Hinweis auf der
 * Urlaubsanträge-Seite, wenn sich ein offener Antrag mit einer laufenden
 * Krankmeldung desselben Mitarbeiters überschneidet.
 *
 * Endpunkt: GET /api/langzeitkrankmeldungen/urlaubs-hinweise?mitarbeiterId=&von=&bis=
 * (nicht /api/urlaub/antraege/hinweise — der alte Pfad lag auf der
 * permitAll-Kette der Zeiterfassungs-App und hätte Gesundheitsdaten ohne
 * Login preisgegeben, siehe UrlaubsantragController.java).
 *
 * DSGVO: Testdaten sind ausschließlich Dummy-Namen (Max Mustermann, Erika
 * Musterfrau). Der Hinweistext selbst kommt 1:1 vom Server — die Seite baut
 * nichts dazu und holt keine weiteren Details (Diagnose, Phase, Notiz) nach.
 */

const ANTRAG_MIT_HINWEIS = {
    id: 1,
    mitarbeiterName: 'Max Mustermann',
    mitarbeiterId: 10, jahresUrlaub: 30,
    von: '2026-03-10',
    bis: '2026-03-20',
    bemerkung: null,
    status: 'OFFEN',
    typ: 'URLAUB',
    rueckzugBeantragt: false,
};

const ANTRAG_OHNE_HINWEIS = {
    id: 2,
    mitarbeiterName: 'Erika Musterfrau',
    mitarbeiterId: 11, jahresUrlaub: 28,
    von: '2026-04-01',
    bis: '2026-04-05',
    bemerkung: null,
    status: 'OFFEN',
    typ: 'URLAUB',
    rueckzugBeantragt: false,
};

const WARNTEXT = 'In diesem Zeitraum läuft eine Krankmeldung (seit 01.03.2026). Bitte prüfen, ob der Urlaub wirklich passt.';

/** Keine Rückzugsanfragen, solange ein Test nichts anderes sagt. */
const seite = (eintraege: unknown[], gesamt = eintraege.length, nr = 0) => ({ eintraege, gesamt, seite: nr, seitenGroesse: 25 });
const LEERE_SEITE = seite([]);
function stubbeFetch(mock: (url: string, init?: RequestInit) => Promise<unknown>) {
    vi.stubGlobal('fetch', vi.fn((url: string, init?: RequestInit) => (url.startsWith('/api/urlaub/antraege/rueckzuege')
        ? Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve(LEERE_SEITE) }) : mock(url, init))));
}

function renderSeite() {
    return render(
        <ToastProvider>
            <ConfirmProvider>
                <MemoryRouter initialEntries={['/urlaubsantraege']}>
                    <GenehmigenAnsicht />
                </MemoryRouter>
            </ConfirmProvider>
        </ToastProvider>,
    );
}

/** Baut einen fetch-Mock, der die Antragsliste und die Hinweis-Abfrage bedient. */
function mockFetch(opts: {
    antraege?: unknown[];
    hinweise?: (mitarbeiterId: string) => { ok: boolean; warnungen?: string[] };
}) {
    const antraege = opts.antraege ?? [ANTRAG_MIT_HINWEIS, ANTRAG_OHNE_HINWEIS];
    return vi.fn((url: string) => {
        if (url.startsWith('/api/urlaub/antraege/seite?')) {
            return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve(seite(antraege)) });
        }
        if (url.startsWith('/api/langzeitkrankmeldungen/urlaubs-hinweise')) {
            const mitarbeiterId = new URL(url, 'http://localhost').searchParams.get('mitarbeiterId') ?? '';
            const ergebnis = opts.hinweise?.(mitarbeiterId) ?? { ok: true, warnungen: [] };
            if (!ergebnis.ok) {
                return Promise.resolve({ ok: false, status: 500, json: () => Promise.resolve({}) });
            }
            return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve({ warnungen: ergebnis.warnungen ?? [] }) });
        }
        return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve([]) });
    });
}

describe('GenehmigenAnsicht - Hinweis bei laufender Krankmeldung', () => {
    afterEach(() => {
        vi.unstubAllGlobals();
    });

    it('zeigt den Warnhinweis-Kasten nur beim Antrag, dessen Zeitraum in eine laufende Krankmeldung fällt', async () => {
        const fetchMock = mockFetch({
            hinweise: (mitarbeiterId) => mitarbeiterId === '10' ? { ok: true, warnungen: [WARNTEXT] } : { ok: true, warnungen: [] },
        });
        stubbeFetch(fetchMock);

        const { container } = renderSeite();

        expect(await screen.findByText('Max Mustermann')).toBeInTheDocument();
        expect(screen.getByText('Erika Musterfrau')).toBeInTheDocument();

        await waitFor(() => {
            expect(screen.getByText(WARNTEXT)).toBeInTheDocument();
        });

        const karteMitHinweis = container.querySelector('[data-antrag-id="1"]') as HTMLElement;
        const karteOhneHinweis = container.querySelector('[data-antrag-id="2"]') as HTMLElement;
        expect(within(karteMitHinweis).getByText(WARNTEXT)).toBeInTheDocument();
        expect(within(karteOhneHinweis).queryByText(WARNTEXT)).not.toBeInTheDocument();

        // Bündelt die Abfragen statt einer nach der anderen (kriterien.md,
        // Performance: kein Fetch-Wasserfall) -- für 2 offene Anträge genau
        // 1 Aufruf der Antragsliste + 2 Aufrufe des Hinweis-Endpunkts.
        const hinweisAufrufe = fetchMock.mock.calls.filter(([url]) =>
            String(url).startsWith('/api/langzeitkrankmeldungen/urlaubs-hinweise'));
        expect(hinweisAufrufe.length).toBe(2);
    });

    it('zeigt gar keinen Kasten, wenn die Warnungsliste für alle Anträge leer ist', async () => {
        const fetchMock = mockFetch({ hinweise: () => ({ ok: true, warnungen: [] }) });
        stubbeFetch(fetchMock);

        renderSeite();

        expect(await screen.findByText('Max Mustermann')).toBeInTheDocument();
        await waitFor(() => expect(fetchMock).toHaveBeenCalled());
        expect(screen.queryByText(/Krankmeldung/)).not.toBeInTheDocument();
    });

    it('"Genehmigen" bleibt trotz Warnhinweis anklickbar -- eine Warnung ist keine Sperre', async () => {
        const fetchMock = mockFetch({
            hinweise: (mitarbeiterId) => mitarbeiterId === '10' ? { ok: true, warnungen: [WARNTEXT] } : { ok: true, warnungen: [] },
        });
        stubbeFetch(fetchMock);

        const { container } = renderSeite();
        await waitFor(() => expect(screen.getByText(WARNTEXT)).toBeInTheDocument());

        const karte = container.querySelector('[data-antrag-id="1"]') as HTMLElement;
        const genehmigenKnopf = within(karte).getByRole('button', { name: /Genehmigen/ });
        expect(genehmigenKnopf).toBeEnabled();
    });

    it('ein Fehler bei der Hinweis-Abfrage lässt die Antragsliste stehen und zeigt keinen Kasten', async () => {
        const fetchMock = mockFetch({ hinweise: () => ({ ok: false }) });
        stubbeFetch(fetchMock);

        renderSeite();

        expect(await screen.findByText('Max Mustermann')).toBeInTheDocument();
        expect(screen.getByText('Erika Musterfrau')).toBeInTheDocument();

        await waitFor(() => {
            const hinweisAufrufe = fetchMock.mock.calls.filter(([url]) =>
                String(url).startsWith('/api/langzeitkrankmeldungen/urlaubs-hinweise'));
            expect(hinweisAufrufe.length).toBe(2);
        });

        expect(screen.queryByText(/Krankmeldung/)).not.toBeInTheDocument();
        // Kein Kasten heißt nicht "kaputte Seite" -- die Anträge bleiben da,
        // beide "Genehmigen"-Knöpfe bleiben klickbar.
        for (const knopf of screen.getAllByRole('button', { name: /Genehmigen/ })) {
            expect(knopf).toBeEnabled();
        }
    });
});

/**
 * Issue #270: Entscheidungen des Büros müssen sichtbar bestätigt oder abgelehnt
 * werden (Toast), ein Antrag lässt sich stornieren, und nirgends steht ein
 * Rohwert wie „STORNIERT" auf dem Bildschirm.
 */
describe('GenehmigenAnsicht - Genehmigen, Stornieren und Klartext', () => {
    afterEach(() => {
        vi.unstubAllGlobals();
    });

    const ANTRAG_GENEHMIGT = { ...ANTRAG_OHNE_HINWEIS, id: 3, status: 'GENEHMIGT' };

    function mockFetchMitAktionen(opts: {
        antraege?: unknown[];
        aktion?: (url: string) => { status: number; body: unknown } | undefined;
    }) {
        const aufrufe: string[] = [];
        const fetchMock = vi.fn((url: string, init?: RequestInit) => {
            if (init?.method === 'PUT') {
                aufrufe.push(url);
                const antwort = opts.aktion?.(url) ?? { status: 200, body: { id: 1, status: 'GENEHMIGT' } };
                return Promise.resolve({ ok: antwort.status < 400, status: antwort.status, json: () => Promise.resolve(antwort.body) });
            }
            if (url.startsWith('/api/urlaub/antraege/seite?')) {
                return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve(seite(opts.antraege ?? [ANTRAG_OHNE_HINWEIS])) });
            }
            return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve({ warnungen: [] }) });
        });
        stubbeFetch(fetchMock);
        return { fetchMock, aufrufe };
    }

    const toastText = async (muster: RegExp) => {
        const container = await screen.findByTestId('toast-container');
        return within(container).findByText(muster);
    };

    it('zeigt beim Genehmigen die Meldung des Servers statt stillem Nichts', async () => {
        const meldung = 'Für den 03.08.2026 ist noch keine Arbeitszeit hinterlegt. Bitte zuerst Arbeitszeit zuweisen.';
        mockFetchMitAktionen({ aktion: () => ({ status: 400, body: { status: 400, message: meldung } }) });
        renderSeite();
        await screen.findByText('Erika Musterfrau');

        fireEvent.click(screen.getByRole('button', { name: /Genehmigen/ }));
        fireEvent.click(await within(screen.getByRole('dialog')).findByRole('button', { name: 'Genehmigen' }));

        expect(await toastText(new RegExp(meldung.slice(0, 30)))).toBeInTheDocument();
    });

    it('bestätigt eine erfolgreiche Genehmigung per Toast und lädt die Liste neu', async () => {
        const { fetchMock } = mockFetchMitAktionen({});
        renderSeite();
        await screen.findByText('Erika Musterfrau');
        const listenAufrufeVorher = fetchMock.mock.calls.filter(([url]) => String(url).startsWith('/api/urlaub/antraege/seite?')).length;

        fireEvent.click(screen.getByRole('button', { name: /Genehmigen/ }));
        fireEvent.click(await within(screen.getByRole('dialog')).findByRole('button', { name: 'Genehmigen' }));

        expect(await toastText(/Antrag genehmigt\./)).toBeInTheDocument();
        await waitFor(() => {
            const listenAufrufe = fetchMock.mock.calls.filter(([url]) => String(url).startsWith('/api/urlaub/antraege/seite?')).length;
            expect(listenAufrufe).toBe(listenAufrufeVorher + 1);
        });
    });

    describe('Krank im Urlaub', () => {
        const KRANK_IM_URLAUB = { ...ANTRAG_OHNE_HINWEIS, typ: 'KRANKHEIT', urlaubstageImZeitraum: 3 };
        const oeffne = async (antrag: object = KRANK_IM_URLAUB) => {
            const { aufrufe } = mockFetchMitAktionen({ antraege: [antrag] });
            renderSeite();
            await screen.findByText('Erika Musterfrau');
            fireEvent.click(screen.getByRole('button', { name: /Genehmigen/ }));
            return aufrufe;
        };

        it.each([['Ja, Urlaub zurückgeben', 'true'], ['Nein, Urlaub bleibt', 'false']])('„%s“ genehmigt mit urlaubZurueck=%s', async (knopf, wert) => {
            const aufrufe = await oeffne();
            const dialog = await screen.findByRole('dialog', { name: 'Liegt ein Attest vor?' });
            expect(within(dialog).getByText(/3 Urlaubstage/)).toBeInTheDocument();
            fireEvent.click(within(dialog).getByRole('button', { name: knopf }));
            expect(await toastText(/Antrag genehmigt\./)).toBeInTheDocument();
            expect(aufrufe).toEqual([`/api/urlaub/antraege/2/approve?urlaubZurueck=${wert}`]);
            expect(screen.queryByRole('dialog')).toBeNull();
        });

        it('„Abbrechen“ ändert nichts', async () => {
            const aufrufe = await oeffne({ ...KRANK_IM_URLAUB, urlaubstageImZeitraum: 1 });
            const dialog = await screen.findByRole('dialog', { name: 'Liegt ein Attest vor?' });
            expect(within(dialog).getByText(/1 Urlaubstag\b/)).toBeInTheDocument();
            fireEvent.click(within(dialog).getByRole('button', { name: 'Abbrechen' }));
            expect(screen.queryByRole('dialog')).toBeNull();
            expect(aufrufe).toEqual([]);
        });

        it('ohne Urlaub im Zeitraum bleibt es bei der einfachen Rückfrage', async () => {
            const aufrufe = await oeffne({ ...KRANK_IM_URLAUB, urlaubstageImZeitraum: 0 });
            fireEvent.click(await within(await screen.findByRole('dialog', { name: 'Genehmigen' })).findByRole('button', { name: 'Genehmigen' }));
            expect(await toastText(/Antrag genehmigt\./)).toBeInTheDocument();
            expect(aufrufe).toEqual(['/api/urlaub/antraege/2/approve']);
        });
    });

    it('storniert einen genehmigten Antrag erst nach Rückfrage über PUT …/storno', async () => {
        const { aufrufe } = mockFetchMitAktionen({ antraege: [ANTRAG_GENEHMIGT], aktion: () => ({ status: 200, body: { ...ANTRAG_GENEHMIGT, status: 'STORNIERT' } }) });
        renderSeite();
        await screen.findByText('Erika Musterfrau');

        // Genehmigte Anträge haben keinen Genehmigen-/Ablehnen-Knopf mehr, aber „Stornieren".
        expect(screen.queryByRole('button', { name: /Genehmigen/ })).not.toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Stornieren' }));

        const dialog = await screen.findByRole('dialog');
        expect(within(dialog).getByText('Urlaubsantrag stornieren?')).toBeInTheDocument();
        expect(within(dialog).getByText(/Resturlaub steigt wieder/)).toBeInTheDocument();
        // Abbrechen → nichts passiert.
        fireEvent.click(within(dialog).getByRole('button', { name: 'Abbrechen' }));
        expect(aufrufe).toHaveLength(0);

        fireEvent.click(screen.getByRole('button', { name: 'Stornieren' }));
        fireEvent.click(await within(await screen.findByRole('dialog')).findByRole('button', { name: 'Stornieren' }));

        await waitFor(() => expect(aufrufe).toEqual(['/api/urlaub/antraege/3/storno']));
        expect(await toastText(/Antrag storniert\./)).toBeInTheDocument();
    });

    it('fragt beim Stornieren typabhängig nach – bei einer Krankmeldung ohne Resturlaub', async () => {
        mockFetchMitAktionen({ antraege: [{ ...ANTRAG_GENEHMIGT, typ: 'KRANKHEIT' }] });
        renderSeite();
        await screen.findByText('Erika Musterfrau');

        const stornieren = screen.getByRole('button', { name: 'Stornieren' });
        // Sekundär-Schema (rose), nicht das rote Gefahr-Rot.
        expect(stornieren.className).toContain('text-rose-700');
        expect(stornieren.className).not.toContain('text-red-600');
        fireEvent.click(stornieren);

        const dialog = await screen.findByRole('dialog');
        expect(within(dialog).getByText('Krankmeldung stornieren?')).toBeInTheDocument();
        expect(within(dialog).getByText(/Bereits eingetragene Tage werden aus dem Kalender gelöscht\./)).toBeInTheDocument();
        expect(within(dialog).queryByText(/Resturlaub/)).not.toBeInTheDocument();
    });

    it('zeigt beim Storno den 409-Text, wenn ein Monat festgeschrieben ist', async () => {
        const meldung = 'Der Monat 08/2026 ist bereits festgeschrieben. Bitte zuerst den Monatsabschluss zurücksetzen.';
        mockFetchMitAktionen({ antraege: [ANTRAG_GENEHMIGT], aktion: () => ({ status: 409, body: { status: 409, message: meldung } }) });
        renderSeite();
        await screen.findByText('Erika Musterfrau');

        fireEvent.click(screen.getByRole('button', { name: 'Stornieren' }));
        fireEvent.click(await within(await screen.findByRole('dialog')).findByRole('button', { name: 'Stornieren' }));

        expect(await toastText(/bereits festgeschrieben/)).toBeInTheDocument();
    });

    it('erklärt das Stornieren über einen Info-Knopf direkt am Knopf', async () => {
        mockFetchMitAktionen({ antraege: [ANTRAG_GENEHMIGT] });
        renderSeite();
        await screen.findByText('Erika Musterfrau');

        fireEvent.click(screen.getByRole('button', { name: 'Mehr zu: Stornieren' }));
        const popover = await screen.findByRole('dialog', { name: 'Stornieren' });
        expect(within(popover).getByText(/Was passiert im Hintergrund\?/)).toBeInTheDocument();
        expect(within(popover).getByText(/Bei Urlaub steigt der Resturlaub/)).toBeInTheDocument();
        expect(within(popover).getByText(/Nachricht aufs Handy/)).toBeInTheDocument();
    });

    it('zeigt stornierte Anträge mit Klartext-Badge und ohne Rohwert im Leerzustand', async () => {
        const storniert = { ...ANTRAG_OHNE_HINWEIS, id: 4, status: 'STORNIERT' };
        const fetchMock = vi.fn((url: string) => {
            if (url.startsWith('/api/urlaub/antraege/seite?status=STORNIERT')) {
                return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve(seite([storniert])) });
            }
            if (url.startsWith('/api/urlaub/antraege/seite?')) {
                return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve(LEERE_SEITE) });
            }
            return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve({ warnungen: [] }) });
        });
        stubbeFetch(fetchMock);
        renderSeite();

        expect(await screen.findByText('Keine offenen Anträge.')).toBeInTheDocument();
        expect(screen.queryByText(/"OFFEN"/)).not.toBeInTheDocument();

        fireEvent.click(screen.getByText('Offene Anträge'));
        fireEvent.click(await screen.findByRole('option', { name: 'Stornierte Anträge' }));

        expect(await screen.findByText('Storniert')).toBeInTheDocument();
        expect(screen.queryByText('STORNIERT')).not.toBeInTheDocument();
        // Stornierte Anträge haben keine Aktionen mehr.
        expect(screen.queryByRole('button', { name: 'Stornieren' })).not.toBeInTheDocument();
    });
});

describe('GenehmigenAnsicht - Resturlaub mit Vorjahresrest', () => {
    afterEach(() => {
        vi.unstubAllGlobals();
    });

    it('zeigt bei offenen Urlaubsanträgen den Resturlaub mit dem Rest aus dem Vorjahr, je Mitarbeiter zum ersten Urlaubstag geladen', async () => {
        const fetchMock = vi.fn((url: string) => {
            if (url.startsWith('/api/urlaub/antraege/seite?')) {
                return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve(seite([ANTRAG_MIT_HINWEIS, ANTRAG_OHNE_HINWEIS])) });
            }
            if (url.startsWith('/api/urlaub/resturlaub')) {
                const params = new URL(url, 'http://localhost').searchParams;
                const gefunden = params.get('mitarbeiterId') === '10';
                const body = gefunden
                    ? { verbleibend: 33.5, jahr: 2026, ausVorjahrOffen: 3.5, verfallen: 0, verfallsdatum: '2026-03-31' }
                    : { error: 'Mitarbeiter nicht gefunden' };
                return Promise.resolve({ ok: gefunden, status: gefunden ? 200 : 400, json: () => Promise.resolve(body) });
            }
            return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve({ warnungen: [] }) });
        });
        stubbeFetch(fetchMock);
        renderSeite();

        expect(await screen.findByText('33,5 Tage')).toBeVisible();
        expect(screen.getByText('(davon 3,5 Tage aus dem Vorjahr – bis 31.03.2026 nehmen, danach verfallen sie)')).toBeVisible();
        const aufrufe = fetchMock.mock.calls.map(([url]) => String(url)).filter(url => url.startsWith('/api/urlaub/resturlaub'));
        expect(aufrufe).toEqual([
            '/api/urlaub/resturlaub?mitarbeiterId=10&jahr=2026&stichtag=2026-03-10',
            '/api/urlaub/resturlaub?mitarbeiterId=11&jahr=2026&stichtag=2026-04-01',
        ]);
        // Ein Fehler beim zweiten Mitarbeiter blendet nur dessen Angabe aus.
        expect(screen.getAllByText(/^Resturlaub zum Urlaubsbeginn:/)).toHaveLength(1);
    });
});

describe('GenehmigenAnsicht - Laden scheitert', () => {
    afterEach(() => vi.unstubAllGlobals());

    it('sagt es und bietet „Erneut versuchen“, statt eine leere Liste vorzugaukeln', async () => {
        let geht = false;
        stubbeFetch((url: string) => {
            if (!url.startsWith('/api/urlaub/antraege/seite?')) return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve({ warnungen: [] }) });
            return Promise.resolve(geht
                ? { ok: true, status: 200, json: () => Promise.resolve(seite([ANTRAG_OHNE_HINWEIS])) }
                : { ok: false, status: 403, json: () => Promise.resolve({ message: 'Anträge genehmigen darf nur ein Admin.' }) });
        });
        renderSeite();
        expect((await screen.findAllByText('Anträge genehmigen darf nur ein Admin.')).length).toBeGreaterThan(0);
        expect(screen.queryByText('Keine offenen Anträge.')).not.toBeInTheDocument();
        geht = true;
        fireEvent.click(screen.getByRole('button', { name: /Erneut versuchen/ }));
        expect(await screen.findByText('Erika Musterfrau')).toBeInTheDocument();
    });
});

describe('GenehmigenAnsicht - Möchten zurückziehen', () => {
    afterEach(() => vi.unstubAllGlobals());

    const RUECKZUG = {
        id: 21, mitarbeiterId: 10, mitarbeiterName: 'Max Mustermann', typ: 'URLAUB', von: '2099-12-23', bis: '2100-01-10',
        bemerkung: 'Montage geht vor', rueckzugBeantragtAm: '2026-12-01T08:15:00', schonBegonnen: false,
    };

    function stubbe(anfragen: (typeof RUECKZUG)[], fehler?: { status: number; message: string }) {
        let offen = anfragen;
        const puts: string[] = [];
        const listen: string[] = [];
        const json = (body: unknown, status = 200) => Promise.resolve({ ok: status < 400, status, json: () => Promise.resolve(body) });
        vi.stubGlobal('fetch', vi.fn((url: string, init?: RequestInit) => {
            if (init?.method === 'PUT') {
                puts.push(url);
                offen = [];
                // Wie der echte Server: 204 ohne Inhalt.
                return fehler ? json({ message: fehler.message }, fehler.status) : Promise.resolve({ ok: true, status: 204, json: () => Promise.reject(new SyntaxError('kein Inhalt')) });
            }
            if (url.startsWith('/api/urlaub/antraege/rueckzuege')) return json({ eintraege: offen, gesamt: offen.length, seite: 0, seitenGroesse: 25 });
            if (url.startsWith('/api/urlaub/antraege/seite?')) { listen.push(url); return json(LEERE_SEITE); }
            return json({ warnungen: [] });
        }));
        return { puts, listen };
    }
    const abschnitt = () => screen.findByRole('region', { name: 'Möchten zurückziehen' });

    it('ohne Anfragen erscheint der Abschnitt nicht', async () => {
        stubbe([]);
        renderSeite();
        expect(await screen.findByText('Keine offenen Anträge.')).toBeInTheDocument();
        expect(screen.queryByText('Möchten zurückziehen')).not.toBeInTheDocument();
    });

    it('zeigt wer, was und wann, und warnt bei schon begonnenen', async () => {
        stubbe([RUECKZUG, { ...RUECKZUG, id: 22, mitarbeiterName: 'Erika Musterfrau', typ: 'ZEITAUSGLEICH', schonBegonnen: true }]);
        renderSeite();
        const bereich = await abschnitt();
        expect(within(bereich).getByText('Max Mustermann')).toBeInTheDocument();
        expect(within(bereich).getAllByText('23.12.2099 bis 10.01.2100')).toHaveLength(2);
        expect(within(bereich).getAllByText('Läuft schon oder ist vorbei. Beim Genehmigen wird der ganze Zeitraum storniert.')).toHaveLength(1);
    });

    it('genehmigt nach Rückfrage und lädt beide Listen neu', async () => {
        const { puts, listen } = stubbe([RUECKZUG]);
        renderSeite();
        fireEvent.click(within(await abschnitt()).getByRole('button', { name: 'Zurückziehen genehmigen' }));
        const dialog = await screen.findByRole('dialog');
        expect(within(dialog).getByText(/Urlaub von Max Mustermann vom 23.12.2099 bis 10.01.2100/)).toBeInTheDocument();
        fireEvent.click(within(dialog).getByRole('button', { name: 'Zurückziehen genehmigen' }));
        expect(await screen.findByText('Zurückziehen genehmigt. Der Antrag ist storniert.')).toBeInTheDocument();
        expect(puts).toEqual(['/api/urlaub/antraege/21/rueckzug/genehmigen']);
        await waitFor(() => expect(screen.queryByText('Möchten zurückziehen')).not.toBeInTheDocument());
        expect(listen.length).toBe(2);
    });

    it('lehnt nach Rückfrage ab', async () => {
        const { puts } = stubbe([RUECKZUG]);
        renderSeite();
        fireEvent.click(within(await abschnitt()).getByRole('button', { name: 'Ablehnen' }));
        fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Ablehnen' }));
        expect(await screen.findByText('Zurückziehen abgelehnt. Der Antrag bleibt genehmigt.')).toBeInTheDocument();
        expect(puts).toEqual(['/api/urlaub/antraege/21/rueckzug/ablehnen']);
    });

    it('war ein anderer Admin schneller, steht das da und die Liste ist wieder aktuell', async () => {
        stubbe([RUECKZUG], { status: 400, message: 'Für diesen Antrag ist kein Zurückziehen beantragt.' });
        renderSeite();
        fireEvent.click(within(await abschnitt()).getByRole('button', { name: 'Zurückziehen genehmigen' }));
        fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Zurückziehen genehmigen' }));
        expect(await screen.findByText('Für diesen Antrag ist kein Zurückziehen beantragt.')).toBeInTheDocument();
        await waitFor(() => expect(screen.queryByText('Möchten zurückziehen')).not.toBeInTheDocument());
    });
});

describe('GenehmigenAnsicht - Mehr laden', () => {
    afterEach(() => vi.unstubAllGlobals());

    const antrag = (id: number, name: string, status = 'OFFEN') => ({ ...ANTRAG_OHNE_HINWEIS, id, mitarbeiterName: name, status });

    /** Zwei offene Anträge auf zwei Seiten, ein genehmigter. Merkt sich die Abfragen der Liste. */
    function stubbe() {
        const abfragen: string[] = [];
        stubbeFetch((url, init) => {
            const { pathname, searchParams } = new URL(url, 'http://localhost');
            const json = (body: unknown) => Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve(body) });
            if (init?.method === 'PUT') return json({});
            if (pathname !== '/api/urlaub/antraege/seite') return json({ warnungen: [] });
            const nr = Number(searchParams.get('seite'));
            abfragen.push(`${searchParams.get('status')} ${nr} ${searchParams.get('groesse')}`);
            if (searchParams.get('status') !== 'OFFEN') return json(seite([antrag(3, 'Petra Platzhalter', 'GENEHMIGT')]));
            return json(seite([nr === 0 ? antrag(1, 'Max Mustermann') : antrag(2, 'Erika Musterfrau')], 2, nr));
        });
        return abfragen;
    }

    it('lädt die nächste Seite dazu und zählt mit', async () => {
        const abfragen = stubbe();
        renderSeite();
        expect(await screen.findByText('Max Mustermann')).toBeInTheDocument();
        expect(screen.getByText('1 von 2 angezeigt')).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Mehr laden' }));
        expect(await screen.findByText('Erika Musterfrau')).toBeInTheDocument();
        expect(screen.getByText('Max Mustermann')).toBeInTheDocument();
        expect(screen.getByText('2 von 2 angezeigt')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Mehr laden' })).not.toBeInTheDocument();
        expect(abfragen).toEqual(['OFFEN 0 25', 'OFFEN 1 25']);
    });

    it('ein anderer Stand und eine Entscheidung beginnen wieder bei der ersten Seite', async () => {
        const abfragen = stubbe();
        renderSeite();
        await screen.findByText('Max Mustermann');
        fireEvent.click(screen.getByRole('button', { name: 'Mehr laden' }));
        await screen.findByText('Erika Musterfrau');
        fireEvent.click(screen.getAllByRole('button', { name: /Genehmigen/ })[0]);
        fireEvent.click(await within(screen.getByRole('dialog')).findByRole('button', { name: 'Genehmigen' }));
        expect(await screen.findByText('1 von 2 angezeigt')).toBeInTheDocument();
        fireEvent.click(screen.getByText('Offene Anträge'));
        fireEvent.click(await screen.findByRole('option', { name: 'Genehmigte Anträge' }));
        expect(await screen.findByText('Petra Platzhalter')).toBeInTheDocument();
        expect(screen.queryByText('Max Mustermann')).not.toBeInTheDocument();
        expect(abfragen).toEqual(['OFFEN 0 25', 'OFFEN 1 25', 'OFFEN 0 25', 'GENEHMIGT 0 25']);
    });

    it('zeigt am genehmigten Antrag, dass der Mitarbeiter ihn zurückziehen möchte, und kommt ohne Jahresurlaub aus', async () => {
        stubbeFetch((url) => Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve(url.startsWith('/api/urlaub/antraege/seite')
            ? seite([{ ...antrag(3, 'Petra Platzhalter', 'GENEHMIGT'), jahresUrlaub: null, rueckzugBeantragt: true }]) : { warnungen: [] }) }));
        renderSeite();
        expect(await screen.findByText('Zurückziehen beantragt')).toBeInTheDocument();
        expect(screen.queryByText(/Jahresurlaub/)).not.toBeInTheDocument();
    });
});
