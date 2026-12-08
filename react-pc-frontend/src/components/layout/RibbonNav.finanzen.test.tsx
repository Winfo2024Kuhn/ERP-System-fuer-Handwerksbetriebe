import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider } from '../../auth/AuthContext';
import { ToastProvider } from '../ui/toast';
import { RibbonNavigation } from './RibbonNav';
import { MobileBottomNav } from './MobileBottomNav';
import { antwort, aufrufe, stubbeFetch } from '../../features/telefon/telefonTestdaten';
import { setzeTelefonBerechtigungZurueck } from '../../features/telefon/useTelefonBerechtigung';
import { setzeZeiterfassungSichtbarkeitZurueck } from '../../features/zeiterfassung/useZeiterfassungSichtbarkeit';
import { setzeFinanzenSichtbarkeitZurueck } from '../../features/finanzen/useFinanzenSichtbarkeit';

/** Dummy-Daten (DSGVO): Max Mustermann aus der Werkstatt. */
function stubbe(darf: boolean) {
    return stubbeFetch(
        (url) => (url.pathname === '/api/auth/me'
            ? antwort({ id: 1, displayName: 'Max Mustermann', username: 'max', active: true, roles: [], admin: false, requiresInitialSetup: false })
            : undefined),
        (url) => (url.pathname === '/api/finanzen/sichtbarkeit' ? antwort({ darfFinanzenSehen: darf }) : undefined),
        (url) => (url.pathname === '/api/zeitverwaltung/sichtbarkeit' ? antwort({ darfZeiterfassungSehen: true }) : undefined),
        (url) => (url.pathname === '/api/telefon/berechtigung' ? antwort({ darfTelefonSehen: false }) : undefined),
        (url) => (url.pathname === '/api/notifications/summary' ? antwort({ totalCount: 0, categories: [], recentItems: [] }) : undefined),
    );
}

function zeige(inhalt: React.ReactNode) {
    return render(
        <MemoryRouter initialEntries={['/projekte']}>
            <ToastProvider><AuthProvider>{inhalt}</AuthProvider></ToastProvider>
        </MemoryRouter>,
    );
}

async function oeffneMehr() {
    const mehr = await screen.findByRole('button', { name: /Mehr/ });
    await new Promise((r) => setTimeout(r, 10));
    fireEvent.click(mehr);
    const blatt = await screen.findByRole('heading', { name: 'Weitere Bereiche' });
    return blatt.closest('div.fixed') as HTMLElement;
}

describe('Menü – Bereich „Finanzen & Controlling“', () => {
    beforeEach(() => {
        setzeTelefonBerechtigungZurueck();
        setzeZeiterfassungSichtbarkeitZurueck();
        setzeFinanzenSichtbarkeitZurueck();
    });
    afterEach(() => vi.unstubAllGlobals());

    it('Menüleiste: zeigt mit Recht den Reiter samt Erfolgsanalyse', async () => {
        stubbe(true);
        zeige(<RibbonNavigation />);
        fireEvent.click(await screen.findByRole('button', { name: 'Finanzen & Controlling' }));
        expect(await screen.findByRole('link', { name: /Erfolgsanalyse/ })).toHaveAttribute('href', '/analyse');
    });

    it('Menüleiste: blendet den Reiter ohne Recht aus, die übrigen bleiben', async () => {
        const fetchMock = stubbe(false);
        zeige(<RibbonNavigation />);
        await waitFor(() => expect(aufrufe(fetchMock, '/api/finanzen/sichtbarkeit')).toHaveLength(1));
        expect(await screen.findByRole('button', { name: 'Kommunikation' })).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Finanzen & Controlling' })).toBeNull();
    });

    it('Handy-Navigation: zeigt die Finanzen-Seiten unter „Mehr“ nur mit Recht', async () => {
        stubbe(true);
        const { unmount } = zeige(<MobileBottomNav />);
        expect(within(await oeffneMehr()).getByRole('link', { name: /Erfolgsanalyse/ })).toBeInTheDocument();
        unmount();

        setzeFinanzenSichtbarkeitZurueck();
        const fetchMock = stubbe(false);
        zeige(<MobileBottomNav />);
        await waitFor(() => expect(aufrufe(fetchMock, '/api/finanzen/sichtbarkeit')).toHaveLength(1));
        const bereich = await oeffneMehr();
        expect(within(bereich).queryByRole('link', { name: /Erfolgsanalyse/ })).toBeNull();
        expect(within(bereich).queryByRole('link', { name: /Offene Posten/ })).toBeNull();
        expect(within(bereich).getByRole('link', { name: /Leistungen/ })).toBeInTheDocument();
    });
});
