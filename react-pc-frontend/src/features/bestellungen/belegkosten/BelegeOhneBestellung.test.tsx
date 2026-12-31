import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { ToastProvider, useToast } from '../../../components/ui/toast';
import { BelegeOhneBestellung } from './BelegeOhneBestellung';
import type { OffenerBeleg } from './belegkostenApi';
import { useBelegeOhneBestellung } from './useBelegeOhneBestellung';

vi.mock('../../../components/ZuordnungModal', () => ({
    ZuordnungModal: ({ belegId, onSuccess }: { belegId: number; onSuccess: () => void }) => <div role="dialog" aria-label={`Zuordnung ${belegId}`}><button onClick={onSuccess}>Zuordnung speichern</button></div>,
}));

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
const eintrag = (id: number, teil: Partial<OffenerBeleg> = {}): OffenerBeleg => ({
    id, belegNummer: `B-${id}`, belegDatum: '2026-09-12', beschreibung: 'Tankquittung', betragNetto: 50, betragBrutto: 59.5,
    lieferantName: null, originalDateiname: null, mimeType: 'image/jpeg', pdfUrl: `/api/buchhaltung/belege/${id}/datei`, vorschlagKostenstelle: null, bar: false, kassenbon: true, ...teil,
});

let alle: OffenerBeleg[];
let status: number;
let abfragen: URL[];

beforeEach(() => {
    alle = Array.from({ length: 45 }, (_, i) => eintrag(i + 1));
    status = 200; abfragen = [];
    vi.stubGlobal('fetch', vi.fn(async (eingabe: RequestInfo | URL) => {
        const url = new URL(String(eingabe), 'http://localhost');
        abfragen.push(url);
        if (status !== 200) return json({}, status);
        const suche = (url.searchParams.get('suche') ?? '').toLowerCase();
        const treffer = alle.filter((b) => `${b.belegNummer} ${b.beschreibung}`.toLowerCase().includes(suche));
        const seite = Number(url.searchParams.get('seite')); const groesse = Number(url.searchParams.get('groesse'));
        return json({ eintraege: treffer.slice(seite * groesse, (seite + 1) * groesse), gesamt: treffer.length, seite, seitenGroesse: groesse });
    }));
});
afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

function Aufbau({ aktiv, suche, onGeaendert }: { aktiv: boolean; suche: string; onGeaendert: () => void }) {
    const toast = useToast();
    const belege = useBelegeOhneBestellung(aktiv, suche, toast.error);
    return <><output>{String(belege.anzahl)}</output><BelegeOhneBestellung belege={belege} onGeaendert={onGeaendert} /></>;
}
function zeige({ aktiv = true, suche = '' } = {}) {
    const onGeaendert = vi.fn();
    render(<ToastProvider><Aufbau aktiv={aktiv} suche={suche} onGeaendert={onGeaendert} /></ToastProvider>);
    return onGeaendert;
}

describe('Belege ohne Bestellung', () => {
    it('zeigt die Zahl, lädt 20 und auf Wunsch mehr', async () => {
        zeige();
        const liste = await screen.findByRole('region', { name: 'Belege ohne Bestellung' });
        expect(await within(liste).findByRole('heading', { name: 'Belege ohne Bestellung (45)' })).toBeVisible();
        expect(await within(liste).findByText('20 von 45 angezeigt')).toBeVisible();
        fireEvent.click(within(liste).getByRole('button', { name: 'Mehr laden' }));
        expect(await within(liste).findByText('40 von 45 angezeigt')).toBeVisible();
    });

    it('lädt in einem anderen Reiter nur die Zahl', async () => {
        zeige({ aktiv: false });
        await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('45'));
        expect(abfragen).toHaveLength(1);
        expect(abfragen[0].searchParams.get('groesse')).toBe('1');
    });

    it('sucht auf dem Server', async () => {
        zeige({ suche: 'B-45' });
        expect(await screen.findByRole('heading', { name: 'Belege ohne Bestellung (1)' })).toBeVisible();
        expect(abfragen.at(-1)?.searchParams.get('suche')).toBe('B-45');
    });

    it.each([401, 403])('entfällt bei %i still', async (code) => {
        status = code;
        zeige();
        await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('undefined'));
        await waitFor(() => expect(abfragen).toHaveLength(1));
        await waitFor(() => expect(screen.queryByRole('region')).toBeNull());
        expect(screen.queryByRole('alert')).toBeNull();
    });

    it('nennt Bargeld und Vorschlag, ordnet per Klick zu und lädt danach neu', async () => {
        alle = [eintrag(1, { bar: true, vorschlagKostenstelle: { id: 4, bezeichnung: 'Fuhrpark', quelle: 'KI', begruendung: 'Diesel' } })];
        const onGeaendert = zeige();
        const zeile = await screen.findByRole('listitem');
        expect(zeile).toHaveTextContent('Bar bezahlt');
        expect(zeile).toHaveTextContent('Vorschlag: Fuhrpark');
        fireEvent.click(within(zeile).getByRole('button'));
        alle = [];
        fireEvent.click(within(screen.getByRole('dialog', { name: 'Zuordnung 1' })).getByRole('button'));
        expect(onGeaendert).toHaveBeenCalledOnce();
        expect(await screen.findByText('Kosten zugeordnet.')).toBeVisible();
    });
});
