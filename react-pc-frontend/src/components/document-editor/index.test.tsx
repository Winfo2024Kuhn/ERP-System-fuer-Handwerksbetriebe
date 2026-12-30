import type { ComponentProps, Ref } from 'react';
import { createRef } from 'react';
import { render, screen, waitFor, fireEvent, act, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { MemoryRouter, useSearchParams } from 'react-router-dom';
import type { Editor } from '@tiptap/core';
import { ToastProvider } from '../ui/toast';
import { ConfirmProvider } from '../ui/confirm-dialog';
import { useDatensatzLock } from '../lock/useDatensatzLock';
import DocumentEditor from './index';
import { DOKUMENT_MIT_STEUER } from './steuer/steuerTestHilfe';
import { scrolleMittigInDenBlick } from '../../lib/scrollInDenBlick';
import type { DocumentEditorHandle } from './types';
import { heuteIso } from '../../lib/datum';
import { kopfAktion } from './kopfleisteTestHilfe';

// Die Scroll-Rechnung selbst ist in lib/scrollInDenBlick.test.ts geprüft.
vi.mock('../../lib/scrollInDenBlick', () => ({ scrolleMittigInDenBlick: vi.fn() }));

// DSGVO: ausschliesslich Dummy-Daten.
const ALTE_ADRESSE = 'Max Mustermann\nMusterweg 1\n12345 Musterstadt';
const NEUE_ADRESSE = 'Max Mustermann\nNeue Gasse 7\n54321 Beispielstadt';

// Bewusst "heute": Beim endgueltigen Versand fragt der Editor nach dem Datum,
// wenn das gespeicherte nicht heute ist (DokumentDatumWahl). Mit "heute" bleibt
// die Frage weg und die Tests hier zielen nur auf ihr eigenes Thema.
const HEUTE_ISO = heuteIso();

const dokumentAntwort = {
    id: 1,
    typ: 'RECHNUNG',
    dokumentNummer: 'RE-2026/08/00001',
    datum: HEUTE_ISO,
    betreff: 'Dachsanierung',
    betragNetto: 1000,
    htmlInhalt: '',
    // Bewusst ohne Bloecke: der Test zielt auf die Kopfdaten, und ohne
    // Textbloecke braucht es keine Tiptap-Instanzen in jsdom.
    positionenJson: JSON.stringify({ blocks: [], globalRabatt: 0 }),
    kundenName: 'Max Mustermann',
    kundennummer: 'K-4711',
    rechnungsadresse: ALTE_ADRESSE,
    rechnungsadresseOverride: ALTE_ADRESSE,
    ...DOKUMENT_MIT_STEUER,
    gebucht: false,
    storniert: false,
    zahlungszielTage: 14,
};

// DSGVO: Dummy-Artikeldaten, keine Personenbezuege.
const ARTIKEL_TREFFER = [
    {
        id: 7, produktname: 'T-Stahl', abmessung: '40 x 40 x 5',
        kurzbeschreibung: 'T-Stahl 40x40 Lager',
        beschreibung: '<p>T-Stahl 40 x 40 x 5 mm, verzinkt</p>',
        positionsEinheit: 'lfm', positionsEinzelpreis: 8.4, preisHinweis: 'OK',
    },
    {
        id: 8, produktname: 'Vierkantrohr', abmessung: '40 x 40 x 2',
        positionsEinheit: 'lfm', preisHinweis: 'KEIN_PREIS',
    },
];

/** Alle PUT-Bodies, mit denen das Dokument gespeichert wurde. */
function speicherAufrufe(fetchMock: ReturnType<typeof mockFetch>): Array<Record<string, unknown>> {
    return fetchMock.mock.calls
        .filter(call => {
            const url = call[0] as string;
            const init = call[1] as RequestInit | undefined;
            return typeof url === 'string'
                && url === '/api/ausgangs-dokumente/1'
                && init?.method === 'PUT';
        })
        .map(call => JSON.parse((call[1] as RequestInit).body as string));
}

/** Anzahl der angeforderten Vorschau-PDFs. */
function vorschauAufrufe(fetchMock: ReturnType<typeof mockFetch>): number {
    return fetchMock.mock.calls.filter(call => call[0] === '/api/dokument-generator/preview').length;
}

function jsonAntwort(body: unknown) {
    return Promise.resolve({
        ok: true,
        status: 200,
        json: () => Promise.resolve(body),
        text: () => Promise.resolve(JSON.stringify(body)),
    });
}

/**
 * `dokumentAbweichung` erlaubt Tests, das geladene Dokument punktuell zu
 * veraendern (z.B. `digitalAngenommen: true` fuer den gesperrten Zustand),
 * ohne den restlichen Mock-Aufbau zu duplizieren.
 */
function mockFetch(dokumentAbweichung: Record<string, unknown> = {}) {
    const dokument = { ...dokumentAntwort, ...dokumentAbweichung };
    return vi.fn((url: string, init?: RequestInit) => {
        if (url === '/api/ausgangs-dokumente/1' && init?.method === 'PUT') {
            const gesendet = JSON.parse(init.body as string);
            // Server antwortet mit dem gespeicherten Stand.
            return jsonAntwort({ ...dokument, ...gesendet });
        }
        if (url === '/api/ausgangs-dokumente/1') {
            return jsonAntwort(dokument);
        }
        if (url === '/api/dokument-generator/preview') {
            return Promise.resolve({
                ok: true,
                status: 200,
                blob: () => Promise.resolve(new Blob(['%PDF-1.4'], { type: 'application/pdf' })),
            });
        }
        if (url.startsWith('/api/formulare/templates/selection')) {
            return jsonAntwort({ templateName: null });
        }
        if (url.startsWith('/api/artikel/filteroptionen')) {
            // Contract von ArtikelSuche.tsx: herstellverfahren/fertigungszustand,
            // nicht produktlinien/werkstoffe/profilformen.
            return jsonAntwort({ herstellverfahren: [], fertigungszustand: [] });
        }
        if (url.startsWith('/api/artikel/werkstoffe')) {
            // Eigenes Array-Ergebnis, damit es nicht versehentlich vom
            // /api/artikel-Catch-all (Paging-Objekt) verschluckt wird.
            return jsonAntwort([]);
        }
        if (url.startsWith('/api/artikel')) {
            return jsonAntwort({ artikel: ARTIKEL_TREFFER, gesamt: 2, seite: 0, seitenGroesse: 20 });
        }
        // Textbausteine, Leistungen, Arbeitszeitarten, Abrechnungsverlauf, ...
        return jsonAntwort([]);
    });
}

function renderEditor(props: Partial<ComponentProps<typeof DocumentEditor>> = {}) {
    return render(
        <MemoryRouter initialEntries={['/dokumente/1']}>
            <ConfirmProvider>
                <ToastProvider>
                    <DocumentEditor dokumentId={1} onClose={() => { }} {...props} />
                </ToastProvider>
            </ConfirmProvider>
        </MemoryRouter>
    );
}

/** Wie renderEditor, aber mit einem Ref auf das imperative Handle (Task 7a). */
function renderEditorMitRef(
    ref: Ref<DocumentEditorHandle>,
    props: Partial<ComponentProps<typeof DocumentEditor>> = {}
) {
    return render(
        <MemoryRouter initialEntries={['/dokumente/1']}>
            <ConfirmProvider>
                <ToastProvider>
                    <DocumentEditor ref={ref} dokumentId={1} onClose={() => { }} {...props} />
                </ToastProvider>
            </ConfirmProvider>
        </MemoryRouter>
    );
}

/**
 * Der X-Knopf in der Kopfzeile (DocumentEditorHeader.tsx). Traegt seit
 * Design-Review Abschnitt 7-2 (Befund 4) `aria-label="Editor schließen"` --
 * vorher war er nur ueber `container.querySelector('button')` (erster Button
 * im Baum) erreichbar, siehe Kontext-Log fuer die Begruendung.
 */
function xKnopf(container: HTMLElement): HTMLElement {
    return within(container).getByRole('button', { name: 'Editor schließen' });
}

/** Alle Requests an die Datensatz-Lock-Endpunkte. */
function lockAufrufe(fetchMock: ReturnType<typeof mockFetch>): string[] {
    return fetchMock.mock.calls
        .map(call => call[0] as string)
        .filter(url => typeof url === 'string' && url.includes('/datensatz-locks/'));
}

/** Wie mockFetch, aber der PUT ans Dokument schlaegt serverseitig fehl. */
function mockFetchMitFehlschlagendemSpeichern() {
    const basis = mockFetch();
    return vi.fn((url: string, init?: RequestInit) => {
        if (url === '/api/ausgangs-dokumente/1' && init?.method === 'PUT') {
            return Promise.resolve({
                ok: false,
                status: 500,
                statusText: 'Internal Server Error',
                text: () => Promise.resolve('Serverfehler beim Speichern.'),
                json: () => Promise.resolve({}),
            });
        }
        return basis(url, init);
    });
}

/**
 * Mini-Nachbau der fuer Nachbesserung 1 relevanten Verdrahtung aus
 * DocumentEditorPage.tsx (gehoert Abschnitt 7a, hier NICHT importiert, nur
 * nachgebaut -- die echte Seite zieht Router/Toast/Lock-Bausteine mit, die
 * fuer DIESEN Test nicht noetig sind): liest dokumentId aus der URL und
 * haelt darueber das Seiten-Lock per useDatensatzLock. Damit laesst sich
 * pruefen, ob der Editor der Seite eine neu angelegte Id tatsaechlich ueber
 * den Router mitteilt -- nur dann sieht dieser Wrapper sie und akquiriert.
 *
 * Abweichung Design-/Code-Review Abschnitt 7-2 (Befund 5): frueher auf den
 * VORGAENGER-Hook (aeltere, mittlerweile abgeloeste Sperr-Route) nachgebaut
 * -- der wird zusammen mit seinem Modal in Abschnitt 8 komplett geloescht,
 * dieser Test haette dann sofort gebrochen. Jetzt auf useDatensatzLock
 * (`/api/datensatz-locks/...`) umgestellt, exakt dieselbe Aussage.
 */
function SeiteMitSeitenLock(props: Omit<ComponentProps<typeof DocumentEditor>, 'dokumentId'>) {
    const [searchParams] = useSearchParams();
    const roh = searchParams.get('dokumentId');
    const dokumentId = roh ? Number(roh) : undefined;
    useDatensatzLock('AUSGANG', dokumentId);
    return <DocumentEditor {...props} dokumentId={dokumentId} />;
}

function renderNeuesDokumentMitSeitenLock(props: Partial<ComponentProps<typeof DocumentEditor>> = {}) {
    return render(
        <MemoryRouter initialEntries={['/dokument-editor']}>
            <ConfirmProvider>
                <ToastProvider>
                    <SeiteMitSeitenLock onClose={() => { }} {...props} />
                </ToastProvider>
            </ConfirmProvider>
        </MemoryRouter>
    );
}

/**
 * Stubbt das Anlegen eines neuen Dokuments (id 42) samt einem serverseitig
 * PLAUSIBLEN Lock-Verfall: bleiben Acquire/Heartbeat laenger als
 * STALE_AFTER_MS aus, antwortet der naechste PUT mit 409 -- genau das
 * Verhalten von DatensatzLockService. Nur so beweist der Test etwas: eine
 * Stub, die PUT immer erlaubt, wuerde den eigentlichen Fehler (Seite pingt
 * nie, weil sie die neue Id nie sieht) nicht aufdecken.
 */
function mockFetchNeuesDokument() {
    const STALE_AFTER_MS = 90_000;
    let dokument: Record<string, unknown> | null = null;
    let letzterHeartbeatMs: number | null = null;
    const pingen = () => { letzterHeartbeatMs = Date.now(); };

    return vi.fn((url: string, init?: RequestInit) => {
        if (url === '/api/ausgangs-dokumente' && init?.method === 'POST') {
            const dto = JSON.parse(init.body as string);
            dokument = {
                id: 42,
                typ: dto.typ,
                dokumentNummer: 'RE-2026/09/00042',
                datum: dto.datum,
                betreff: dto.betreff,
                betragNetto: dto.betragNetto,
                htmlInhalt: dto.htmlInhalt,
                positionenJson: dto.positionenJson,
                ...DOKUMENT_MIT_STEUER,
                gebucht: false,
                storniert: false,
            };
            // Backend haelt das Lock beim Anlegen schon fuer den Ersteller,
            // siehe AusgangsGeschaeftsDokumentController.create.
            pingen();
            return jsonAntwort(dokument);
        }
        if (url === '/api/datensatz-locks/AUSGANG/42/acquire' && init?.method === 'POST') {
            pingen();
            return jsonAntwort({
                status: 'ACQUIRED', holderUserId: 1, holderDisplayName: 'Max Mustermann',
                acquiredAt: new Date().toISOString(), lastHeartbeatAt: new Date().toISOString(),
            });
        }
        if (url === '/api/datensatz-locks/AUSGANG/42/heartbeat' && init?.method === 'POST') {
            pingen();
            return jsonAntwort({
                status: 'ACQUIRED', holderUserId: 1, holderDisplayName: 'Max Mustermann',
                acquiredAt: new Date().toISOString(), lastHeartbeatAt: new Date().toISOString(),
            });
        }
        if (url === '/api/ausgangs-dokumente/42' && init?.method === 'PUT') {
            const veraltetSeitMs = letzterHeartbeatMs == null ? Infinity : Date.now() - letzterHeartbeatMs;
            if (veraltetSeitMs > STALE_AFTER_MS) {
                return Promise.resolve({
                    ok: false,
                    status: 409,
                    statusText: 'Conflict',
                    headers: new Headers({ 'content-type': 'text/plain' }),
                    text: () => Promise.resolve('Dokument wird gerade von einem anderen Benutzer bearbeitet.'),
                });
            }
            const gesendet = JSON.parse(init.body as string);
            dokument = { ...dokument, ...gesendet };
            return jsonAntwort(dokument);
        }
        if (url === '/api/ausgangs-dokumente/42') {
            return jsonAntwort(dokument ?? {});
        }
        if (url === '/api/dokument-generator/preview') {
            return Promise.resolve({
                ok: true,
                status: 200,
                blob: () => Promise.resolve(new Blob(['%PDF-1.4'], { type: 'application/pdf' })),
            });
        }
        if (url.startsWith('/api/formulare/templates/selection')) {
            return jsonAntwort({ templateName: null });
        }
        return jsonAntwort([]);
    });
}

/** Adresse ueber den Inline-Editor aendern und bestaetigen. */
async function adresseAendern(user: ReturnType<typeof userEvent.setup>, neueAdresse: string) {
    await user.click(screen.getByTitle('Rechnungsadresse für dieses Dokument bearbeiten'));
    const textarea = await screen.findByRole('textbox', { name: /Rechnungsadresse bearbeiten/i });
    await user.clear(textarea);
    await user.paste(neueAdresse);
    await user.click(screen.getByRole('button', { name: /Übernehmen/i }));
}

describe('DocumentEditor – Rechnungsadresse', () => {
    let fetchMock: ReturnType<typeof mockFetch>;

    beforeEach(() => {
        fetchMock = mockFetch();
        global.fetch = fetchMock as unknown as typeof fetch;
        // jsdom kennt keine Blob-URLs.
        global.URL.createObjectURL = vi.fn(() => `blob:vorschau-${Math.random()}`);
        global.URL.revokeObjectURL = vi.fn();
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('speichert die geänderte Adresse und nicht den Stand davor', async () => {
        // Regression: handleSave las `kontextDaten` aus einer eingefrorenen
        // useCallback-Closure. Da eine reine Adressänderung keine der Deps
        // berührt, ging die Adresse VOR der Änderung ans Backend.
        const user = userEvent.setup();
        renderEditor();

        // Grosszuegiger Timeout: der Initial-Load laeuft ueber mehrere
        // sequentielle Fetch-Roundtrips.
        await waitFor(() => expect(screen.getByText(/Musterweg 1/)).toBeInTheDocument(), { timeout: 3000 });

        await adresseAendern(user, NEUE_ADRESSE);
        await user.click(screen.getByRole('button', { name: /^Speichern/i }));

        await waitFor(() => expect(speicherAufrufe(fetchMock).length).toBeGreaterThan(0));
        const letzterBody = speicherAufrufe(fetchMock).at(-1)!;
        expect(letzterBody.rechnungsadresseOverride).toBe(NEUE_ADRESSE);
    });

    it('rendert die Vorschau nach dem Speichern neu', async () => {
        const user = userEvent.setup();
        renderEditor();

        // Grosszuegiger Timeout: der Initial-Load laeuft ueber mehrere
        // sequentielle Fetch-Roundtrips.
        await waitFor(() => expect(screen.getByText(/Musterweg 1/)).toBeInTheDocument(), { timeout: 3000 });
        await waitFor(() => expect(vorschauAufrufe(fetchMock)).toBeGreaterThan(0));

        const vorDemSpeichern = vorschauAufrufe(fetchMock);

        await adresseAendern(user, NEUE_ADRESSE);
        await user.click(screen.getByRole('button', { name: /^Speichern/i }));

        await waitFor(() => expect(vorschauAufrufe(fetchMock)).toBeGreaterThan(vorDemSpeichern));
    });

    it('meldet eine unbestätigte Adressänderung als ungespeichert', async () => {
        const user = userEvent.setup();
        renderEditor();

        // Grosszuegiger Timeout: der Initial-Load laeuft ueber mehrere
        // sequentielle Fetch-Roundtrips.
        await waitFor(() => expect(screen.getByText(/Musterweg 1/)).toBeInTheDocument(), { timeout: 3000 });
        await adresseAendern(user, NEUE_ADRESSE);

        expect(await screen.findByText(/^Ungespeichert$/)).toBeInTheDocument();
    });

    it('löst bei unveränderter Adresse kein Speichern aus', async () => {
        // "Übernehmen" ohne echte Änderung darf die Adressvererbung vom
        // Vorgang nicht kappen und kein Dirty-Flag setzen.
        const user = userEvent.setup();
        renderEditor();

        // Grosszuegiger Timeout: der Initial-Load laeuft ueber mehrere
        // sequentielle Fetch-Roundtrips.
        await waitFor(() => expect(screen.getByText(/Musterweg 1/)).toBeInTheDocument(), { timeout: 3000 });
        await adresseAendern(user, ALTE_ADRESSE);

        // Positiv-Anker zuerst, damit die Negativ-Assertion nicht bloss zu
        // frueh greift: die Adresse steht unveraendert da.
        expect(await screen.findByText(/Musterweg 1/)).toBeInTheDocument();
        expect(screen.queryByText(/^Ungespeichert$/)).not.toBeInTheDocument();
        expect(speicherAufrufe(fetchMock)).toHaveLength(0);
    });
});

/** Das Zahlungsziel-Feld in der Summenzeile (SummenFooter). */
function zahlungszielFeld(): HTMLElement {
    return screen.getByTitle('Zahlungsziel in Tagen');
}

/** Alle POST-Bodies, mit denen ein neues Dokument angelegt wurde. */
function anlageAufrufe(fetchMock: ReturnType<typeof mockFetchNeuesDokument>): Array<Record<string, unknown>> {
    return fetchMock.mock.calls
        .filter(call => call[0] === '/api/ausgangs-dokumente' && (call[1] as RequestInit | undefined)?.method === 'POST')
        .map(call => JSON.parse((call[1] as RequestInit).body as string));
}

/**
 * Laesst Fake-Timer in kleinen Schritten laufen: der Initial-Load ist eine
 * Kette aus mehreren Fetches und React-Commits, die ein einzelner Flush nicht
 * immer komplett abbildet. Fuer das Warten AUF etwas gibt es
 * `warteMitFakeTimern`; diese Funktion ist fuer das begrenzte Nachfassen da,
 * bevor gezeigt wird, dass etwas NICHT passiert.
 */
async function zeitVergehenLassen(schritte = 20) {
    for (let i = 0; i < schritte; i++) {
        await act(async () => { await vi.advanceTimersByTimeAsync(10); });
    }
}

/**
 * Wartet, bis die Zusicherung haelt — der Ersatz fuer `waitFor` bei laufenden
 * Fake-Timern: Testing Library erkennt nur Jests Fake-Timer und wartet sonst
 * auf echte Zeit, die hier nie vergeht.
 */
async function warteMitFakeTimern(pruefung: () => void, versuche = 60) {
    for (let i = 0; i < versuche; i++) {
        try {
            pruefung();
            return;
        } catch {
            await act(async () => { await vi.advanceTimersByTimeAsync(10); });
        }
    }
    pruefung();
}

/** Tippt ein Zahlungsziel und schließt die Eingabe mit Enter ab. */
function zahlungszielEingeben(wert: string) {
    fireEvent.change(zahlungszielFeld(), { target: { value: wert } });
    fireEvent.keyDown(zahlungszielFeld(), { key: 'Enter' });
}

/** Beantwortet die Rückfrage, die ab neun Tagen erscheint. */
async function rueckfrageBeantworten(tage: number, antwort: 'ja' | 'abbrechen') {
    const name = antwort === 'ja' ? `Ja, ${tage} Tage` : 'Abbrechen';
    fireEvent.click(await screen.findByRole('button', { name }));
}

describe('DocumentEditor – Zahlungsziel', () => {
    // Regression: handleSave schickte `zahlungszielTage` weder im PUT noch im
    // POST mit, und eine reine Zahlungsziel-Aenderung galt nicht als
    // ungespeichert. Im versendeten PDF stand das neue Zahlungsziel, in der
    // Datenbank (Offene Posten, Mahnwesen) blieb das alte.
    //
    // Die Eingabe wird erst beim Abschluss uebernommen (Enter oder Feld
    // verlassen) und ab neun Tagen nachgefragt -- siehe `zahlungszielEingeben`
    // und `rueckfrageBeantworten`.
    let fetchMock: ReturnType<typeof mockFetch>;

    beforeEach(() => {
        fetchMock = mockFetch();
        global.fetch = fetchMock as unknown as typeof fetch;
        global.URL.createObjectURL = vi.fn(() => `blob:vorschau-${Math.random()}`);
        global.URL.revokeObjectURL = vi.fn();
    });

    afterEach(() => {
        vi.useRealTimers();
        vi.restoreAllMocks();
    });

    it('schickt das geänderte Zahlungsziel beim Speichern mit (PUT)', async () => {
        const user = userEvent.setup();
        renderEditor();
        // Positiv-Anker: das gespeicherte Zahlungsziel des Dokuments steht da.
        await waitFor(() => expect(zahlungszielFeld()).toHaveValue('14'), { timeout: 3000 });

        zahlungszielEingeben('30');
        await rueckfrageBeantworten(30, 'ja');
        // Anker auf den Editor-Zustand, nicht auf das Feld: der Entwurf im Feld
        // zeigt die 30 schon beim Tippen, uebernommen ist sie erst danach.
        expect(await screen.findByText(/^Ungespeichert$/)).toBeInTheDocument();

        await user.click(screen.getByRole('button', { name: /^Speichern/i }));

        await waitFor(() => expect(speicherAufrufe(fetchMock).length).toBeGreaterThan(0));
        expect(speicherAufrufe(fetchMock).at(-1)!.zahlungszielTage).toBe(30);
    });

    it('meldet eine reine Zahlungsziel-Änderung als ungespeichert', async () => {
        renderEditor();
        await waitFor(() => expect(zahlungszielFeld()).toHaveValue('14'), { timeout: 3000 });

        zahlungszielEingeben('30');
        await rueckfrageBeantworten(30, 'ja');

        expect(await screen.findByText(/^Ungespeichert$/)).toBeInTheDocument();
    });

    it('übernimmt nichts, wenn die Rückfrage abgebrochen wird', async () => {
        renderEditor();
        await waitFor(() => expect(zahlungszielFeld()).toHaveValue('14'), { timeout: 3000 });

        zahlungszielEingeben('30');
        await rueckfrageBeantworten(30, 'abbrechen');

        await waitFor(() => expect(zahlungszielFeld()).toHaveValue('14'));
        expect(screen.queryByText(/^Ungespeichert$/)).not.toBeInTheDocument();
        expect(speicherAufrufe(fetchMock)).toHaveLength(0);
    });

    it('übernimmt bis acht Tage ohne Rückfrage', async () => {
        renderEditor();
        await waitFor(() => expect(zahlungszielFeld()).toHaveValue('14'), { timeout: 3000 });

        zahlungszielEingeben('5');

        expect(await screen.findByText(/^Ungespeichert$/)).toBeInTheDocument();
        expect(zahlungszielFeld()).toHaveValue('5');
        expect(screen.queryByRole('button', { name: 'Ja, 5 Tage' })).not.toBeInTheDocument();
    });

    it('weist ein zu großes Zahlungsziel mit einer Meldung ab', async () => {
        renderEditor();
        await waitFor(() => expect(zahlungszielFeld()).toHaveValue('14'), { timeout: 3000 });

        zahlungszielEingeben('400');

        expect(await screen.findByText(/zwischen 1 und 365 Tagen/i)).toBeInTheDocument();
        await waitFor(() => expect(zahlungszielFeld()).toHaveValue('14'));
        expect(screen.queryByText(/^Ungespeichert$/)).not.toBeInTheDocument();
        expect(speicherAufrufe(fetchMock)).toHaveLength(0);
    });

    it('weist ein Zahlungsziel unter einem Tag mit einer Meldung ab', async () => {
        renderEditor();
        await waitFor(() => expect(zahlungszielFeld()).toHaveValue('14'), { timeout: 3000 });

        zahlungszielEingeben('0');

        expect(await screen.findByText(/zwischen 1 und 365 Tagen/i)).toBeInTheDocument();
        await waitFor(() => expect(zahlungszielFeld()).toHaveValue('14'));
        expect(speicherAufrufe(fetchMock)).toHaveLength(0);
    });

    it('schickt ein vor dem ersten Speichern geändertes Zahlungsziel beim Anlegen mit (POST)', async () => {
        const neuFetch = mockFetchNeuesDokument();
        global.fetch = neuFetch as unknown as typeof fetch;
        renderNeuesDokumentMitSeitenLock();

        await screen.findByTitle('Zahlungsziel in Tagen');
        zahlungszielEingeben('21');
        await rueckfrageBeantworten(21, 'ja');
        // Anker auf den Editor-Zustand (siehe PUT-Test oben).
        expect(await screen.findByText(/^Ungespeichert$/)).toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', { name: /^Speichern/i }));

        await waitFor(() => expect(anlageAufrufe(neuFetch)).toHaveLength(1));
        expect(anlageAufrufe(neuFetch)[0].zahlungszielTage).toBe(21);
    });

    it('übernimmt ein vor dem Kontext-Load eingetipptes Zahlungsziel (keine Rückdrehung durch die späte Antwort)', async () => {
        // Ein neues Dokument ist sofort bedienbar, waehrend loadKontext noch
        // laedt. Tippt der Nutzer in dieser Zeit ein Zahlungsziel, darf die
        // spaete Projekt-Antwort es nicht auf den Kunden-Standard zurueckdrehen
        // — wie bei der Rechnungsadresse (adresseUserEditedRef).
        const projekt = {
            id: 7, auftragsnummer: 'P-2026-007', bauvorhaben: 'Dachsanierung',
            kundennummer: 'K-4711', kunde: 'Max Mustermann', kundenId: 5,
            kundeDto: { name: 'Max Mustermann', zahlungsziel: 30, kundenEmails: [] },
        };
        const basis = mockFetchNeuesDokument();
        let kontextAntwortFreigeben = () => { };
        let kontextAntwortGelesen = false;
        const neuFetch = vi.fn((url: string, init?: RequestInit) => {
            if (url !== '/api/projekte/7') return basis(url, init);
            return new Promise(resolve => {
                kontextAntwortFreigeben = () => resolve({
                    ok: true,
                    status: 200,
                    json: () => {
                        kontextAntwortGelesen = true;
                        return Promise.resolve(projekt);
                    },
                });
            });
        }) as unknown as ReturnType<typeof mockFetchNeuesDokument>;
        global.fetch = neuFetch as unknown as typeof fetch;
        renderNeuesDokumentMitSeitenLock({ projektId: 7 });

        await screen.findByTitle('Zahlungsziel in Tagen');
        zahlungszielEingeben('21');
        await rueckfrageBeantworten(21, 'ja');
        // Anker auf den Editor-Zustand (siehe PUT-Test oben).
        expect(await screen.findByText(/^Ungespeichert$/)).toBeInTheDocument();

        await act(async () => {
            kontextAntwortFreigeben();
            // Makrotask-Grenze: die ganze await-Kette in loadKontext laeuft vorher ab.
            await new Promise(resolve => setTimeout(resolve, 0));
        });
        // Positiv-Anker: die spaete Antwort wurde tatsaechlich verarbeitet.
        expect(kontextAntwortGelesen).toBe(true);
        expect(zahlungszielFeld()).toHaveValue('21');

        fireEvent.click(screen.getByRole('button', { name: /^Speichern/i }));
        await waitFor(() => expect(anlageAufrufe(neuFetch)).toHaveLength(1));
        expect(anlageAufrufe(neuFetch)[0].zahlungszielTage).toBe(21);
    });

    it('erfindet beim Anlegen kein Zahlungsziel, solange keins bekannt ist', async () => {
        // Ohne Projekt, Anfrage oder Kunde kennt der Editor kein Zahlungsziel
        // und zeigt nur seinen Standard an. Der darf nicht still gespeichert
        // werden: dann uebernimmt das Backend beim Anlegen den Kunden-Standard,
        // statt den Editor-Standard fuer einen gepflegten Wert zu halten.
        const neuFetch = mockFetchNeuesDokument();
        global.fetch = neuFetch as unknown as typeof fetch;
        renderNeuesDokumentMitSeitenLock();

        // Unverändert gibt es keinen Speichern-Knopf; Strg+S speichert trotzdem.
        fireEvent.keyDown(window, { key: 's', ctrlKey: true });

        await waitFor(() => expect(anlageAufrufe(neuFetch)).toHaveLength(1));
        expect(anlageAufrufe(neuFetch)[0]).not.toHaveProperty('zahlungszielTage');
    });

    it('speichert eine reine Zahlungsziel-Änderung automatisch (Auto-Save)', async () => {
        vi.useFakeTimers();
        renderEditor();
        await warteMitFakeTimern(() => expect(zahlungszielFeld()).toHaveValue('14'));

        zahlungszielEingeben('5');
        // Auto-Save prueft alle 10 s.
        await act(async () => { await vi.advanceTimersByTimeAsync(10_000); });

        await warteMitFakeTimern(() => expect(speicherAufrufe(fetchMock).at(-1)?.zahlungszielTage).toBe(5));
    });

    it('löst bei einem zurückgetippten Zahlungsziel kein Speichern aus', async () => {
        // Getippt wird ueber mehrere Zwischenstaende: am Ende steht wieder der
        // gespeicherte Wert. Bliebe das Dokument trotzdem als geaendert
        // markiert, liefe der Auto-Save — bei einem noch nie gespeicherten
        // Dokument legte er es samt Nummernkreis an, ohne dass sich fachlich
        // etwas geaendert hat.
        vi.useFakeTimers();
        fetchMock = mockFetch({ zahlungszielTage: 5 });
        global.fetch = fetchMock as unknown as typeof fetch;

        renderEditor();
        await warteMitFakeTimern(() => expect(zahlungszielFeld()).toHaveValue('5'));

        zahlungszielEingeben('3');
        // Positiv-Anker: der Zwischenwert IST eine Aenderung.
        await warteMitFakeTimern(() => expect(screen.getByText(/^Ungespeichert$/)).toBeInTheDocument());
        zahlungszielEingeben('5');

        await act(async () => { await vi.advanceTimersByTimeAsync(10_000); });
        await zeitVergehenLassen();

        expect(screen.queryByText(/^Ungespeichert$/)).not.toBeInTheDocument();
        expect(speicherAufrufe(fetchMock)).toHaveLength(0);
    });

    it('speichert ein während des Speicherns erneut geändertes Zahlungsziel nach, danach Ruhe', async () => {
        // Die Antwort des ersten PUT darf die zweite Aenderung nicht als
        // gespeichert abhaken (Lost Update). Ist alles gespeichert, darf der
        // Auto-Save aber auch nicht endlos weiter speichern.
        vi.useFakeTimers();
        const basis = mockFetch();
        let putAbrufe = 0;
        let erstenPutFreigeben = () => { };
        fetchMock = vi.fn((url: string, init?: RequestInit) => {
            if (url !== '/api/ausgangs-dokumente/1' || init?.method !== 'PUT') return basis(url, init);
            putAbrufe++;
            if (putAbrufe > 1) return basis(url, init);
            return new Promise(resolve => {
                erstenPutFreigeben = () => resolve(basis(url, init));
            });
        }) as unknown as ReturnType<typeof mockFetch>;
        global.fetch = fetchMock as unknown as typeof fetch;

        renderEditor();
        await warteMitFakeTimern(() => expect(zahlungszielFeld()).toHaveValue('14'));

        zahlungszielEingeben('5');
        fireEvent.click(screen.getByRole('button', { name: /^Speichern/i }));
        await warteMitFakeTimern(() => expect(speicherAufrufe(fetchMock)).toHaveLength(1));
        // Der erste PUT haengt noch: jetzt erneut aendern.
        zahlungszielEingeben('3');
        await act(async () => { erstenPutFreigeben(); });
        await zeitVergehenLassen();

        await act(async () => { await vi.advanceTimersByTimeAsync(10_000); });
        await warteMitFakeTimern(
            () => expect(speicherAufrufe(fetchMock).map(body => body.zahlungszielTage)).toEqual([5, 3]),
        );

        await act(async () => { await vi.advanceTimersByTimeAsync(10_000); });
        await zeitVergehenLassen();
        expect(speicherAufrufe(fetchMock)).toHaveLength(2);
    });

    it('nimmt nach einem Speichern mit Zwischenänderung den gespeicherten Wert als Bezug', async () => {
        // Gespeichert wurde 3, angezeigt wird 2. Tippt der Nutzer auf den Wert
        // von VOR dem Speichern (5) zurueck, ist das eine Aenderung gegenueber
        // der Datenbank — sonst verschwaende "Ungespeichert" und Rechnung und
        // Faelligkeit liefen auseinander.
        vi.useFakeTimers();
        const basis = mockFetch({ zahlungszielTage: 5 });
        let putAbrufe = 0;
        let erstenPutFreigeben = () => { };
        fetchMock = vi.fn((url: string, init?: RequestInit) => {
            if (url !== '/api/ausgangs-dokumente/1' || init?.method !== 'PUT') return basis(url, init);
            putAbrufe++;
            if (putAbrufe > 1) return basis(url, init);
            return new Promise(resolve => {
                erstenPutFreigeben = () => resolve(basis(url, init));
            });
        }) as unknown as ReturnType<typeof mockFetch>;
        global.fetch = fetchMock as unknown as typeof fetch;

        renderEditor();
        await warteMitFakeTimern(() => expect(zahlungszielFeld()).toHaveValue('5'));

        zahlungszielEingeben('3');
        fireEvent.click(screen.getByRole('button', { name: /^Speichern/i }));
        await warteMitFakeTimern(() => expect(speicherAufrufe(fetchMock)).toHaveLength(1));
        zahlungszielEingeben('2');
        await act(async () => { erstenPutFreigeben(); });
        await zeitVergehenLassen();

        // Zurueck auf 5: das ist der Stand VOR dem Speichern, nicht der in der
        // Datenbank (3).
        zahlungszielEingeben('5');
        await act(async () => { await vi.advanceTimersByTimeAsync(10_000); });

        await warteMitFakeTimern(() => expect(speicherAufrufe(fetchMock).at(-1)?.zahlungszielTage).toBe(5));
    });

    it('meldet ein frisch geladenes Dokument mit abgeleitetem Zahlungsziel nicht als geändert', async () => {
        // Ohne eigenen Wert zeigt der Editor den Kunden-Standard. Das ist kein
        // Nutzer-Eingriff: kein "Ungespeichert", kein Auto-Save.
        vi.useFakeTimers();
        const basis = mockFetch({ kundeId: 5, zahlungszielTage: null });
        fetchMock = vi.fn((url: string, init?: RequestInit) => url === '/api/kunden/5'
            ? jsonAntwort({ id: 5, name: 'Max Mustermann', kundennummer: 'K-4711', zahlungsziel: 30 })
            : basis(url, init));
        global.fetch = fetchMock as unknown as typeof fetch;

        renderEditor();
        // Positiv-Anker: der Kunden-Standard ist angekommen (vor dem Laden stehen 8 Tage da).
        await warteMitFakeTimern(() => expect(zahlungszielFeld()).toHaveValue('30'));

        await act(async () => { await vi.advanceTimersByTimeAsync(10_000); });
        await zeitVergehenLassen();

        expect(screen.queryByText(/^Ungespeichert$/)).not.toBeInTheDocument();
        expect(speicherAufrufe(fetchMock)).toHaveLength(0);
    });

    // Mit ?projektId=…&dokumentId=… bzw. ?anfrageId=…&dokumentId=… (ProjektEditor,
    // DokumentHierarchie) holen loadKontext und loadDokument denselben Datensatz
    // parallel. Kam die Antwort von loadKontext zuletzt an, stand der Kunden-
    // Standard statt des gespeicherten Zahlungsziels im Editor – und ginge beim
    // Speichern jetzt in die Datenbank.
    it.each([
        {
            quelle: 'Projekt',
            props: { projektId: 7 },
            dokument: { projektId: 7 },
            url: '/api/projekte/7',
            antwort: {
                id: 7, auftragsnummer: 'P-2026-007', bauvorhaben: 'Dachsanierung',
                kundennummer: 'K-4711', kunde: 'Max Mustermann', kundenId: 5,
                kundeDto: { name: 'Max Mustermann', zahlungsziel: 30, kundenEmails: [] },
            },
        },
        {
            quelle: 'Anfrage',
            props: { anfrageId: 9 },
            dokument: { anfrageId: 9 },
            url: '/api/anfragen/9',
            antwort: {
                id: 9, anfragesnummer: 'AN-2026-009', bauvorhaben: 'Dachsanierung',
                kundennummer: 'K-4711', kundenName: 'Max Mustermann', kundenId: 5,
                zahlungsziel: 30, kundenEmails: [],
            },
        },
    ])('überschreibt das gespeicherte Zahlungsziel nicht mit einer verspäteten $quelle-Antwort', async ({ props, dokument, url, antwort }) => {
        const basis = mockFetch(dokument);
        let abrufe = 0;
        let kontextAntwortFreigeben = () => { };
        let kontextAntwortGelesen = false;
        fetchMock = vi.fn((aufgerufeneUrl: string, init?: RequestInit) => {
            if (aufgerufeneUrl !== url) return basis(aufgerufeneUrl, init);
            abrufe++;
            // Der erste Abruf stammt aus loadKontext: dessen Effekt steht vor
            // loadDokument, und nur loadDokument wartet vorher auf das Dokument.
            if (abrufe > 1) return jsonAntwort(antwort);
            return new Promise(resolve => {
                kontextAntwortFreigeben = () => resolve({
                    ok: true,
                    status: 200,
                    json: () => {
                        kontextAntwortGelesen = true;
                        return Promise.resolve(antwort);
                    },
                });
            });
        }) as unknown as ReturnType<typeof mockFetch>;
        global.fetch = fetchMock as unknown as typeof fetch;

        const user = userEvent.setup();
        renderEditor(props);
        await waitFor(() => expect(zahlungszielFeld()).toHaveValue('14'), { timeout: 3000 });

        await act(async () => {
            kontextAntwortFreigeben();
            // Makrotask-Grenze: die ganze await-Kette in loadKontext laeuft vorher ab.
            await new Promise(resolve => setTimeout(resolve, 0));
        });
        // Positiv-Anker: die verspaetete Antwort wurde tatsaechlich verarbeitet.
        expect(kontextAntwortGelesen).toBe(true);
        expect(zahlungszielFeld()).toHaveValue('14');

        // Unverändert gibt es keinen Speichern-Knopf; Strg+S speichert trotzdem.
        await user.keyboard('{Control>}s{/Control}');
        await waitFor(() => expect(speicherAufrufe(fetchMock).length).toBeGreaterThan(0));
        expect(speicherAufrufe(fetchMock).at(-1)!.zahlungszielTage).toBe(14);
    });
});

describe('DocumentEditor – Material einfügen', () => {
    let fetchMock: ReturnType<typeof mockFetch>;

    beforeEach(() => {
        fetchMock = mockFetch();
        global.fetch = fetchMock as unknown as typeof fetch;
        // jsdom kennt keine Blob-URLs.
        global.URL.createObjectURL = vi.fn(() => `blob:vorschau-${Math.random()}`);
        global.URL.revokeObjectURL = vi.fn();
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    /** Oeffnet das Material-Auswahlfenster ueber den Knopf in der Kopfzeile. */
    async function materialFensterOeffnen(user: ReturnType<typeof userEvent.setup>) {
        await screen.findByRole('button', { name: 'Einfügen' });
        await kopfAktion(user, 'Einfügen', 'Material');
    }

    it('öffnet über den Material-Knopf das Auswahlfenster', async () => {
        const user = userEvent.setup();
        renderEditor();

        await waitFor(() => expect(screen.getByText(/Musterweg 1/)).toBeInTheDocument(), { timeout: 3000 });
        await materialFensterOeffnen(user);

        expect(await screen.findByText('Material auswählen')).toBeInTheDocument();
    });

    it('speichert die Materialauswahl als SERVICE-Block mit artikelId', async () => {
        const user = userEvent.setup();
        renderEditor();

        await waitFor(() => expect(screen.getByText(/Musterweg 1/)).toBeInTheDocument(), { timeout: 3000 });
        await materialFensterOeffnen(user);

        await user.click(await screen.findByLabelText('T-Stahl auswählen'));
        await user.clear(screen.getByLabelText('Menge für T-Stahl'));
        await user.type(screen.getByLabelText('Menge für T-Stahl'), '12');
        await user.click(screen.getByRole('button', { name: /Übernehmen/i }));

        await user.click(screen.getByRole('button', { name: /^Speichern/i }));

        await waitFor(() => expect(speicherAufrufe(fetchMock).length).toBeGreaterThan(0));
        const gespeichert = speicherAufrufe(fetchMock).at(-1)!;
        const bloecke = JSON.parse(gespeichert.positionenJson as string).blocks;
        const material = bloecke.find((b: Record<string, unknown>) => b.artikelId === 7);

        expect(material).toMatchObject({
            type: 'SERVICE',
            title: 'T-Stahl 40x40 Lager',
            description: '<p>T-Stahl 40 x 40 x 5 mm, verzinkt</p>',
            quantity: 12,
            unit: 'lfm',
            price: 8.4,
            artikelId: 7,
        });
    });

    it('übernimmt einen Artikel ohne ermittelbaren Preis mit price 0', async () => {
        // ARTIKEL_TREFFER[1] (id 8) hat bewusst kein positionsEinzelpreis -
        // deckt den Fallback in ArtikelAuswahlDialog.tsx ab, der einen
        // fehlenden Preis zu 0 macht statt die Position zu verwerfen.
        const user = userEvent.setup();
        renderEditor();

        await waitFor(() => expect(screen.getByText(/Musterweg 1/)).toBeInTheDocument(), { timeout: 3000 });
        await materialFensterOeffnen(user);

        await user.click(await screen.findByLabelText('Vierkantrohr auswählen'));
        await user.click(screen.getByRole('button', { name: /Übernehmen/i }));

        await user.click(screen.getByRole('button', { name: /^Speichern/i }));

        await waitFor(() => expect(speicherAufrufe(fetchMock).length).toBeGreaterThan(0));
        const gespeichert = speicherAufrufe(fetchMock).at(-1)!;
        const bloecke = JSON.parse(gespeichert.positionenJson as string).blocks;
        const material = bloecke.find((b: Record<string, unknown>) => b.artikelId === 8);

        expect(material).toMatchObject({
            type: 'SERVICE',
            title: 'Vierkantrohr 40 x 40 x 2',
            // Ohne gepflegten Kundentext baut das Auswahlfenster einen aus den
            // Stammdaten - sonst druckte das PDF ersatzweise den title, also die
            // Innensicht (siehe kundentext.ts).
            description: '<p>Vierkantrohr, 40 x 40 x 2 mm</p>',
            unit: 'lfm',
            price: 0,
            artikelId: 8,
        });
    });

    it('übernimmt mehrere Artikel in einem Rutsch, fortlaufend in Auswahlreihenfolge', async () => {
        // Regression-Schutz fuer die im Code begruendete Entscheidung, ALLE
        // Bloecke ueber einen einzigen insertBlocksBeforeClosure-Aufruf
        // einzufuegen statt wiederholt addBlock aufzurufen: Ein wiederholter
        // addBlock-Aufruf wuerde bei jedem Schritt auf einem veralteten
        // blocks-State rechnen und die Positionsnummern durcheinanderbringen.
        const user = userEvent.setup();
        renderEditor();

        await waitFor(() => expect(screen.getByText(/Musterweg 1/)).toBeInTheDocument(), { timeout: 3000 });
        await materialFensterOeffnen(user);

        await user.click(await screen.findByLabelText('T-Stahl auswählen'));
        await user.click(screen.getByLabelText('Vierkantrohr auswählen'));
        await user.click(screen.getByRole('button', { name: /Übernehmen/i }));

        await user.click(screen.getByRole('button', { name: /^Speichern/i }));

        await waitFor(() => expect(speicherAufrufe(fetchMock).length).toBeGreaterThan(0));
        const gespeichert = speicherAufrufe(fetchMock).at(-1)!;
        const bloecke = JSON.parse(gespeichert.positionenJson as string).blocks;
        const materialArtikelIds = bloecke
            .filter((b: Record<string, unknown>) => b.type === 'SERVICE' && b.artikelId != null)
            .map((b: Record<string, unknown>) => b.artikelId);

        expect(materialArtikelIds).toEqual([7, 8]);
    });

    it('schließt das Fenster nach dem Übernehmen', async () => {
        const user = userEvent.setup();
        renderEditor();

        await waitFor(() => expect(screen.getByText(/Musterweg 1/)).toBeInTheDocument(), { timeout: 3000 });
        await materialFensterOeffnen(user);
        await user.click(await screen.findByLabelText('T-Stahl auswählen'));
        await user.click(screen.getByRole('button', { name: /Übernehmen/i }));

        await waitFor(() => expect(screen.queryByText('Material auswählen')).not.toBeInTheDocument());
    });

    it('zeigt den Material-Knopf bei digital angenommenem Dokument nicht', async () => {
        fetchMock = mockFetch({ digitalAngenommen: true });
        global.fetch = fetchMock as unknown as typeof fetch;

        renderEditor();

        await waitFor(() => expect(screen.getByText(/Musterweg 1/)).toBeInTheDocument(), { timeout: 3000 });
        expect(screen.queryByRole('button', { name: 'Material' })).not.toBeInTheDocument();
    });
});

describe('DocumentEditor – kein eigenes Lock mehr', () => {
    // Regression: der Editor hatte frueher einen zweiten, nie gestoppten
    // Heartbeat auf der alten, mittlerweile abgeloesten Sperr-Route UND ein
    // eigenes Acquire, zusaetzlich zum Lock-Hook der Seite. Beides ist raus
    // -- der Editor haelt und beruehrt gar kein Lock mehr, das macht
    // ausschliesslich die Seite (useDatensatzLock, anderer Task).
    let fetchMock: ReturnType<typeof mockFetch>;

    beforeEach(() => {
        fetchMock = mockFetch();
        global.fetch = fetchMock as unknown as typeof fetch;
        global.URL.createObjectURL = vi.fn(() => `blob:vorschau-${Math.random()}`);
        global.URL.revokeObjectURL = vi.fn();
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('sendet nach Mount und Unmount keinen Request an einen Datensatz-Lock-Endpunkt', async () => {
        const { unmount } = renderEditor();
        await waitFor(() => expect(screen.getByText(/Musterweg 1/)).toBeInTheDocument(), { timeout: 3000 });

        // Kurze Pause: ein sofortiger Heartbeat-Ping direkt nach dem Mount
        // (so verhielt sich die fruehere zweite Lock-Schleife) haette hier
        // laengst gefeuert.
        await new Promise(resolve => setTimeout(resolve, 50));
        unmount();

        expect(lockAufrufe(fetchMock)).toEqual([]);
    });
});

describe('DocumentEditor – readOnly-Prop', () => {
    let fetchMock: ReturnType<typeof mockFetch>;

    beforeEach(() => {
        fetchMock = mockFetch();
        global.fetch = fetchMock as unknown as typeof fetch;
        global.URL.createObjectURL = vi.fn(() => `blob:vorschau-${Math.random()}`);
        global.URL.revokeObjectURL = vi.fn();
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('verhaelt sich wie ein gesperrtes Dokument (kein Material-Knopf, kein Speichern)', async () => {
        renderEditor({ readOnly: true });

        await waitFor(() => expect(screen.getByText(/Musterweg 1/)).toBeInTheDocument(), { timeout: 3000 });
        expect(screen.queryByRole('button', { name: 'Material' })).not.toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /^Speichern/i })).not.toBeInTheDocument();
    });
});

describe('DocumentEditor – "Gebucht"-Badge (Design-Review Abschnitt 7-2, Befund 1)', () => {
    // Regression: das Badge haengte bisher an isLocked, das AUCH bei
    // Fremdsperre/eigenem "Fertig"/Sperrfehler true ist -- "Gebucht" heisst
    // in diesem Produkt "in der Buchhaltung erfasst" und stand faelschlich
    // auf einem Dokument mit gebucht=false (dokumentAntwort.gebucht ist
    // ueberall in dieser Datei false, siehe oben).
    let fetchMock: ReturnType<typeof mockFetch>;

    beforeEach(() => {
        global.URL.createObjectURL = vi.fn(() => `blob:vorschau-${Math.random()}`);
        global.URL.revokeObjectURL = vi.fn();
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('zeigt "Gebucht" NICHT bei Fremdsperre (readOnly=true), obwohl isLocked dadurch true wird', async () => {
        fetchMock = mockFetch();
        global.fetch = fetchMock as unknown as typeof fetch;
        renderEditor({ readOnly: true });

        await waitFor(() => expect(screen.getByText(/Musterweg 1/)).toBeInTheDocument(), { timeout: 3000 });
        expect(screen.queryByText('Gebucht')).not.toBeInTheDocument();
    });

    it('zeigt "Gebucht" weiterhin fuer eine tatsaechlich gebuchte Rechnung', async () => {
        fetchMock = mockFetch({ gebucht: true });
        global.fetch = fetchMock as unknown as typeof fetch;
        renderEditor();

        await waitFor(() => expect(screen.getByText(/Musterweg 1/)).toBeInTheDocument(), { timeout: 3000 });
        expect(screen.getByText('Gebucht')).toBeInTheDocument();
    });

    it('zeigt "Gebucht" NICHT fuer ein storniertes Dokument (eigenes Badge "Storniert")', async () => {
        fetchMock = mockFetch({ storniert: true });
        global.fetch = fetchMock as unknown as typeof fetch;
        renderEditor();

        await waitFor(() => expect(screen.getByText(/Musterweg 1/)).toBeInTheDocument(), { timeout: 3000 });
        expect(screen.queryByText('Gebucht')).not.toBeInTheDocument();
        expect(screen.getByText('Storniert')).toBeInTheDocument();
    });
});

describe('DocumentEditor – Tab schließen (X-Button-Ablauf)', () => {
    let fetchMock: ReturnType<typeof mockFetch>;

    beforeEach(() => {
        fetchMock = mockFetch();
        global.fetch = fetchMock as unknown as typeof fetch;
        global.URL.createObjectURL = vi.fn(() => `blob:vorschau-${Math.random()}`);
        global.URL.revokeObjectURL = vi.fn();
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('haelt die Reihenfolge speichern -> onLockFreigeben -> window.close ein', async () => {
        const user = userEvent.setup();
        const reihenfolge: string[] = [];

        const basisFetch = mockFetch();
        fetchMock = vi.fn((url: string, init?: RequestInit) => {
            if (url === '/api/ausgangs-dokumente/1' && init?.method === 'PUT') {
                reihenfolge.push('speichern');
            }
            return basisFetch(url, init);
        });
        global.fetch = fetchMock as unknown as typeof fetch;

        const onLockFreigeben = vi.fn(async () => { reihenfolge.push('onLockFreigeben'); });
        vi.spyOn(window, 'close').mockImplementation(() => { reihenfolge.push('window.close'); });

        const { container } = renderEditor({ onLockFreigeben });
        await waitFor(() => expect(screen.getByText(/Musterweg 1/)).toBeInTheDocument(), { timeout: 3000 });
        await adresseAendern(user, NEUE_ADRESSE);

        await user.click(xKnopf(container));
        await user.click(await screen.findByRole('button', { name: /Speichern & Schließen/ }));

        await waitFor(() => expect(reihenfolge).toContain('window.close'));
        expect(reihenfolge).toEqual(['speichern', 'onLockFreigeben', 'window.close']);
    });

    it('zeigt den Tab-Schließen-Hinweis, wenn window.close wirkungslos bleibt', async () => {
        // Simuliert genau den gemeldeten Fehler (macOS Safari): window.close()
        // tut nichts, weil der Browser es nicht zulaesst.
        const user = userEvent.setup();
        vi.spyOn(window, 'close').mockImplementation(() => { /* wirkungslos */ });
        const onLockFreigeben = vi.fn().mockResolvedValue(undefined);

        const { container } = renderEditor({ onLockFreigeben });
        await waitFor(() => expect(screen.getByText(/Musterweg 1/)).toBeInTheDocument(), { timeout: 3000 });

        // Keine ungespeicherten Aenderungen: das X schliesst direkt, ohne
        // den Warn-Dialog.
        await user.click(xKnopf(container));

        // Ueber den Text suchen, nicht ueber die Rolle: @dnd-kit/core rendert
        // waehrend der ganzen Editor-Lebensdauer selbst eine unsichtbare
        // role="status"-Ankuendigung (Drag&Drop-Screenreader-Live-Region) ohne
        // eigenen aria-label -- getByRole('status', {name}) faende die nie
        // (kein "Name aus Inhalt" fuer die Rolle status), aber ein blosses
        // getByRole('status') faende IMMER zuerst die von dnd-kit.
        const hinweis = await screen.findByText(
            /kannst diesen Tab jetzt schließen/,
            undefined,
            { timeout: 2000 },
        );
        expect(hinweis).toHaveAttribute('role', 'status');
        expect(onLockFreigeben).toHaveBeenCalledTimes(1);
    });

    it('bricht bei fehlgeschlagenem Speichern ab: kein onLockFreigeben, kein window.close, Toast, Editor bleibt offen', async () => {
        const user = userEvent.setup();
        fetchMock = mockFetchMitFehlschlagendemSpeichern();
        global.fetch = fetchMock as unknown as typeof fetch;

        const onLockFreigeben = vi.fn().mockResolvedValue(undefined);
        const closeSpy = vi.spyOn(window, 'close').mockImplementation(() => { });

        const { container } = renderEditor({ onLockFreigeben });
        await waitFor(() => expect(screen.getByText(/Musterweg 1/)).toBeInTheDocument(), { timeout: 3000 });
        await adresseAendern(user, NEUE_ADRESSE);

        await user.click(xKnopf(container));
        await user.click(await screen.findByRole('button', { name: /Speichern & Schließen/ }));

        expect(await screen.findByText(/Speichern fehlgeschlagen/)).toBeInTheDocument();
        expect(onLockFreigeben).not.toHaveBeenCalled();
        expect(closeSpy).not.toHaveBeenCalled();
        // Editor (samt Warn-Dialog) bleibt offen -- kein TabSchliessenHinweis.
        expect(screen.getByRole('button', { name: /Speichern & Schließen/ })).toBeInTheDocument();
    });

    it('raeumt den 150ms-Warte-Timer beim Unmount auf', async () => {
        // Nachbesserung 1 (Kontext-Log): ohne clearTimeout im Cleanup laeuft
        // ein verwaister Timer weiter und versucht spaeter, State auf einer
        // laengst ungemounteten Komponente zu setzen. Ueber die exakte
        // Timer-Id geprueft (nicht nur "clearTimeout wurde irgendwann
        // aufgerufen") -- sonst wuerde ein voellig unabhaengiger
        // clearTimeout-Aufruf anderswo im Baum den Test faelschlich gruen
        // machen, ohne dass DIESER Timer je abgeraeumt wurde.
        const user = userEvent.setup();
        const onLockFreigeben = vi.fn().mockResolvedValue(undefined);
        vi.spyOn(window, 'close').mockImplementation(() => { });
        const setTimeoutSpy = vi.spyOn(window, 'setTimeout');
        const clearTimeoutSpy = vi.spyOn(window, 'clearTimeout');

        const { container, unmount } = renderEditor({ onLockFreigeben });
        await waitFor(() => expect(screen.getByText(/Musterweg 1/)).toBeInTheDocument(), { timeout: 3000 });

        // Keine ungespeicherten Aenderungen: das X loest tabSchliessen()
        // direkt aus, der 150ms-Timer wird geplant.
        await user.click(xKnopf(container));

        const timerAufrufe150ms = setTimeoutSpy.mock.calls
            .map((call, index) => ({ verzoegerungMs: call[1], id: setTimeoutSpy.mock.results[index].value }))
            .filter(aufruf => aufruf.verzoegerungMs === 150);
        expect(timerAufrufe150ms.length).toBeGreaterThan(0);
        const tabSchliessenTimerId = timerAufrufe150ms.at(-1)!.id;

        // Sofort unmounten, deutlich vor den 150ms.
        unmount();

        expect(clearTimeoutSpy).toHaveBeenCalledWith(tabSchliessenTimerId);
    });
});

describe('DocumentEditor – 409 beim Speichern: zwei verschiedene Ursachen', () => {
    // Nachbesserung 1 (Kontext-Log): eine Fremdsperre (Text-Body vom
    // Lock-Check in update()) und ein Versionskonflikt (JSON-Body vom
    // RestExceptionHandler) landen beide mit Status 409 beim Client -- vorher
    // zeigte handleSave in BEIDEN Faellen res.text() im Toast, beim
    // Versionskonflikt also den rohen JSON-String.
    let fetchMock: ReturnType<typeof mockFetch>;

    beforeEach(() => {
        fetchMock = mockFetch();
        global.fetch = fetchMock as unknown as typeof fetch;
        global.URL.createObjectURL = vi.fn(() => `blob:vorschau-${Math.random()}`);
        global.URL.revokeObjectURL = vi.fn();
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('zeigt bei einem Versionskonflikt (JSON-Body) die Neu-laden-Meldung statt rohem JSON', async () => {
        const user = userEvent.setup();
        const basis = mockFetch();
        fetchMock = vi.fn((url: string, init?: RequestInit) => {
            if (url === '/api/ausgangs-dokumente/1' && init?.method === 'PUT') {
                return Promise.resolve({
                    ok: false,
                    status: 409,
                    statusText: 'Conflict',
                    headers: new Headers({ 'content-type': 'application/json' }),
                    json: () => Promise.resolve({
                        status: 409,
                        message: 'Jemand anders hat diese Daten gerade gespeichert. Deine Änderungen wurden nicht übernommen — bitte neu laden.',
                        field: null, fields: [], details: null,
                    }),
                    text: () => Promise.resolve('{"status":409,"message":"..."}'),
                });
            }
            return basis(url, init);
        });
        global.fetch = fetchMock as unknown as typeof fetch;

        renderEditor();
        await waitFor(() => expect(screen.getByText(/Musterweg 1/)).toBeInTheDocument(), { timeout: 3000 });
        // Unverändert gibt es keinen Speichern-Knopf; Strg+S speichert trotzdem.
        await user.keyboard('{Control>}s{/Control}');

        expect(await screen.findByText('Nicht gespeichert')).toBeInTheDocument();
        expect(screen.getByText(/Jemand anders hat diese Daten gerade gespeichert/)).toBeInTheDocument();
        expect(screen.queryByText(/"status":409/)).not.toBeInTheDocument();
    });

    it('zeigt bei einer Fremdsperre (Text-Body) weiterhin die einfache Warnmeldung, keinen Neu-laden-Dialog', async () => {
        const user = userEvent.setup();
        const basis = mockFetch();
        fetchMock = vi.fn((url: string, init?: RequestInit) => {
            if (url === '/api/ausgangs-dokumente/1' && init?.method === 'PUT') {
                return Promise.resolve({
                    ok: false,
                    status: 409,
                    statusText: 'Conflict',
                    headers: new Headers({ 'content-type': 'text/plain' }),
                    text: () => Promise.resolve('Dokument wird gerade von einem anderen Benutzer bearbeitet.'),
                });
            }
            return basis(url, init);
        });
        global.fetch = fetchMock as unknown as typeof fetch;

        renderEditor();
        await waitFor(() => expect(screen.getByText(/Musterweg 1/)).toBeInTheDocument(), { timeout: 3000 });
        // Unverändert gibt es keinen Speichern-Knopf; Strg+S speichert trotzdem.
        await user.keyboard('{Control>}s{/Control}');

        expect(await screen.findByText(/wird gerade von einem anderen Benutzer bearbeitet/)).toBeInTheDocument();
        expect(screen.queryByText('Nicht gespeichert')).not.toBeInTheDocument();
    });
});

describe('DocumentEditor – Sperre nach Neuanlage bleibt am Leben', () => {
    // Nachbesserung 1 (Kontext-Log): ein neu angelegtes Dokument schrieb
    // seine Id frueher per window.history.replaceState in die URL -- die
    // Seite (liest dokumentId ueber react-router aus denselben
    // Suchparametern) bekam davon nichts mit, ihr Lock-Hook blieb auf 'idle'
    // und pingte nie. Nach STALE_AFTER (90s) scheiterte jeder weitere PUT
    // (auch der 10s-Autosave) mit 409, ohne dass der Editor das noch
    // reparieren konnte (das alte tryAcquireLock-Retry ist ja weg).
    afterEach(() => {
        vi.useRealTimers();
        vi.restoreAllMocks();
    });

    it('kann ein frisch angelegtes Dokument auch nach mehr als 90s noch speichern', async () => {
        vi.useFakeTimers();
        const fetchMock = mockFetchNeuesDokument();
        global.fetch = fetchMock as unknown as typeof fetch;
        global.URL.createObjectURL = vi.fn(() => `blob:vorschau-${Math.random()}`);
        global.URL.revokeObjectURL = vi.fn();

        renderNeuesDokumentMitSeitenLock();
        await act(async () => { await vi.advanceTimersByTimeAsync(0); });

        // Neues Dokument: kein Ladevorgang, Strg+S legt es sofort an.
        fireEvent.keyDown(window, { key: 's', ctrlKey: true });
        // Mehrfach in kleinen Schritten flushen: das Anlegen stoesst eine
        // ganze Kette an (POST -> setSearchParams -> Seite re-rendert ->
        // Lock-Hook-Effekt -> Acquire-Fetch) ueber mehrere React-Commits
        // hinweg, die ein einzelner 0ms-Flush nicht immer vollstaendig
        // abbildet.
        for (let i = 0; i < 10; i++) {
            await act(async () => { await vi.advanceTimersByTimeAsync(10); });
        }

        const angelegt = fetchMock.mock.calls.some(
            call => call[0] === '/api/ausgangs-dokumente' && (call[1] as RequestInit)?.method === 'POST'
        );
        expect(angelegt).toBe(true);

        // Die Seite muss die neue Id uebernommen und ihr Lock akquiriert
        // haben -- sonst pingt sie nie, und genau das ist der Fehler.
        const akquiriert = fetchMock.mock.calls.some(
            call => call[0] === '/api/datensatz-locks/AUSGANG/42/acquire'
        );
        expect(akquiriert).toBe(true);

        // Mehr als STALE_AFTER (90s) vergehen -- der Seiten-Heartbeat (alle
        // 30s) muss das Lock in der Zwischenzeit am Leben gehalten haben.
        await act(async () => { await vi.advanceTimersByTimeAsync(91_000); });

        const speichernVorher = fetchMock.mock.calls.filter(call => (call[1] as RequestInit)?.method === 'PUT').length;
        fireEvent.keyDown(window, { key: 's', ctrlKey: true });
        await act(async () => { await vi.advanceTimersByTimeAsync(0); });

        expect(fetchMock.mock.calls.filter(call => (call[1] as RequestInit)?.method === 'PUT').length).toBeGreaterThan(speichernVorher);
        expect(screen.getByText('Gespeichert')).toBeInTheDocument();
        expect(screen.queryByText(/wird gerade von einem anderen Benutzer bearbeitet/)).not.toBeInTheDocument();
    });
});

describe('DocumentEditor – imperatives Handle speichernFuerFreigabe (Task 7a)', () => {
    // Abweichung vom Plan (Kontext-Log Abschnitt 7a): DocumentEditor bot bisher
    // keinen Weg von aussen, einen Speichervorgang auszuloesen -- die Seite
    // braucht das aber fuer den Untaetigkeits-Timer (erst speichern, dann die
    // Sperre freigeben). Kleinstmoegliche Ergaenzung: forwardRef +
    // useImperativeHandle mit genau einer Methode, siehe types.ts.
    let fetchMock: ReturnType<typeof mockFetch>;

    beforeEach(() => {
        fetchMock = mockFetch();
        global.fetch = fetchMock as unknown as typeof fetch;
        global.URL.createObjectURL = vi.fn(() => `blob:vorschau-${Math.random()}`);
        global.URL.revokeObjectURL = vi.fn();
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('speichert ueber das Ref, wenn ungespeicherte Aenderungen vorliegen', async () => {
        const ref = createRef<DocumentEditorHandle>();
        renderEditorMitRef(ref);
        await waitFor(() => expect(screen.getByText(/Musterweg 1/)).toBeInTheDocument(), { timeout: 3000 });

        await adresseAendern(userEvent.setup(), NEUE_ADRESSE);

        await act(async () => {
            await ref.current!.speichernFuerFreigabe();
        });

        const aufrufe = speicherAufrufe(fetchMock);
        expect(aufrufe.length).toBeGreaterThanOrEqual(1);
        expect(aufrufe.at(-1)?.rechnungsadresseOverride).toBe(NEUE_ADRESSE);
    });

    it('ist ein No-op ohne ungespeicherte Aenderungen -- kein Leerlauf-Speichern bei jedem Idle-Ablauf', async () => {
        const ref = createRef<DocumentEditorHandle>();
        renderEditorMitRef(ref);
        await waitFor(() => expect(screen.getByText(/Musterweg 1/)).toBeInTheDocument(), { timeout: 3000 });

        await act(async () => {
            await ref.current!.speichernFuerFreigabe();
        });

        expect(speicherAufrufe(fetchMock).length).toBe(0);
    });

    it('speichert nicht ueber ein gesperrtes (readOnly) Dokument', async () => {
        const ref = createRef<DocumentEditorHandle>();
        renderEditorMitRef(ref, { readOnly: true });
        await waitFor(() => expect(screen.getByText(/Musterweg 1/)).toBeInTheDocument(), { timeout: 3000 });

        await act(async () => {
            await ref.current!.speichernFuerFreigabe();
        });

        expect(speicherAufrufe(fetchMock).length).toBe(0);
    });
});

describe('DocumentEditor – Rückgängig & Wiederholen', () => {
    // DSGVO: ausschliesslich Dummy-Daten. Drei Bloecke: ein Textbaustein und
    // zwei Leistungen -- reicht, um Loeschen/Tippen/Formatierung/Rabatt/
    // Mehrfach-Rueckgaengig ueber die echte Oberflaeche zu pruefen.
    const BLOECKE = [
        { id: 't1', type: 'TEXT', content: '<p>Vielen Dank für Ihre Anfrage.</p>', fontSize: 10 },
        { id: 's1', type: 'SERVICE', title: 'Dachrinne reinigen', quantity: 2, unit: 'Stk', price: 100, fontSize: 10 },
        { id: 's2', type: 'SERVICE', title: 'Ziegel ersetzen', quantity: 5, unit: 'Stk', price: 20, fontSize: 10 },
    ];

    let fetchMock: ReturnType<typeof mockFetch>;

    beforeEach(() => {
        fetchMock = mockFetch({ positionenJson: JSON.stringify({ blocks: BLOECKE, globalRabatt: 0 }) });
        global.fetch = fetchMock as unknown as typeof fetch;
        global.URL.createObjectURL = vi.fn(() => `blob:vorschau-${Math.random()}`);
        global.URL.revokeObjectURL = vi.fn();
        // jsdom kennt scrollIntoView nicht (Vorbild EmailThreadView.test.tsx).
        window.HTMLElement.prototype.scrollIntoView = vi.fn();
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    /** Wartet auf den vollstaendig geladenen Editor mit den drei Beispiel-Bloecken. */
    async function ladenAbwarten() {
        await waitFor(() => expect(screen.getByDisplayValue('Dachrinne reinigen')).toBeInTheDocument(), { timeout: 3000 });
    }

    /** Loeschen-Knopf einer Karte (traegt svg.lucide-trash-2). */
    function muelleimer(container: HTMLElement, blockId: string): HTMLButtonElement {
        const treffer = Array.from(
            container.querySelectorAll<HTMLButtonElement>(`[data-block-id="${blockId}"] button`)
        ).find(b => b.querySelector('svg.lucide-trash-2'));
        if (!treffer) throw new Error(`Kein Löschen-Knopf für Block ${blockId} gefunden`);
        return treffer;
    }

    function rueckgaengigKnopf(): HTMLElement {
        return screen.getByRole('button', { name: 'Rückgängig' });
    }

    function strgZ() {
        fireEvent.keyDown(document.body, { key: 'z', ctrlKey: true });
    }
    function strgY() {
        fireEvent.keyDown(document.body, { key: 'y', ctrlKey: true });
    }

    it('1. Position löschen ⇒ Karte weg; Strg+Z ⇒ wieder da; Strg+Y ⇒ wieder weg', async () => {
        const { container } = renderEditor();
        await ladenAbwarten();

        fireEvent.click(muelleimer(container, 's1'));
        await waitFor(() => expect(container.querySelector('[data-block-id="s1"]')).not.toBeInTheDocument());
        expect(rueckgaengigKnopf()).not.toBeDisabled();

        strgZ();
        await waitFor(() => expect(container.querySelector('[data-block-id="s1"]')).toBeInTheDocument());
        expect(screen.getByDisplayValue('Dachrinne reinigen')).toBeInTheDocument();

        strgY();
        await waitFor(() => expect(container.querySelector('[data-block-id="s1"]')).not.toBeInTheDocument());
    });

    it('1b. Leistung über den Picker eingefügt heißt im Verlauf "Leistung eingefügt", nicht "Position eingefügt"', async () => {
        // Nachbesserung (Code-Review): ausserhalb des Kategorie-Bestaetigungs-
        // Dialogs (kein projektId hier) rief der Leistungs-Picker addBlock ohne
        // die dritte, explizite Bezeichnung auf -- der generische Fallback
        // benennt eine SERVICE-Einfuegung dann "Position eingefügt". Die
        // Wortliste im Plan verlangt "Leistung eingefügt", unabhaengig vom Pfad.
        const user = userEvent.setup();
        const basis = mockFetch({ positionenJson: JSON.stringify({ blocks: BLOECKE, globalRabatt: 0 }) });
        const DUMMY_LEISTUNG = {
            id: 99, name: 'Dachrinne inspizieren', description: '', price: 42,
            unit: 'Stk',
        };
        fetchMock = vi.fn((url: string, init?: RequestInit) => {
            if (url === '/api/leistungen') return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve([DUMMY_LEISTUNG]) });
            return basis(url, init);
        }) as unknown as ReturnType<typeof mockFetch>;
        global.fetch = fetchMock as unknown as typeof fetch;

        renderEditor();
        await ladenAbwarten();

        await kopfAktion(user, 'Einfügen', 'Leistung');
        await user.click(await screen.findByText('Dachrinne inspizieren'));

        expect(rueckgaengigKnopf()).toHaveAttribute('title', 'Rückgängig: Leistung eingefügt (Strg+Z)');
    });

    it('1c. Leistung mit eigener Einheit: „km“ landet unverändert in der Position', async () => {
        const user = userEvent.setup();
        const basis = mockFetch({ positionenJson: JSON.stringify({ blocks: BLOECKE, globalRabatt: 0 }) });
        const ANFAHRT = { id: 98, name: 'Anfahrt', description: '<p>Fahrt zur Baustelle</p>', price: 0.9, unit: 'km' };
        fetchMock = vi.fn((url: string, init?: RequestInit) => {
            if (url === '/api/leistungen') return Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve([ANFAHRT]) });
            return basis(url, init);
        }) as unknown as ReturnType<typeof mockFetch>;
        global.fetch = fetchMock as unknown as typeof fetch;

        const { container } = renderEditor();
        await ladenAbwarten();
        const vorher = new Set([...container.querySelectorAll('[data-block-id]')].map((k) => k.getAttribute('data-block-id')));

        await kopfAktion(user, 'Einfügen', 'Leistung');
        await user.click(await screen.findByText('Anfahrt'));
        await user.keyboard('{Escape}');

        const neueKarte = await waitFor(() => {
            const karte = [...container.querySelectorAll<HTMLElement>('[data-block-id]')]
                .find((k) => !vorher.has(k.getAttribute('data-block-id')));
            expect(karte).toBeDefined();
            return karte!;
        });
        const aufklappen = within(neueKarte).queryByRole('button', { name: 'Aufklappen' });
        if (aufklappen) await user.click(aufklappen);
        expect(neueKarte.querySelector('[data-verlauf-feld="unit"]')).toHaveValue('km');
    });

    it('2. Tippen im selben Feld wird zu einem Schritt gebündelt', async () => {
        const user = userEvent.setup();
        const { container } = renderEditor();
        await ladenAbwarten();

        const titelfeld = container.querySelector<HTMLInputElement>('[data-block-id="s1"] [data-verlauf-feld="title"]')!;
        await user.type(titelfeld, 'XY');
        await waitFor(() => expect(titelfeld).toHaveValue('Dachrinne reinigenXY'));

        strgZ();
        await waitFor(() => expect(titelfeld).toHaveValue('Dachrinne reinigen'));
    });

    it('3. Feldwechsel trennt Schritte: das erste Strg+Z betrifft nur das zuletzt geänderte Feld', async () => {
        const user = userEvent.setup();
        const { container } = renderEditor();
        await ladenAbwarten();

        const titelfeld = container.querySelector<HTMLInputElement>('[data-block-id="s1"] [data-verlauf-feld="title"]')!;
        await user.type(titelfeld, 'X');
        await waitFor(() => expect(titelfeld).toHaveValue('Dachrinne reinigenX'));

        // Menge/Einheit/EP stehen nur bei aufgeklappter Karte im DOM.
        const karteS1 = container.querySelector('[data-block-id="s1"]') as HTMLElement;
        await user.click(within(karteS1).getByRole('button', { name: 'Aufklappen' }));

        const mengenfeld = container.querySelector<HTMLInputElement>('[data-block-id="s1"] [data-verlauf-feld="quantity"]')!;
        await user.clear(mengenfeld);
        await user.type(mengenfeld, '9');
        await waitFor(() => expect(mengenfeld).toHaveValue('9'));

        strgZ();
        await waitFor(() => expect(mengenfeld).toHaveValue('2'));
        expect(titelfeld).toHaveValue('Dachrinne reinigenX');
    });

    it('4. Formatierung ist ein eigener Schritt, getippter Text bleibt beim Rückgängig erhalten', async () => {
        const { container } = renderEditor();
        await ladenAbwarten();

        // Tiptap haengt den Editor erst nach dem Laden asynchron ein -- unter Last spaeter als
        // ladenAbwarten(). Deshalb auf Element samt editor-Instanz warten statt sofort abzufragen.
        const pm = await waitFor(() => {
            const element = container.querySelector('[data-block-id="t1"] .ProseMirror') as (HTMLElement & { editor?: Editor }) | null;
            expect(element?.editor, '.ProseMirror für t1 nicht gefunden').toBeDefined();
            return element as HTMLElement & { editor: Editor };
        }, { timeout: 3000 });

        // Echte Fokussierung zuerst (wie ein Klick des Nutzers) -- sonst greift
        // das Phantom-Gate (Fokus-Nachweis) und die Aenderung wird automatisch
        // statt als Nutzer-Schritt behandelt. Ueber ein echtes DOM-Fokus-Event
        // statt editor.commands.focus(), damit React onFocus zuverlaessig feuert.
        fireEvent.focus(pm);
        await act(async () => { pm.editor.commands.insertContent(' Danke.'); });
        await act(async () => { pm.editor.commands.toggleBulletList(); });
        await waitFor(() => expect(pm.editor.getHTML()).toContain('<ul>'));

        strgZ();

        await waitFor(() => expect(pm.editor.getHTML()).not.toContain('<ul>'));
        expect(pm.editor.getHTML()).toContain('Danke.');
    });

    /** Oeffnet den Rabatt-Dialog im "Gesamtes Dokument"-Modus und liefert das Eingabefeld. */
    async function rabattFeldOeffnen(user: ReturnType<typeof userEvent.setup>): Promise<HTMLElement> {
        await user.click(screen.getByRole('button', { name: 'Rabatt' }));
        await user.click(await screen.findByRole('button', { name: 'Gesamtes Dokument' }));
        const ueberschrift = await screen.findByText('Pauschalrabatt auf gesamtes Dokument');
        const bereich = ueberschrift.closest('.py-6') as HTMLElement;
        return within(bereich).getByRole('spinbutton');
    }

    it('5. Rabatt ist ein Schritt: 10 % übernehmen zeigt ihn in der Fußzeile, Strg+Z nimmt ihn zurück', async () => {
        const user = userEvent.setup();
        renderEditor();
        await ladenAbwarten();

        const rabattFeld = await rabattFeldOeffnen(user);
        await user.clear(rabattFeld);
        await user.type(rabattFeld, '10');
        await user.click(screen.getByRole('button', { name: 'Rabatt übernehmen' }));

        expect(await screen.findByText('Rabatt 10,00 %')).toBeInTheDocument();

        strgZ();

        await waitFor(() => expect(screen.queryByText('Rabatt 10,00 %')).not.toBeInTheDocument());
    });

    it('5b. Ein Pauschalrabatt erzeugt die Vorschau rechts neu', async () => {
        // Regression: globalRabatt fehlte im Vorschau-Marker, das PDF rechts
        // zeigte nach einer Rabattaenderung weiter den alten Betrag. Positionen
        // mit discount 0: so aendert der Dialog nur den Pauschalrabatt, nicht die Bloecke.
        fetchMock = mockFetch({ positionenJson: JSON.stringify({ blocks: BLOECKE.map(b => (b.type === 'SERVICE' ? { ...b, discount: 0 } : b)), globalRabatt: 0 }) });
        global.fetch = fetchMock as unknown as typeof fetch;
        const user = userEvent.setup();
        renderEditor();
        await ladenAbwarten();
        await waitFor(() => expect(vorschauAufrufe(fetchMock)).toBeGreaterThan(0));

        const rabattFeld = await rabattFeldOeffnen(user);
        await user.clear(rabattFeld);
        await user.type(rabattFeld, '10');
        await user.click(screen.getByRole('button', { name: 'Rabatt übernehmen' }));

        await waitFor(() => {
            const rabatte = fetchMock.mock.calls
                .filter(call => call[0] === '/api/dokument-generator/preview')
                .map(call => JSON.parse((call[1] as RequestInit).body as string).globalRabattProzent);
            expect(rabatte).toContain(10);
        }, { timeout: 6000 });
    });

    it('6. Rückgängig einer bereits gespeicherten Rabattänderung meldet sich erneut als ungespeichert und sendet globalRabatt 0', async () => {
        // Regression: globalRabatt fehlte vor baueDokumentSignatur in der
        // Ungespeichert-Signatur. Ohne den Fix waere der Stand nach dem
        // Rueckgaengig lokal wieder 0, der zuvor gespeicherte Stand aber
        // weiterhin 10 -- ohne erneutes "Ungespeichert" haette niemand die
        // Rueck-Aenderung je gespeichert, das Dokument bliebe fuer immer bei
        // 10 % Rabatt in der Datenbank stehen.
        const user = userEvent.setup();
        renderEditor();
        await ladenAbwarten();

        const rabattFeld = await rabattFeldOeffnen(user);
        await user.clear(rabattFeld);
        await user.type(rabattFeld, '10');
        await user.click(screen.getByRole('button', { name: 'Rabatt übernehmen' }));
        expect(await screen.findByText(/^Ungespeichert$/)).toBeInTheDocument();

        // Erst speichern -- der Server kennt jetzt 10 %.
        await user.click(screen.getByRole('button', { name: /^Speichern/i }));
        await waitFor(() => expect(speicherAufrufe(fetchMock).length).toBeGreaterThan(0));
        expect(speicherAufrufe(fetchMock).at(-1)!.positionenJson).toContain('"globalRabatt":10');
        await waitFor(() => expect(screen.queryByText(/^Ungespeichert$/)).not.toBeInTheDocument());

        // Rückgängig: lokal wieder 0 %, aber der zuletzt gespeicherte Stand ist 10 %.
        strgZ();
        await waitFor(() => expect(screen.queryByText('Rabatt 10,00 %')).not.toBeInTheDocument());
        expect(await screen.findByText(/^Ungespeichert$/)).toBeInTheDocument();

        // Der Knopf zeigt nach dem ersten Speichern 2s lang "Gespeichert" statt
        // "Speichern" (saveSuccess) -- abwarten, bis er wieder anklickbar heisst.
        await waitFor(() => expect(screen.getByRole('button', { name: /^Speichern$/i })).toBeInTheDocument(), { timeout: 3000 });
        await user.click(screen.getByRole('button', { name: /^Speichern$/i }));
        await waitFor(() => expect(speicherAufrufe(fetchMock).length).toBeGreaterThan(1));
        const gespeichert = speicherAufrufe(fetchMock).at(-1)!;
        const positionen = JSON.parse(gespeichert.positionenJson as string);
        expect(positionen.globalRabatt).toBe(0);
    });

    it('7. Dropdown nimmt mehrere Schritte auf einmal zurück', async () => {
        const user = userEvent.setup();
        const { container } = renderEditor();
        await ladenAbwarten();

        fireEvent.click(muelleimer(container, 's2'));
        await waitFor(() => expect(container.querySelector('[data-block-id="s2"]')).not.toBeInTheDocument());
        fireEvent.click(muelleimer(container, 's1'));
        await waitFor(() => expect(container.querySelector('[data-block-id="s1"]')).not.toBeInTheDocument());
        fireEvent.click(muelleimer(container, 't1'));
        await waitFor(() => expect(container.querySelector('[data-block-id="t1"]')).not.toBeInTheDocument());

        await user.click(screen.getByRole('button', { name: 'Liste der letzten Änderungen' }));
        const eintraege = await screen.findAllByRole('menuitem');
        expect(eintraege).toHaveLength(3);

        fireEvent.mouseEnter(eintraege[2]);
        expect(await screen.findByText('3 Schritte rückgängig machen')).toBeInTheDocument();

        await user.click(eintraege[2]);

        await waitFor(() => expect(container.querySelector('[data-block-id="t1"]')).toBeInTheDocument());
        expect(container.querySelector('[data-block-id="s1"]')).toBeInTheDocument();
        expect(container.querySelector('[data-block-id="s2"]')).toBeInTheDocument();
    });

    it('8. Gebuchte Rechnung: keine Rückgängig-/Wiederholen-Knöpfe, Strg+Z ändert nichts', async () => {
        fetchMock = mockFetch({ gebucht: true, positionenJson: JSON.stringify({ blocks: BLOECKE, globalRabatt: 0 }) });
        global.fetch = fetchMock as unknown as typeof fetch;
        const { container } = renderEditor();
        await ladenAbwarten();

        expect(screen.queryByRole('button', { name: 'Rückgängig' })).not.toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Wiederholen' })).not.toBeInTheDocument();

        strgZ();
        expect(container.querySelector('[data-block-id="s1"]')).toBeInTheDocument();
        expect(screen.getByDisplayValue('Dachrinne reinigen')).toBeInTheDocument();
    });

    it('9. Sperre leert den Verlauf: nach dem Entsperren sind die Knöpfe wieder da, aber deaktiviert', async () => {
        const { container, rerender } = renderEditor();
        await ladenAbwarten();

        fireEvent.click(muelleimer(container, 's1'));
        await waitFor(() => expect(container.querySelector('[data-block-id="s1"]')).not.toBeInTheDocument());
        expect(rueckgaengigKnopf()).not.toBeDisabled();

        const baum = (readOnly: boolean) => (
            <MemoryRouter initialEntries={['/dokumente/1']}>
                <ConfirmProvider>
                    <ToastProvider>
                        <DocumentEditor dokumentId={1} onClose={() => { }} readOnly={readOnly} />
                    </ToastProvider>
                </ConfirmProvider>
            </MemoryRouter>
        );

        rerender(baum(true));
        await waitFor(() => expect(screen.queryByRole('button', { name: 'Rückgängig' })).not.toBeInTheDocument());

        rerender(baum(false));
        await waitFor(() => expect(rueckgaengigKnopf()).toBeDisabled());
    });

    it('10. Strg+Z im Adress-Entwurf greift nicht in den Dokument-Verlauf ein', async () => {
        const user = userEvent.setup();
        const { container } = renderEditor();
        await ladenAbwarten();

        fireEvent.click(muelleimer(container, 's1'));
        await waitFor(() => expect(container.querySelector('[data-block-id="s1"]')).not.toBeInTheDocument());

        await user.click(screen.getByTitle('Rechnungsadresse für dieses Dokument bearbeiten'));
        const textarea = await screen.findByRole('textbox', { name: /Rechnungsadresse bearbeiten/i });
        fireEvent.keyDown(textarea, { key: 'z', ctrlKey: true });

        expect(container.querySelector('[data-block-id="s1"]')).not.toBeInTheDocument();
    });

    it('11. Strg+Z bei offenem Dialog greift nicht in den Dokument-Verlauf ein', async () => {
        const user = userEvent.setup();
        const { container } = renderEditor();
        await ladenAbwarten();

        fireEvent.click(muelleimer(container, 's1'));
        await waitFor(() => expect(container.querySelector('[data-block-id="s1"]')).not.toBeInTheDocument());

        await kopfAktion(user, 'Einfügen', 'Textbaustein');
        await screen.findByPlaceholderText('Textbaustein suchen…');

        strgZ();

        expect(container.querySelector('[data-block-id="s1"]')).not.toBeInTheDocument();
    });

    it('12. Speichern lässt den Verlauf stehen', async () => {
        const user = userEvent.setup();
        const { container } = renderEditor();
        await ladenAbwarten();

        fireEvent.click(muelleimer(container, 's1'));
        await waitFor(() => expect(container.querySelector('[data-block-id="s1"]')).not.toBeInTheDocument());

        await user.click(screen.getByRole('button', { name: /^Speichern/i }));
        await waitFor(() => expect(speicherAufrufe(fetchMock).length).toBeGreaterThan(0));

        expect(rueckgaengigKnopf()).not.toBeDisabled();
    });

    it('13. Erfolgreicher PDF-Export leert den Verlauf', async () => {
        const user = userEvent.setup();
        const basis = mockFetch({ positionenJson: JSON.stringify({ blocks: BLOECKE, globalRabatt: 0 }) });
        fetchMock = vi.fn((url: string, init?: RequestInit) => {
            if (url === '/api/dokument-generator/pdf') {
                return Promise.resolve({
                    ok: true,
                    status: 200,
                    blob: () => Promise.resolve(new Blob(['%PDF-1.4'], { type: 'application/pdf' })),
                });
            }
            return basis(url, init);
        }) as unknown as ReturnType<typeof mockFetch>;
        global.fetch = fetchMock as unknown as typeof fetch;

        const { container } = renderEditor();
        await ladenAbwarten();

        fireEvent.click(muelleimer(container, 's1'));
        await waitFor(() => expect(container.querySelector('[data-block-id="s1"]')).not.toBeInTheDocument());
        expect(rueckgaengigKnopf()).not.toBeDisabled();

        await kopfAktion(user, 'Versenden', /PDF herunterladen/);
        await user.click(await screen.findByText('Standard PDF-Datei herunterladen'));
        // Offene Rechnung: Der Export bucht – erst nach der Warnung (Issue #261).
        await user.click(await screen.findByRole('button', { name: 'Exportieren & Buchen' }));

        await waitFor(() => expect(rueckgaengigKnopf()).toBeDisabled());
    });

    it('14. „Stelle zeigen": nach Strg+Z wird die Karte kurz hervorgehoben und in den Blick gescrollt', async () => {
        const { container } = renderEditor();
        await ladenAbwarten();

        fireEvent.click(muelleimer(container, 's1'));
        await waitFor(() => expect(container.querySelector('[data-block-id="s1"]')).not.toBeInTheDocument());

        strgZ();

        await waitFor(() => {
            const karte = container.querySelector('[data-block-id="s1"]');
            expect(karte).not.toBeNull();
            expect(karte).toHaveClass('verlauf-hervorgehoben');
        });
        expect(scrolleMittigInDenBlick).toHaveBeenCalledWith(container.querySelector('[data-block-id="s1"]'));
    });
});

describe('DocumentEditor – keine Phantom-Schritte beim Öffnen (Tiptap normalisiert HTML beim Mount)', () => {
    // Befund aus dem Abschnitt-1-Review: der bestehende setEditable-Effekt in
    // TiptapEditor.tsx feuert beim Mounten EIN onChange mit Tiptaps
    // normalisiertem HTML (z.B. '' -> '<p></p>', '<ul><li>Punkt</li></ul>' ->
    // '<ul><li><p>Punkt</p></li></ul>'). Ohne Gate (Fokus des jeweiligen
    // Editors) würde das schon beim blossen Öffnen eines Dokuments einen
    // Schritt im Verlauf erzeugen, den niemand gemacht hat.
    beforeEach(() => {
        global.URL.createObjectURL = vi.fn(() => `blob:vorschau-${Math.random()}`);
        global.URL.revokeObjectURL = vi.fn();
        window.HTMLElement.prototype.scrollIntoView = vi.fn();
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    it.each([
        { beschreibung: 'Listeninhalt', content: '<ul><li>Punkt</li></ul>' },
        { beschreibung: 'leerem Inhalt', content: '' },
        { beschreibung: 'Text ohne umschliessendes Tag', content: 'Nur Text ohne Tag' },
    ])('erzeugt beim Öffnen eines Textbausteins mit $beschreibung keinen Verlaufsschritt', async ({ content }) => {
        const fetchMock = mockFetch({
            positionenJson: JSON.stringify({
                blocks: [{ id: 't1', type: 'TEXT', content, fontSize: 10 }],
                globalRabatt: 0,
            }),
        });
        global.fetch = fetchMock as unknown as typeof fetch;

        renderEditor();
        await waitFor(() => expect(document.querySelector('.ProseMirror')).toBeInTheDocument(), { timeout: 3000 });
        // Dem normalisierenden Mount-Aufruf Zeit geben, bevor geprüft wird.
        await new Promise(resolve => setTimeout(resolve, 50));

        expect(screen.getByRole('button', { name: 'Rückgängig' })).toBeDisabled();
    });
});

describe('DocumentEditor – data-block-id-Vertrag (SortableBlock)', () => {
    // Abschnitt-1-Review, Mutationsprobe: `data-block-id` in SortableBlock.tsx
    // entfernt ⇒ nichts wurde rot (🟡-Befund). "Stelle zeigen" (Task 4) haengt
    // an genau diesem Attribut, deshalb hier explizit zugesichert -- mit
    // echtem Editor gerendert, nicht nur ueber einen Mock erschlossen.
    beforeEach(() => {
        global.URL.createObjectURL = vi.fn(() => `blob:vorschau-${Math.random()}`);
        global.URL.revokeObjectURL = vi.fn();
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('trägt data-block-id am äußeren SortableBlock-Wrapper jedes Root-Blocks', async () => {
        const fetchMock = mockFetch({
            positionenJson: JSON.stringify({
                blocks: [{ id: 's1', type: 'SERVICE', title: 'Dachrinne reinigen', quantity: 2, unit: 'Stk', price: 100, fontSize: 10 }],
                globalRabatt: 0,
            }),
        });
        global.fetch = fetchMock as unknown as typeof fetch;

        const { container } = renderEditor();
        await waitFor(() => expect(screen.getByDisplayValue('Dachrinne reinigen')).toBeInTheDocument(), { timeout: 3000 });

        const wrapper = container.querySelector('[data-block-id="s1"]');
        expect(wrapper).not.toBeNull();
        // Der Titel der Position muss INNERHALB des markierten Wrappers liegen --
        // sonst waere data-block-id nur zufaellig irgendwo im Baum vorhanden.
        expect(within(wrapper as HTMLElement).getByDisplayValue('Dachrinne reinigen')).toBeInTheDocument();
    });
});

describe('DocumentEditor – Leistung in Stammdaten speichern', () => {
    // DSGVO: Dummy-Daten. Position stammt aus Leistung 7, Kurztext wurde geaendert.
    const URSPRUNG = {
        id: 7, name: 'Geländer montieren', description: '<p>Montage inkl. Befestigung</p>', price: 120,
        unit: 'm', folderId: 12,
    };
    const ORDNER: Record<string, unknown> = {
        '/api/produktkategorien/haupt?light=true': [{ id: 1, bezeichnung: 'Geländer', parentId: null, leaf: false }],
        '/api/produktkategorien/1/unterkategorien?light=true': [{ id: 12, bezeichnung: 'Edelstahl', parentId: 1, leaf: true }],
        '/api/produktkategorien/12?light=true': { id: 12, bezeichnung: 'Edelstahl', parentId: 1 },
        '/api/produktkategorien/1?light=true': { id: 1, bezeichnung: 'Geländer', parentId: null },
    };
    const geaendert = JSON.stringify({
        blocks: [{
            id: 'pos-1', type: 'SERVICE', title: 'Geländer montieren, V4A', description: '<p>Montage inkl. Befestigung</p>',
            quantity: 3, unit: 'm', price: 120, fontSize: 10, leistungId: 7, kategorieId: 12,
        }],
        globalRabatt: 0,
    });
    let fetchMock: ReturnType<typeof vi.fn>;

    beforeEach(() => {
        const basis = mockFetch({ positionenJson: geaendert });
        fetchMock = vi.fn((url: string, init?: RequestInit) => {
            if (url === '/api/leistungen' && init?.method === 'POST') {
                const body = JSON.parse(init.body as string);
                return jsonAntwort({ ...URSPRUNG, ...body, id: 99 });
            }
            if (url === '/api/leistungen/7' && init?.method === 'PUT') {
                const body = JSON.parse(init.body as string);
                return jsonAntwort({ ...URSPRUNG, ...body, id: 7 });
            }
            if (url === '/api/leistungen') return jsonAntwort([URSPRUNG]);
            if (url in ORDNER) return jsonAntwort(ORDNER[url]);
            return basis(url, init);
        });
        global.fetch = fetchMock as unknown as typeof fetch;
        global.URL.createObjectURL = vi.fn(() => `blob:vorschau-${Math.random()}`);
        global.URL.revokeObjectURL = vi.fn();
        Element.prototype.scrollIntoView = vi.fn();
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    const knopf = () => screen.queryByRole('button', { name: 'In Stammdaten speichern' });
    const DIALOG = 'In Stammdaten speichern';

    it('ändert die gespeicherte Leistung; danach weicht die Position nicht mehr ab', async () => {
        const user = userEvent.setup();
        renderEditor();

        await waitFor(() => expect(knopf()).toBeInTheDocument(), { timeout: 3000 });
        await user.click(knopf()!);
        const dialog = await screen.findByRole('dialog', { name: DIALOG });
        await user.click(within(dialog).getByRole('button', { name: /^Speichern$/ }));

        await waitFor(() => expect(screen.queryByRole('dialog', { name: DIALOG })).not.toBeInTheDocument());
        expect(knopf()).not.toBeInTheDocument();
        expect(await screen.findByText('Leistung „Geländer montieren, V4A“ in den Stammdaten gespeichert.')).toBeInTheDocument();
        const put = fetchMock.mock.calls.find(([url, init]) => url === '/api/leistungen/7' && (init as RequestInit | undefined)?.method === 'PUT');
        expect(JSON.parse((put![1] as RequestInit).body as string)).toMatchObject({ name: 'Geländer montieren, V4A', folderId: 12 });
        expect(fetchMock.mock.calls.some(([url, init]) => url === '/api/leistungen' && (init as RequestInit | undefined)?.method === 'POST')).toBe(false);
    });

    it('verknuepft die Position nach dem Speichern mit der neuen Leistung; Rückgängig holt den Knopf zurück', async () => {
        const user = userEvent.setup();
        renderEditor();

        await waitFor(() => expect(knopf()).toBeInTheDocument(), { timeout: 3000 });
        await user.click(knopf()!);
        const dialog = await screen.findByRole('dialog', { name: DIALOG });
        await user.click(within(dialog).getByRole('radio', { name: 'Als neue Leistung speichern' }));
        await waitFor(() => expect(within(dialog).getByTestId('speicherziel')).toHaveTextContent('Geländer › Edelstahl'));
        await user.click(within(dialog).getByRole('button', { name: /^Speichern$/ }));

        await waitFor(() => expect(screen.queryByRole('dialog', { name: DIALOG })).not.toBeInTheDocument());
        expect(knopf()).not.toBeInTheDocument();
        expect(await screen.findByText(/Neue Leistung „Geländer montieren, V4A“ im Ordner „Geländer › Edelstahl“ gespeichert/)).toBeInTheDocument();

        // Kein haengender "Dialog offen"-Zustand: Rückgängig ist bedienbar und
        // nimmt genau die Verknuepfung zurueck.
        const rueckgaengig = screen.getByRole('button', { name: 'Rückgängig' });
        expect(rueckgaengig).toHaveAttribute('title', 'Rückgängig: Als neue Leistung gespeichert (Strg+Z)');
        await user.click(rueckgaengig);
        await waitFor(() => expect(knopf()).toBeInTheDocument());
        // Der Dialog oeffnet sich dabei nicht von selbst wieder.
        expect(screen.queryByRole('dialog', { name: DIALOG })).not.toBeInTheDocument();
    });

    it('schliesst den Dialog bei Sperre und oeffnet ihn danach nicht von selbst wieder', async () => {
        const user = userEvent.setup();
        const { rerender } = renderEditor();

        await waitFor(() => expect(knopf()).toBeInTheDocument(), { timeout: 3000 });
        await user.click(knopf()!);
        expect(await screen.findByRole('dialog', { name: DIALOG })).toBeInTheDocument();

        const mitProps = (readOnly: boolean) => (
            <MemoryRouter initialEntries={['/dokumente/1']}>
                <ConfirmProvider>
                    <ToastProvider>
                        <DocumentEditor dokumentId={1} onClose={() => { }} readOnly={readOnly} />
                    </ToastProvider>
                </ConfirmProvider>
            </MemoryRouter>
        );
        rerender(mitProps(true));
        await waitFor(() => expect(screen.queryByRole('dialog', { name: DIALOG })).not.toBeInTheDocument());
        rerender(mitProps(false));
        await waitFor(() => expect(knopf()).toBeInTheDocument());
        expect(screen.queryByRole('dialog', { name: DIALOG })).not.toBeInTheDocument();
    });
});

describe('DocumentEditor – Textbaustein aus der Auswahl', () => {
    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('merkt sich, aus welchem gespeicherten Textbaustein der Text stammt', async () => {
        const user = userEvent.setup();
        const basis = mockFetch();
        const fetchMock = vi.fn((url: string, init?: RequestInit) => {
            if (url === '/api/textbausteine') {
                return jsonAntwort([{ id: 4, name: 'Statik', typ: 'FREITEXT', html: '<p>Die Typenstatik liegt zugrunde.</p>', dokumenttypen: [] }]);
            }
            return basis(url, init);
        });
        global.fetch = fetchMock as unknown as typeof fetch;
        global.URL.createObjectURL = vi.fn(() => `blob:vorschau-${Math.random()}`);
        global.URL.revokeObjectURL = vi.fn();
        renderEditor();
        await waitFor(() => expect(screen.getByText(/Musterweg 1/)).toBeInTheDocument(), { timeout: 3000 });

        await kopfAktion(user, 'Einfügen', 'Textbaustein');
        await user.click(await screen.findByRole('button', { name: /Statik/ }));
        await user.click(screen.getByRole('button', { name: /^Speichern/i }));

        await waitFor(() => expect(speicherAufrufe(fetchMock as unknown as ReturnType<typeof mockFetch>).length).toBeGreaterThan(0));
        const bloecke = JSON.parse(speicherAufrufe(fetchMock as unknown as ReturnType<typeof mockFetch>).at(-1)!.positionenJson as string).blocks;
        expect(bloecke.find((b: Record<string, unknown>) => b.type === 'TEXT')).toMatchObject({ textbausteinId: 4 });
        expect(bloecke.find((b: Record<string, unknown>) => b.type === 'TEXT').textbausteinRolle).toBeUndefined();
    });
});

describe('DocumentEditor – einfache Rechnung schliesst den Auftrag ab', () => {
    // DSGVO: ausschliesslich Dummy-Daten. Die Rechnung erbt die Bloecke des
    // Angebots samt IDs; "Rüstkosten" ist nicht angefallen und wird geloescht.
    const ANGEBOT_ID = 10;
    const BLOECKE = [
        { id: 's1', type: 'SERVICE', title: 'Geländer montieren', quantity: 1, unit: 'Stk', price: 9000, fontSize: 10 },
        { id: 's2', type: 'SERVICE', title: 'Anfahrt', quantity: 1, unit: 'psch', price: 600, fontSize: 10 },
        { id: 's3', type: 'SERVICE', title: 'Rüstkosten', quantity: 1, unit: 'psch', price: 400, fontSize: 10 },
    ];

    function verlaufAntwort(weiterePositionen: unknown[] = []) {
        return {
            basisdokumentId: ANGEBOT_ID,
            basisdokumentNummer: 'AN-2026-0010',
            basisdokumentTyp: 'ANGEBOT',
            basisdokumentBetragNetto: 10000,
            positionen: [
                { id: 1, dokumentNummer: 'RE-2026/08/00001', typ: 'RECHNUNG', datum: HEUTE_ISO, betragNetto: 10000, storniert: false },
                ...weiterePositionen,
            ],
            bereitsAbgerechnet: 10000,
            restbetrag: 0,
            basisdokumentPositionenJson: JSON.stringify({ blocks: BLOECKE, globalRabatt: 0 }),
        };
    }

    function mockFetchMitVerlauf(dokumentAbweichung: Record<string, unknown>, verlauf: unknown) {
        const basis = mockFetch({
            vorgaengerId: ANGEBOT_ID,
            positionenJson: JSON.stringify({ blocks: BLOECKE, globalRabatt: 0 }),
            ...dokumentAbweichung,
        });
        return vi.fn((url: string, init?: RequestInit) => {
            if (url === `/api/ausgangs-dokumente/${ANGEBOT_ID}/abrechnungsverlauf`) return jsonAntwort(verlauf);
            return basis(url, init);
        });
    }

    /** Abrechnungsstand aus den Vorschau-Requests, juengster zuletzt. */
    function vorschauVerlaeufe(fetchMock: ReturnType<typeof vi.fn>): Array<Record<string, unknown>> {
        return fetchMock.mock.calls
            .filter(call => call[0] === '/api/dokument-generator/preview')
            .map(call => JSON.parse((call[1] as RequestInit).body as string).abrechnungsverlauf)
            .filter(Boolean);
    }

    function muelleimer(container: HTMLElement, blockId: string): HTMLButtonElement {
        const treffer = Array.from(
            container.querySelectorAll<HTMLButtonElement>(`[data-block-id="${blockId}"] button`)
        ).find(b => b.querySelector('svg.lucide-trash-2'));
        if (!treffer) throw new Error(`Kein Löschen-Knopf für Block ${blockId} gefunden`);
        return treffer;
    }

    beforeEach(() => {
        global.URL.createObjectURL = vi.fn(() => `blob:vorschau-${Math.random()}`);
        global.URL.revokeObjectURL = vi.fn();
        window.HTMLElement.prototype.scrollIntoView = vi.fn();
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('meldet ohne andere Rechnung den Abschluss und nennt die entfallene Leistung', async () => {
        const fetchMock = mockFetchMitVerlauf({}, verlaufAntwort());
        global.fetch = fetchMock as unknown as typeof fetch;
        const { container } = renderEditor();
        await waitFor(() => expect(screen.getByDisplayValue('Rüstkosten')).toBeInTheDocument(), { timeout: 3000 });
        await waitFor(() => expect(fetchMock.mock.calls.some(c => c[0] === `/api/ausgangs-dokumente/${ANGEBOT_ID}/abrechnungsverlauf`)).toBe(true));

        fireEvent.click(muelleimer(container, 's3'));

        await waitFor(() => {
            const letzter = vorschauVerlaeufe(fetchMock).at(-1);
            expect(letzter?.differenzHinweis).toBe('Rüstkosten');
            expect(letzter?.schliesstAuftragAb).toBe(true);
            expect(letzter?.positionen).toEqual([]);
        }, { timeout: 5000 });
    });

    it('meldet keinen Abschluss, wenn am Angebot schon eine andere Rechnung haengt', async () => {
        const fetchMock = mockFetchMitVerlauf({}, verlaufAntwort([
            { id: 2, dokumentNummer: 'RE-2026/08/00002', typ: 'TEILRECHNUNG', datum: HEUTE_ISO, betragNetto: 2000, storniert: false },
        ]));
        global.fetch = fetchMock as unknown as typeof fetch;
        renderEditor();

        await waitFor(() => {
            const letzter = vorschauVerlaeufe(fetchMock).at(-1);
            expect(letzter?.schliesstAuftragAb).toBe(false);
            expect(letzter?.differenzHinweis).toBeNull();
        }, { timeout: 5000 });
    });

    it('laesst eine gebuchte Bestandsrechnung ohne gespeichertes Kennzeichen wie bisher', async () => {
        const fetchMock = mockFetchMitVerlauf({
            gebucht: true,
            positionenJson: JSON.stringify({ blocks: BLOECKE.slice(0, 2), globalRabatt: 0 }),
        }, verlaufAntwort());
        global.fetch = fetchMock as unknown as typeof fetch;
        renderEditor();

        await waitFor(() => {
            const letzter = vorschauVerlaeufe(fetchMock).at(-1);
            expect(letzter?.schliesstAuftragAb).toBe(false);
            expect(letzter?.differenzHinweis).toBeNull();
        }, { timeout: 5000 });
    });

    it('druckt eine gebuchte Rechnung mit gespeichertem Kennzeichen weiter als abschliessend', async () => {
        const fetchMock = mockFetchMitVerlauf({
            gebucht: true,
            positionenJson: JSON.stringify({ blocks: BLOECKE.slice(0, 2), globalRabatt: 0, schliesstAuftragAb: true }),
        }, verlaufAntwort());
        global.fetch = fetchMock as unknown as typeof fetch;
        renderEditor();

        await waitFor(() => {
            const letzter = vorschauVerlaeufe(fetchMock).at(-1);
            expect(letzter?.schliesstAuftragAb).toBe(true);
        }, { timeout: 5000 });
    });

    it('schickt bei gebuchter abschliessender Rechnung keine spaeter angelegten Rechnungen als Vorrechnungen', async () => {
        const fetchMock = mockFetchMitVerlauf({
            gebucht: true,
            positionenJson: JSON.stringify({ blocks: BLOECKE.slice(0, 2), globalRabatt: 0, schliesstAuftragAb: true }),
        }, verlaufAntwort([
            { id: 2, dokumentNummer: 'RE-2026/09/00002', typ: 'RECHNUNG', datum: HEUTE_ISO, betragNetto: 500, storniert: false },
        ]));
        global.fetch = fetchMock as unknown as typeof fetch;
        renderEditor();

        await waitFor(() => {
            const letzter = vorschauVerlaeufe(fetchMock).at(-1);
            expect(letzter?.schliesstAuftragAb).toBe(true);
            expect(letzter?.positionen).toEqual([]);
        }, { timeout: 5000 });
    });

    it('schreibt das Kennzeichen beim Speichern ins positionenJson', async () => {
        const fetchMock = mockFetchMitVerlauf({}, verlaufAntwort());
        global.fetch = fetchMock as unknown as typeof fetch;
        const user = userEvent.setup();
        const { container } = renderEditor();
        await waitFor(() => expect(screen.getByDisplayValue('Rüstkosten')).toBeInTheDocument(), { timeout: 3000 });
        await waitFor(() => expect(fetchMock.mock.calls.some(c => c[0] === `/api/ausgangs-dokumente/${ANGEBOT_ID}/abrechnungsverlauf`)).toBe(true));

        fireEvent.click(muelleimer(container, 's3'));
        await user.click(screen.getByRole('button', { name: /^Speichern/i }));

        await waitFor(() => expect(speicherAufrufe(fetchMock as unknown as ReturnType<typeof mockFetch>).length).toBeGreaterThan(0));
        const gespeichert = JSON.parse(speicherAufrufe(fetchMock as unknown as ReturnType<typeof mockFetch>).at(-1)!.positionenJson as string);
        expect(gespeichert.schliesstAuftragAb).toBe(true);
    });

    it('schreibt kein Kennzeichen, wenn am Angebot schon eine andere Rechnung haengt', async () => {
        const fetchMock = mockFetchMitVerlauf({}, verlaufAntwort([
            { id: 2, dokumentNummer: 'RE-2026/08/00002', typ: 'TEILRECHNUNG', datum: HEUTE_ISO, betragNetto: 2000, storniert: false },
        ]));
        global.fetch = fetchMock as unknown as typeof fetch;
        const user = userEvent.setup();
        const { container } = renderEditor();
        await waitFor(() => expect(screen.getByDisplayValue('Rüstkosten')).toBeInTheDocument(), { timeout: 3000 });
        await waitFor(() => expect(fetchMock.mock.calls.some(c => c[0] === `/api/ausgangs-dokumente/${ANGEBOT_ID}/abrechnungsverlauf`)).toBe(true));

        fireEvent.click(muelleimer(container, 's3'));
        await user.click(screen.getByRole('button', { name: /^Speichern/i }));

        await waitFor(() => expect(speicherAufrufe(fetchMock as unknown as ReturnType<typeof mockFetch>).length).toBeGreaterThan(0));
        const gespeichert = JSON.parse(speicherAufrufe(fetchMock as unknown as ReturnType<typeof mockFetch>).at(-1)!.positionenJson as string);
        expect(gespeichert).not.toHaveProperty('schliesstAuftragAb');
    });
});

describe('DocumentEditor – eigene Zeilen im Abrechnungsstand', () => {
    // DSGVO: ausschliesslich Dummy-Daten. Einfache Rechnung am Angebot, die den
    // Auftrag abschliesst; "Rüstkosten" fehlt -> Differenzzeile "Nicht angefallen".
    const ANGEBOT_ID = 10;
    const BLOECKE = [
        { id: 's1', type: 'SERVICE', title: 'Geländer montieren', quantity: 1, unit: 'Stk', price: 9000, fontSize: 10 },
        { id: 's2', type: 'SERVICE', title: 'Anfahrt', quantity: 1, unit: 'psch', price: 600, fontSize: 10 },
    ];
    const VERLAUF = {
        basisdokumentId: ANGEBOT_ID,
        basisdokumentNummer: 'AN-2026-0010',
        basisdokumentTyp: 'ANGEBOT',
        basisdokumentBetragNetto: 10000,
        positionen: [{ id: 1, dokumentNummer: 'RE-2026/08/00001', typ: 'RECHNUNG', datum: HEUTE_ISO, betragNetto: 9600, storniert: false }],
        bereitsAbgerechnet: 9600,
        restbetrag: 400,
        basisdokumentPositionenJson: JSON.stringify({ blocks: [...BLOECKE, { id: 's3', type: 'SERVICE', title: 'Rüstkosten', quantity: 1, unit: 'psch', price: 400 }], globalRabatt: 0 }),
    };

    function mockMitVerlauf(positionenJson: Record<string, unknown>, verlauf: unknown = VERLAUF) {
        const basis = mockFetch({ vorgaengerId: ANGEBOT_ID, positionenJson: JSON.stringify(positionenJson) });
        return vi.fn((url: string, init?: RequestInit) => {
            if (url === `/api/ausgangs-dokumente/${ANGEBOT_ID}/abrechnungsverlauf`) return jsonAntwort(verlauf);
            return basis(url, init);
        });
    }

    function letzterVerlauf(fetchMock: ReturnType<typeof vi.fn>): Record<string, unknown> | undefined {
        return fetchMock.mock.calls
            .filter(call => call[0] === '/api/dokument-generator/preview')
            .map(call => JSON.parse((call[1] as RequestInit).body as string).abrechnungsverlauf)
            .filter(Boolean)
            .at(-1);
    }

    beforeEach(() => {
        global.URL.createObjectURL = vi.fn(() => `blob:vorschau-${Math.random()}`);
        global.URL.revokeObjectURL = vi.fn();
        window.HTMLElement.prototype.scrollIntoView = vi.fn();
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('zeigt den Abrechnungsstand links, nimmt die Differenzzeile von der Rechnung und speichert das', async () => {
        const fetchMock = mockMitVerlauf({ blocks: BLOECKE, globalRabatt: 0 });
        global.fetch = fetchMock as unknown as typeof fetch;
        const user = userEvent.setup();
        renderEditor();

        await waitFor(() => expect(screen.getByText('Nicht angefallen')).toBeInTheDocument(), { timeout: 5000 });
        expect(screen.getByText('diese Rechnung')).toBeInTheDocument();
        // Alte Rechnung ohne Schluessel: alles automatisch.
        await waitFor(() => {
            const verlauf = letzterVerlauf(fetchMock);
            expect(verlauf?.dieseRechnungZeile).toBeNull();
            expect(verlauf?.differenzZeile).toBeNull();
        }, { timeout: 5000 });

        await user.click(screen.getAllByRole('button', { name: 'Zeile von der Rechnung entfernen' })[1]);

        expect(screen.getByText('Steht nicht auf der Rechnung')).toBeInTheDocument();
        await waitFor(() => expect(letzterVerlauf(fetchMock)?.differenzZeile)
            .toEqual({ bezeichnung: null, unterzeile: null, ausblenden: true }), { timeout: 5000 });

        await user.click(screen.getByRole('button', { name: /^Speichern/i }));
        await waitFor(() => expect(speicherAufrufe(fetchMock as unknown as ReturnType<typeof mockFetch>).length).toBeGreaterThan(0));
        const gespeichert = JSON.parse(speicherAufrufe(fetchMock as unknown as ReturnType<typeof mockFetch>).at(-1)!.positionenJson as string);
        expect(gespeichert.abschlussZeilen).toEqual({ differenz: { ausgeblendet: true } });

        await user.click(screen.getByRole('button', { name: 'Wieder einblenden' }));
        expect(screen.queryByText('Steht nicht auf der Rechnung')).toBeNull();
    });

    it('schickt gespeicherte Anpassungen nicht mit, wenn der Abrechnungsstand nicht sichtbar ist', async () => {
        // Inzwischen haengt eine weitere Rechnung am Angebot: die einfache Rechnung
        // schliesst nicht mehr ab, links steht kein Abrechnungsstand.
        const mitWeitererRechnung = {
            ...VERLAUF,
            positionen: [
                ...VERLAUF.positionen,
                { id: 2, dokumentNummer: 'RE-2026/08/00002', typ: 'RECHNUNG', datum: HEUTE_ISO, betragNetto: 100, storniert: false },
            ],
        };
        const fetchMock = mockMitVerlauf({
            blocks: BLOECKE,
            globalRabatt: 0,
            abschlussZeilen: { dieseRechnung: { bezeichnung: 'Rechnung Treppengeländer' }, differenz: { ausgeblendet: true } },
        }, mitWeitererRechnung);
        global.fetch = fetchMock as unknown as typeof fetch;
        renderEditor();

        await waitFor(() => {
            const verlauf = letzterVerlauf(fetchMock);
            expect(verlauf?.schliesstAuftragAb).toBe(false);
            expect(verlauf?.dieseRechnungZeile).toBeNull();
            expect(verlauf?.differenzZeile).toBeNull();
        }, { timeout: 5000 });
        expect(screen.queryByText('Rechnung Treppengeländer')).toBeNull();
    });

    it('laedt gespeicherte eigene Texte und schickt sie ans PDF', async () => {
        const fetchMock = mockMitVerlauf({
            blocks: BLOECKE,
            globalRabatt: 0,
            abschlussZeilen: { dieseRechnung: { bezeichnung: 'Rechnung Treppengeländer' } },
        });
        global.fetch = fetchMock as unknown as typeof fetch;
        renderEditor();

        await waitFor(() => expect(screen.getByText('Rechnung Treppengeländer')).toBeInTheDocument(), { timeout: 5000 });
        await waitFor(() => expect(letzterVerlauf(fetchMock)?.dieseRechnungZeile)
            .toEqual({ bezeichnung: 'Rechnung Treppengeländer', unterzeile: null, ausblenden: false }), { timeout: 5000 });
    });
});

describe('DocumentEditor – Timer nach dem Schließen', () => {
    // Regression (CI-Lauf zu PR #317): Nach erfolgreichem Speichern zeigt der
    // Knopf 2 s lang „Gespeichert“. Der Timer dafür wurde beim Schließen des
    // Editors nicht abgeräumt und feuerte nach Testende, als jsdom schon
    // abgebaut war („window is not defined“) – der ganze Testlauf brach ab.
    let fetchMock: ReturnType<typeof mockFetch>;

    beforeEach(() => {
        fetchMock = mockFetch();
        global.fetch = fetchMock as unknown as typeof fetch;
        global.URL.createObjectURL = vi.fn(() => `blob:vorschau-${Math.random()}`);
        global.URL.revokeObjectURL = vi.fn();
    });

    afterEach(() => {
        vi.useRealTimers();
        vi.restoreAllMocks();
    });

    it('lässt nach dem Speichern und Schließen keinen Timer zurück', async () => {
        vi.useFakeTimers();
        const { unmount } = renderEditor();
        await warteMitFakeTimern(() => expect(zahlungszielFeld()).toHaveValue('14'));

        zahlungszielEingeben('5');
        // Auto-Save prueft alle 10 s.
        await act(async () => { await vi.advanceTimersByTimeAsync(10_000); });
        await warteMitFakeTimern(() => expect(screen.getByText('Gespeichert')).toBeInTheDocument());

        // Schließen, bevor die 2 s um sind.
        unmount();

        expect(vi.getTimerCount()).toBe(0);
        // Auch ein Vorspulen darf nichts mehr auslösen.
        expect(() => vi.advanceTimersByTime(2_000)).not.toThrow();
    });
});
