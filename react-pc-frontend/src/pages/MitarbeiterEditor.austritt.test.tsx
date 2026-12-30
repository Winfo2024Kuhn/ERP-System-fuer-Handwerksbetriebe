import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../components/ui/confirm-dialog';
import { ToastProvider } from '../components/ui/toast';
import MitarbeiterEditor from './MitarbeiterEditor';

vi.mock('../auth/AuthContext', () => ({ useAuth: () => ({ isAdmin: true, user: null }) }));
vi.mock('../features/zeiterfassung/useZeiterfassungSichtbarkeit', () => ({ useZeiterfassungSichtbarkeit: () => false }));

const MAX = {
    id: 4, vorname: 'Max', nachname: 'Mustermann', eintrittsdatum: '2020-01-01', austrittsdatum: null as string | null, aktiv: true, jahresUrlaub: 30,
    lohnart: 'STUNDENLOHN', stundenlohn: 20, abteilungIds: [], hatAnmeldeCode: false, fuehrtZeitkonto: false, positionId: 1, positionName: 'Monteur',
};
const antwort = (body: unknown) => Promise.resolve(new Response(JSON.stringify(body), { status: 200 }));
let gesendet: Record<string, unknown> | null;

function stubbe(mitarbeiter: typeof MAX) {
    vi.stubGlobal('fetch', vi.fn((url: string, init?: RequestInit) => {
        if (url.startsWith('/api/mitarbeiter/seite?')) return antwort({ eintraege: [mitarbeiter], gesamt: 1, seite: 0, seitenGroesse: 24 });
        if (url === '/api/mitarbeiter/4' && init?.method === 'PUT') { gesendet = JSON.parse(String(init.body)); return antwort({ ...mitarbeiter, ...gesendet }); }
        if (url === '/api/positionen') return antwort([{ id: 1, name: 'Monteur', beschreibung: null, anzahlMitarbeiter: 1 }, { id: 2, name: 'Werkstattleiter', beschreibung: null, anzahlMitarbeiter: 0 }]);
        if (url === '/api/zeitverwaltung/zeitkonten/4') return antwort({ mitarbeiterId: 4, fuehrtZeitkonto: false, eingerichtet: false, aktuell: null, letzteVersion: null, historie: [] });
        return antwort([]);
    }));
}

beforeEach(() => { gesendet = null; });
afterEach(() => vi.unstubAllGlobals());

async function bearbeite(mitarbeiter: typeof MAX) {
    stubbe(mitarbeiter);
    const user = userEvent.setup();
    render(<MemoryRouter><ConfirmProvider><ToastProvider><MitarbeiterEditor /></ToastProvider></ConfirmProvider></MemoryRouter>);
    await user.click(await screen.findByText('Mustermann', { exact: true }));
    return {
        user,
        oeffne: async () => {
            await user.click(screen.getByRole('button', { name: 'Bearbeiten' }));
            return within(await screen.findByRole('dialog'));
        },
    };
}

describe('MitarbeiterEditor: Position und Austrittsdatum', () => {
    it('zeigt beides in der Detailansicht', async () => {
        await bearbeite({ ...MAX, austrittsdatum: '2099-01-31' });
        expect(await screen.findByText('Monteur')).toBeVisible();
        expect(screen.getByText('31.01.2099')).toBeVisible();
    });

    it('wechselt die Position und schickt sie mit', async () => {
        const { user, oeffne } = await bearbeite(MAX);
        const dialog = await oeffne();
        await user.click(dialog.getByRole('combobox', { name: 'Position' }));
        await user.click(await screen.findByRole('option', { name: 'Werkstattleiter' }));
        await user.click(dialog.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(gesendet).toMatchObject({ positionId: 2, austrittsdatum: null, aktiv: true }));
    });

    it('nimmt beim Wiedereinschalten ein vergangenes Austrittsdatum heraus und sagt es am Feld', async () => {
        const { user, oeffne } = await bearbeite({ ...MAX, aktiv: false, austrittsdatum: '2024-06-30' });
        const dialog = await oeffne();
        expect(dialog.queryByText(/Mit dem Speichern/)).not.toBeInTheDocument();
        await user.click(dialog.getByRole('checkbox', { name: /^Aktiv/ }));
        expect(dialog.getByText('Austrittsdatum herausgenommen, weil der Mitarbeiter wieder aktiv ist.')).toBeVisible();
        await user.click(dialog.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(gesendet).toMatchObject({ austrittsdatum: null, aktiv: true }));
    });

    it('kündigt ein vergangenes Datum am Feld an', async () => {
        const { oeffne } = await bearbeite({ ...MAX, austrittsdatum: '2024-06-30' });
        const dialog = await oeffne();
        expect(dialog.getByText('Das Datum ist schon vorbei. Mit dem Speichern ist der Mitarbeiter nicht mehr aktiv.')).toBeVisible();
    });

    it('speichert nicht, wenn der Austritt vor dem Eintritt liegt', async () => {
        const { user, oeffne } = await bearbeite({ ...MAX, austrittsdatum: '2019-06-30' });
        const dialog = await oeffne();
        await user.click(dialog.getByRole('button', { name: 'Speichern' }));
        expect((await screen.findAllByText('Das Austrittsdatum liegt vor dem Eintrittsdatum.')).length).toBeGreaterThan(1);
        expect(gesendet).toBeNull();
    });
});
