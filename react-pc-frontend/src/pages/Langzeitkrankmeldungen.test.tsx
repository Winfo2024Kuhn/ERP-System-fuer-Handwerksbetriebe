/**
 * Vitest-Suite fuer die Desktop-Seite "Lange Krankheit".
 *
 * Prueft die Kernanforderungen aus dem Plan (Task 15, Abschnitt 5):
 * Karten rendern, Filterwechsel loest den richtigen Fetch aus, ein
 * API-Fehler zeigt einen Toast statt eines stillen console.error, der
 * 42-Tage-Hinweis erscheint in beiden Varianten (Rest-Tage bzw. ueberfaellig
 * mit "Auf Krankengeld umstellen"), und das Notiz-Label im Anlegen-Dialog
 * traegt den DSGVO-Hinweis.
 *
 * DSGVO: ausschliesslich Dummy-Daten (Max Mustermann & Co.), keine echten
 * Namen, keine Diagnosen.
 */
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, useLocation } from 'react-router-dom';
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import Langzeitkrankmeldungen from './Langzeitkrankmeldungen';
import { ToastProvider } from '../components/ui/toast';
import { ConfirmProvider } from '../components/ui/confirm-dialog';

function jsonResponse(body: unknown, status = 200): Response {
    return {
        ok: status >= 200 && status < 300,
        status,
        json: async () => body,
    } as Response;
}

const MELDUNG_LAUFEND = {
    id: 1,
    mitarbeiterId: 10,
    mitarbeiterName: 'Mustermann, Max',
    beginn: '2026-03-01',
    ende: null,
    status: 'LAUFEND',
    statusLabel: 'Läuft noch',
    lohnfortzahlungBis: '2026-04-11',
    notiz: null,
    version: 3,
    umstellungFaellig: false,
    aktuellePhaseTyp: 'LOHNFORTZAHLUNG',
    aktuellePhaseLabel: 'Lohnfortzahlung durch den Betrieb',
    restTageLohnfortzahlung: 12,
    heuteGeplanteStunden: null,
    geplanteRueckkehr: '2026-05-01',
    phasen: [],
    krankheitstageBis: '2026-03-20',
    bemFaellig: false,
    bemAngebotenAm: null,
    attestBestaetigtAm: null,
    urlaubInKrankheit: null,
    hinweise: [],
};

// Wie der Server nach Tag 42 antwortet: keine aktuelle Phase, dafür umstellungFaellig.
const MELDUNG_UEBERFAELLIG = {
    ...MELDUNG_LAUFEND,
    id: 2,
    mitarbeiterId: 11,
    mitarbeiterName: 'Beispiel, Erika',
    lohnfortzahlungBis: '2026-03-14',
    umstellungFaellig: true,
    aktuellePhaseTyp: null,
    aktuellePhaseLabel: null,
    restTageLohnfortzahlung: -3,
    geplanteRueckkehr: null,
};

function Adresse() {
    return <output data-testid="adresse">{useLocation().search}</output>;
}

function renderSeite(query = '') {
    return render(
        <MemoryRouter initialEntries={[`/langzeitkrankmeldungen${query}`]}>
            <ToastProvider>
                <ConfirmProvider>
                    <Langzeitkrankmeldungen />
                    <Adresse />
                </ConfirmProvider>
            </ToastProvider>
        </MemoryRouter>,
    );
}

describe('Langzeitkrankmeldungen', () => {
    let fetchMock: ReturnType<typeof vi.fn>;

    beforeEach(() => {
        fetchMock = vi.fn((input: RequestInfo | URL) => {
            const url = String(input);
            if (url.startsWith('/api/langzeitkrankmeldungen?status=')) {
                return Promise.resolve(jsonResponse([MELDUNG_LAUFEND, MELDUNG_UEBERFAELLIG]));
            }
            if (url === '/api/langzeitkrankmeldungen/vorschlaege') return Promise.resolve(jsonResponse([]));
            if (url === '/api/mitarbeiter') {
                return Promise.resolve(jsonResponse([{ id: 10, vorname: 'Max', nachname: 'Mustermann', aktiv: true }]));
            }
            if (url === '/api/zeitverwaltung/zeitkonten') {
                return Promise.resolve(jsonResponse([]));
            }
            return Promise.resolve(jsonResponse({ error: 'Unbekannte Route im Test' }, 404));
        });
        vi.stubGlobal('fetch', fetchMock);
    });

    afterEach(() => {
        vi.unstubAllGlobals();
        vi.restoreAllMocks();
    });

    it('rendert die Karten der geladenen Krankmeldungen', async () => {
        renderSeite();

        expect(await screen.findByText('Mustermann, Max')).toBeInTheDocument();
        expect(screen.getByText('Beispiel, Erika')).toBeInTheDocument();
    });

    it('laedt beim ersten Rendern die laufenden Krankmeldungen (Default-Filter)', async () => {
        renderSeite();
        await screen.findByText('Mustermann, Max');

        expect(fetchMock).toHaveBeenCalledWith('/api/langzeitkrankmeldungen?status=LAUFEND');
    });

    it('loest bei Filterwechsel einen neuen Fetch mit dem richtigen Status aus', async () => {
        const user = userEvent.setup();
        renderSeite();
        await screen.findByText('Mustermann, Max');

        await user.click(screen.getByText('Läuft noch'));
        const dropdown = await screen.findByRole('listbox');
        await user.click(within(dropdown).getByRole('option', { name: 'Abgeschlossen' }));

        await waitFor(() =>
            expect(fetchMock).toHaveBeenCalledWith('/api/langzeitkrankmeldungen?status=BEENDET'),
        );
    });

    it('zeigt einen Toast statt eines stillen Fehlers, wenn das Laden fehlschlaegt', async () => {
        fetchMock.mockImplementation((input: RequestInfo | URL) => {
            const url = String(input);
            if (url.startsWith('/api/langzeitkrankmeldungen?status=')) {
                return Promise.resolve(jsonResponse({ error: 'Serverfehler' }, 500));
            }
            return Promise.resolve(jsonResponse([]));
        });

        renderSeite();

        // Toast UND eigener Fehlerzustand zeigen bewusst denselben Sachverhalt --
        // gezielt auf den Toast pruefen (die eine Stelle, die garantiert
        // gerendert wird, sobald der Fehler passiert ist), nicht auf beide Treffer stossen.
        const toastContainer = await screen.findByTestId('toast-container');
        expect(within(toastContainer).getByText(/nicht geladen werden/i)).toBeInTheDocument();
    });

    it('sagt bei laufender Lohnfortzahlung, dass nichts zu tun ist', async () => {
        renderSeite();
        expect(await screen.findByText('Nichts zu tun. Der Betrieb zahlt noch bis 11.04.2026 Lohn.')).toBeInTheDocument();
    });

    // Nachbesserung Abschnitt 5, Befund 1 (BLOCKER): gestempelte/geplante
    // Stunden im Stufenplan-Vergleich muessen mit deutschem Komma erscheinen
    // ("4,5 h"), nicht mit englischem Punkt.
    it('zeigt gestempelte und geplante Stunden mit deutschem Komma statt englischem Punkt', async () => {
        const user = userEvent.setup();
        fetchMock.mockImplementation((input: RequestInfo | URL) => {
            const url = String(input);
            if (url.startsWith('/api/langzeitkrankmeldungen?status=')) {
                return Promise.resolve(jsonResponse([MELDUNG_LAUFEND]));
            }
            if (url === '/api/langzeitkrankmeldungen/1') {
                return Promise.resolve(jsonResponse({
                    ...MELDUNG_LAUFEND,
                    stufenplanTage: [
                        { datum: '2026-04-01', geplanteStunden: 4.5, gestempelteStunden: 5.5, ueberPlan: true },
                    ],
                }));
            }
            if (url === '/api/langzeitkrankmeldungen/vorschlaege') return Promise.resolve(jsonResponse([]));
            if (url === '/api/mitarbeiter') return Promise.resolve(jsonResponse([]));
            if (url === '/api/zeitverwaltung/zeitkonten') return Promise.resolve(jsonResponse([]));
            return Promise.resolve(jsonResponse({ error: 'Unbekannte Route im Test' }, 404));
        });

        renderSeite();
        await screen.findByText('Mustermann, Max');
        await user.click(screen.getByRole('button', { name: 'Details anzeigen' }));

        expect(await screen.findByText('5,5 h gestempelt, 4,5 h geplant')).toBeInTheDocument();
        expect(screen.queryByText(/5\.5 h gestempelt/)).not.toBeInTheDocument();
    });

    it('zeigt bei ueberschrittener Lohnfortzahlung das Enddatum und den Umstellen-Knopf', async () => {
        renderSeite();
        await screen.findByText('Beispiel, Erika');

        expect(screen.getByText(/Der Betrieb hat bis 14\.03\.2026 Lohn gezahlt/)).toBeInTheDocument();
        expect(screen.getByRole('button', { name: /Auf Krankengeld umstellen/ })).toBeInTheDocument();
        const karte = screen.getByText('Beispiel, Erika').closest('[data-meldung-id]') as HTMLElement;
        expect(within(karte).getByText('Lohnfortzahlung vorbei')).toBeInTheDocument();
    });

    it.each([
        ['41', { restTageLohnfortzahlung: 1 }, 'Bald umstellen: Der Betrieb zahlt nur noch bis 11.04.2026 Lohn. Ab diesem Tag kannst du hier auf Krankengeld umstellen.', false],
        ['42', { restTageLohnfortzahlung: 0 }, 'Heute zahlt der Betrieb zum letzten Mal Lohn. Ab morgen zahlt die Krankenkasse.', true],
        ['43', { umstellungFaellig: true, aktuellePhaseTyp: null, aktuellePhaseLabel: null, restTageLohnfortzahlung: -1 }, 'Der Betrieb hat bis 11.04.2026 Lohn gezahlt. Jetzt zahlt die Krankenkasse.', true],
    ])('Tag %s: Text und Umstellen-Knopf passen zum Stand', async (_tag, teil, text, mitKnopf) => {
        fetchMock.mockImplementation((input: RequestInfo | URL) => Promise.resolve(jsonResponse(
            String(input).startsWith('/api/langzeitkrankmeldungen?status=') ? [{ ...MELDUNG_LAUFEND, ...teil }] : [])));
        renderSeite();
        expect(await screen.findByText(text)).toBeInTheDocument();
        expect(screen.queryAllByRole('button', { name: 'Auf Krankengeld umstellen' })).toHaveLength(mitKnopf ? 1 : 0);
    });

    it('erklärt die Lohnfortzahlung im Seitenkopf', async () => {
        renderSeite();
        expect(await screen.findByText(/Der Betrieb zahlt 42 Tage weiter Lohn \(Lohnfortzahlung\)/)).toBeInTheDocument();
    });

    // Nachbesserung Abschnitt 5, Befund 3 (BLOCKER-nah): sobald status !==
    // 'LAUFEND' rendert die Karte gar keine Knoepfe mehr -- ein Fehlklick auf
    // "Wieder voll im Einsatz" liess sich dann nicht mehr rueckgaengig machen.
    // "Doch noch krank" ruft PUT .../{id}/oeffnen und erscheint NUR bei
    // status === 'BEENDET' (nicht bei LAUFEND und -- wie im Befund gefordert
    // -- nicht bei ABGEBROCHEN, das lehnt der Endpunkt laut Backend ohnehin ab).
    const MELDUNG_BEENDET = {
        ...MELDUNG_LAUFEND,
        id: 3,
        mitarbeiterId: 12,
        mitarbeiterName: 'Beispiel, Klaus',
        status: 'BEENDET' as const,
        statusLabel: 'Abgeschlossen',
        version: 5,
        aktuellePhaseTyp: null,
        aktuellePhaseLabel: null,
    };

    function stubMitDetailUndOeffnen(zusatz: Record<string, unknown> = {}) {
        fetchMock.mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
            const url = String(input);
            if (url.startsWith('/api/langzeitkrankmeldungen?status=')) {
                return Promise.resolve(jsonResponse([MELDUNG_LAUFEND, MELDUNG_BEENDET]));
            }
            if (url === '/api/langzeitkrankmeldungen/1') {
                return Promise.resolve(jsonResponse({ ...MELDUNG_LAUFEND, stufenplanTage: [] }));
            }
            if (url === '/api/langzeitkrankmeldungen/3') {
                return Promise.resolve(jsonResponse({ ...MELDUNG_BEENDET, stufenplanTage: [] }));
            }
            if (url === '/api/langzeitkrankmeldungen/3/oeffnen?version=5' && init?.method === 'PUT') {
                return Promise.resolve(jsonResponse(zusatz.oeffnenAntwort ?? { ...MELDUNG_BEENDET, status: 'LAUFEND' }, (zusatz.oeffnenStatus as number) ?? 200));
            }
            if (url === '/api/langzeitkrankmeldungen/vorschlaege') return Promise.resolve(jsonResponse([]));
            if (url === '/api/mitarbeiter') return Promise.resolve(jsonResponse([]));
            if (url === '/api/zeitverwaltung/zeitkonten') return Promise.resolve(jsonResponse([]));
            return Promise.resolve(jsonResponse({ error: 'Unbekannte Route im Test' }, 404));
        });
    }

    it('zeigt "Doch noch krank" nur bei einer abgeschlossenen Meldung, nicht bei einer laufenden', async () => {
        const user = userEvent.setup();
        stubMitDetailUndOeffnen();
        renderSeite();
        await screen.findByText('Mustermann, Max');

        const karteLaufend = screen.getByText('Mustermann, Max').closest('[data-meldung-id]') as HTMLElement;
        await user.click(within(karteLaufend).getByRole('button', { name: 'Details anzeigen' }));
        expect(within(karteLaufend).queryByRole('button', { name: 'Doch noch krank' })).not.toBeInTheDocument();

        const karteBeendet = screen.getByText('Beispiel, Klaus').closest('[data-meldung-id]') as HTMLElement;
        await user.click(within(karteBeendet).getByRole('button', { name: 'Details anzeigen' }));
        expect(await within(karteBeendet).findByRole('button', { name: 'Doch noch krank' })).toBeInTheDocument();
        // Bei BEENDET gibt es meist keine aktuelle Phase: kein leeres Schild, nur der Stand.
        const schilder = within(karteBeendet).getByTestId('schilder');
        expect(schilder.children).toHaveLength(1);
        expect(schilder).toHaveTextContent('Abgeschlossen');
    });

    describe('„Wieder voll im Einsatz“', () => {
        afterEach(() => { vi.useRealTimers(); });

        /** Öffnet den Dialog am 20.03.2026; `antwort` ist die Antwort auf PUT …/beenden. */
        async function oeffneBeenden(antwort: Response) {
            vi.useFakeTimers({ toFake: ['Date'] });
            vi.setSystemTime(new Date('2026-03-20T12:00:00'));
            const user = userEvent.setup();
            stubMitDetailUndOeffnen();
            const basis = fetchMock.getMockImplementation()!;
            fetchMock.mockImplementation((input: RequestInfo | URL, init?: RequestInit) =>
                (String(input).includes('/beenden') ? Promise.resolve(antwort) : basis(input, init)));
            renderSeite();
            const karte = (await screen.findByText('Mustermann, Max')).closest('[data-meldung-id]') as HTMLElement;
            await user.click(within(karte).getByRole('button', { name: 'Details anzeigen' }));
            await user.click(await within(karte).findByRole('button', { name: 'Wieder voll im Einsatz' }));
            return { user, dialog: await screen.findByRole('dialog', { name: 'Wieder voll im Einsatz' }) };
        }
        const listenAufrufe = () => fetchMock.mock.calls.filter(([url]) => String(url).includes('?status=')).length;

        it('schickt den Tag vor dem ersten Arbeitstag als Ende und lädt neu', async () => {
            const { user, dialog } = await oeffneBeenden(jsonResponse({}));
            const vorher = listenAufrufe();
            await user.click(within(dialog).getByRole('button', { name: 'Krankmeldung abschließen' }));
            await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/langzeitkrankmeldungen/1/beenden?ende=2026-03-19&version=3', { method: 'PUT' }));
            expect(await screen.findByText('Krankmeldung abgeschlossen.')).toBeInTheDocument();
            expect(screen.queryByRole('dialog', { name: 'Wieder voll im Einsatz' })).toBeNull();
            await waitFor(() => expect(listenAufrufe()).toBe(vorher + 1));
        });

        it('lässt nach einer Fehlerantwort Dialog und Eingabe stehen', async () => {
            const { user, dialog } = await oeffneBeenden(jsonResponse({ message: 'Der Monat ist schon abgeschlossen.' }, 400));
            await user.click(within(dialog).getByRole('button', { name: 'Erster Arbeitstag' }));
            await user.click(document.querySelector('[data-date="2026-03-17"]')!);
            await user.click(within(dialog).getByRole('button', { name: 'Krankmeldung abschließen' }));
            expect(await screen.findByText('Der Monat ist schon abgeschlossen.')).toBeInTheDocument();
            expect(within(dialog).getByText('Letzter Krankheitstag: 16.03.2026')).toBeInTheDocument();
            expect(within(dialog).getByRole('button', { name: 'Krankmeldung abschließen' })).toBeEnabled();
        });
    });

    it('nimmt eine Stufenplan-Zeile schon vor Ablauf der 42 Tage an', async () => {
        vi.useFakeTimers({ toFake: ['Date'] });
        vi.setSystemTime(new Date('2026-03-20T12:00:00'));
        try {
            const user = userEvent.setup();
            stubMitDetailUndOeffnen();
            const basis = fetchMock.getMockImplementation()!;
            const gesendet: unknown[] = [];
            fetchMock.mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
                if (!String(input).includes('/1/phasen')) return basis(input, init);
                gesendet.push(JSON.parse(String(init?.body)));
                return Promise.resolve(jsonResponse({ id: 9 }, 201));
            });
            renderSeite();
            const karte = (await screen.findByText('Mustermann, Max')).closest('[data-meldung-id]') as HTMLElement;
            await user.click(within(karte).getByRole('button', { name: 'Details anzeigen' }));
            const feld = await within(karte).findByRole('group', { name: 'ab' });
            await user.click(within(feld).getByRole('button'));
            await user.click(document.querySelector('[data-date="2026-03-23"]')!);
            await user.type(within(karte).getByLabelText('Stunden pro Tag'), '4');
            await user.click(within(karte).getByRole('button', { name: 'Zeile hinzufügen' }));
            await waitFor(() => expect(gesendet).toEqual([{ typ: 'WIEDEREINGLIEDERUNG', vonDatum: '2026-03-23', bisDatum: null, stundenProTag: 4 }]));
        } finally {
            vi.useRealTimers();
        }
    });

    it('"Doch noch krank" ruft PUT .../oeffnen mit der Version und laedt die Liste neu', async () => {
        const user = userEvent.setup();
        stubMitDetailUndOeffnen();
        renderSeite();
        await screen.findByText('Beispiel, Klaus');

        const karteBeendet = screen.getByText('Beispiel, Klaus').closest('[data-meldung-id]') as HTMLElement;
        await user.click(within(karteBeendet).getByRole('button', { name: 'Details anzeigen' }));
        await user.click(await within(karteBeendet).findByRole('button', { name: 'Doch noch krank' }));

        await waitFor(() =>
            expect(fetchMock).toHaveBeenCalledWith('/api/langzeitkrankmeldungen/3/oeffnen?version=5', { method: 'PUT' }),
        );
        const toastContainer = await screen.findByTestId('toast-container');
        expect(within(toastContainer).getByText(/wieder geöffnet/i)).toBeInTheDocument();
    });

    it('zeigt bei "Doch noch krank" die Server-Meldung im Toast, statt still zu scheitern', async () => {
        const user = userEvent.setup();
        stubMitDetailUndOeffnen({
            oeffnenAntwort: { error: 'Eine zurückgenommene Krankmeldung lässt sich nicht wieder öffnen. Bitte neu anlegen.' },
            oeffnenStatus: 400,
        });
        renderSeite();
        await screen.findByText('Beispiel, Klaus');

        const karteBeendet = screen.getByText('Beispiel, Klaus').closest('[data-meldung-id]') as HTMLElement;
        await user.click(within(karteBeendet).getByRole('button', { name: 'Details anzeigen' }));
        await user.click(await within(karteBeendet).findByRole('button', { name: 'Doch noch krank' }));

        const toastContainer = await screen.findByTestId('toast-container');
        expect(within(toastContainer).getByText(/Bitte neu anlegen/)).toBeInTheDocument();
    });

    it('traegt im Notiz-Label des Anlegen-Dialogs den Diagnose-Hinweis', async () => {
        const user = userEvent.setup();
        renderSeite();
        await screen.findByText('Mustermann, Max');

        await user.click(screen.getByRole('button', { name: 'Neue lange Krankheit' }));

        expect(
            await screen.findByText('Interne Notiz (bitte keine Diagnosen eintragen)'),
        ).toBeInTheDocument();
    });
});

/**
 * Issue #270: Das Tageslimit im Stufenplan kommt aus `aktuell.arbeitszeit` des
 * Zeitkontos (nicht flach), und „Auf Krankengeld umstellen" fragt den Beginn ab.
 */
describe('Langzeitkrankmeldungen - Stufenplan-Limit und Krankengeld-Beginn (#270)', () => {
    let fetchMock: ReturnType<typeof vi.fn>;
    beforeEach(() => {
        fetchMock = vi.fn();
        vi.stubGlobal('fetch', fetchMock);
    });
    afterEach(() => {
        vi.unstubAllGlobals();
    });

    const arbeitszeit = (stunden: number) => ({
        montagStunden: stunden, dienstagStunden: stunden, mittwochStunden: stunden, donnerstagStunden: stunden,
        freitagStunden: stunden - 0.5, samstagStunden: 0, sonntagStunden: 0, buchungStartZeit: '07:00', buchungEndeZeit: '16:00',
    });
    const zeitkonto = (mitarbeiterId: number, aktuell: unknown) => ({
        mitarbeiterId, mitarbeiterVersion: 1, mitarbeiterName: 'Mustermann, Max', fuehrtZeitkonto: true, eingerichtet: aktuell !== null,
        hinweis: null, aktuell, letzteVersion: aktuell, historie: aktuell ? [aktuell] : [],
    });

    function stubMitZeitkonten(zeitkonten: unknown[], phasenAntwort?: { status: number; body: unknown }) {
        const postBodies: unknown[] = [];
        fetchMock.mockImplementation((input: RequestInfo | URL, init?: RequestInit) => {
            const url = String(input);
            if (url.startsWith('/api/langzeitkrankmeldungen?status=')) {
                return Promise.resolve(jsonResponse([MELDUNG_LAUFEND, MELDUNG_UEBERFAELLIG]));
            }
            if (url === '/api/langzeitkrankmeldungen/1' || url === '/api/langzeitkrankmeldungen/2') {
                const meldung = url.endsWith('/1') ? MELDUNG_LAUFEND : MELDUNG_UEBERFAELLIG;
                return Promise.resolve(jsonResponse({ ...meldung, stufenplanTage: [] }));
            }
            if (url.startsWith('/api/langzeitkrankmeldungen/2/phasen?version=3') && init?.method === 'POST') {
                postBodies.push(JSON.parse(String(init.body)));
                const antwort = phasenAntwort ?? { status: 201, body: { id: 9 } };
                return Promise.resolve(jsonResponse(antwort.body, antwort.status));
            }
            if (url === '/api/langzeitkrankmeldungen/vorschlaege') return Promise.resolve(jsonResponse([]));
            if (url === '/api/mitarbeiter') return Promise.resolve(jsonResponse([]));
            if (url === '/api/zeitverwaltung/zeitkonten') return Promise.resolve(jsonResponse(zeitkonten));
            return Promise.resolve(jsonResponse({ error: 'Unbekannte Route im Test' }, 404));
        });
        return postBodies;
    }

    it('liest das Tageslimit aus aktuell.arbeitszeit statt „max. 0" zu zeigen', async () => {
        const user = userEvent.setup();
        stubMitZeitkonten([zeitkonto(10, { id: 1, version: 1, mitarbeiterId: 10, gueltigVon: '2026-01-01', gueltigBis: null, vorlageId: null, arbeitszeit: arbeitszeit(7.5) })]);
        renderSeite();
        await screen.findByText('Mustermann, Max');

        const karte = screen.getByText('Mustermann, Max').closest('[data-meldung-id]') as HTMLElement;
        await user.click(within(karte).getByRole('button', { name: 'Details anzeigen' }));

        expect(await within(karte).findByPlaceholderText('max. 7,5')).toBeInTheDocument();
        expect(within(karte).queryByPlaceholderText('max. 0')).not.toBeInTheDocument();
    });

    it('fällt ohne eingerichtete Arbeitszeit (aktuell = null) auf 8 Stunden zurück', async () => {
        const user = userEvent.setup();
        stubMitZeitkonten([zeitkonto(10, null)]);
        renderSeite();
        await screen.findByText('Mustermann, Max');

        const karte = screen.getByText('Mustermann, Max').closest('[data-meldung-id]') as HTMLElement;
        await user.click(within(karte).getByRole('button', { name: 'Details anzeigen' }));

        expect(await within(karte).findByPlaceholderText('max. 8')).toBeInTheDocument();
    });

    it('öffnet beim Umstellen einen Dialog mit dem Tag nach Ende der Lohnfortzahlung als Vorgabe', async () => {
        const user = userEvent.setup();
        const postBodies = stubMitZeitkonten([]);
        renderSeite();
        await screen.findByText('Beispiel, Erika');

        await user.click(screen.getByRole('button', { name: /Auf Krankengeld umstellen/ }));

        const dialog = await screen.findByRole('dialog', { name: 'Auf Krankengeld umstellen' });
        // Lohnfortzahlung bis 14.03.2026 → Vorgabe 15.03.2026
        expect(within(dialog).getByText(/Lohnfortzahlung bis 14\.03\.2026/)).toBeInTheDocument();
        expect(within(dialog).getByText('15.03.2026')).toBeInTheDocument();
        // Noch nichts gesendet, bis „Umstellen" bestätigt wird.
        expect(postBodies).toHaveLength(0);

        // Info-Knopf erklärt, dass die Lohnfortzahlung automatisch endet.
        await user.click(within(dialog).getByRole('button', { name: 'Mehr zu: Krankengeld ab' }));
        const info = await screen.findByRole('dialog', { name: 'Krankengeld ab' });
        expect(within(info).getByText(/endet automatisch am Tag vor dem gewählten Beginn/)).toBeInTheDocument();
        await user.keyboard('{Escape}');

        await user.click(within(dialog).getByRole('button', { name: 'Umstellen' }));

        await waitFor(() => expect(postBodies).toHaveLength(1));
        expect(postBodies[0]).toEqual({ typ: 'KRANKENGELD', vonDatum: '2026-03-15', bisDatum: null, stundenProTag: null });
        const toastContainer = await screen.findByTestId('toast-container');
        expect(within(toastContainer).getByText('Auf Krankengeld umgestellt.')).toBeInTheDocument();
    });

    it('zeigt beim Umstellen die Server-Meldung im Toast', async () => {
        const user = userEvent.setup();
        stubMitZeitkonten([], { status: 400, body: { error: 'Der Beginn liegt vor dem Beginn der Krankmeldung.' } });
        renderSeite();
        await screen.findByText('Beispiel, Erika');

        await user.click(screen.getByRole('button', { name: /Auf Krankengeld umstellen/ }));
        const dialog = await screen.findByRole('dialog', { name: 'Auf Krankengeld umstellen' });
        await user.click(within(dialog).getByRole('button', { name: 'Umstellen' }));

        const toastContainer = await screen.findByTestId('toast-container');
        expect(await within(toastContainer).findByText('Der Beginn liegt vor dem Beginn der Krankmeldung.')).toBeInTheDocument();
        // Der Dialog bleibt offen, damit das Datum korrigiert werden kann.
        expect(screen.getByRole('heading', { name: 'Auf Krankengeld umstellen' })).toBeInTheDocument();
    });
});

describe('Langzeitkrankmeldungen - geführter Ablauf', () => {
    let fetchMock: ReturnType<typeof vi.fn>;
    const VORSCHLAG = { mitarbeiterId: 10, mitarbeiterName: 'Max Mustermann', beginn: '2026-02-20', tage: 28 };

    beforeEach(() => {
        vi.useFakeTimers({ toFake: ['Date'] });
        vi.setSystemTime(new Date('2026-03-20T12:00:00'));
    });
    afterEach(() => { vi.useRealTimers(); vi.unstubAllGlobals(); });

    /** `antworten` gehen vor; Schlüssel ist „METHODE Adresse“. */
    function stub(antworten: Record<string, Response | (() => Response | Promise<Response>)> = {}, liste: unknown[] = [MELDUNG_LAUFEND]) {
        fetchMock = vi.fn((input: RequestInfo | URL, init?: RequestInit) => {
            const url = String(input);
            const antwort = antworten[`${init?.method ?? 'GET'} ${url}`];
            if (antwort) return Promise.resolve(typeof antwort === 'function' ? antwort() : antwort);
            if (url.includes('?status=')) return Promise.resolve(jsonResponse(liste));
            if (url === '/api/mitarbeiter') return Promise.resolve(jsonResponse([{ id: 10, vorname: 'Max', nachname: 'Mustermann', aktiv: true }]));
            if (/\/langzeitkrankmeldungen\/\d+$/.test(url)) return Promise.resolve(jsonResponse({ ...MELDUNG_LAUFEND, stufenplanTage: [] }));
            return Promise.resolve(jsonResponse([]));
        });
        vi.stubGlobal('fetch', fetchMock);
    }
    const formular = () => screen.findByRole('dialog', { name: 'Neue lange Krankheit' });

    it('öffnet aus dem Vorschlag das ausgefüllte Formular und holt danach die Vorschläge neu', async () => {
        const user = userEvent.setup();
        stub({ 'GET /api/langzeitkrankmeldungen/vorschlaege': () => jsonResponse([VORSCHLAG]) });
        renderSeite();
        expect(await screen.findByText('Max Mustermann ist seit 20.02.2026 krank (28 Tage).')).toBeInTheDocument();
        await user.click(screen.getByRole('button', { name: 'Neue lange Krankheit für Max Mustermann' }));
        const dialog = await formular();
        expect(await within(dialog).findByText('Mustermann, Max')).toBeInTheDocument();
        expect(within(dialog).getByText('20.02.2026')).toBeInTheDocument();
        // 42 Tage ab Beginn
        expect(within(dialog).getByText('02.04.2026')).toBeInTheDocument();
        await user.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/langzeitkrankmeldungen', expect.objectContaining({
            method: 'POST', body: JSON.stringify({ mitarbeiterId: 10, beginn: '2026-02-20', lohnfortzahlungBis: '2026-04-02', notiz: null }),
        })));
        await waitFor(() => expect(fetchMock.mock.calls.filter(([url]) => String(url).endsWith('/vorschlaege'))).toHaveLength(2));
    });

    it('meldet, wenn die Vorschläge nicht laden, und zeigt die Liste trotzdem', async () => {
        stub({ 'GET /api/langzeitkrankmeldungen/vorschlaege': jsonResponse({}, 500) });
        renderSeite();
        expect(await screen.findByText('Die Vorschläge für lange Krankheiten konnten nicht geladen werden.')).toBeInTheDocument();
        expect(await screen.findByText('Mustermann, Max')).toBeInTheDocument();
    });

    it('klappt die neue lange Krankheit nach dem Speichern auf, samt Hinweisen des Servers', async () => {
        const user = userEvent.setup();
        stub({
            'POST /api/langzeitkrankmeldungen': jsonResponse({ id: 1 }, 201),
            'GET /api/langzeitkrankmeldungen/1': () => jsonResponse({ ...MELDUNG_LAUFEND, stufenplanTage: [], hinweise: ['Der Februar 2026 ist abgeschlossen. Dort fehlen 3 Krankheitstage.'] }),
        });
        renderSeite('?neu=1&mitarbeiterId=10&beginn=2026-02-20');
        const dialog = await formular();
        await within(dialog).findByText('Mustermann, Max');
        await user.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        expect(await screen.findByText('Der Februar 2026 ist abgeschlossen. Dort fehlen 3 Krankheitstage.')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Details schließen' })).toBeInTheDocument();
    });

    it('zeigt beim Zurücknehmen den Grund des Servers, wenn ein Monat abgeschlossen ist', async () => {
        const user = userEvent.setup();
        stub({ 'PUT /api/langzeitkrankmeldungen/1/abbrechen?version=3': jsonResponse({ message: 'Der Februar 2026 ist abgeschlossen.' }, 409) });
        renderSeite();
        await user.click(await screen.findByRole('button', { name: 'Details anzeigen' }));
        await user.click(await screen.findByRole('button', { name: 'Zurücknehmen' }));
        expect(await screen.findByText(/Die automatisch eingetragenen Krankheitstage werden gelöscht\. Zurückgegebener Urlaub zählt wieder als Urlaub\./)).toBeInTheDocument();
        await user.click(await screen.findByRole('button', { name: 'Ja, zurücknehmen' }));
        expect(within(await screen.findByRole('dialog', { name: 'Nicht gespeichert' })).getByText('Der Februar 2026 ist abgeschlossen.')).toBeInTheDocument();
    });

    it('Link ?neu=1 öffnet das ausgefüllte Formular und räumt die Adresse auf', async () => {
        stub();
        renderSeite('?neu=1&mitarbeiterId=10&beginn=2026-02-20');
        const dialog = await formular();
        expect(await within(dialog).findByText('Mustermann, Max')).toBeInTheDocument();
        expect(within(dialog).getByText('20.02.2026')).toBeInTheDocument();
        expect(screen.getByTestId('adresse')).toBeEmptyDOMElement();
    });

    it('Link ?meldungId klappt die Meldung auf, auch wenn sie im Filter fehlt', async () => {
        const beendet = { ...MELDUNG_LAUFEND, id: 12, mitarbeiterName: 'Beispiel, Klaus', status: 'BEENDET', statusLabel: 'Abgeschlossen', ende: '2026-03-10', aktuellePhaseTyp: null, stufenplanTage: [] };
        stub({ 'GET /api/langzeitkrankmeldungen/12': jsonResponse(beendet) });
        renderSeite('?meldungId=12');
        const karte = (await screen.findByText('Beispiel, Klaus')).closest('[data-meldung-id]') as HTMLElement;
        expect(await within(karte).findByRole('button', { name: 'Doch noch krank' })).toBeInTheDocument();
        expect(within(karte).getByText('letzter Krankheitstag: 10.03.2026')).toBeInTheDocument();
        expect(within(karte).queryByText(/geplante Rückkehr/)).toBeNull();
        expect(screen.getByText('Mustermann, Max')).toBeInTheDocument();
        expect(screen.getByTestId('adresse')).toBeEmptyDOMElement();
    });

    it('Link auf eine Meldung aus der Liste zeigt sie nur einmal, aufgeklappt', async () => {
        stub();
        renderSeite('?meldungId=1');
        expect(await screen.findByText('Verlauf')).toBeInTheDocument();
        await waitFor(() => expect(document.querySelectorAll('[data-meldung-id="1"]')).toHaveLength(1));
    });

    it('sagt, wenn es die verlinkte Meldung nicht gibt', async () => {
        stub({ 'GET /api/langzeitkrankmeldungen/99': jsonResponse({ message: 'Krankmeldung nicht gefunden.' }, 404) });
        renderSeite('?meldungId=99');
        expect(await screen.findByText('Krankmeldung nicht gefunden.')).toBeInTheDocument();
    });

    it('meldet einen Serverfehler beim Aufklappen mit dem Satz des Servers', async () => {
        const user = userEvent.setup();
        stub({ 'GET /api/langzeitkrankmeldungen/1': jsonResponse({ message: 'Gerade nicht erreichbar.' }, 500) });
        renderSeite();
        await user.click(await screen.findByRole('button', { name: 'Details anzeigen' }));
        expect(await screen.findByText('Gerade nicht erreichbar.')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Details anzeigen' })).toHaveAttribute('aria-expanded', 'false');
    });

    const MIT_URLAUB = { ...MELDUNG_LAUFEND, bemFaellig: true, urlaubInKrankheit: { tage: 5, von: '2026-03-09', bis: '2026-03-13' } };

    it('gibt Urlaub erst nach der Rückfrage zurück und zeigt den neuen Stand', async () => {
        const user = userEvent.setup();
        stub({
            'POST /api/langzeitkrankmeldungen/1/urlaub-zurueckgeben?version=3': jsonResponse({}),
            'GET /api/langzeitkrankmeldungen/1': jsonResponse({ ...MELDUNG_LAUFEND, version: 4, attestBestaetigtAm: '2026-03-20', stufenplanTage: [] }),
        }, [MIT_URLAUB]);
        renderSeite();
        const knopf = await screen.findByRole('button', { name: 'Attest liegt vor, Urlaub zurückgeben' });
        await user.click(knopf);
        await user.click(within(await screen.findByRole('dialog', { name: 'Liegt das Attest vor?' })).getByRole('button', { name: 'Abbrechen' }));
        expect(fetchMock.mock.calls.some(([url]) => String(url).includes('urlaub-zurueckgeben'))).toBe(false);
        await user.click(knopf);
        await user.click(within(await screen.findByRole('dialog', { name: 'Liegt das Attest vor?' })).getByRole('button', { name: 'Urlaub zurückgeben' }));
        expect(await screen.findByText('Urlaub zurückgegeben.')).toBeInTheDocument();
        expect(await screen.findByText(/Attest bestätigt am 20\.03\.2026/)).toBeInTheDocument();
    });

    it('merkt sich das Gespräch', async () => {
        const user = userEvent.setup();
        stub({
            'POST /api/langzeitkrankmeldungen/1/gespraech-angeboten?version=3': jsonResponse({}),
            'GET /api/langzeitkrankmeldungen/1': jsonResponse({ ...MELDUNG_LAUFEND, bemAngebotenAm: '2026-03-20', stufenplanTage: [] }),
        }, [MIT_URLAUB]);
        renderSeite();
        await user.click(await screen.findByRole('button', { name: 'Gespräch angeboten' }));
        expect(await screen.findByText('Gespräch angeboten am 20.03.2026.')).toBeInTheDocument();
    });

    it('zeigt bei 409 den Grund des Servers, z. B. einen abgeschlossenen Monat', async () => {
        const user = userEvent.setup();
        stub({ 'POST /api/langzeitkrankmeldungen/1/gespraech-angeboten?version=3': jsonResponse({ message: 'Der März 2026 ist abgeschlossen.' }, 409) }, [MIT_URLAUB]);
        renderSeite();
        await user.click(await screen.findByRole('button', { name: 'Gespräch angeboten' }));
        expect(within(await screen.findByRole('dialog', { name: 'Nicht gespeichert' })).getByText('Der März 2026 ist abgeschlossen.')).toBeInTheDocument();
    });

    it('hat in der aufgeklappten Karte höchstens einen roten Hauptknopf', async () => {
        const user = userEvent.setup();
        stub({}, [{ ...MELDUNG_UEBERFAELLIG, id: 1, bemFaellig: true }]);
        stubDetail({ ...MELDUNG_UEBERFAELLIG, id: 1, bemFaellig: true, stufenplanTage: [] });
        renderSeite();
        await user.click(await screen.findByRole('button', { name: 'Details anzeigen' }));
        await screen.findByRole('button', { name: 'Zeile hinzufügen' });
        const karte = document.querySelector('[data-meldung-id="1"]')!;
        const rote = [...karte.querySelectorAll('button')].filter((k) => k.className.split(' ').includes('bg-rose-600'));
        expect(rote.map((k) => k.textContent)).toEqual(['Auf Krankengeld umstellen']);
    });

    function stubDetail(detail: unknown) {
        const basis = fetchMock.getMockImplementation()!;
        fetchMock.mockImplementation((input: RequestInfo | URL, init?: RequestInit) =>
            (String(input) === '/api/langzeitkrankmeldungen/1' ? Promise.resolve(jsonResponse(detail)) : basis(input, init)));
    }

    it('hält den Krankengeld-Dialog während des Speicherns offen', async () => {
        const user = userEvent.setup();
        let fertig: (res: Response) => void = () => {};
        stub({ 'POST /api/langzeitkrankmeldungen/2/phasen?version=3': () => new Promise<Response>((ok) => { fertig = ok; }) }, [MELDUNG_UEBERFAELLIG]);
        renderSeite();
        await user.click(await screen.findByRole('button', { name: 'Auf Krankengeld umstellen' }));
        const dialog = await screen.findByRole('dialog', { name: 'Auf Krankengeld umstellen' });
        await user.click(within(dialog).getByRole('button', { name: 'Umstellen' }));
        await user.keyboard('{Escape}');
        await user.click(within(dialog).getByRole('button', { name: 'Fenster schließen' }));
        expect(dialog).toBeInTheDocument();
        fertig(jsonResponse({}, 201));
        await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Auf Krankengeld umstellen' })).toBeNull());
    });
});
