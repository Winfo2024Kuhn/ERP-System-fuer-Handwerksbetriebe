import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, useLocation } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../../../components/ui/confirm-dialog';
import { ToastProvider } from '../../../components/ui/toast';
import { geklaert, nachweis, zeile } from '../../bestellungen/wareneingang/wareneingang.testdaten';
import { ProjektWareneingang } from './ProjektWareneingang';

/** Reiter „Wareneingang“ im Projekt: dieselbe Liste und dasselbe Fenster, begrenzt auf ein Projekt. */

const PFAD = '/api/bestellungen-uebersicht/wareneingang';
const antwort = (body: unknown, status = 200) => ({ ok: status < 300, status, json: async () => body }) as Response;
const aufrufe = (pfad: string) => vi.mocked(fetch).mock.calls.map(([url]) => new URL(String(url), 'http://localhost')).filter(u => u.pathname === pfad);

let eintraege: unknown[];
let zahl: Response;

beforeEach(() => {
    eintraege = [zeile()];
    zahl = antwort({ zuTun: 3, erweitert: true });
    let klar = false;
    vi.stubGlobal('fetch', vi.fn(async (eingabe: RequestInfo | URL, init?: RequestInit) => {
        const url = new URL(String(eingabe), 'http://localhost');
        if (url.pathname === `${PFAD}/zahl`) return zahl;
        if (url.pathname === PFAD) return antwort({ eintraege, gesamt: eintraege.length, seite: 0, seitenGroesse: 25 });
        if (url.pathname === `${PFAD}/71/klaerung` && init?.method === 'POST') { klar = true; return antwort(geklaert()); }
        // Mit projektId kommt nur der Teil dieses Projekts
        if (url.pathname === `${PFAD}/71`) return antwort({ ...(klar ? geklaert() : nachweis()), nurTeil: url.searchParams.get('projektId') === '5' });
        return antwort({}, 404);
    }));
});

function Adresse() {
    const { search } = useLocation();
    return <output data-testid="adresse">{search}</output>;
}
const zeige = (start = '/projekte?projektId=5&tab=wareneingang') => render(
    <MemoryRouter initialEntries={[start]}><ToastProvider><ConfirmProvider><ProjektWareneingang projektId={5} /></ConfirmProvider></ToastProvider><Adresse /></MemoryRouter>,
);

describe('Reiter „Wareneingang“ im Projekt', () => {
    it('lädt nur die Lieferungen dieses Projekts und lässt den Projektnamen weg', async () => {
        zeige();
        const eintrag = (await screen.findByRole('button', { name: /Muster Stahlhandel GmbH/ })).closest('li')!;
        expect(eintrag).not.toHaveTextContent('Handlauf Musterstraße');
        expect(aufrufe(PFAD).map(u => u.searchParams.get('projektId'))).toEqual(['5']);
    });

    it('das Fenster sagt, dass nur die Positionen dieses Projekts stehen, und merkt sich die Adresse', async () => {
        zeige();
        await userEvent.click(await screen.findByRole('button', { name: /Muster Stahlhandel GmbH/ }));
        const fenster = await screen.findByRole('dialog', { name: /Lieferschein 4711/ });
        expect(within(fenster).getByText(/nur die Positionen (dieses Projekts|, die zu diesem Projekt)/i)).toBeInTheDocument();
        expect(screen.getByTestId('adresse')).toHaveTextContent('?projektId=5&tab=wareneingang&lieferung=71');
        await userEvent.click(within(fenster).getByRole('button', { name: 'Schließen' }));
        await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
        expect(screen.getByTestId('adresse')).toHaveTextContent('?projektId=5&tab=wareneingang');
    });

    it('nach dem Klären steht der neue Stand in der Liste, und das Fenster zeigt weiter nur den Teil des Projekts', async () => {
        zeige('/projekte?projektId=5&tab=wareneingang&lieferung=71');
        await userEvent.click(await screen.findByRole('button', { name: 'Mangel klären' }));
        await userEvent.click(await screen.findByRole('radio', { name: /Nachgeliefert/ }));
        await userEvent.click(within(screen.getByRole('dialog', { name: /Mangel klären/ })).getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(aufrufe(`${PFAD}/71`).length).toBeGreaterThan(1));
        expect(aufrufe(`${PFAD}/71`).every(u => u.searchParams.get('projektId') === '5')).toBe(true);
        await waitFor(() => expect(screen.getByRole('button', { name: /Muster Stahlhandel GmbH/, hidden: true }).closest('li')).toHaveTextContent('Geklärt'));
    });

    it('leer: erklärt, wann hier etwas steht', async () => {
        eintraege = [];
        zeige();
        expect(await screen.findByText('Noch keine Lieferung zu diesem Projekt.')).toBeInTheDocument();
        expect(screen.getByText(/sobald ihre Rechnung diesem Projekt zugeordnet ist/)).toBeInTheDocument();
    });

    it('ohne Recht: sagt es und lädt keine Liste', async () => {
        zahl = antwort({ message: 'Kein Recht' }, 403);
        zeige();
        expect(await screen.findByText('Dir fehlt das Recht, Lieferscheine zu sehen.')).toBeInTheDocument();
        expect(aufrufe(PFAD)).toHaveLength(0);
    });
});
