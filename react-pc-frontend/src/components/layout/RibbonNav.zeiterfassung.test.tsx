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

/** Dummy-Daten (DSGVO): Max Mustermann aus der Werkstatt bzw. dem Büro. */
function stubbe(darf: boolean, admin = false) {
    return stubbeFetch(
        (url) => (url.pathname === '/api/auth/me'
            ? antwort({ id: 1, displayName: 'Max Mustermann', username: 'max', active: true, roles: admin ? ['ADMIN'] : [], admin, requiresInitialSetup: false })
            : undefined),
        (url) => (url.pathname === '/api/zeitverwaltung/sichtbarkeit' ? antwort({ darfZeiterfassungSehen: darf }) : undefined),
        (url) => (url.pathname === '/api/telefon/berechtigung' ? antwort({ darfTelefonSehen: false }) : undefined),
        (url) => (url.pathname === '/api/notifications/summary' ? antwort({ totalCount: 0, categories: [], recentItems: [] }) : undefined),
    );
}

function zeige(inhalt: React.ReactNode, pfad = '/projekte') {
    return render(
        <MemoryRouter initialEntries={[pfad]}>
            <ToastProvider><AuthProvider>{inhalt}</AuthProvider></ToastProvider>
        </MemoryRouter>,
    );
}

async function oeffneMehr() {
    const mehr = await screen.findByRole('button', { name: /Mehr/ });
    // Die Navigation schließt beim Start einmal alle Blätter (setTimeout 0) – das abwarten.
    await new Promise((r) => setTimeout(r, 10));
    fireEvent.click(mehr);
    const blatt = await screen.findByRole('heading', { name: 'Weitere Bereiche' });
    return blatt.closest('div.fixed') as HTMLElement;
}

describe('Menü – Bereich „Zeiterfassung“', () => {
    beforeEach(() => { setzeTelefonBerechtigungZurueck(); setzeZeiterfassungSichtbarkeitZurueck(); });
    afterEach(() => vi.unstubAllGlobals());

    it('Menüleiste: zeigt mit Recht den Reiter „Zeiterfassung“ samt Seiten', async () => {
        stubbe(true);
        zeige(<RibbonNavigation />);
        fireEvent.click(await screen.findByRole('button', { name: 'Zeiterfassung' }));
        expect(await screen.findByRole('link', { name: /Auswertung/ })).toHaveAttribute('href', '/auswertung');
        expect(screen.getByRole('link', { name: /Kalender/ })).toHaveAttribute('href', '/zeitbuchungen');
        expect(screen.getByRole('link', { name: /Urlaubsanträge/ })).toHaveAttribute('href', '/urlaubsantraege');
    });

    it('Menüleiste: Monatsabschluss, Report Centre, Zeitkonten, Feiertage und Lange Krankheit sehen nur Admins', async () => {
        const nurAdmin = [
            [/Monatsabschluss/, '/monatsabschluss'], [/Report Centre/, '/report-centre'], [/Zeitkonten/, '/zeitkonten'],
            [/Feiertage/, '/feiertage'], [/Lange Krankheit/, '/langzeitkrankmeldungen'],
        ] as const;
        stubbe(true, true);
        const { unmount } = zeige(<RibbonNavigation />);
        fireEvent.click(await screen.findByRole('button', { name: 'Zeiterfassung' }));
        expect(await screen.findByRole('link', { name: /Lange Krankheit/ })).toBeInTheDocument();
        for (const [name, href] of nurAdmin) expect(screen.getByRole('link', { name })).toHaveAttribute('href', href);
        expect(screen.getByText('Einstellungen')).toBeInTheDocument();
        unmount();

        setzeZeiterfassungSichtbarkeitZurueck();
        stubbe(true, false);
        zeige(<RibbonNavigation />);
        fireEvent.click(await screen.findByRole('button', { name: 'Zeiterfassung' }));
        expect(await screen.findByRole('link', { name: /Auswertung/ })).toBeInTheDocument();
        for (const [name] of nurAdmin) expect(screen.queryByRole('link', { name })).toBeNull();
        // Die leere Untergruppe verschwindet mit.
        expect(screen.queryByText('Einstellungen')).toBeNull();
    });

    it('Menüleiste: ohne Recht steht im Reiter nur „Urlaubsanträge“', async () => {
        const fetchMock = stubbe(false);
        zeige(<RibbonNavigation />);
        await waitFor(() => expect(aufrufe(fetchMock, '/api/zeitverwaltung/sichtbarkeit')).toHaveLength(1));
        expect(await screen.findByRole('button', { name: 'Kommunikation' })).toBeInTheDocument();
        expect(screen.getByRole('button', { name: /Vorlagen & Stammdaten/ })).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Zeiterfassung' }));
        expect(await screen.findByRole('link', { name: /Urlaubsanträge/ })).toHaveAttribute('href', '/urlaubsantraege');
        for (const name of [/Monatsabschluss/, /Zeitkonten/, /Lange Krankheit/, /Auswertung/]) expect(screen.queryByRole('link', { name })).toBeNull();
        expect(screen.getAllByText('Abwesenheiten')).toHaveLength(1);
        expect(screen.queryByText('Berichte')).toBeNull();
    });

    it('Menüleiste: zeigt die gesperrten Seiten nicht, solange das Recht noch geprüft wird', async () => {
        stubbeFetch(
            (url) => (url.pathname === '/api/zeitverwaltung/sichtbarkeit' ? new Promise<Response>(() => undefined) as unknown as Response : undefined),
            (url) => (url.pathname === '/api/notifications/summary' ? antwort({ totalCount: 0, categories: [], recentItems: [] }) : undefined),
        );
        zeige(<RibbonNavigation />);
        fireEvent.click(await screen.findByRole('button', { name: 'Zeiterfassung' }));
        expect(await screen.findByRole('link', { name: /Urlaubsanträge/ })).toBeInTheDocument();
        expect(screen.queryByRole('link', { name: /Auswertung/ })).toBeNull();
    });

    it.each([[true], [false]])('Handy-Navigation: zeigt mit Recht den Reiter „Zeit“, die Feiertage unter „Mehr“ nur für Admins (Admin: %s)', async (admin) => {
        stubbe(true, admin);
        zeige(<MobileBottomNav />);
        expect(await screen.findByRole('link', { name: /Zeit/ })).toHaveAttribute('href', '/zeitbuchungen');
        expect(screen.queryByRole('link', { name: 'Urlaub' })).toBeNull();
        const bereich = await oeffneMehr();
        if (admin) expect(within(bereich).getByRole('link', { name: /Feiertage/ })).toBeInTheDocument();
        else {
            expect(within(bereich).queryByRole('link', { name: /Feiertage/ })).toBeNull();
            expect(within(bereich).queryByText('Einstellungen')).toBeNull();
        }
    });

    it.each([[true], [false]])('Handy-Navigation: „Zeitkonten“ und „Lange Krankheit“ unter „Zeit“ nur für Admins (Admin: %s)', async (admin) => {
        stubbe(true, admin);
        zeige(<MobileBottomNav />, '/zeitbuchungen');
        const zeit = await screen.findByRole('link', { name: /Zeit/ });
        // Die Navigation schließt beim Start einmal alle Menüs (setTimeout 0) – das abwarten.
        await new Promise((r) => setTimeout(r, 10));
        fireEvent.click(zeit);
        expect(await screen.findByRole('link', { name: 'Auswertung' })).toBeInTheDocument();
        for (const [name, href] of [['Zeitkonten', '/zeitkonten'], ['Lange Krankheit', '/langzeitkrankmeldungen']]) {
            const eintrag = screen.queryByRole('link', { name });
            if (admin) expect(eintrag).toHaveAttribute('href', href);
            else expect(eintrag).toBeNull();
        }
    });

    it('Handy-Navigation: ohne Recht „Urlaub“ statt „Zeit“, keine Feiertage', async () => {
        const fetchMock = stubbe(false);
        zeige(<MobileBottomNav />);
        await waitFor(() => expect(aufrufe(fetchMock, '/api/zeitverwaltung/sichtbarkeit')).toHaveLength(1));
        expect(await screen.findByRole('link', { name: /Projekte/ })).toBeInTheDocument();
        expect(await screen.findByRole('link', { name: 'Urlaub' })).toHaveAttribute('href', '/urlaubsantraege');
        expect(screen.queryByRole('link', { name: /Zeit/ })).toBeNull();
        const bereich = await oeffneMehr();
        expect(within(bereich).queryByRole('link', { name: /Feiertage/ })).toBeNull();
        expect(within(bereich).getByRole('link', { name: /Leistungen/ })).toBeInTheDocument();
    });
});
