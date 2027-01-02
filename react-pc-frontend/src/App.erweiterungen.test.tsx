import { cleanup, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';

/** Die echte Routentabelle aus App.tsx mit einer erfundenen Erweiterung. */
vi.mock('./erweiterungen/gefunden', async () => {
    const { lazy } = await import('react');
    const { useParams } = await import('react-router-dom');
    const { beispielErweiterung } = await import('./test/beispielErweiterung');
    const Auftrag = () => <p>Auftrag {useParams().id}</p>;
    const Planung = lazy(async () => ({ default: () => <p>Seite Planung</p> }));
    return {
        ERWEITERUNGEN: [beispielErweiterung({ seiten: [
            { pfad: '/erweiterungen/beispiel/planung', seite: Planung },
            { pfad: '/erweiterungen/beispiel/auftrag/:id', seite: Auftrag },
            { pfad: '/erweiterungen/beispiel/zahlen', seite: () => <p>Seite Zahlen</p>, nurAdmin: true },
            { pfad: '/erweiterungen/beispiel/kaputt', seite: () => { throw new Error('kaputte Seite'); } },
        ] })],
    };
});
vi.mock('./components/layout/MainLayout', async () => {
    const { Outlet } = await import('react-router-dom');
    return { MainLayout: () => <><nav>Menü</nav><Outlet /></> };
});
vi.mock('./pages/ProjektEditor', () => ({ default: () => <p>Projektliste</p> }));

async function oeffne(pfad: string, admin = false) {
    vi.resetModules();
    vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify({
        id: 1, displayName: 'Max Mustermann', username: 'max', active: true, roles: admin ? ['ADMIN'] : ['USER'], admin, requiresInitialSetup: false,
    }), { status: 200, headers: { 'Content-Type': 'application/json' } })));
    window.history.replaceState(null, '', pfad);
    const { default: App } = await import('./App');
    render(<App />);
}

describe('Seiten von Erweiterungen', () => {
    afterEach(() => { cleanup(); vi.unstubAllGlobals(); vi.restoreAllMocks(); window.history.replaceState(null, '', '/'); });

    it('erscheinen im Rahmen mit Menü, auch nachgeladen und mit Parameter', async () => {
        await oeffne('/erweiterungen/beispiel/planung');
        expect(await screen.findByText('Seite Planung')).toBeInTheDocument();
        expect(screen.getByText('Menü')).toBeInTheDocument();
        cleanup();
        await oeffne('/erweiterungen/beispiel/auftrag/7');
        expect(await screen.findByText('Auftrag 7')).toBeInTheDocument();
    });

    it('mit nurAdmin sehen nur Admins', async () => {
        await oeffne('/erweiterungen/beispiel/zahlen', true);
        expect(await screen.findByText('Seite Zahlen')).toBeInTheDocument();
        cleanup();
        await oeffne('/erweiterungen/beispiel/zahlen');
        expect(await screen.findByText('Projektliste')).toBeInTheDocument();
        expect(screen.queryByText('Seite Zahlen')).toBeNull();
    });

    // Der Bereichsschutz vergleicht genau: Eine andere Schreibweise darf nicht an ihm vorbeiführen.
    it.each(['/erweiterungen/beispiel/gibtesnicht', '/erweiterungen/Beispiel/Planung'])('%s führt zu den Projekten', async (pfad) => {
        await oeffne(pfad);
        expect(await screen.findByText('Projektliste')).toBeInTheDocument();
        await waitFor(() => expect(window.location.pathname).toBe('/projekte'));
    });

    it('reißen mit einem Fehler nicht die ganze App mit', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => undefined);
        await oeffne('/erweiterungen/beispiel/kaputt');
        await waitFor(() => expect(console.error).toHaveBeenCalled());
        expect(screen.getByText('Menü')).toBeInTheDocument();
    });
});
