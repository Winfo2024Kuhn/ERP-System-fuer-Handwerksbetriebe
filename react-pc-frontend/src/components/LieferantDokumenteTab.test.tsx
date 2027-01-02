import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, MemoryRouter, RouterProvider } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { eintrag } from '../features/lieferanten/dokumente/hochladen/hochladenTestdaten';
import LieferantDokumenteTab from './LieferantDokumenteTab';
import { POSITIONSSUCHE_FEHLER_TEXT } from '../features/lieferanten/dokumente/usePositionssuche';
import { ToastProvider } from './ui/toast';
import { ConfirmProvider } from './ui/confirm-dialog';
import type { LieferantDokument, LieferantDokumentTyp } from '../types';

// useOptionalAuth: das Fenster „Dokument hochladen“ fragt über useKiFunktionAktiv(), ob die KI an ist (ohne Rahmen: an).
const auth = vi.hoisted(() => ({ isAdmin: false }));
vi.mock('../auth/AuthContext', () => ({ useAuth: () => ({ isAdmin: auth.isAdmin }), useOptionalAuth: () => null }));
vi.mock('./ui/PdfCanvasViewer', () => ({
    PdfCanvasViewer: ({ url }: { url: string }) => <div data-testid="pdf">{url}</div>,
}));

/**
 * Lieferanten-Reiter „Dokumente“: Typ-Filter Werkstoffzeugnis und die
 * Positionssuche (Material, Charge …) zusätzlich zur Suche im Browser.
 * DSGVO: nur Fantasie-Daten (Musterstahl GmbH).
 */

const LIEFERANT_ID = 7;

function dokument(id: number, typ: LieferantDokumentTyp, nummer: string): LieferantDokument {
    return {
        id,
        typ,
        originalDateiname: `${nummer}.pdf`,
        uploadDatum: '2026-09-01T10:00:00',
        geschaeftsdaten: { dokumentNummer: nummer, dokumentDatum: '2026-09-01' },
        projektAnteile: [],
        verknuepfteDokumente: [],
    };
}

const DOKUMENTE = [
    dokument(1, 'LIEFERSCHEIN', 'LS-1001'),
    dokument(2, 'WERKSTOFFZEUGNIS', 'WZ-2002'),
    dokument(3, 'RECHNUNG', 'RE-3003'),
];

function antwort(body: unknown, status = 200) {
    return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

function rendere(dokumente = DOKUMENTE, adresse = '/lieferanten') {
    return render(
        <MemoryRouter initialEntries={[adresse]}>
            <ToastProvider>
                <ConfirmProvider>
                    <LieferantDokumenteTab lieferantId={LIEFERANT_ID} lieferantName="Musterstahl GmbH" dokumente={dokumente} />
                </ConfirmProvider>
            </ToastProvider>
        </MemoryRouter>,
    );
}

function suchfeld() {
    return screen.getByRole('textbox', { name: 'Dokumente durchsuchen' });
}

function sichtbareNummern() {
    return screen.queryAllByRole('heading', { level: 4 }).map(h => h.textContent);
}

function positionssucheAufrufe(fetchMock: ReturnType<typeof vi.fn>) {
    return fetchMock.mock.calls.filter(([url]) => String(url).includes('/positionssuche'));
}

describe('LieferantDokumenteTab – verlinktes Dokument (?dokument=)', () => {
    beforeEach(() => {
        globalThis.fetch = vi.fn((url: string) => Promise.resolve(url === '/api/werkstoffzeugnisse/2'
            ? antwort({ dokumentId: 2, version: 0, seitenGesamt: 1, stand: 'NICHT_GELESEN', vonHand: false, bearbeitetVon: null, bearbeitetAm: null, aufteilbar: false, nichtAufteilbarGrund: null, offeneSeiten: [], originalUrl: '', darfBearbeiten: true, teile: [] })
            : antwort([]))) as unknown as typeof fetch;
    });
    afterEach(() => vi.restoreAllMocks());

    it('öffnet das Zeugnis aus der Glocke und nach dem Schließen nicht noch einmal', async () => {
        rendere(DOKUMENTE, `/lieferanten?lieferantId=${LIEFERANT_ID}&tab=dokumente&dokument=2`);
        const fenster = await screen.findByRole('dialog', { name: 'Dokument bearbeiten' });
        expect(await within(fenster).findByRole('heading', { name: 'Inhalt des Werkstoffzeugnisses' })).toBeInTheDocument();
        fireEvent.click(within(fenster).getByRole('button', { name: 'Abbrechen' }));
        await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Dokument bearbeiten' })).toBeNull());
    });

    it('nimmt den Hinweis „Neu aufteilen“ nach dem Speichern weg, auch wenn die Beträge gleich bleiben', async () => {
        const satz = 'Die Rechnung wurde neu ausgelesen. Ordne sie neu zu und speichere.';
        const anteil = { projektId: 10, projektName: 'Halle Mustermann', prozentanteil: null, betrag: 50 };
        const rechnung = { ...DOKUMENTE[2], projektAnteile: [anteil] } as unknown as LieferantDokument;
        let gespeichert = false;
        globalThis.fetch = vi.fn((url: string) => {
            if (url.endsWith('/positionen/3/zuordnen')) { gespeichert = true; return Promise.resolve(antwort({ success: true })); }
            if (url.endsWith('/positionen/3/vorschau')) return Promise.resolve(antwort({ ziele: [], nichtZugeordnet: 0, speicherbar: true, hinweis: null }));
            if (url.endsWith('/positionen/3')) {
                return Promise.resolve(antwort({
                    geschaeftsdokumentId: 3, dokumentTyp: 'RECHNUNG', auslesbar: true, nachPositionenAufgeteilt: true, neuAufteilenHinweis: gespeichert ? null : satz,
                    positionen: [{ id: 1, positionNr: 1, positionsArt: 'WARE', bezeichnung: 'Flachstahl', menge: 2, gesamtpreisNetto: 50, projektId: 10, projektName: 'Halle Mustermann', kostenstelleId: null }],
                }));
            }
            if (url.includes('/zuordnungen/3')) return Promise.resolve(antwort([anteil]));
            if (url.includes('/geschaeftsdaten/3')) return Promise.resolve(antwort({ id: 3, dokumentTyp: 'RECHNUNG', dokumentNummer: 'RE-3003', betragNetto: 50 }));
            if (url.endsWith('/acquire')) return Promise.resolve(antwort({ status: 'ACQUIRED', holderUserId: 9, holderDisplayName: 'Max Mustermann', acquiredAt: '2026-09-01T09:00:00Z', lastHeartbeatAt: '2026-09-01T09:00:00Z' }));
            return Promise.resolve(antwort(url.includes('/lieferanten/7/dokumente') ? [rechnung] : []));
        }) as unknown as typeof fetch;
        rendere([rechnung], `/lieferanten?lieferantId=${LIEFERANT_ID}&tab=dokumente&dokument=3`);

        const bearbeiten = await screen.findByRole('dialog', { name: 'Dokument bearbeiten' });
        const knopf = await within(bearbeiten).findByRole('button', { name: 'Neu aufteilen' });
        await waitFor(() => expect(knopf).toBeEnabled());
        fireEvent.click(knopf);
        const fenster = await screen.findByRole('dialog', { name: 'Rechnung RE-3003' });
        await waitFor(() => expect(within(fenster).getByRole('button', { name: 'Speichern' })).toBeEnabled());
        fireEvent.click(within(fenster).getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(screen.queryByText(satz)).toBeNull());
        expect(await within(bearbeiten).findByRole('button', { name: 'Aufteilung bearbeiten' })).toBeInTheDocument();
    });

    it('sagt Bescheid, wenn es das Dokument nicht mehr gibt', async () => {
        rendere(DOKUMENTE, `/lieferanten?lieferantId=${LIEFERANT_ID}&tab=dokumente&dokument=99`);
        expect(await screen.findByText('Das Dokument ist nicht mehr da. Vielleicht wurde es gelöscht.')).toBeInTheDocument();
        expect(screen.queryByRole('dialog', { name: 'Dokument bearbeiten' })).toBeNull();
    });

    it('wartet, solange noch der vorige Lieferant angezeigt wird', async () => {
        rendere(DOKUMENTE, '/lieferanten?lieferantId=8&tab=dokumente&dokument=99');
        await screen.findByRole('textbox', { name: 'Dokumente durchsuchen' });
        expect(screen.queryByText(/Das Dokument ist nicht mehr da/)).toBeNull();
    });
});

describe('LieferantDokumenteTab – Werkstoffzeugnis und Positionssuche', () => {
    let fetchMock: ReturnType<typeof vi.fn>;

    beforeEach(() => {
        vi.useFakeTimers({ shouldAdvanceTime: true });
        fetchMock = vi.fn((url: string) => {
            if (url.includes('/positionssuche')) {
                return Promise.resolve(antwort([{ dokumentId: 2, trefferText: 'Flachstahl 50x5 · S235JR · Charge 123456', weitereTreffer: 2 }]));
            }
            return Promise.resolve(antwort([]));
        });
        globalThis.fetch = fetchMock as unknown as typeof fetch;
    });

    afterEach(() => {
        vi.useRealTimers();
        vi.restoreAllMocks();
    });

    it('beschriftet das Zeugnis und bietet den Platzhalter für Material und Charge', () => {
        rendere();
        expect(suchfeld()).toHaveAttribute('placeholder', 'Nummer, Material, Charge, Kommission …');
        expect(screen.getAllByText('Werkstoffzeugnis').length).toBeGreaterThan(0);
        expect(sichtbareNummern()).toEqual(expect.arrayContaining(['LS-1001', 'WZ-2002', 'RE-3003']));
    });

    it('filtert auf Werkstoffzeugnisse', async () => {
        rendere();
        fireEvent.click(screen.getByRole('combobox', { name: 'Dokumenttyp' }));
        fireEvent.click(await screen.findByRole('option', { name: 'Werkstoffzeugnisse' }));
        expect(sichtbareNummern()).toEqual(['WZ-2002']);
    });

    it('fragt die Positionen erst nach 300 ms ab und vereinigt mit den Browser-Treffern', async () => {
        rendere();
        fireEvent.change(suchfeld(), { target: { value: 'LS' } });

        // Browser-Suche wirkt sofort
        expect(sichtbareNummern()).toEqual(['LS-1001']);
        // Synchron: shouldAdvanceTime schiebt die Uhr alle 20 ms echter Zeit weiter. Ein
        // asynchrones act gäbe ihm unter Last Gelegenheit, aus 299 ms über 300 ms zu machen.
        act(() => { vi.advanceTimersByTime(299); });
        expect(positionssucheAufrufe(fetchMock)).toHaveLength(0);

        fireEvent.change(suchfeld(), { target: { value: 'S235' } });
        await act(async () => { vi.advanceTimersByTime(300); });
        expect(positionssucheAufrufe(fetchMock)).toHaveLength(1);
        expect(positionssucheAufrufe(fetchMock)[0][0]).toBe(`/api/lieferanten/${LIEFERANT_ID}/dokumente/positionssuche?q=S235`);

        // Zeugnis kommt über die Positionen dazu, mit Trefferzeile
        expect(await screen.findByText('WZ-2002')).toBeInTheDocument();
        expect(sichtbareNummern()).toEqual(['WZ-2002']);
        const zeile = screen.getByTestId('positions-treffer');
        expect(zeile).toHaveTextContent('Flachstahl 50x5 · S235JR · Charge 123456 und 2 weitere');
        expect(within(zeile).getByText('S235')).toBeInstanceOf(HTMLElement);
        expect(within(zeile).getByText('S235').tagName).toBe('MARK');
    });

    it('zeigt Browser-Treffer und Positionstreffer zusammen', async () => {
        fetchMock.mockImplementation((url: string) => Promise.resolve(
            url.includes('/positionssuche')
                ? antwort([{ dokumentId: 2, trefferText: 'Rundrohr RE 33,7', weitereTreffer: 0 }])
                : antwort([]),
        ));
        rendere();
        fireEvent.change(suchfeld(), { target: { value: 'RE' } });
        expect(sichtbareNummern()).toEqual(['RE-3003']);
        await act(async () => { vi.advanceTimersByTime(300); });
        expect(await screen.findByText('WZ-2002')).toBeInTheDocument();
        expect(sichtbareNummern()).toEqual(expect.arrayContaining(['RE-3003', 'WZ-2002']));
        expect(screen.getByText(/von 3 Dokumenten gefunden/).textContent).toContain('2');
    });

    it('schickt unter zwei Zeichen keine Positionssuche', async () => {
        rendere();
        fireEvent.change(suchfeld(), { target: { value: ' S ' } });
        await act(async () => { vi.advanceTimersByTime(1000); });
        expect(positionssucheAufrufe(fetchMock)).toHaveLength(0);
    });

    it('bricht eine laufende Anfrage ab, wenn weiter getippt wird', async () => {
        const signale: AbortSignal[] = [];
        fetchMock.mockImplementation((url: string, init?: RequestInit) => {
            if (!url.includes('/positionssuche')) return Promise.resolve(antwort([]));
            if (init?.signal) signale.push(init.signal);
            return new Promise<Response>((_resolve, reject) => {
                init?.signal?.addEventListener('abort', () => reject(new DOMException('abgebrochen', 'AbortError')));
            });
        });
        rendere();
        fireEvent.change(suchfeld(), { target: { value: 'Flach' } });
        await act(async () => { vi.advanceTimersByTime(300); });
        expect(signale).toHaveLength(1);
        fireEvent.change(suchfeld(), { target: { value: 'Flachstahl' } });
        expect(signale[0].aborted).toBe(true);
    });

    it('meldet einen Fehler der Positionssuche genau einmal – die Browser-Treffer bleiben', async () => {
        fetchMock.mockImplementation((url: string) => Promise.resolve(
            url.includes('/positionssuche') ? new Response(null, { status: 500 }) : antwort([]),
        ));
        rendere();
        fireEvent.change(suchfeld(), { target: { value: 'LS-1001' } });
        await act(async () => { vi.advanceTimersByTime(300); });
        expect(positionssucheAufrufe(fetchMock)).toHaveLength(1);
        expect(sichtbareNummern()).toEqual(['LS-1001']);
        expect(screen.queryByTestId('positions-treffer')).toBeNull();
        expect(await screen.findByText(POSITIONSSUCHE_FEHLER_TEXT)).toBeInTheDocument();

        // Weitere Fehler im selben Reiter: kein zweiter Toast
        fireEvent.change(suchfeld(), { target: { value: 'LS-100' } });
        await act(async () => { vi.advanceTimersByTime(300); });
        expect(positionssucheAufrufe(fetchMock)).toHaveLength(2);
        await act(async () => { await Promise.resolve(); });
        expect(screen.getAllByText(POSITIONSSUCHE_FEHLER_TEXT)).toHaveLength(1);
    });

    it('meldet auch ohne Anmeldung (401) einmal', async () => {
        fetchMock.mockImplementation((url: string) => (url.includes('/positionssuche')
            ? Promise.resolve(new Response(null, { status: 401 }))
            : Promise.resolve(antwort([]))));
        rendere();
        fireEvent.change(suchfeld(), { target: { value: 'S235' } });
        await act(async () => { vi.advanceTimersByTime(300); });
        expect(await screen.findByText(POSITIONSSUCHE_FEHLER_TEXT)).toBeInTheDocument();
    });

    it('meldet einen Netzwerkfehler einmal', async () => {
        fetchMock.mockImplementation((url: string) => (url.includes('/positionssuche')
            ? Promise.reject(new TypeError('Failed to fetch'))
            : Promise.resolve(antwort([]))));
        rendere();
        fireEvent.change(suchfeld(), { target: { value: 'S235' } });
        await act(async () => { vi.advanceTimersByTime(300); });
        expect(await screen.findByText(POSITIONSSUCHE_FEHLER_TEXT)).toBeInTheDocument();
    });

    it('wertet eine abgebrochene Anfrage nicht als Fehler', async () => {
        fetchMock.mockImplementation((url: string, init?: RequestInit) => {
            if (!url.includes('/positionssuche')) return Promise.resolve(antwort([]));
            return new Promise<Response>((_resolve, reject) => {
                init?.signal?.addEventListener('abort', () => reject(new DOMException('abgebrochen', 'AbortError')));
            });
        });
        rendere();
        fireEvent.change(suchfeld(), { target: { value: 'Flach' } });
        await act(async () => { vi.advanceTimersByTime(300); });
        fireEvent.change(suchfeld(), { target: { value: '' } });
        await act(async () => { await Promise.resolve(); await Promise.resolve(); });
        expect(screen.queryByText(POSITIONSSUCHE_FEHLER_TEXT)).toBeNull();
    });

    it('zeigt den Treffer auch für ein Zeugnis in einer Dokumentenkette', async () => {
        const ls = { ...dokument(1, 'LIEFERSCHEIN', 'LS-1001'), verknuepfteDokumente: [{ id: 2, typ: 'WERKSTOFFZEUGNIS' as const }] };
        const zeugnis = { ...dokument(2, 'WERKSTOFFZEUGNIS', 'WZ-2002'), verknuepfteDokumente: [{ id: 1, typ: 'LIEFERSCHEIN' as const }] };
        fetchMock.mockImplementation((url: string) => Promise.resolve(
            url.includes('/positionssuche')
                ? antwort([
                    { dokumentId: 1, trefferText: 'Flachstahl 50x5', weitereTreffer: 0 },
                    { dokumentId: 2, trefferText: 'Flachstahl 50x5 · S235JR', weitereTreffer: 0 },
                ])
                : antwort([]),
        ));
        rendere([ls, zeugnis]);
        fireEvent.change(suchfeld(), { target: { value: 'flachstahl' } });
        await act(async () => { vi.advanceTimersByTime(300); });
        expect(await screen.findByText(/Dokumentenketten \(1\)/)).toBeInTheDocument();
        expect(await screen.findAllByTestId('positions-treffer')).toHaveLength(2);
        expect(screen.getByText('Werkstoffzeugnis WZ-2002')).toBeInTheDocument();
    });
});

describe('LieferantDokumenteTab – Dokument einer Kette zuordnen', () => {
    let fetchMock: ReturnType<typeof vi.fn>;
    const zeugnisVorschlag = {
        dokument: {
            id: 2, typ: 'WERKSTOFFZEUGNIS', dokumentNummer: 'WZ-2002', dokumentDatum: '2026-09-01', betragBrutto: null, betragNetto: null,
            liefertermin: null, dateiname: 'WZ-2002.pdf', pdfUrl: '/pdf/WZ-2002',
        },
        lieferantName: 'Musterstahl GmbH', kettenDokumentId: 1, kettenDokumentTyp: 'LIEFERSCHEIN', kettenDokumentNummer: 'LS-1001',
        trefferquote: 88, sicher: true, eindeutig: true, gruende: ['Belegnummer wird genannt'], gehoertSchonZu: null,
    };

    beforeEach(() => {
        fetchMock = vi.fn((url: string) => {
            if (url.includes('/ketten-vorschlaege')) return Promise.resolve(antwort([zeugnisVorschlag]));
            if (url.includes('/ketten-verknuepfen')) return Promise.resolve(antwort({ success: true }));
            return Promise.resolve(antwort([]));
        });
        globalThis.fetch = fetchMock as unknown as typeof fetch;
    });

    afterEach(() => vi.restoreAllMocks());

    const aufrufe = (teil: string) => fetchMock.mock.calls.filter(([url]) => String(url).includes(teil));

    it('bietet „Zu Kette zuordnen“ an Einzeldokumenten, nicht bei Sonstigem', () => {
        rendere([...DOKUMENTE, dokument(4, 'SONSTIG', 'SO-4004')]);
        expect(screen.getByRole('button', { name: 'Werkstoffzeugnis WZ-2002 zu Kette zuordnen' })).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Lieferschein LS-1001 zu Kette zuordnen' })).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /SO-4004 zu Kette zuordnen/ })).not.toBeInTheDocument();
    });

    it('ordnet ein Einzeldokument zu und lädt die Dokumente neu', async () => {
        rendere();
        await userEvent.click(screen.getByRole('button', { name: 'Werkstoffzeugnis WZ-2002 zu Kette zuordnen' }));
        // Aus Sicht des Nutzers sucht dieses Dokument seine Bestellung
        const dialog = await screen.findByRole('dialog', { name: /Passende Bestellung suchen – Musterstahl GmbH/ });
        expect(within(dialog).getByRole('region', { name: 'Dieses Dokument' })).toBeInTheDocument();
        await within(dialog).findByText('Belegnummer wird genannt');
        expect(aufrufe('/ketten-vorschlaege')[0][0]).toBe('/api/bestellungen-uebersicht/ketten-vorschlaege?dokumentIds=2&alleLieferanten=false');
        // Vorschau des eigenen Dokuments über den Download des Lieferanten
        expect(within(dialog).getAllByTestId('pdf')[0]).toHaveTextContent(`/api/lieferanten/${LIEFERANT_ID}/dokumente/2/download`);

        await userEvent.click(within(dialog).getByRole('button', { name: 'Werkstoffzeugnis WZ-2002 gehört dazu' }));
        await waitFor(() => expect(aufrufe('/ketten-verknuepfen')).toHaveLength(1));
        expect(JSON.parse((aufrufe('/ketten-verknuepfen')[0][1] as RequestInit).body as string)).toEqual({ kettenDokumentId: 1, dokumentId: 2 });
        await waitFor(() => expect(screen.queryByRole('dialog', { name: /Passende Bestellung suchen/ })).not.toBeInTheDocument());
        await waitFor(() => expect(aufrufe(`/api/lieferanten/${LIEFERANT_ID}/dokumente`).length).toBeGreaterThan(0));
    });

    it('öffnet an einer Dokumentenkette die Suche mit allen Dokumenten der Kette', async () => {
        const ls = { ...dokument(1, 'LIEFERSCHEIN', 'LS-1001'), verknuepfteDokumente: [{ id: 3, typ: 'RECHNUNG' as const }] };
        const re = { ...dokument(3, 'RECHNUNG', 'RE-3003'), verknuepfteDokumente: [{ id: 1, typ: 'LIEFERSCHEIN' as const }] };
        rendere([ls, re, dokument(2, 'WERKSTOFFZEUGNIS', 'WZ-2002')]);
        await userEvent.click(screen.getByRole('button', { name: 'Dokument zur Kette RE-3003 hinzufügen' }));
        await screen.findByRole('dialog', { name: /Dokument zur Kette hinzufügen/ });
        await waitFor(() => expect(aufrufe('/ketten-vorschlaege')).toHaveLength(1));
        expect(aufrufe('/ketten-vorschlaege')[0][0]).toBe('/api/bestellungen-uebersicht/ketten-vorschlaege?dokumentIds=1&dokumentIds=3&alleLieferanten=false');

        await userEvent.click(screen.getByRole('button', { name: 'Abbrechen' }));
        expect(screen.queryByRole('dialog', { name: /Dokument zur Kette hinzufügen/ })).not.toBeInTheDocument();
        expect(aufrufe('/ketten-verknuepfen')).toHaveLength(0);
    });
});

describe('LieferantDokumenteTab – Kette als gerade Linie', () => {
    beforeEach(() => {
        globalThis.fetch = vi.fn(() => Promise.resolve(antwort([]))) as unknown as typeof fetch;
    });

    afterEach(() => vi.restoreAllMocks());

    function mitDatum(id: number, typ: LieferantDokumentTyp, nummer: string, datum: string | undefined, verknuepft: Array<[number, LieferantDokumentTyp]>, extra: Partial<LieferantDokument> = {}): LieferantDokument {
        const basis = dokument(id, typ, nummer);
        return {
            ...basis,
            geschaeftsdaten: { ...basis.geschaeftsdaten, dokumentDatum: datum },
            verknuepfteDokumente: verknuepft.map(([refId, refTyp]) => ({ id: refId, typ: refTyp })),
            ...extra,
        };
    }

    it('zeigt alle Belege untereinander, das Zeugnis unter seinem Lieferschein, und öffnet per Klick die Details', async () => {
        const ab = mitDatum(10, 'AUFTRAGSBESTAETIGUNG', 'AB-55', '2026-03-14', []);
        const ls1 = mitDatum(11, 'LIEFERSCHEIN', 'LS-1', '2026-03-20', [[10, 'AUFTRAGSBESTAETIGUNG']], { uploadedByName: 'Max Mustermann' });
        const ls2 = mitDatum(12, 'LIEFERSCHEIN', 'LS-2', '2026-03-27', [[10, 'AUFTRAGSBESTAETIGUNG']]);
        // Zeugnis ohne Datum, Verknüpfung nur vom Zeugnis zum Lieferschein
        const zeugnis = mitDatum(13, 'WERKSTOFFZEUGNIS', '4107891', undefined, [[11, 'LIEFERSCHEIN']]);
        const re = mitDatum(14, 'RECHNUNG', 'R-900', '2026-04-02', [[12, 'LIEFERSCHEIN']], {
            geschaeftsdaten: { dokumentNummer: 'R-900', dokumentDatum: '2026-04-02', betragBrutto: 1250, referenzNummer: 'REF-77' },
        });
        rendere([re, zeugnis, ls2, ab, ls1]);

        const liste = screen.getByRole('list', { name: 'Belege der Kette R-900' });
        expect(within(liste).getAllByRole('listitem').map(z => z.textContent)).toEqual([
            expect.stringContaining('AB-55'),
            expect.stringContaining('LS-1'),
            expect.stringContaining('4107891'),
            expect.stringContaining('LS-2'),
            expect.stringContaining('R-900'),
        ]);
        // Keine waagrechten Kästen mehr, eine Linie mit fünf Punkten
        expect(liste.querySelectorAll('[data-punkt]')).toHaveLength(5);
        // Zeugnis ohne Belegdatum: Eingangsdatum mit Hinweis
        expect(within(liste).getByText('Eingang')).toBeInTheDocument();
        // Zusatzzeile mit Referenz und Erfasser
        expect(within(liste).getByText('Ref: REF-77')).toBeInTheDocument();
        expect(within(liste).getByText('Max Mustermann')).toBeInTheDocument();

        await userEvent.click(within(liste).getByRole('button', { name: /^Lieferschein LS-2 \d/ }));
        expect(await screen.findByRole('dialog', { name: 'Dokument bearbeiten' })).toBeInTheDocument();
    });
});

describe('LieferantDokumenteTab – Beleg löschen und Abgelegt', () => {
    let fetchMock: ReturnType<typeof vi.fn>;

    beforeEach(() => {
        auth.isAdmin = true;
    });

    afterEach(() => {
        auth.isAdmin = false;
        vi.unstubAllGlobals();
    });

    it('fragt vor dem Löschen nach und entfernt den Beleg erst nach Bestätigung', async () => {
        fetchMock = vi.fn(() => Promise.resolve(new Response(null, { status: 204 })));
        vi.stubGlobal('fetch', fetchMock);
        const user = userEvent.setup();
        rendere([dokument(4, 'SONSTIG', 'SO-4004')]);

        await user.click(screen.getByRole('button', { name: 'Beleg löschen' }));
        const dialog = await screen.findByRole('dialog');
        expect(within(dialog).getByText(/SO-4004/)).toBeInTheDocument();

        await user.click(within(dialog).getByRole('button', { name: 'Abbrechen' }));
        expect(fetchMock).not.toHaveBeenCalled();

        await user.click(screen.getByRole('button', { name: 'Beleg löschen' }));
        await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Löschen' }));

        await waitFor(() => expect(screen.queryByText('SO-4004')).not.toBeInTheDocument());
        expect(fetchMock).toHaveBeenCalledWith('/api/lieferant-dokumente/4', { method: 'DELETE' });
    });

    it('zeigt die Begründung des Servers, wenn der Beleg nicht gelöscht werden darf', async () => {
        const meldung = 'Eine Rechnung kann nach GoBD nicht gelöscht werden.';
        vi.stubGlobal('fetch', vi.fn(() => Promise.resolve(antwort({ message: meldung }, 422))));
        const user = userEvent.setup();
        rendere([dokument(3, 'RECHNUNG', 'RE-3003')]);

        await user.click(screen.getByRole('button', { name: 'Beleg löschen' }));
        await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Löschen' }));

        expect(await screen.findByText(meldung)).toBeInTheDocument();
        expect(screen.getByText('RE-3003')).toBeInTheDocument();
    });

    it('kennzeichnet abgelegte Belege und erklärt das Kennzeichen', async () => {
        vi.stubGlobal('fetch', vi.fn(() => Promise.resolve(antwort([]))));
        const user = userEvent.setup();
        rendere([{ ...dokument(5, 'LIEFERSCHEIN', 'LS-5005'), ausgeblendet: true }, dokument(6, 'LIEFERSCHEIN', 'LS-6006')]);

        expect(screen.getAllByText('Abgelegt')).toHaveLength(1);
        await user.click(screen.getByRole('button', { name: /Abgelegt/ }));
        expect(await screen.findByText(/wurde auf der Seite Bestellungen abgelegt/)).toBeInTheDocument();
    });
});

describe('LieferantDokumenteTab – Stift „Bearbeiten“ und Zuordnung auf der Karte', () => {
    beforeEach(() => {
        globalThis.fetch = vi.fn(() => Promise.resolve(antwort([]))) as unknown as typeof fetch;
    });
    afterEach(() => vi.restoreAllMocks());

    const zugeordnet = (): LieferantDokument => ({
        ...dokument(8, 'RECHNUNG', '0008882419'),
        geschaeftsdaten: { dokumentNummer: '0008882419', dokumentDatum: '2026-09-02', betragNetto: 29.51, betragBrutto: 35.9 },
        projektAnteile: [{ id: 1, kostenstelleId: 3, kostenstelleName: 'Fuhrpark', prozent: 100, berechneterBetrag: 29.51 }] as unknown as LieferantDokument['projektAnteile'],
    });

    it('öffnet über den Stift den Dialog „Dokument bearbeiten“', async () => {
        const user = userEvent.setup();
        rendere([zugeordnet()]);

        await user.click(screen.getByRole('button', { name: 'Rechnung 0008882419 bearbeiten' }));

        expect(await screen.findByRole('dialog', { name: 'Dokument bearbeiten' })).toBeInTheDocument();
    });

    it('zeigt die Zuordnung nur an, ohne eigenen Bearbeiten-Link', () => {
        rendere([zugeordnet()]);

        expect(screen.getByText('Fuhrpark')).toBeInTheDocument();
        expect(screen.getByText('100 % · 29,51 €')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Bearbeiten' })).not.toBeInTheDocument();
    });

    it('bietet den Stift auch an jedem Beleg einer Dokumentenkette', async () => {
        const user = userEvent.setup();
        const ls = { ...dokument(20, 'LIEFERSCHEIN', 'LS-20') };
        const re = { ...dokument(21, 'RECHNUNG', 'RE-21'), verknuepfteDokumente: [{ id: 20, typ: 'LIEFERSCHEIN' as const }] };
        rendere([ls, re]);

        await user.click(screen.getByRole('button', { name: 'Lieferschein LS-20 bearbeiten' }));

        expect(await screen.findByRole('dialog', { name: 'Dokument bearbeiten' })).toBeInTheDocument();
    });
});

describe('LieferantDokumenteTab – Dokument hochladen', () => {
    afterEach(() => vi.restoreAllMocks());

    it('eine gespeicherte Rechnung steht in der Liste, das Fenster bleibt für den Rest der Sammel-PDF offen', async () => {
        vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:http://localhost/datei');
        vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => undefined);
        let stand = DOKUMENTE;
        globalThis.fetch = vi.fn(async (url: string) => {
            if (url.endsWith('/analyze')) return antwort([eintrag({ dokumentNummer: 'ER-1' }, btoa('a'), '1'), eintrag({ dokumentNummer: 'ER-2' }, btoa('b'), '2')]);
            if (url.endsWith('/import')) { stand = [dokument(9, 'RECHNUNG', 'ER-1'), ...DOKUMENTE]; return antwort(stand[0]); }
            return antwort(url.endsWith('/dokumente') ? stand : []);
        }) as unknown as typeof fetch;
        // Bei offenen Rechnungen sperrt das Fenster den Seitenwechsel, das braucht den Router der App.
        const router = createMemoryRouter([{ path: '*', element: <ToastProvider><ConfirmProvider><LieferantDokumenteTab lieferantId={LIEFERANT_ID} lieferantName="Musterstahl GmbH" dokumente={DOKUMENTE} /></ConfirmProvider></ToastProvider> }]);
        render(<RouterProvider router={router} />);
        await userEvent.click(screen.getByRole('button', { name: 'Dokument hochladen' }));
        const fenster = screen.getByRole('dialog', { name: 'Dokument hochladen' });
        fireEvent.change(within(fenster).getByLabelText('Dokumentdatei'), { target: { files: [new File(['%PDF'], 'sammel.pdf', { type: 'application/pdf' })] } });
        fireEvent.click(await within(fenster).findByRole('button', { name: 'Speichern & nächste' }));
        expect(await within(fenster).findByText('Rechnung 2 von 2')).toBeInTheDocument();
        await waitFor(() => expect(sichtbareNummern()).toContain('ER-1'));
        expect(within(fenster).getByLabelText('Rechnungsnummer')).toHaveValue('ER-2');
    });
});
