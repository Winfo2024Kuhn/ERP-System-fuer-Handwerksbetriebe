import { act, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { antwort, aufrufe, zeigeMitUmgebung } from '../features/email/signatur/signaturTestdaten';
import Urlaubsantraege from './Urlaubsantraege';

/** Ein Modul, zwei Rollen: Admins genehmigen, alle anderen beantragen nur für sich. Nur Dummy-Daten (DSGVO). */

const FREMDER_ANTRAG = {
    id: 9, mitarbeiterName: 'Erika Musterfrau', mitarbeiterId: 11, jahresUrlaub: 28,
    von: '2099-04-01', bis: '2099-04-05', bemerkung: null, status: 'OFFEN', typ: 'URLAUB', rueckzugBeantragt: false,
};

function zeige(admin: boolean, adresse = '/') {
    const mock = vi.fn(async (eingabe: RequestInfo | URL) => {
        const url = new URL(String(eingabe), 'http://localhost');
        switch (url.pathname) {
            case '/api/auth/me': return antwort({ id: 1, displayName: 'Max Mustermann', username: 'max', active: true, roles: [], admin, requiresInitialSetup: false });
            case '/api/mein-urlaub': return antwort({ mitarbeiterZugeordnet: true, jahr: 2026, verbleibend: 20, ausVorjahrOffen: 0, verfallen: 0, verfallsdatum: null });
            case '/api/mein-urlaub/antraege': return antwort({ eintraege: [], gesamt: 0, seite: 0, seitenGroesse: 25 });
            case '/api/urlaub/antraege/seite': return antwort({ eintraege: [{ ...FREMDER_ANTRAG, status: url.searchParams.get('status') }], gesamt: 1, seite: 0, seitenGroesse: 25 });
            case '/api/urlaub/antraege/rueckzuege': return antwort({ eintraege: [], gesamt: 0, seite: 0, seitenGroesse: 25 });
            case '/api/langzeitkrankmeldungen/urlaubs-hinweise': return antwort({ warnungen: [] });
            default: return antwort({}, 404);
        }
    });
    vi.stubGlobal('fetch', mock);
    return { mock, router: zeigeMitUmgebung(<Urlaubsantraege />, adresse) };
}

describe('Urlaubsantraege', () => {
    afterEach(() => vi.unstubAllGlobals());

    it('Mitarbeiter: nur eigene Anträge, kein Umschalter und keine Abfrage fremder Anträge', async () => {
        const { mock } = zeige(false);
        expect(await screen.findByRole('region', { name: 'Neuer Antrag' })).toBeInTheDocument();
        expect(screen.queryByRole('radiogroup', { name: 'Ansicht' })).not.toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /Genehmigen/ })).not.toBeInTheDocument();
        expect(aufrufe(mock, '/api/urlaub/antraege/seite')).toHaveLength(0);
    });

    it('Mitarbeiter: auch ein Link zu einem fremden Antrag zeigt nur die eigenen', async () => {
        const { mock } = zeige(false, '/?status=OFFEN&antragId=9');
        expect(await screen.findByRole('region', { name: 'Neuer Antrag' })).toBeInTheDocument();
        expect(aufrufe(mock, '/api/urlaub/antraege/seite')).toHaveLength(0);
    });

    it('Admin: beginnt mit „Genehmigen“ und wechselt zu den eigenen Anträgen', async () => {
        const { mock, router } = zeige(true);
        expect(await screen.findByText('Erika Musterfrau')).toBeInTheDocument();
        expect(screen.getByRole('radio', { name: 'Genehmigen' })).toBeChecked();
        expect(aufrufe(mock, '/api/mein-urlaub')).toHaveLength(0);
        await userEvent.click(screen.getByRole('radio', { name: 'Meine Anträge' }));
        expect(await screen.findByRole('region', { name: 'Neuer Antrag' })).toBeInTheDocument();
        expect(screen.queryByText('Erika Musterfrau')).not.toBeInTheDocument();
        expect(router.state.location.search).toBe('?ansicht=meine');
        await userEvent.click(screen.getByRole('radio', { name: 'Genehmigen' }));
        expect(await screen.findByText('Erika Musterfrau')).toBeInTheDocument();
        expect(router.state.location.search).toBe('');
    });

    it('Admin: ?ansicht=meine öffnet gleich die eigenen Anträge', async () => {
        zeige(true, '/?ansicht=meine');
        expect(await screen.findByRole('region', { name: 'Neuer Antrag' })).toBeInTheDocument();
        expect(screen.getByRole('radio', { name: 'Meine Anträge' })).toBeChecked();
    });

    it('Admin: ?ansicht=genehmigen (Rückzugsanfrage aus der Glocke) öffnet „Genehmigen“', async () => {
        const { router } = zeige(true, '/?ansicht=meine');
        await screen.findByRole('region', { name: 'Neuer Antrag' });
        await act(() => router.navigate('/?ansicht=genehmigen&antragId=9'));
        expect(await screen.findByText('Erika Musterfrau')).toBeInTheDocument();
        expect(screen.getByRole('radio', { name: 'Genehmigen' })).toBeChecked();
    });

    it('Admin: der Link aus der Glocke öffnet „Genehmigen“ mit dem passenden Stand', async () => {
        const { mock } = zeige(true, '/?status=STORNIERT&antragId=9');
        expect(await screen.findByText('Erika Musterfrau')).toBeInTheDocument();
        expect(screen.getByText('Storniert')).toBeInTheDocument();
        await waitFor(() => expect(aufrufe(mock, '/api/urlaub/antraege/seite').length).toBeGreaterThan(0));
    });
});
