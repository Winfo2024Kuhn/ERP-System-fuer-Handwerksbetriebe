import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from './ui/toast';
import { ConfirmProvider } from './ui/confirm-dialog';
import EingangsrechnungenTab from './EingangsrechnungenTab';
import { KEINE_VERBINDUNG } from '../lib/apiFehler';

vi.mock('../lib/herunterladen', () => ({ starteDownload: vi.fn() }));

// Der echte Bearbeiten-Dialog lädt PDF und Sperre; hier zählt nur, dass Speichern die Liste neu lädt.
vi.mock('./LieferantDokumentModal', () => ({
    default: ({ isOpen, onSave }: { isOpen: boolean; onSave?: (dok: object, info: object) => void }) =>
        isOpen ? <button onClick={() => onSave?.({}, {})}>Dialog speichern</button> : null,
}));

const rechnung = {
    id: 1,
    dokumentId: 10,
    lieferantId: 20,
    lieferantName: 'Musterstahl GmbH',
    dokumentNummer: 'RE-1001',
    dokumentDatum: '2026-10-01',
    zahlungsziel: '2026-10-31',
    betragNetto: 100,
    betragBrutto: 119,
    bezahlt: false,
    bezahltAm: null,
    bereitsGezahlt: false,
    zahlungsart: null,
    dateiname: 're-1001.pdf',
    pdfUrl: '/api/dokumente/re-1001.pdf',
    ueberfaellig: false,
    genehmigt: false,
    darfGenehmigen: true,
    skontoTage: null,
    skontoProzent: null,
    nettoTage: null,
    skontoFrist: null,
    skontoVerbleibendeTage: null,
    skontoAbgelaufen: false,
    tatsaechlichGezahlt: null,
    mitSkonto: false,
};

const renderTab = () =>
    render(
        <MemoryRouter>
            <ToastProvider>
                <ConfirmProvider>
                    <EingangsrechnungenTab />
                </ConfirmProvider>
            </ToastProvider>
        </MemoryRouter>,
    );

describe('EingangsrechnungenTab – Genehmigen ohne Recht', () => {
    beforeEach(() => {
        vi.stubGlobal('fetch', vi.fn(async (_input: RequestInfo | URL, init?: RequestInit) => {
            if (init?.method === 'PATCH') {
                return new Response(null, { status: 403 });
            }
            return new Response(JSON.stringify([rechnung]), { status: 200 });
        }));
    });

    afterEach(() => {
        vi.unstubAllGlobals();
    });

    it('nennt das Abteilungsrecht statt einer fest eingebauten Abteilung', async () => {
        // Wer genehmigen darf, steuert das Recht „Rechnungen genehmigen“ je
        // Abteilung (Einstellungen → Abteilungen & Rechte) – nicht der Name „Büro“.
        const user = userEvent.setup();
        renderTab();

        const haken = await screen.findByRole('checkbox', { name: 'Rechnung genehmigen' });
        await user.click(haken);

        const meldung = await screen.findByRole('alert');
        await waitFor(() => expect(meldung).toHaveTextContent('Rechnungen genehmigen'));
        expect(meldung).toHaveTextContent('Einstellungen → Abteilungen & Rechte');
        expect(meldung).not.toHaveTextContent(/Abteilung Büro/);
    });

    it('schickt keinen Anmelde-Code der Handy-App mit, auch wenn noch einer gespeichert ist', async () => {
        localStorage.setItem('frontendUserSelection', JSON.stringify({ id: 1, loginToken: 'alt' }));
        const user = userEvent.setup();
        renderTab();
        await user.click(await screen.findByRole('checkbox', { name: 'Rechnung genehmigen' }));
        await screen.findByRole('alert');

        const aufrufe = vi.mocked(fetch).mock.calls;
        expect(aufrufe.length).toBeGreaterThan(0);
        for (const [, init] of aufrufe) {
            expect(new Headers(init?.headers).has('X-Auth-Token')).toBe(false);
        }
        localStorage.removeItem('frontendUserSelection');
    });
});

describe('EingangsrechnungenTab – Fehler beim Speichern und Laden', () => {
    afterEach(() => {
        vi.unstubAllGlobals();
    });

    /** Liefert die Liste per GET; PUT/PATCH auf die Haken antworten wie übergeben. */
    const stubFetch = (hakenAntwort: () => Promise<Response>, listenAntwort = () => new Response(JSON.stringify([rechnung]))) => {
        const fetchMock = vi.fn(async (_input: RequestInfo | URL, init?: RequestInit) =>
            init?.method === 'PUT' || init?.method === 'PATCH' ? hakenAntwort() : listenAntwort());
        vi.stubGlobal('fetch', fetchMock);
        return fetchMock;
    };
    const listenAbrufe = (fetchMock: ReturnType<typeof stubFetch>) =>
        fetchMock.mock.calls.filter(([url]) => String(url) === '/api/offene-posten/eingang').length;

    it('zeigt beim Bezahlt-Haken die Meldung vom Server und lässt den Dialog mit dem Betrag offen', async () => {
        const user = userEvent.setup();
        const fetchMock = stubFetch(async () => new Response(
            JSON.stringify({ status: 409, message: 'Jemand anders hat diese Daten gerade gespeichert.' }),
            { status: 409 },
        ));
        renderTab();

        await user.click(await screen.findByRole('checkbox', { name: 'Offen' }));
        const dialog = await screen.findByRole('dialog', { name: 'Wie viel hast du bezahlt?' });
        expect(within(dialog).getByLabelText('Gezahlter Betrag (brutto)')).toHaveValue('119,00');
        // Erst der Dialog speichert, der Haken allein schickt nichts.
        expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'PUT')).toBe(false);
        await user.click(within(dialog).getByRole('button', { name: 'Als bezahlt markieren' }));

        expect(await screen.findByText('Jemand anders hat diese Daten gerade gespeichert.')).toBeInTheDocument();
        const put = fetchMock.mock.calls.find(([, init]) => init?.method === 'PUT');
        expect(String(put?.[0])).toBe('/api/offene-posten/eingang/1/bezahlt');
        expect(JSON.parse(String(put?.[1]?.body))).toEqual({ bezahlt: true, gezahltBrutto: 119 });
        expect(screen.getByRole('dialog', { name: 'Wie viel hast du bezahlt?' })).toBeInTheDocument();
        expect(within(dialog).getByLabelText('Gezahlter Betrag (brutto)')).toHaveValue('119,00');
    });

    it('nimmt beim Genehmigen einen deutschen Ersatztext statt Springs Statustext', async () => {
        const user = userEvent.setup();
        stubFetch(async () => new Response(JSON.stringify({
            timestamp: '2026-10-12T19:00:00.000+00:00',
            status: 500,
            error: 'Internal Server Error',
            path: '/api/offene-posten/eingang/1/genehmigen',
        }), { status: 500 }));
        renderTab();

        await user.click(await screen.findByRole('checkbox', { name: 'Rechnung genehmigen' }));

        expect(await screen.findByText('Die Rechnung konnte nicht genehmigt werden.')).toBeInTheDocument();
        expect(screen.queryByText('Internal Server Error')).not.toBeInTheDocument();
    });

    it('meldet einen Verbindungsfehler beim Bezahlt-Haken, ohne neu zu laden', async () => {
        const user = userEvent.setup();
        const fetchMock = stubFetch(async () => { throw new TypeError('Failed to fetch'); });
        renderTab();

        await user.click(await screen.findByRole('checkbox', { name: 'Offen' }));
        const dialog = await screen.findByRole('dialog', { name: 'Wie viel hast du bezahlt?' });
        await user.click(within(dialog).getByRole('button', { name: 'Als bezahlt markieren' }));

        expect(await screen.findByText(KEINE_VERBINDUNG)).toBeInTheDocument();
        expect(listenAbrufe(fetchMock)).toBe(1);
        expect(within(dialog).getByRole('button', { name: 'Als bezahlt markieren' })).toBeEnabled();
    });

    it('leere Liste: behauptet nicht, dass alles bezahlt ist, denn manche sehen nur genehmigte Rechnungen', async () => {
        vi.stubGlobal('fetch', vi.fn(async () => new Response('[]', { status: 200 })));
        renderTab();
        expect(await screen.findByText('Keine offenen Eingangsrechnungen')).toBeInTheDocument();
        expect(screen.getByText('Für dich ist gerade keine offene Rechnung sichtbar.')).toBeInTheDocument();
        expect(screen.queryByText(/sind bezahlt/)).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('checkbox', { name: 'Bezahlte anzeigen' }));
        expect(await screen.findByText('Noch keine Eingangsrechnungen')).toBeInTheDocument();
        expect(screen.queryByText('Keine offenen Eingangsrechnungen')).not.toBeInTheDocument();
        expect(screen.queryByText('Für dich ist gerade keine offene Rechnung sichtbar.')).not.toBeInTheDocument();
    });

    it('zeigt einen Ladefehler als Fehler und nicht als „alles bezahlt“', async () => {
        const user = userEvent.setup();
        let listeKlappt = false;
        const fetchMock = stubFetch(
            async () => new Response(null, { status: 204 }),
            () => listeKlappt ? new Response(JSON.stringify([rechnung])) : new Response(null, { status: 500 }),
        );
        renderTab();

        expect(await screen.findByText(
            'Die Eingangsrechnungen konnten nicht geladen werden. Bitte auf „Neu laden“ klicken.'
        )).toBeInTheDocument();
        expect(screen.getByText('Die Eingangsrechnungen konnten nicht geladen werden.')).toBeInTheDocument();
        expect(screen.queryByText('Keine offenen Eingangsrechnungen')).not.toBeInTheDocument();
        expect(screen.queryByText('Offene Summe')).not.toBeInTheDocument();

        listeKlappt = true;
        await user.click(screen.getByRole('button', { name: /Neu laden/ }));

        expect(await screen.findByText('RE-1001')).toBeInTheDocument();
        expect(listenAbrufe(fetchMock)).toBe(2);
    });
});

describe('EingangsrechnungenTab – automatisch erkannt bezahlt', () => {
    afterEach(() => {
        vi.unstubAllGlobals();
    });

    it('zeigt die Zahlungsart auch dann, wenn die Rechnung schon als bezahlt gilt', async () => {
        // Seit der Vereinheitlichung ist bei bereitsGezahlt immer auch bezahlt gesetzt.
        const automatischBezahlt = { ...rechnung, bezahlt: true, bereitsGezahlt: true, zahlungsart: 'SEPA_LASTSCHRIFT' };
        vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify([automatischBezahlt]))));
        renderTab();

        const badge = await screen.findByText('SEPA-Lastschrift');
        expect(badge).toHaveAttribute('title', 'Beim Eingang als bezahlt markiert');
    });

    it('zeigt „Automatisch bezahlt“, wenn keine Zahlungsart erkannt wurde', async () => {
        const ohneArt = { ...rechnung, bezahlt: true, bereitsGezahlt: true, zahlungsart: null };
        vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify([ohneArt]))));
        renderTab();

        expect(await screen.findByText('Automatisch bezahlt')).toBeInTheDocument();
    });

    it('zeigt kein Zahlungsart-Schild bei von Hand bezahlten Rechnungen', async () => {
        const vonHand = { ...rechnung, bezahlt: true, bereitsGezahlt: false, zahlungsart: 'UEBERWEISUNG' };
        vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify([vonHand]))));
        renderTab();

        expect(await screen.findByText('RE-1001')).toBeInTheDocument();
        expect(screen.queryByText('Überweisung')).not.toBeInTheDocument();
    });
});

describe('EingangsrechnungenTab – E-Rechnung-Kennzeichen', () => {
    const XML_URL = '/api/lieferanten/20/dokumente/10/original-xml';

    const zeigeMit = (eintraege: object[]) => {
        vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify(eintraege), { status: 200 })));
        renderTab();
    };

    afterEach(() => {
        vi.unstubAllGlobals();
    });

    it('zeigt an einer E-Rechnung Kennzeichen und XML-Download in der Zeile', async () => {
        zeigeMit([{ ...rechnung, originalXmlUrl: XML_URL, lesefassung: true }]);

        expect(await screen.findByText('E-Rechnung · Lesefassung')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Original-XML zu Rechnung RE-1001 herunterladen' })).toBeInTheDocument();
    });

    it('nennt eine E-Rechnung mit PDF ohne das Wort Lesefassung', async () => {
        zeigeMit([{ ...rechnung, originalXmlUrl: XML_URL, lesefassung: false }]);

        expect(await screen.findByText('E-Rechnung')).toBeInTheDocument();
        expect(screen.queryByText(/Lesefassung/)).not.toBeInTheDocument();
    });

    it('zeigt ohne XML kein Kennzeichen', async () => {
        zeigeMit([{ ...rechnung, originalXmlUrl: null, lesefassung: false }]);

        expect(await screen.findByText('RE-1001')).toBeInTheDocument();
        expect(screen.queryByText(/E-Rechnung/)).not.toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /Original-XML/ })).not.toBeInTheDocument();
    });
});

describe('EingangsrechnungenTab – Bitte prüfen', () => {
    const zeigeMit = (eintraege: object[]) => {
        vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify(eintraege), { status: 200 })));
        renderTab();
    };

    afterEach(() => {
        vi.unstubAllGlobals();
    });

    it('markiert eine Rechnung mit fehlendem Zahlungsziel gelb und nennt den Grund', async () => {
        zeigeMit([{ ...rechnung, zahlungsziel: null, fehlendeAngaben: ['Zahlungsziel fehlt'] }]);

        const zeile = (await screen.findByText('RE-1001')).closest('tr')!;
        expect(zeile).toHaveAttribute('data-zu-pruefen');
        expect(zeile.className).toContain('bg-amber-50');
        expect(within(zeile).getByText('Bitte prüfen')).toBeInTheDocument();
        expect(within(zeile).getByText('Zahlungsziel fehlt')).toBeInTheDocument();
    });

    it('zeigt mehrere Gründe in der Reihenfolge vom Server', async () => {
        zeigeMit([{ ...rechnung, fehlendeAngaben: ['Rechnungsdatum fehlt', 'Automatisch gelesene Werte unsicher'] }]);

        const zeile = (await screen.findByText('RE-1001')).closest('tr')!;
        const gruende = within(zeile).getAllByRole('listitem').map(li => li.textContent);
        expect(gruende).toEqual(['Rechnungsdatum fehlt', 'Automatisch gelesene Werte unsicher']);
    });

    it('zeigt nichts bei leerem Array und bei fehlendem Feld', async () => {
        zeigeMit([
            { ...rechnung, fehlendeAngaben: [] },
            { ...rechnung, id: 2, dokumentNummer: 'RE-1002' },
        ]);

        expect(await screen.findByText('RE-1002')).toBeInTheDocument();
        expect(screen.queryByText('Bitte prüfen')).not.toBeInTheDocument();
        expect(screen.queryByText(/zu prüfen/)).not.toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /Mehr zu: Bitte prüfen/ })).not.toBeInTheDocument();
    });

    it('zeigt bei überfällig und zu prüfen beide Schilder und lässt die Zeile rot', async () => {
        zeigeMit([{ ...rechnung, ueberfaellig: true, fehlendeAngaben: ['Rechnungsnummer fehlt'] }]);

        const zeile = (await screen.findByText('RE-1001')).closest('tr')!;
        expect(within(zeile).getByText('Überfällig')).toBeInTheDocument();
        expect(within(zeile).getByText('Bitte prüfen')).toBeInTheDocument();
        expect(zeile.className).toContain('bg-red-50');
        expect(zeile.className).not.toContain('amber');
    });

    it('markiert bezahlte Rechnungen nicht', async () => {
        zeigeMit([{ ...rechnung, bezahlt: true, fehlendeAngaben: ['Zahlungsziel fehlt'] }]);

        expect(await screen.findByText('RE-1001')).toBeInTheDocument();
        expect(screen.queryByText('Bitte prüfen')).not.toBeInTheDocument();
    });

    it('zählt die zu prüfenden Rechnungen und erklärt die Markierung im Info-Knopf', async () => {
        const user = userEvent.setup();
        zeigeMit([
            { ...rechnung, fehlendeAngaben: ['Zahlungsziel fehlt'] },
            { ...rechnung, id: 2, dokumentNummer: 'RE-1002', fehlendeAngaben: ['Betrag fehlt'] },
            { ...rechnung, id: 3, dokumentNummer: 'RE-1003', fehlendeAngaben: [] },
        ]);

        expect(await screen.findByText('2 Rechnungen bitte prüfen')).toBeInTheDocument();
        await user.click(screen.getByRole('button', { name: 'Mehr zu: Bitte prüfen' }));
        expect(screen.getByText(/liest Lieferanten-Rechnungen automatisch aus/)).toBeInTheDocument();
        expect(screen.getByText(/Dann verschwindet die Markierung von selbst/)).toBeInTheDocument();
    });

    it('nennt eine einzelne Rechnung in der Einzahl', async () => {
        zeigeMit([{ ...rechnung, fehlendeAngaben: ['Zahlungsziel fehlt'] }]);

        expect(await screen.findByText('1 Rechnung bitte prüfen')).toBeInTheDocument();
    });

    it('nimmt die Markierung nach dem Speichern im Bearbeiten-Dialog von selbst weg', async () => {
        const user = userEvent.setup();
        let ergaenzt = false;
        const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
            if (String(input) === '/api/lieferant-dokumente/10') return new Response(JSON.stringify({ id: 10 }));
            return new Response(JSON.stringify([ergaenzt
                ? { ...rechnung, fehlendeAngaben: [] }
                : { ...rechnung, zahlungsziel: null, fehlendeAngaben: ['Zahlungsziel fehlt'] }]));
        });
        vi.stubGlobal('fetch', fetchMock);
        renderTab();

        expect(await screen.findByText('Zahlungsziel fehlt')).toBeInTheDocument();
        await user.click(screen.getByTitle('Rechnung bearbeiten'));
        ergaenzt = true;
        await user.click(await screen.findByRole('button', { name: 'Dialog speichern' }));

        expect(await screen.findByText('RE-1001')).toBeInTheDocument();
        await waitFor(() => expect(screen.queryByText('Bitte prüfen')).not.toBeInTheDocument());
        expect(screen.queryByText(/bitte prüfen/)).not.toBeInTheDocument();
        expect(screen.getByText('RE-1001').closest('tr')).not.toHaveAttribute('data-zu-pruefen');
    });

    it('färbt auch eine Gutschrift unter ihrer Rechnung gelb, wenn etwas fehlt', async () => {
        zeigeMit([
            rechnung,
            { ...rechnung, id: 2, dokumentNummer: 'GS-1001', typ: 'GUTSCHRIFT', referenzNummer: 'RE-1001', fehlendeAngaben: ['Betrag fehlt'] },
        ]);

        const kind = (await screen.findByText('GS-1001')).closest('tr')!;
        expect(within(kind).getByText('Gutschrift')).toBeInTheDocument();
        expect(kind.className).toContain('bg-amber-50');
        expect(kind.className).not.toContain('bg-slate-50/30');
        // Ohne Markierung bleibt die Gutschrift-Zeile leicht grau abgesetzt.
        const eltern = screen.getByText('RE-1001').closest('tr')!;
        expect(eltern.className).toContain('bg-white');
    });

    it('benennt den Dokument-Knopf für Screenreader', async () => {
        zeigeMit([rechnung, { ...rechnung, id: 2, dokumentNummer: 'RE-1002', genehmigt: true }]);

        expect(await screen.findByRole('button', { name: 'Rechnung RE-1001 bearbeiten' })).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Rechnung RE-1002 öffnen' })).toBeInTheDocument();
    });
});

describe('EingangsrechnungenTab – Gutschriften', () => {
    afterEach(() => {
        vi.unstubAllGlobals();
    });

    it('hakt eine Gutschrift direkt ab, ohne nach einem Betrag zu fragen', async () => {
        const user = userEvent.setup();
        const gutschrift = {
            ...rechnung, id: 5, typ: 'GUTSCHRIFT', dokumentNummer: 'GS-1001', betragNetto: -50, betragBrutto: -59.5,
            vorschlagGezahltBrutto: null, betragMitSkonto: null,
        };
        const fetchMock = vi.fn(async (_input: RequestInfo | URL, init?: RequestInit) =>
            init?.method === 'PUT' ? new Response(JSON.stringify({ ...gutschrift, bezahlt: true })) : new Response(JSON.stringify([gutschrift])));
        vi.stubGlobal('fetch', fetchMock);
        renderTab();

        await user.click(await screen.findByRole('checkbox', { name: 'Offen' }));

        await waitFor(() => expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'PUT')).toBe(true));
        const put = fetchMock.mock.calls.find(([, init]) => init?.method === 'PUT');
        expect(String(put?.[0])).toBe('/api/offene-posten/eingang/5/bezahlt');
        expect(JSON.parse(String(put?.[1]?.body))).toEqual({ bezahlt: true });
        expect(screen.queryByRole('dialog', { name: 'Wie viel hast du bezahlt?' })).not.toBeInTheDocument();
    });
});

describe('EingangsrechnungenTab – Sammelüberweisung für die Buchhaltung', () => {
    // Mit dem Recht „Genehmigte Rechnungen sehen“ liefert der Server nur genehmigte, alle mit darfGenehmigen=false.
    const frei = {
        ...rechnung, id: 1, genehmigt: true, darfGenehmigen: false, vorschlagGezahltBrutto: 119, ueberweisungSperrgrund: null,
    };
    const ohneBestaetigteBank = {
        ...frei, id: 2, dokumentNummer: 'RE-1002', ueberweisungSperrgrund: 'Bankverbindung noch nicht bestätigt',
    };
    const vorschau = {
        posten: [{
            id: 1, lieferantName: 'Musterstahl GmbH', dokumentNummer: 'RE-1001', betrag: 119, betragBrutto: 119,
            skontoBetrag: null, skontoProzent: null, skontoFrist: null, mitSkonto: false,
            iban: 'DE02120300000000202051', kontoinhaber: 'Musterstahl GmbH', verwendungszweck: 'Rechnung RE-1001', sperrgrund: null,
        }],
        anzahl: 1, summe: 119, auftraggeberName: 'Mustermann Metallbau', auftraggeberIban: 'AT611904300234573201', auftraggeberFehler: null,
    };

    const zeigeMit = (eintraege: object[]) => {
        const fetchMock = vi.fn<typeof fetch>(async (input) => {
            const url = String(input);
            if (url.endsWith('/sammelueberweisung/vorschau')) return new Response(JSON.stringify(vorschau));
            if (url.endsWith('/sammelueberweisung')) return new Response('<Document/>');
            if (url.endsWith('/bezahlt-sammel')) return new Response(JSON.stringify({ anzahl: 1, uebersprungen: 0 }));
            return new Response(JSON.stringify(eintraege));
        });
        vi.stubGlobal('fetch', fetchMock);
        renderTab();
        return fetchMock;
    };

    beforeEach(() => {
        vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:x'), revokeObjectURL: vi.fn() }));
    });

    afterEach(() => {
        vi.unstubAllGlobals();
    });

    it('lässt ohne Genehmigungsrecht ankreuzen, herunterladen und als bezahlt markieren', async () => {
        const user = userEvent.setup();
        const fetchMock = zeigeMit([frei]);

        await user.click(await screen.findByRole('checkbox', { name: 'RE-1001 für Überweisung auswählen' }));
        const leiste = screen.getByRole('region', { name: 'Ausgewählte Rechnungen' });
        expect(leiste).toHaveTextContent('1 Rechnung');
        await user.click(within(leiste).getByRole('button', { name: 'Überweisung herunterladen' }));
        const dialog = await screen.findByRole('dialog', { name: 'Sammelüberweisung' });
        await within(dialog).findByRole('textbox', { name: 'Betrag für RE-1001' });
        await user.click(within(dialog).getByRole('button', { name: 'Datei herunterladen' }));
        await user.click(await within(dialog).findByRole('button', { name: 'Als bezahlt markieren' }));

        expect(await screen.findByText('1 Rechnung als bezahlt markiert.')).toBeInTheDocument();
        const gesendet = fetchMock.mock.calls.find(([url]) => String(url).endsWith('/bezahlt-sammel'));
        expect(JSON.parse(String(gesendet?.[1]?.body)).posten).toEqual([{ id: 1, gezahltBrutto: 119 }]);
    });

    it('lässt den Genehmigt-Haken ohne Genehmigungsrecht gesperrt', async () => {
        zeigeMit([frei]);

        const genehmigt = await screen.findByRole('checkbox', { name: 'Genehmigung zurücknehmen' });
        expect(genehmigt).toBeDisabled();
        expect(genehmigt.closest('label')).toHaveAttribute('title', 'Nur mit dem Abteilungsrecht „Rechnungen genehmigen“');
    });

    it('sperrt auch hier Zeilen mit Grund, der Kopf-Haken nimmt nur die überweisbaren', async () => {
        const user = userEvent.setup();
        zeigeMit([frei, ohneBestaetigteBank]);

        const gesperrt = await screen.findByRole('checkbox', { name: 'RE-1002 für Überweisung auswählen' });
        expect(gesperrt).toBeDisabled();
        expect(gesperrt).toHaveAccessibleDescription('Bankverbindung noch nicht bestätigt');
        await user.click(screen.getByRole('checkbox', { name: 'Alle überweisbaren Rechnungen auswählen' }));

        expect(screen.getByRole('checkbox', { name: 'RE-1001 für Überweisung auswählen' })).toBeChecked();
        expect(screen.getByRole('region', { name: 'Ausgewählte Rechnungen' })).toHaveTextContent('1 Rechnung');
    });

    it('bietet mit Genehmigungsrecht Ankreuzen und Genehmigen an', async () => {
        zeigeMit([{ ...frei, darfGenehmigen: true }]);

        expect(await screen.findByRole('checkbox', { name: 'RE-1001 für Überweisung auswählen' })).toBeEnabled();
        expect(screen.getByRole('checkbox', { name: 'Genehmigung zurücknehmen' })).toBeEnabled();
    });
});
