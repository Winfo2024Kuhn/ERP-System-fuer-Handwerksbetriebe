import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { ToastProvider } from '../../../components/ui/toast';
import { setzeFinanzenSichtbarkeitZurueck } from '../../finanzen/useFinanzenSichtbarkeit';
import { BelegkostenKnopf } from './BelegkostenKnopf';
import type { OffenerBeleg } from './belegkostenApi';

vi.mock('../../../components/ZuordnungModal', () => ({
    ZuordnungModal: ({ belegId, onSuccess }: { belegId: number; onSuccess: () => void }) => <div role="dialog" aria-label={`Zuordnung ${belegId}`}><button onClick={onSuccess}>Zuordnung speichern</button></div>,
}));
vi.mock('../../../components/kasse/BelegDetailModal', () => ({
    BelegDetailModal: ({ beleg, onSaved }: { beleg: { id: number }; onSaved: () => void }) => <div role="dialog" aria-label={`Beleg prüfen ${beleg.id}`}><button onClick={onSaved}>Beleg speichern</button></div>,
}));

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
const eintrag = (id: number, teil: Partial<OffenerBeleg> = {}): OffenerBeleg => ({
    id, belegNummer: `B-${id}`, belegDatum: '2026-09-12', beschreibung: 'Tankquittung', betragNetto: 50, betragBrutto: 59.5,
    lieferantName: null, originalDateiname: null, mimeType: 'image/jpeg', pdfUrl: `/api/buchhaltung/belege/${id}/datei`, vorschlagKostenstelle: null, ...teil,
});

let alle: OffenerBeleg[];
let belegeAntwort: ((url: URL) => Response | undefined) | null;
let abfragen: URL[];
let darfFinanzen: boolean;

beforeEach(() => {
    setzeFinanzenSichtbarkeitZurueck();
    alle = Array.from({ length: 45 }, (_, i) => eintrag(i + 1));
    belegeAntwort = null; abfragen = []; darfFinanzen = true;
    vi.stubGlobal('fetch', vi.fn(async (eingabe: RequestInfo | URL) => {
        const url = new URL(String(eingabe), 'http://localhost');
        if (url.pathname === '/api/finanzen/sichtbarkeit') return json({ darfFinanzenSehen: darfFinanzen });
        if (/^\/api\/buchhaltung\/belege\/\d+$/.test(url.pathname)) return json({ id: Number(url.pathname.split('/').pop()) });
        if (url.pathname !== '/api/bestellungen-uebersicht/belege-offen') return json([]);
        abfragen.push(url);
        const eigene = belegeAntwort?.(url);
        if (eigene) return eigene;
        const suche = (url.searchParams.get('suche') ?? '').toLowerCase();
        const treffer = alle.filter(b => `${b.belegNummer} ${b.beschreibung}`.toLowerCase().includes(suche));
        const seite = Number(url.searchParams.get('seite')); const groesse = Number(url.searchParams.get('groesse'));
        return json({ eintraege: treffer.slice(seite * groesse, (seite + 1) * groesse), gesamt: treffer.length, seite, seitenGroesse: groesse });
    }));
});
afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

function zeige(onGeaendert = vi.fn()) {
    const view = render(<ToastProvider><BelegkostenKnopf stand={0} onGeaendert={onGeaendert} /></ToastProvider>);
    return { onGeaendert, neuerStand: () => view.rerender(<ToastProvider><BelegkostenKnopf stand={1} onGeaendert={onGeaendert} /></ToastProvider>) };
}
async function oeffne() {
    fireEvent.click(await screen.findByRole('button', { name: /^Belegkosten zuordnen/ }));
    return screen.findByRole('dialog', { name: 'Belegkosten zuordnen' });
}

describe('Knopf „Belegkosten zuordnen“', () => {
    it('zeigt die Zahl vom Server und holt sie bei neuem Stand frisch', async () => {
        const { neuerStand } = zeige();
        expect(await screen.findByRole('button', { name: 'Belegkosten zuordnen (45)' })).toBeInTheDocument();
        expect(abfragen).toHaveLength(1);
        alle = alle.slice(0, 3);
        neuerStand();
        expect(await screen.findByRole('button', { name: 'Belegkosten zuordnen (3)' })).toBeInTheDocument();
    });

    it('fehlt ohne Recht auf Belege und meldet nichts', async () => {
        belegeAntwort = () => json({}, 403);
        zeige();
        await waitFor(() => expect(abfragen).toHaveLength(1));
        await waitFor(() => expect(screen.queryByRole('button', { name: /Belegkosten/ })).not.toBeInTheDocument());
        expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    });

    it('bleibt bei einem Ladefehler ohne Zahl stehen und meldet ihn', async () => {
        belegeAntwort = () => json({}, 500);
        zeige();
        expect(await screen.findByRole('alert')).toHaveTextContent('Die Belege konnten nicht geladen werden.');
        expect(screen.getByRole('button', { name: 'Belegkosten zuordnen' })).toBeInTheDocument();
    });
});

describe('Dialog „Belegkosten zuordnen“', () => {
    it('lädt 20 Belege, zählt mit und lädt mehr', async () => {
        zeige();
        const dialog = await oeffne();
        expect(within(dialog).getByText('Belege ohne Lieferant, zum Beispiel Tankquittungen')).toBeInTheDocument();
        expect(await within(dialog).findByText('20 von 45')).toBeInTheDocument();
        fireEvent.click(within(dialog).getByRole('button', { name: 'Mehr laden' }));
        expect(await within(dialog).findByText('40 von 45')).toBeInTheDocument();
        expect(within(dialog).getAllByRole('listitem')).toHaveLength(40);
    });

    it('sucht beim Server und sagt, wenn nichts passt', async () => {
        zeige();
        const dialog = await oeffne();
        const feld = within(dialog).getByRole('searchbox', { name: 'Belege durchsuchen' });
        fireEvent.change(feld, { target: { value: 'B-45' } });
        expect(await within(dialog).findByText('1 von 1')).toBeInTheDocument();
        expect(abfragen.at(-1)?.searchParams.get('suche')).toBe('B-45');
        fireEvent.change(feld, { target: { value: 'gibtsnicht' } });
        expect(await within(dialog).findByText('Keine Treffer für „gibtsnicht“.')).toBeInTheDocument();
        // Die Zahl am Knopf meint alle offenen Belege, nicht die Treffer.
        expect(screen.getByText('Belegkosten zuordnen (45)')).toBeInTheDocument();
    });

    it('unterscheidet leer und Fehler; „Neu laden“ holt die Liste', async () => {
        alle = [];
        belegeAntwort = url => url.searchParams.get('groesse') === '20' ? json({}, 500) : undefined;
        zeige();
        const dialog = await oeffne();
        const fehler = await within(dialog).findByRole('button', { name: 'Neu laden' });
        belegeAntwort = null;
        fireEvent.click(fehler);
        expect(await within(dialog).findByText('Alles zugeordnet. Es gibt keine offenen Belege.')).toBeInTheDocument();
    });

    it('zeigt den KI-Vorschlag und den Info-Knopf', async () => {
        alle = [eintrag(1, { vorschlagKostenstelle: { id: 4, bezeichnung: 'Fuhrpark', quelle: 'KI', begruendung: 'Diesel' } })];
        zeige();
        const dialog = await oeffne();
        expect(await within(dialog).findByText('Vorschlag: Fuhrpark')).toBeInTheDocument();
        fireEvent.click(within(dialog).getByRole('button', { name: 'Mehr zu: Belegkosten zuordnen' }));
        expect(screen.getByText('Hier stehen Belege ohne Lieferant, denen noch keine Kostenstelle zugeordnet ist.')).toBeInTheDocument();
    });

    it('öffnet per Zeile die Zuordnung und meldet danach die Änderung', async () => {
        const { onGeaendert } = zeige();
        const dialog = await oeffne();
        fireEvent.click(await within(dialog).findByRole('button', { name: 'B-2 zuordnen' }));
        expect(screen.queryByRole('dialog', { name: 'Belegkosten zuordnen' })).not.toBeInTheDocument();
        const vorher = abfragen.length;
        fireEvent.click(within(screen.getByRole('dialog', { name: 'Zuordnung 2' })).getByRole('button'));
        expect(onGeaendert).toHaveBeenCalledOnce();
        expect(await screen.findByText('Beleg zugeordnet.')).toBeInTheDocument();
        await waitFor(() => expect(abfragen.length).toBeGreaterThan(vorher));
    });

    it('trägt den Lieferanten im Prüf-Fenster ein und lädt die Liste danach neu', async () => {
        const { onGeaendert } = zeige();
        const dialog = await oeffne();
        fireEvent.click(await within(dialog).findByRole('button', { name: 'Lieferant für B-1 eintragen' }));
        const pruefen = await screen.findByRole('dialog', { name: 'Beleg prüfen 1' });
        alle = alle.slice(1);
        fireEvent.click(within(pruefen).getByRole('button'));
        expect(await within(dialog).findByText('20 von 44')).toBeInTheDocument();
        expect(screen.queryByRole('dialog', { name: 'Beleg prüfen 1' })).not.toBeInTheDocument();
        expect(onGeaendert).toHaveBeenCalledOnce();
    });

    it('bietet „Lieferant eintragen“ ohne Finanzen-Recht nicht an', async () => {
        darfFinanzen = false;
        zeige();
        const dialog = await oeffne();
        await within(dialog).findByText('20 von 45');
        expect(within(dialog).queryByRole('button', { name: /Lieferant für/ })).not.toBeInTheDocument();
    });
});
