import { cleanup, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';

/** Die echte Routentabelle aus App.tsx: Diese Seiten der Zeiterfassung öffnet nur ein Admin. Dummy-Daten (DSGVO). */
vi.mock('./components/layout/MainLayout', async () => {
    const { Outlet } = await import('react-router-dom');
    return { MainLayout: () => <Outlet /> };
});
vi.mock('./pages/Langzeitkrankmeldungen', () => ({ default: () => <p>Seite Lange Krankheit</p> }));
vi.mock('./pages/Monatsabschluss', () => ({ default: () => <p>Seite Monatsabschluss</p> }));
vi.mock('./pages/ReportCentre', () => ({ default: () => <p>Seite Report Centre</p> }));
vi.mock('./pages/ZeiterfassungZeitkonten', () => ({ default: () => <p>Seite Zeitkonten</p> }));
vi.mock('./pages/ZeiterfassungFeiertage', () => ({ default: () => <p>Seite Feiertage</p> }));
vi.mock('./pages/ProjektEditor', () => ({ default: () => <p>Projektliste</p> }));

const SEITEN = [
    ['/langzeitkrankmeldungen', 'Seite Lange Krankheit'],
    ['/monatsabschluss', 'Seite Monatsabschluss'],
    ['/report-centre', 'Seite Report Centre'],
    ['/zeitkonten', 'Seite Zeitkonten'],
    ['/feiertage', 'Seite Feiertage'],
];

async function oeffne(pfad: string, admin: boolean) {
    vi.resetModules();
    vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify({
        id: 1, displayName: 'Max Mustermann', username: 'max', active: true, roles: admin ? ['ADMIN'] : ['USER'], admin, requiresInitialSetup: false,
    }), { status: 200, headers: { 'Content-Type': 'application/json' } })));
    window.history.replaceState(null, '', pfad);
    const { default: App } = await import('./App');
    render(<App />);
}

describe('Seiten der Zeiterfassung nur für Admins', () => {
    afterEach(() => { cleanup(); vi.unstubAllGlobals(); window.history.replaceState(null, '', '/'); });

    it.each(SEITEN)('%s: Admins sehen die Seite', async (pfad, inhalt) => {
        await oeffne(pfad, true);
        expect(await screen.findByText(inhalt)).toBeInTheDocument();
    });

    it.each(SEITEN)('%s: alle anderen landen bei den Projekten', async (pfad, inhalt) => {
        await oeffne(pfad, false);
        expect(await screen.findByText('Projektliste')).toBeInTheDocument();
        await waitFor(() => expect(window.location.pathname).toBe('/projekte'));
        expect(screen.queryByText(inhalt)).toBeNull();
    });
});
