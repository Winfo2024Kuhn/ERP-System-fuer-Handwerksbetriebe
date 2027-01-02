import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { useState } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../components/ui/toast';
import { ConfirmProvider } from '../components/ui/confirm-dialog';
import { eintrag } from '../features/lieferanten/dokumente/hochladen/hochladenTestdaten';
import BestellungenUebersicht from './BestellungenUebersicht';

vi.mock('../components/ui/PdfCanvasViewer', () => ({
    PdfCanvasViewer: ({ url }: { url: string }) => <div data-testid="pdf">{url}</div>,
}));

const heute = new Date();
const vorTagen = (tage: number) => {
    const d = new Date(heute);
    d.setDate(d.getDate() - tage);
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
};

function dok(id: number, typ: string, nummer: string, datum: string, extra: Record<string, unknown> = {}) {
    return {
        id, typ, dokumentNummer: nummer, dokumentDatum: datum, betragBrutto: null, betragNetto: null,
        liefertermin: null, dateiname: `${nummer}.pdf`, pdfUrl: `/pdf/${nummer}.pdf`, ausgeblendet: false, positionenAnzahl: 0, bezahlt: false, ...extra,
    };
}

const LAUFEND = {
    id: '1', lieferantId: 1, lieferantName: 'Max Mustermann GmbH',
    dokumente: [
        dok(1, 'AUFTRAGSBESTAETIGUNG', 'AB-1', vorTagen(10)),
        dok(2, 'LIEFERSCHEIN', 'LS-1', vorTagen(5)),
        dok(3, 'LIEFERSCHEIN', 'LS-2', vorTagen(4)),
    ],
    verbindungen: [{ vonId: 2, zuId: 1 }, { vonId: 3, zuId: 1 }], rechnungsVorschlag: null, abschluesse: [],
};
const ZUORDNEN = {
    id: '20', lieferantId: 4, lieferantName: 'Muster Metallbau GmbH',
    dokumente: [
        dok(20, 'AUFTRAGSBESTAETIGUNG', 'AB-20', vorTagen(20)),
        dok(21, 'RECHNUNG', 'RE-4711', vorTagen(9), { betragBrutto: 1200, zugeordnet: true }),
        dok(22, 'RECHNUNG', 'RE-4712', vorTagen(6), { betragBrutto: 300, zugeordnet: false }),
        // ältere Antwort ohne die neuen Felder = offen
        dok(23, 'RECHNUNG', 'RE-4713', vorTagen(3), { betragBrutto: 80 }),
        dok(24, 'GUTSCHRIFT', 'GS-1', vorTagen(2), { betragBrutto: -20 }),
    ],
    verbindungen: [{ vonId: 21, zuId: 20 }, { vonId: 22, zuId: 20 }, { vonId: 23, zuId: 20 }], rechnungsVorschlag: null, abschluesse: [],
};
const VERGANGEN = {
    id: '4', lieferantId: 2, lieferantName: 'Erika Musterfrau KG',
    dokumente: [dok(4, 'LIEFERSCHEIN', 'LS-9', vorTagen(30)), dok(5, 'RECHNUNG', 'RE-9', vorTagen(20), { ausgeblendet: true, betragBrutto: 119 })],
    verbindungen: [{ vonId: 5, zuId: 4 }], rechnungsVorschlag: null, abschluesse: ['ABGELEGT'],
};

/** Laufende Ketten Nr. 1…n, neueste zuerst. */
const laufendeKetten = (n: number, name = (i: number) => `Lieferant ${i}`) => Array.from({ length: n }, (_, i) => ({
    id: String(1000 + i), lieferantId: i + 1, lieferantName: name(i + 1),
    dokumente: [dok(1000 + i, 'AUFTRAGSBESTAETIGUNG', `AB-${i + 1}`, vorTagen(1))], verbindungen: [], rechnungsVorschlag: null, abschluesse: [],
}));
const antwort = (laufend: unknown[], gesamtLaufend = laufend.length, extra: Record<string, unknown> = {}, zahlen: Record<string, number> = {}) => ({
    offeneAnfragen: [], laufendeBestellungen: laufend, abgeschlossen: [], ...extra,
    gesamt: { offeneAnfragen: 0, offeneAnfragenAktuell: 0, laufendeBestellungen: gesamtLaufend, laufendeBestellungenAktuell: gesamtLaufend, abgeschlossen: 0, ...zahlen },
});
const seite = (eintraege: unknown[], gesamt = eintraege.length) => ({ eintraege, gesamt, seite: 0, seitenGroesse: 25 });

const PFAD = '/api/bestellungen-uebersicht';
/** Antworten je Test; ein Promise erlaubt, eine Antwort künstlich zu verzögern. */
let liefere: (url: URL) => unknown;
let liefereVergangene: (url: URL) => unknown;
let kettenVorschlaege: unknown[] = [];
/** Pfade, deren POST mit 500 scheitert. */
let kaputt: string[] = [];

const ok = (body: unknown) => ({ ok: true, status: 200, json: async () => body }) as Response;

async function antwortFuer(url: URL): Promise<Response> {
    const pfad = url.pathname;
    if (pfad === PFAD) return ok(await liefere(url));
    if (pfad === `${PFAD}/vergangene`) return ok(await liefereVergangene(url));
    if (kaputt.includes(pfad)) return { ok: false, status: 500, json: async () => ({}) } as Response;
    if (pfad.startsWith(`${PFAD}/geschaeftsdaten/`)) return ok({ id: 22, dokumentNummer: null, betragNetto: 252.1, betragBrutto: 300 });
    if (pfad.startsWith(`${PFAD}/zuordnungen/`)) return ok([]);
    if (pfad === `${PFAD}/wareneingang/zahl`) return ok({ zuTun: 0, erweitert: false });
    if (pfad === `${PFAD}/wareneingang`) return ok(seite([], 0));
    if (pfad === `${PFAD}/belege-offen`) return ok(seite([], 0));
    if (pfad === `${PFAD}/ketten-vorschlaege`) return ok(kettenVorschlaege);
    if (['ablegen', 'ausblenden', 'einblenden', 'ketten-verknuepfen', 'rechnung-verknuepfen'].some(p => pfad === `${PFAD}/${p}`)) return ok({ success: true });
    if (pfad === `${PFAD}/abhaengen`) return ok({ geloest: 1 });
    return { ok: false, status: 404, json: async () => ({}) } as Response;
}

const aufrufe = (pfad: string) => vi.mocked(fetch).mock.calls.map(c => new URL(String(c[0]), 'http://localhost')).filter(u => u.pathname === pfad);
const uebersichtAufrufe = () => aufrufe(PFAD);
const vergangeneAufrufe = () => aufrufe(`${PFAD}/vergangene`);
const posts = (pfad: string) => vi.mocked(fetch).mock.calls.filter(c => String(c[0]) === `${PFAD}/${pfad}`).map(c => JSON.parse((c[1] as RequestInit).body as string));

function zeige() {
    render(<MemoryRouter><ToastProvider><ConfirmProvider><BestellungenUebersicht /></ConfirmProvider></ToastProvider></MemoryRouter>);
}
const suchfeld = () => screen.getByRole('searchbox', { name: 'Bestellungen durchsuchen' });
const tab = (name: RegExp) => screen.getByRole('tab', { name });
async function menue(lieferant: string, eintrag: string) {
    await userEvent.click(await screen.findByRole('button', { name: `Weitere Aktionen für ${lieferant}` }));
    await userEvent.click(await screen.findByRole('menuitem', { name: eintrag }));
}

beforeEach(() => {
    kettenVorschlaege = [];
    kaputt = [];
    liefere = () => antwort([LAUFEND], 1, { abgeschlossen: [ZUORDNEN] }, { abgeschlossen: 1 });
    liefereVergangene = () => seite([VERGANGEN]);
    vi.stubGlobal('fetch', vi.fn(async (url: RequestInfo | URL) => antwortFuer(new URL(String(url), 'http://localhost'))));
});
afterEach(() => vi.unstubAllGlobals());

describe('BestellungenUebersicht – Tabs', () => {
    it('zeigt links die Arbeit mit Zahlen, rechts „Vergangene“ ohne Zahl, und lädt Vergangenes erst beim Öffnen', async () => {
        zeige();
        await screen.findByText('Max Mustermann GmbH');
        expect(screen.getAllByRole('tab').map(t => t.textContent)).toEqual(['Angebote0', 'Bestellt1', 'Wareneingang0', 'Kosten zuordnen1', 'Vergangene']);
        expect(vergangeneAufrufe()).toHaveLength(0);

        await userEvent.click(tab(/Vergangene/));
        expect(await screen.findByText('Erika Musterfrau KG')).toBeInTheDocument();
        expect(vergangeneAufrufe()[0].search).toBe('?seite=0&groesse=25');
        expect(screen.getByRole('button', { name: 'Mehr zu: Vergangene' })).toBeInTheDocument();
    });

    it('öffnet einen Beleg per Klick in der Vorschau', async () => {
        zeige();
        await userEvent.click(await screen.findByRole('button', { name: 'Lieferschein LS-2 öffnen' }));
        expect(await screen.findByTestId('pdf')).toHaveTextContent('/pdf/LS-2.pdf');
    });

    describe('Karten oder Liste', () => {
        beforeEach(() => localStorage.clear());
        const waehle = (name: string) => userEvent.click(screen.getByRole('radio', { name }));

        it('startet mit Karten; die Liste gilt für alle Reiter und die Suche, ohne neu zu laden', async () => {
            zeige();
            await screen.findByRole('heading', { level: 3, name: 'Max Mustermann GmbH' });
            expect(screen.getByRole('radio', { name: 'Karten' })).toHaveAttribute('aria-checked', 'true');
            const vorher = vi.mocked(fetch).mock.calls.length;
            await waehle('Liste');
            expect(screen.getByRole('table')).toBeInTheDocument();
            expect(screen.getByRole('radio', { name: 'Liste' })).toHaveAttribute('aria-checked', 'true');
            expect(vi.mocked(fetch).mock.calls).toHaveLength(vorher);

            await userEvent.click(tab(/Vergangene/));
            expect(await screen.findByRole('table', { name: 'Vergangene Bestellungen' })).toBeInTheDocument();
            expect(screen.getByRole('radio', { name: 'Liste' })).toHaveAttribute('aria-checked', 'true');
            await userEvent.type(suchfeld(), 'Muster');
            expect(await screen.findByRole('table', { name: 'Laufende Treffer' })).toBeInTheDocument();
            await waehle('Karten');
            expect(screen.queryByRole('table')).not.toBeInTheDocument();
            expect(suchfeld()).toHaveValue('Muster');
        });

        it('offene Bestellungen bleiben beim Wechsel offen, auch mehrere', async () => {
            liefere = () => antwort(laufendeKetten(3));
            zeige();
            const knoepfe = await screen.findAllByRole('button', { name: /^1 Beleg\s*zu/ });
            await userEvent.click(knoepfe[0]);
            await userEvent.click(knoepfe[2]);
            await waehle('Liste');
            expect(screen.getAllByRole('button', { name: /^1 Beleg\s*zu/ }).map(k => k.getAttribute('aria-expanded'))).toEqual(['true', 'false', 'true']);
            expect(screen.getAllByRole('group', { name: 'Belege der Bestellung' })).toHaveLength(2);
        });

        it('merkt sich die Wahl im Browser', async () => {
            const { unmount } = render(<MemoryRouter><ToastProvider><ConfirmProvider><BestellungenUebersicht /></ConfirmProvider></ToastProvider></MemoryRouter>);
            await screen.findByRole('heading', { level: 3, name: 'Max Mustermann GmbH' });
            await waehle('Liste');
            unmount();
            zeige();
            expect(await screen.findByRole('table')).toBeInTheDocument();
        });

        it('gesperrter Speicher oder kaputter Wert: Karten, und der Wechsel klappt trotzdem', async () => {
            const lesen = vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => { throw new Error('gesperrt'); });
            const schreiben = vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => { throw new Error('gesperrt'); });
            try {
                zeige();
                await screen.findByRole('heading', { level: 3, name: 'Max Mustermann GmbH' });
                await waehle('Liste');
                expect(screen.getByRole('table')).toBeInTheDocument();
                await userEvent.click(tab(/Vergangene/));
                expect(await screen.findByRole('table', { name: 'Vergangene Bestellungen' })).toBeInTheDocument();
            } finally { lesen.mockRestore(); schreiben.mockRestore(); }
        });
    });

    it('„Rechnung suchen“ öffnet die Suche nur für Rechnungen', async () => {
        zeige();
        await userEvent.click(await screen.findByRole('button', { name: 'Rechnung suchen' }));
        expect(await screen.findByRole('dialog', { name: /Rechnung suchen – Max Mustermann GmbH/ })).toBeInTheDocument();
        await waitFor(() => expect(aufrufe(`${PFAD}/ketten-vorschlaege`)[0]?.search).toBe('?dokumentIds=1&dokumentIds=2&dokumentIds=3&alleLieferanten=false&typ=RECHNUNG'));
    });

    it('„Dokument hinzufügen“ sucht alle Arten, ordnet zu und lädt still neu', async () => {
        kettenVorschlaege = [{
            dokument: dok(9, 'WERKSTOFFZEUGNIS', 'WZ-9', vorTagen(4)),
            lieferantName: 'Max Mustermann GmbH', kettenDokumentId: 2, kettenDokumentTyp: 'LIEFERSCHEIN', kettenDokumentNummer: 'LS-1',
            trefferquote: 90, sicher: true, eindeutig: true, gruende: ['Belegnummer wird genannt'], gehoertSchonZu: null,
        }];
        zeige();
        await menue('Max Mustermann GmbH', 'Dokument hinzufügen');
        const dialog = await screen.findByRole('dialog', { name: /Dokument zur Kette hinzufügen – Max Mustermann GmbH/ });
        await userEvent.click(await within(dialog).findByRole('button', { name: 'Werkstoffzeugnis WZ-9 gehört dazu' }));
        await waitFor(() => expect(posts('ketten-verknuepfen')).toEqual([{ kettenDokumentId: 2, dokumentId: 9 }]));
        await waitFor(() => expect(uebersichtAufrufe()).toHaveLength(2));
    });

    it('hängt einen Beleg erst nach Rückfrage ab und lädt still neu', async () => {
        zeige();
        await userEvent.click(await screen.findByRole('button', { name: 'Weitere Aktionen für Max Mustermann GmbH' }));
        (await screen.findByRole('menuitem', { name: 'Beleg abhängen' })).focus();
        await userEvent.keyboard('{Enter}');
        await userEvent.click(await screen.findByRole('menuitem', { name: 'Lieferschein LS-1 abhängen' }));
        const frage = await screen.findByRole('dialog', { name: 'Beleg abhängen?' });
        expect(posts('abhaengen')).toEqual([]);
        await userEvent.click(within(frage).getByRole('button', { name: 'Abhängen' }));
        expect(await screen.findByText('Lieferschein LS-1 abgehängt.')).toBeInTheDocument();
        expect(posts('abhaengen')).toEqual([{ dokumentId: 2 }]);
        await waitFor(() => expect(uebersichtAufrufe()).toHaveLength(2));
    });

    it('Abhängen abgebrochen: nichts wird geschickt, der Beleg bleibt', async () => {
        zeige();
        await userEvent.click(await screen.findByRole('button', { name: 'Weitere Aktionen für Max Mustermann GmbH' }));
        (await screen.findByRole('menuitem', { name: 'Beleg abhängen' })).focus();
        await userEvent.keyboard('{Enter}');
        await userEvent.click(await screen.findByRole('menuitem', { name: 'Lieferschein LS-1 abhängen' }));
        await userEvent.click(within(await screen.findByRole('dialog', { name: 'Beleg abhängen?' })).getByRole('button', { name: 'Abbrechen' }));
        await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Beleg abhängen?' })).not.toBeInTheDocument());
        expect(posts('abhaengen')).toEqual([]);
        expect(uebersichtAufrufe()).toHaveLength(1);
    });

    it('meldet ein gescheitertes Abhängen', async () => {
        kaputt = [`${PFAD}/abhaengen`];
        zeige();
        await userEvent.click(await screen.findByRole('button', { name: 'Weitere Aktionen für Max Mustermann GmbH' }));
        (await screen.findByRole('menuitem', { name: 'Beleg abhängen' })).focus();
        await userEvent.keyboard('{Enter}');
        await userEvent.click(await screen.findByRole('menuitem', { name: 'Lieferschein LS-1 abhängen' }));
        await userEvent.click(within(await screen.findByRole('dialog', { name: 'Beleg abhängen?' })).getByRole('button', { name: 'Abhängen' }));
        expect(await screen.findByText('Der Beleg konnte nicht abgehängt werden.')).toBeInTheDocument();
    });

    it('lädt eine Rechnung über das Menü zum jüngsten Lieferschein hoch; das Fenster übersteht ein Neuladen der Karten', async () => {
        vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:http://localhost/datei');
        vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => undefined);
        const upload = vi.fn();
        let karten: unknown[] = [LAUFEND];
        liefere = () => antwort(karten);
        vi.mocked(fetch).mockImplementation(async (eingabe, init) => {
            const url = new URL(String(eingabe), 'http://localhost');
            if (url.pathname === `${PFAD}/rechnung-vorgabe`) return ok({ lieferantId: 1, lieferantName: 'Max Mustermann GmbH', bestellDokumentNummer: 'LS-2', bestellDokumentTyp: 'LIEFERSCHEIN', bestellnummer: null });
            if (url.pathname === '/api/lieferanten/1/dokumente/analyze') return ok([eintrag()]);
            if (url.pathname === `${PFAD}/rechnung-hochladen`) { upload((init?.body as FormData).get('bestellDokumentId')); return ok(dok(99, 'RECHNUNG', 'RE-NEU', vorTagen(0))); }
            return antwortFuer(url);
        });
        zeige();
        await userEvent.click(await screen.findByRole('button', { name: 'Weitere Aktionen für Max Mustermann GmbH' }));
        (await screen.findByRole('menuitem', { name: 'Rechnung hochladen' })).focus();
        await userEvent.keyboard('{Enter}');
        const fenster = await screen.findByRole('dialog', { name: 'Rechnung hochladen' });
        await within(fenster).findByRole('button', { name: 'Datei auswählen' });
        await userEvent.upload(within(fenster).getByLabelText('Rechnungsdatei'), new File(['%PDF'], 'rechnung.pdf', { type: 'application/pdf' }));
        await within(fenster).findByDisplayValue('RE-4711');
        karten = [];
        fireEvent.click(screen.getByRole('button', { name: 'Neu laden', hidden: true }));
        await waitFor(() => expect(screen.queryByRole('button', { name: 'Weitere Aktionen für Max Mustermann GmbH', hidden: true })).toBeNull());
        expect(within(fenster).getByDisplayValue('RE-4711')).toBeInTheDocument();
        fireEvent.click(within(fenster).getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(upload).toHaveBeenCalledWith('3'));
        await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
        await waitFor(() => expect(uebersichtAufrufe()).toHaveLength(3));
    });

    it('„Projekten zuordnen“ nennt die offenen Belege und öffnet die erste offene mit Leiste', async () => {
        zeige();
        await screen.findByText('Max Mustermann GmbH');
        await userEvent.click(tab(/Kosten zuordnen/));
        await userEvent.click(await screen.findByRole('button', { name: 'Projekten zuordnen' }));
        expect(await screen.findByRole('heading', { name: 'Rechnung RE-4712' })).toBeInTheDocument();
        const leiste = screen.getByRole('group', { name: 'Rechnungen und Gutschriften dieser Bestellung' });
        expect(within(leiste).getAllByRole('button').map(b => b.textContent)).toEqual([
            expect.stringMatching(/^RE-4711.*zugeordnet$/), expect.stringMatching(/^RE-4712.*offen$/), expect.stringMatching(/^RE-4713.*offen$/),
            expect.stringMatching(/^Gutschrift GS-1.*-20,00.*offen$/),
        ]);
        // Schließen ohne Speichern lädt nicht neu
        await userEvent.click(screen.getByRole('button', { name: 'Abbrechen' }));
        expect(screen.queryByRole('group', { name: 'Rechnungen und Gutschriften dieser Bestellung' })).toBeNull();
        expect(uebersichtAufrufe()).toHaveLength(1);
    });
});

describe('BestellungenUebersicht – Rechnung gefunden', () => {
    const mitVorschlag = (extra: Record<string, unknown>) => ({
        ...LAUFEND, rechnungsVorschlag: {
            rechnung: dok(9, 'RECHNUNG', 'RE-77', vorTagen(1)), lieferantName: 'Max Mustermann GmbH', bestellDokumentId: 3, bestellDokumentTyp: 'LIEFERSCHEIN',
            bestellDokumentNummer: 'LS-2', trefferquote: 90, sicher: true, eindeutig: true, gruende: ['Gleicher Betrag'], gehoertSchonZu: null, ...extra,
        },
    });

    it('sicherer Vorschlag: ein Klick ordnet zu', async () => {
        liefere = () => antwort([mitVorschlag({})]);
        zeige();
        await userEvent.click(await screen.findByRole('button', { name: 'Rechnung RE-77 zuordnen' }));
        expect(await screen.findByText('Rechnung RE-77 zugeordnet.')).toBeInTheDocument();
        expect(posts('rechnung-verknuepfen')).toEqual([{ bestellDokumentId: 3, rechnungDokumentId: 9 }]);
    });

    it('unsicherer Vorschlag: fragt nach, ohne Prozentzahl, Abbrechen schickt nichts', async () => {
        liefere = () => antwort([mitVorschlag({ trefferquote: 45, sicher: false })]);
        zeige();
        await userEvent.click(await screen.findByRole('button', { name: 'Rechnung RE-77 zuordnen' }));
        const frage = await screen.findByRole('dialog', { name: 'Rechnung wirklich zuordnen?' });
        expect(frage).toHaveTextContent('Es stimmt nur wenig überein: Gleicher Betrag.');
        expect(document.body.textContent).not.toContain('%');
        await userEvent.click(within(frage).getByRole('button', { name: 'Abbrechen' }));
        expect(posts('rechnung-verknuepfen')).toEqual([]);
    });

    it('meldet einen Fehler beim Zuordnen', async () => {
        kaputt = [`${PFAD}/rechnung-verknuepfen`];
        liefere = () => antwort([mitVorschlag({})]);
        zeige();
        await userEvent.click(await screen.findByRole('button', { name: 'Rechnung RE-77 zuordnen' }));
        expect(await screen.findByText('Rechnung konnte nicht zugeordnet werden.')).toBeInTheDocument();
    });
});

describe('BestellungenUebersicht – Ablegen und Zurückholen', () => {
    it('legt sofort ab, zieht die Zahl mit und macht es auf Wunsch rückgängig', async () => {
        let abgelegt = false;
        const alle = laufendeKetten(25);
        liefere = () => (abgelegt ? antwort(alle.slice(1), 139) : antwort(alle, 140));
        vi.mocked(fetch).mockImplementation(async eingabe => {
            const url = new URL(String(eingabe), 'http://localhost');
            if (url.pathname.endsWith('/ausblenden')) abgelegt = true;
            if (url.pathname.endsWith('/einblenden')) abgelegt = false;
            return antwortFuer(url);
        });
        zeige();
        await menue('Lieferant 1', 'Ablegen');
        await waitFor(() => expect(tab(/Bestellt/)).toHaveTextContent('139'));
        expect(screen.queryByText('Lieferant 1')).not.toBeInTheDocument();
        expect(await screen.findByText('Bestellung von Lieferant 1 abgelegt.')).toBeInTheDocument();
        expect(posts('ausblenden')).toEqual([{ dokumentIds: [1000] }]);
        // Fokus springt zur nächsten Karte
        await waitFor(() => expect(screen.getByRole('button', { name: 'Weitere Aktionen für Lieferant 2' })).toHaveFocus());

        await userEvent.click(screen.getByRole('button', { name: 'Rückgängig' }));
        expect(await screen.findByText('Lieferant 1')).toBeInTheDocument();
        expect(posts('einblenden')).toEqual([{ dokumentIds: [1000] }]);
        expect(tab(/Bestellt/)).toHaveTextContent('140');
    });

    /** Server, der sich Abgelegtes merkt. `halte` hält die Antwort auf das Ablegen zurück. */
    function mitGedaechtnis(halte?: Promise<void>) {
        let abgelegt = false;
        const weg = { ...LAUFEND, dokumente: LAUFEND.dokumente.map(d => ({ ...d, ausgeblendet: true })), abschluesse: ['ABGELEGT'] };
        liefere = () => (abgelegt ? antwort([]) : antwort([LAUFEND]));
        liefereVergangene = () => seite(abgelegt ? [weg, VERGANGEN] : [VERGANGEN]);
        vi.mocked(fetch).mockImplementation(async eingabe => {
            const url = new URL(String(eingabe), 'http://localhost');
            if (url.pathname.endsWith('/ausblenden')) { await halte; abgelegt = true; }
            if (url.pathname.endsWith('/einblenden')) abgelegt = false;
            return antwortFuer(url);
        });
    }

    it('„Rückgängig“ frischt auch „Vergangene“ auf, wenn man inzwischen dorthin gewechselt hat', async () => {
        mitGedaechtnis();
        zeige();
        await menue('Max Mustermann GmbH', 'Ablegen');
        const rueckgaengig = await screen.findByRole('button', { name: 'Rückgängig' });
        await userEvent.click(tab(/Vergangene/));
        expect(await screen.findByText('Max Mustermann GmbH')).toBeInTheDocument();
        await userEvent.click(rueckgaengig);
        await waitFor(() => expect(screen.queryByText('Max Mustermann GmbH')).not.toBeInTheDocument());
        expect(tab(/Bestellt/)).toHaveTextContent('1');
    });

    it('Tab-Wechsel, während das Ablegen noch läuft: „Vergangene“ zeigt die Karte danach', async () => {
        let fertig = () => {};
        mitGedaechtnis(new Promise(loese => { fertig = loese; }));
        zeige();
        await menue('Max Mustermann GmbH', 'Ablegen');
        await userEvent.click(tab(/Vergangene/));
        expect(await screen.findByText('Erika Musterfrau KG')).toBeInTheDocument();
        expect(screen.queryByText('Max Mustermann GmbH')).not.toBeInTheDocument();
        fertig();
        expect(await screen.findByText('Max Mustermann GmbH')).toBeInTheDocument();
    });

    it('letzte Karte abgelegt: der Fokus geht auf den offenen Tab', async () => {
        mitGedaechtnis();
        zeige();
        await menue('Max Mustermann GmbH', 'Ablegen');
        await waitFor(() => expect(tab(/Bestellt/)).toHaveFocus());
    });

    it('nach „Zurückholen“ geht der Fokus zur nächsten Karte, am Ende auf den Tab', async () => {
        const zweite = { ...VERGANGEN, id: '6', lieferantName: 'Muster Glas GmbH', dokumente: [dok(6, 'ANGEBOT', 'AN-6', vorTagen(40), { ausgeblendet: true })], verbindungen: [] };
        let da = [VERGANGEN, zweite];
        liefereVergangene = () => seite(da);
        zeige();
        await screen.findByText('Max Mustermann GmbH');
        await userEvent.click(tab(/Vergangene/));
        const [erster] = await screen.findAllByRole('button', { name: 'Zurückholen' });
        da = [zweite];
        await userEvent.click(erster);
        await waitFor(() => expect(screen.queryByText('Erika Musterfrau KG')).not.toBeInTheDocument());
        await waitFor(() => expect(screen.getByRole('button', { name: 'Zurückholen' })).toHaveFocus());
        da = [];
        await userEvent.click(screen.getByRole('button', { name: 'Zurückholen' }));
        await waitFor(() => expect(tab(/Vergangene/)).toHaveFocus());
    });

    it('scheitert das Zurückholen, bleibt der Fokus auf dem Knopf', async () => {
        kaputt = [`${PFAD}/einblenden`];
        zeige();
        await screen.findByText('Max Mustermann GmbH');
        await userEvent.click(tab(/Vergangene/));
        await userEvent.click(await screen.findByRole('button', { name: 'Zurückholen' }));
        expect(await screen.findByText('Zurückholen hat nicht geklappt. Versuch es noch einmal.')).toBeInTheDocument();
        await waitFor(() => expect(screen.getByRole('button', { name: 'Zurückholen' })).toHaveFocus());
    });

    it('nach „Zurückholen“ bleiben alle nachgeladenen Karten stehen', async () => {
        const viele = Array.from({ length: 30 }, (_, i) => ({ ...VERGANGEN, id: String(700 + i), lieferantName: `Vergangen ${i}` }));
        liefereVergangene = url => { const ab = Number(url.searchParams.get('seite')) * 25; return seite(viele.slice(ab, ab + 25), 30); };
        zeige();
        await screen.findByText('Max Mustermann GmbH');
        await userEvent.click(tab(/Vergangene/));
        await userEvent.click(await screen.findByRole('button', { name: 'Mehr laden' }));
        expect(await screen.findByText('30 von 30 angezeigt')).toBeInTheDocument();
        const vorher = vergangeneAufrufe().length;
        await userEvent.click(screen.getAllByRole('button', { name: 'Zurückholen' })[27]);
        await screen.findByText(/zurückgeholt\.$/);
        await waitFor(() => expect(vergangeneAufrufe()).toHaveLength(vorher + 2));
        expect(screen.getByText('30 von 30 angezeigt')).toBeInTheDocument();
    });

    it('scheitert ein späteres Paket, sagt die Meldung das und die Liste kommt frisch', async () => {
        const gross = { ...LAUFEND, dokumente: Array.from({ length: 600 }, (_, i) => dok(5000 + i, 'LIEFERSCHEIN', `LS-${i}`, vorTagen(3))), verbindungen: [] };
        liefere = () => antwort([gross]);
        let paket = 0;
        vi.mocked(fetch).mockImplementation(async eingabe => {
            const url = new URL(String(eingabe), 'http://localhost');
            if (url.pathname.endsWith('/ausblenden') && ++paket === 2) return { ok: false, status: 500, json: async () => ({}) } as Response;
            return antwortFuer(url);
        });
        zeige();
        await menue('Max Mustermann GmbH', 'Ablegen');
        expect(await screen.findByText('Ein Teil ist schon abgelegt, der Rest nicht. Leg den Rest noch einmal ab.')).toBeInTheDocument();
        await waitFor(() => expect(uebersichtAufrufe()).toHaveLength(2));
        expect(await screen.findByText('Max Mustermann GmbH')).toBeInTheDocument();
    });

    it('zeigt die Karte wieder, wenn das Ablegen scheitert', async () => {
        kaputt = [`${PFAD}/ausblenden`];
        zeige();
        await menue('Max Mustermann GmbH', 'Ablegen');
        expect(await screen.findByText('Ablegen hat nicht geklappt. Versuch es noch einmal.')).toBeInTheDocument();
        expect(await screen.findByText('Max Mustermann GmbH')).toBeInTheDocument();
    });

    it('holt aus „Vergangene“ zurück und lädt beide Listen neu', async () => {
        zeige();
        await screen.findByText('Max Mustermann GmbH');
        await userEvent.click(tab(/Vergangene/));
        liefereVergangene = () => seite([]);
        await userEvent.click(await screen.findByRole('button', { name: 'Zurückholen' }));
        expect(await screen.findByText('Bestellung von Erika Musterfrau KG zurückgeholt.')).toBeInTheDocument();
        expect(posts('einblenden')).toEqual([{ dokumentIds: [5] }]);
        await waitFor(() => expect(uebersichtAufrufe()).toHaveLength(2));
        expect(await screen.findByText('Noch nichts Vergangenes.')).toBeInTheDocument();
    });

    it('legt ältere Angebote gesammelt ab: Rückfrage, Info, Pakete zu 500', async () => {
        const alt = Array.from({ length: 3 }, (_, i) => ({
            ...LAUFEND, id: String(3000 + i * 300), lieferantName: `Altangebot ${i}`, verbindungen: [],
            dokumente: Array.from({ length: 200 }, (_, j) => dok(3000 + i * 300 + j, 'ANGEBOT', `AN-${i}-${j}`, vorTagen(100))),
        }));
        liefere = () => antwort([], 0, { offeneAnfragen: alt }, { offeneAnfragen: 3 });
        zeige();
        await screen.findByRole('tab', { name: /Angebote/ });
        await userEvent.click(tab(/Angebote/));
        const kopf = await screen.findByRole('button', { name: 'Ältere Angebote ohne Bestellung (3)' });
        expect(kopf).toHaveAttribute('aria-expanded', 'false');
        expect(screen.queryByText('Altangebot 0')).not.toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Mehr zu: Ablegen' })).toBeInTheDocument();
        await userEvent.click(screen.getByRole('button', { name: 'Alle ablegen' }));
        const frage = await screen.findByRole('dialog', { name: 'Ältere Angebote ablegen?' });
        expect(frage).toHaveTextContent('3 ältere Angebote');
        await userEvent.click(within(frage).getByRole('button', { name: 'Ablegen' }));
        expect(await screen.findByText('3 ältere Angebote abgelegt.')).toBeInTheDocument();
        expect(posts('ausblenden').map(p => p.dokumentIds.length)).toEqual([500, 100]);
        // „Alle ablegen“ ist mit den Karten verschwunden
        await waitFor(() => expect(tab(/Angebote/)).toHaveFocus());
    });
});

describe('BestellungenUebersicht – nur 25 laden', () => {
    it('alle geladenen Karten weg, laut Server gibt es aber noch welche: kein „Keine laufenden Bestellungen“', async () => {
        let nachschub: (wert: unknown) => void = () => {};
        const alt = laufendeKetten(1).map(k => ({ ...k, dokumente: [dok(1000, 'AUFTRAGSBESTAETIGUNG', 'AB-1', vorTagen(100))] }));
        let runde = 0;
        liefere = () => (runde++ === 0 ? antwort(alt, 3, {}, { laufendeBestellungenAktuell: 0 }) : new Promise(loese => { nachschub = loese; }));
        zeige();
        await menue('Lieferant 1', 'Ablegen');
        await waitFor(() => expect(screen.queryByText('Lieferant 1')).not.toBeInTheDocument());
        expect(screen.queryByText('Keine laufenden Bestellungen.')).not.toBeInTheDocument();
        expect(screen.getByRole('status', { name: 'Bestellungen werden geladen' })).toBeInTheDocument();
        await waitFor(() => expect(uebersichtAufrufe()).toHaveLength(2));
        nachschub(antwort([]));
        expect(await screen.findByText('Keine laufenden Bestellungen.')).toBeInTheDocument();
    });

    it('zählt aus „gesamt“ und holt mit „Mehr laden“ die nächsten 25', async () => {
        liefere = url => {
            const anzahl = Number(url.searchParams.get('anzahl'));
            return antwort(laufendeKetten(Math.min(anzahl, 30)), 30, {}, { offeneAnfragen: 9, offeneAnfragenAktuell: 4 });
        };
        zeige();
        expect(await screen.findByText('25 von 30 angezeigt')).toBeInTheDocument();
        expect(uebersichtAufrufe()[0].search).toBe('?anzahl=25');
        expect(tab(/Bestellt/)).toHaveTextContent('30');
        // „Angebote“ zählt nur die aktuellen
        expect(tab(/Angebote/)).toHaveTextContent('4');
        await userEvent.click(screen.getByRole('button', { name: 'Mehr laden' }));
        await waitFor(() => expect(screen.getAllByText(/^Lieferant \d+$/)).toHaveLength(30));
        expect(uebersichtAufrufe().at(-1)?.searchParams.get('anzahl')).toBe('50');
        expect(screen.queryByRole('button', { name: 'Mehr laden' })).not.toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /Mehr zu: Mehr laden/ })).not.toBeInTheDocument();
    });

    it('zeigt „Mehr laden“, solange bei den überfälligen noch welche fehlen, und bietet dort Sammel-Ablegen an', async () => {
        const alt = Array.from({ length: 25 }, (_, i) => ({
            ...laufendeKetten(1)[0], id: String(2000 + i), lieferantName: `Alt ${i}`, dokumente: [dok(2000 + i, 'AUFTRAGSBESTAETIGUNG', `AB-ALT-${i}`, vorTagen(100 + i))],
        }));
        liefere = () => antwort([...laufendeKetten(5), ...alt], 65, {}, { laufendeBestellungenAktuell: 5 });
        zeige();
        expect(await screen.findByText('30 von 65 angezeigt')).toBeInTheDocument();
        const ueberfaellig = screen.getByRole('region', { name: 'Seit über 2 Monaten keine Rechnung' });
        expect(within(ueberfaellig).getByRole('heading', { level: 2 })).toHaveTextContent('(25 von 60)');
        await userEvent.click(within(ueberfaellig).getByRole('button', { name: 'Angezeigte ablegen' }));
        expect(await screen.findByRole('dialog', { name: 'Bestellungen ohne Rechnung ablegen?' })).toHaveTextContent('Die 35 noch nicht geladenen bleiben hier.');
    });

    it('zeigt den Info-Knopf neben „Mehr laden“', async () => {
        liefere = () => antwort(laufendeKetten(25), 140);
        zeige();
        await screen.findByText('25 von 140 angezeigt');
        await userEvent.click(screen.getByRole('button', { name: /Mehr zu: Mehr laden/ }));
        expect(await screen.findByText(/lädt sie pro Reiter zuerst nur die 25 neuesten Bestellungen/)).toBeInTheDocument();
    });

    it('scheitert „Mehr laden“, bleibt die Liste stehen und ein zweiter Klick versucht es erneut', async () => {
        let geht = false;
        liefere = url => {
            const anzahl = Number(url.searchParams.get('anzahl'));
            if (anzahl > 25 && !geht) throw new TypeError('Failed to fetch');
            return antwort(laufendeKetten(Math.min(anzahl, 30)), 30);
        };
        zeige();
        await userEvent.click(await screen.findByRole('button', { name: 'Mehr laden' }));
        await waitFor(() => expect(screen.getByRole('button', { name: 'Mehr laden' })).toBeEnabled());
        expect(screen.getAllByText(/^Lieferant \d+$/)).toHaveLength(25);
        geht = true;
        await userEvent.click(screen.getByRole('button', { name: 'Mehr laden' }));
        await waitFor(() => expect(screen.getAllByText(/^Lieferant \d+$/)).toHaveLength(30));
    });

    it('Fehler beim ersten Laden: eigene Anzeige mit „Neu laden“', async () => {
        let geht = false;
        liefere = () => { if (!geht) throw new TypeError('Failed to fetch'); return antwort([LAUFEND]); };
        zeige();
        const fehler = await screen.findByRole('alert', { name: 'Bestellungen nicht geladen' });
        geht = true;
        await userEvent.click(within(fehler).getByRole('button', { name: 'Neu laden' }));
        expect(await screen.findByText('Max Mustermann GmbH')).toBeInTheDocument();
    });
});

describe('BestellungenUebersicht – neuer Tag', () => {
    afterEach(() => { vi.useRealTimers(); });

    it('„Neu laden“ rechnet Termine mit dem heutigen Tag', async () => {
        vi.useFakeTimers({ now: new Date(2026, 9, 5, 22, 0), toFake: ['Date'] });
        const ab = dok(1, 'AUFTRAGSBESTAETIGUNG', 'AB-1', '2026-10-01', { liefertermin: '2026-10-08' });
        liefere = () => antwort([{ ...LAUFEND, dokumente: [ab], verbindungen: [] }]);
        zeige();
        expect(await screen.findByText(/in 3 Tagen/)).toBeInTheDocument();
        vi.setSystemTime(new Date(2026, 9, 6, 7, 0));
        await userEvent.click(screen.getByRole('button', { name: 'Neu laden' }));
        expect(await screen.findByText(/in 2 Tagen/)).toBeInTheDocument();
    });
});

describe('BestellungenUebersicht – Suche über alles', () => {
    it('zeigt Treffer getrennt nach „Laufend“ (mit Tab) und „Vergangene“; Leeren bringt den Tab zurück', async () => {
        liefere = url => (url.searchParams.has('suche')
            ? antwort([LAUFEND], 1, { abgeschlossen: [ZUORDNEN] }, { abgeschlossen: 1 })
            : antwort(laufendeKetten(1), 1));
        zeige();
        await screen.findByText('Lieferant 1');
        await userEvent.click(tab(/Angebote/));
        await userEvent.type(suchfeld(), 'Muster 4711');
        const laufend = await screen.findByRole('region', { name: 'Laufend' });
        expect(await within(laufend).findByText('Max Mustermann GmbH')).toBeInTheDocument();
        expect(within(laufend).getByRole('heading', { level: 2 })).toHaveTextContent('Laufend (2)');
        expect(within(laufend).getByText('Bestellt', { selector: '[data-fundort]' })).toBeInTheDocument();
        expect(within(laufend).getByText('Kosten zuordnen', { selector: '[data-fundort]' })).toBeInTheDocument();
        const vergangene = screen.getByRole('region', { name: 'Vergangene' });
        expect(await within(vergangene).findByText('Erika Musterfrau KG')).toBeInTheDocument();
        expect(within(vergangene).getByRole('heading', { level: 2 })).toHaveTextContent('Vergangene (1)');
        // entprellt: ein Aufruf für das ganze Wort; die Zahlen der Tabs bleiben die der offenen Arbeit
        const suchAufrufe = uebersichtAufrufe().filter(u => u.searchParams.has('suche'));
        expect(suchAufrufe).toHaveLength(1);
        expect(suchAufrufe[0].searchParams.get('suche')).toBe('Muster 4711');
        expect(vergangeneAufrufe()[0].searchParams.get('suche')).toBe('Muster 4711');

        await userEvent.click(screen.getByRole('button', { name: 'Suche beenden' }));
        expect(suchfeld()).toHaveValue('');
        expect(tab(/Angebote/)).toHaveAttribute('aria-selected', 'true');
        expect(screen.getByText('Keine offenen Angebote.')).toBeInTheDocument();
        expect(screen.queryByRole('region', { name: 'Laufend' })).not.toBeInTheDocument();
    });

    it('während der Suche ist kein Tab aktiv; ein Klick auf einen Tab beendet sie', async () => {
        zeige();
        await screen.findByText('Max Mustermann GmbH');
        await userEvent.type(suchfeld(), 'Muster');
        await screen.findByRole('region', { name: 'Laufend' });
        expect(screen.getAllByRole('tab').map(t => t.getAttribute('aria-selected'))).toEqual(['false', 'false', 'false', 'false', 'false']);
        expect(screen.queryByRole('tabpanel')).not.toBeInTheDocument();
        expect(screen.getByRole('region', { name: 'Suchergebnisse' })).toBeInTheDocument();
        // auch der Tab, der vorher offen war, führt zurück
        await userEvent.click(tab(/Bestellt/));
        expect(suchfeld()).toHaveValue('');
        expect(tab(/Bestellt/)).toHaveAttribute('aria-selected', 'true');
        await userEvent.type(suchfeld(), 'Muster');
        await screen.findByRole('region', { name: 'Laufend' });
        await userEvent.click(tab(/Kosten zuordnen/));
        expect(suchfeld()).toHaveValue('');
        expect(screen.getByRole('button', { name: 'Projekten zuordnen' })).toBeInTheDocument();
    });

    it('fragt erst ab 2 Zeichen und zeigt bis dahin einen Hinweis', async () => {
        zeige();
        await screen.findByText('Max Mustermann GmbH');
        await userEvent.type(suchfeld(), 'M');
        expect(await screen.findByText('Bitte mindestens 2 Zeichen eingeben.')).toBeInTheDocument();
        expect(uebersichtAufrufe()).toHaveLength(1);
        await userEvent.type(suchfeld(), 'a');
        await waitFor(() => expect(uebersichtAufrufe().at(-1)?.searchParams.get('suche')).toBe('Ma'));
        expect(screen.queryByText('Bitte mindestens 2 Zeichen eingeben.')).not.toBeInTheDocument();
    });

    it('sagt je Abschnitt, wenn nichts passt', async () => {
        liefere = url => (url.searchParams.has('suche') ? antwort([]) : antwort([LAUFEND]));
        liefereVergangene = () => seite([]);
        zeige();
        await screen.findByText('Max Mustermann GmbH');
        await userEvent.type(suchfeld(), 'gibtsnicht');
        expect(await screen.findByText('Keine Bestellung passt zu „gibtsnicht“.')).toBeInTheDocument();
    });

    it('verwirft eine langsame alte Antwort, wenn schon eine neuere Suche läuft', async () => {
        let alteFreigeben: () => void = () => {};
        liefere = url => {
            const suche = url.searchParams.get('suche');
            if (suche === 'alt') return new Promise(resolve => { alteFreigeben = () => resolve(antwort(laufendeKetten(1, () => 'Veraltet GmbH'))); });
            return antwort(laufendeKetten(1, () => (suche === 'neu' ? 'Aktuell GmbH' : 'Lieferant 1')));
        };
        zeige();
        await screen.findByText('Lieferant 1');
        await userEvent.type(suchfeld(), 'alt');
        await waitFor(() => expect(uebersichtAufrufe().some(u => u.searchParams.get('suche') === 'alt')).toBe(true));
        await userEvent.clear(suchfeld());
        await userEvent.type(suchfeld(), 'neu');
        expect(await screen.findByText('Aktuell GmbH')).toBeInTheDocument();
        alteFreigeben();
        await new Promise(r => setTimeout(r, 20));
        expect(screen.queryByText('Veraltet GmbH')).not.toBeInTheDocument();
    });

    it('lädt in beiden Abschnitten getrennt nach', async () => {
        liefere = url => antwort(laufendeKetten(Math.min(Number(url.searchParams.get('anzahl')), 30)), 30);
        liefereVergangene = url => ({
            ...seite(laufendeKetten(url.searchParams.get('seite') === '0' ? 25 : 2, i => `Alt ${i}`).map(k => ({ ...k, id: `${url.searchParams.get('seite')}-${k.id}`, abschluesse: ['BEZAHLT'] })), 27),
        });
        zeige();
        await screen.findByText('25 von 30 angezeigt');
        await userEvent.type(suchfeld(), 'GmbH');
        const vergangene = await screen.findByRole('region', { name: 'Vergangene' });
        await userEvent.click(await within(vergangene).findByRole('button', { name: 'Mehr laden' }));
        await waitFor(() => expect(within(vergangene).getAllByRole('heading', { level: 3 })).toHaveLength(27));
        const laufend = screen.getByRole('region', { name: 'Laufend' });
        await userEvent.click(within(laufend).getByRole('button', { name: 'Mehr laden' }));
        await waitFor(() => expect(within(laufend).getAllByRole('heading', { level: 3 })).toHaveLength(30));
    });

    it('meldet keinen Fehler, wenn die Anfrage beim Verlassen der Seite abgebrochen wird', async () => {
        vi.mocked(fetch).mockImplementation(async (eingabe: RequestInfo | URL, init?: RequestInit) => {
            const url = new URL(String(eingabe), 'http://localhost');
            if (!url.searchParams.has('suche')) return antwortFuer(url);
            // die Suche hängt, bis sie abgebrochen wird
            return new Promise<Response>((_, reject) => {
                init?.signal?.addEventListener('abort', () => reject(new DOMException('signal is aborted without reason', 'AbortError')));
            });
        });
        function Rahmen() {
            const [sichtbar, setSichtbar] = useState(true);
            return (
                <ToastProvider>
                    <ConfirmProvider>
                        <button type="button" onClick={() => setSichtbar(false)}>Seite verlassen</button>
                        {sichtbar && <BestellungenUebersicht />}
                    </ConfirmProvider>
                </ToastProvider>
            );
        }
        render(<MemoryRouter><Rahmen /></MemoryRouter>);
        await screen.findByText('Max Mustermann GmbH');
        await userEvent.type(suchfeld(), 'Muster');
        await waitFor(() => expect(uebersichtAufrufe().some(u => u.searchParams.has('suche'))).toBe(true));
        await userEvent.click(screen.getByRole('button', { name: 'Seite verlassen' }));
        await new Promise(r => setTimeout(r, 20));
        expect(screen.queryByText(/abort|nicht geladen werden/i)).not.toBeInTheDocument();
    });
});

describe('BestellungenUebersicht – Filter in „Vergangene“', () => {
    async function oeffne() {
        zeige();
        await screen.findByText('Max Mustermann GmbH');
        await userEvent.click(tab(/Vergangene/));
        await screen.findByText('Erika Musterfrau KG');
    }

    it('filtert nach Abschluss auf dem Server, „Filter zurücksetzen“ räumt auf', async () => {
        await oeffne();
        expect(screen.queryByRole('button', { name: 'Filter zurücksetzen' })).not.toBeInTheDocument();
        await userEvent.click(screen.getByRole('combobox', { name: 'Abschluss' }));
        await userEvent.click(await screen.findByRole('option', { name: 'Bezahlt' }));
        await waitFor(() => expect(vergangeneAufrufe().at(-1)?.searchParams.get('abschluss')).toBe('BEZAHLT'));
        await userEvent.click(screen.getByRole('button', { name: 'Filter zurücksetzen' }));
        await waitFor(() => expect(vergangeneAufrufe().at(-1)?.search).toBe('?seite=0&groesse=25'));
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Abschluss' }));
        expect(await screen.findByText(/dann findest du sie unter beidem/)).toBeInTheDocument();
    });

    it('unterscheidet „noch nichts da“ von „nichts mit diesem Filter“ und merkt sich den Filter beim Tab-Wechsel', async () => {
        liefereVergangene = url => (url.searchParams.has('abschluss') ? seite([]) : seite([VERGANGEN]));
        await oeffne();
        await userEvent.click(screen.getByRole('combobox', { name: 'Abschluss' }));
        await userEvent.click(await screen.findByRole('option', { name: 'Abgelegt' }));
        expect(await screen.findByText('Mit diesen Filtern gibt es keine vergangene Bestellung.')).toBeInTheDocument();
        await userEvent.click(tab(/Bestellt/));
        await userEvent.click(tab(/Vergangene/));
        await waitFor(() => expect(vergangeneAufrufe().at(-1)?.searchParams.get('abschluss')).toBe('ABGELEGT'));
    });

    it('zeigt einen Fehler mit der Meldung des Servers und lässt neu laden', async () => {
        zeige();
        await screen.findByText('Max Mustermann GmbH');
        const normal = vi.mocked(fetch).getMockImplementation()!;
        vi.mocked(fetch).mockImplementation(async (url, init) => (String(url).includes('/vergangene')
            ? { ok: false, status: 400, json: async () => ({ message: 'Das Von-Datum liegt nach dem Bis-Datum.' }) } as Response
            : normal(url, init)));
        await userEvent.click(tab(/Vergangene/));
        const fehler = await screen.findByRole('alert', { name: 'Bestellungen nicht geladen' });
        expect(fehler).toHaveTextContent('Das Von-Datum liegt nach dem Bis-Datum.');
        vi.mocked(fetch).mockImplementation(normal);
        await userEvent.click(within(fehler).getByRole('button', { name: 'Neu laden' }));
        expect(await screen.findByText('Erika Musterfrau KG')).toBeInTheDocument();
    });
});
