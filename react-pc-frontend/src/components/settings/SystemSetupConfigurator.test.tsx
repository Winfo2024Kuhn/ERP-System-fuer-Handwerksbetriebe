import { describe, expect, it, vi, afterEach } from 'vitest';
import { render, screen, waitFor, fireEvent } from '@testing-library/react';
import { SystemSetupConfigurator } from './SystemSetupConfigurator';
import { ToastProvider } from '../ui/toast';
import { ConfirmProvider } from '../ui/confirm-dialog';
import { kiEinstellungen } from '../../features/ki/kiTestdaten';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { useOptionalAuth } from '../../auth/AuthContext';
import { testRegel, testVorschau } from './sections/nummern/nummernTestdaten';

vi.mock('../../auth/AuthContext', async (original) => ({
    ...await original<typeof import('../../auth/AuthContext')>(),
    useOptionalAuth: vi.fn(() => null),
}));

interface StubOptions {
    /** Zugangsdaten des Haupt-Postfachs für die Häkchen-Prüfung (Dummy-Daten, DSGVO). */
    smtp?: { host: string; port: number; username: string; passwordSet: boolean };
}

// Die Bereiche laden beim Öffnen ihres Reiters mehrere Settings-Endpunkte.
// Wir stubben fetch URL-abhängig, damit jeder Bereich definierte Daten hat.
function stubFetch(options: StubOptions = {}) {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input);
        const json = (body: unknown) =>
            new Response(JSON.stringify(body), { status: 200, headers: { 'Content-Type': 'application/json' } });
        if (url.includes('/api/settings/smtp'))
            return json(options.smtp ?? { host: '', port: 465, username: '', passwordSet: false });
        if (url.includes('/api/settings/ki')) return json(kiEinstellungen());
        if (url.includes('/api/settings/anfrage-funnel-spamfilter')) return json({ aktiv: true });
        if (url.includes('/api/postfaecher')) return json([{
            id: 3, emailAdresse: 'info@musterbetrieb.example', anzeigename: 'Musterbetrieb', aktiv: true,
            sortierung: 0, hauptpostfach: true, fuerGeschaeftsdokumente: false, benutzername: 'info@musterbetrieb.example',
            passwortGesetzt: true, smtpHost: 'mail.your-server.de', smtpPort: 465, imapHost: 'mail.your-server.de',
            imapPort: 993, abrufAktiv: true, letzterAbrufAm: null, letzterAbrufFehler: null, zugewieseneBenutzer: [],
        }]);
        if (url.includes('/api/settings/datei-ordner/test'))
            return json({ success: true, message: 'Ordner gefunden und beschreibbar: C:\\Zeichnungen' });
        if (url.includes('/api/settings/datei-ordner'))
            return json({ pfad: 'C:\\Zeichnungen', networkUrl: '', konfiguriert: false, windowsServer: true });
        if (url.includes('/api/settings/nummern/protokoll')) return json({ eintraege: [], page: 0, size: 10, gesamt: 0 });
        if (url.includes('/api/firma/skonto')) return json({ modus: 'AUS', prozent: null, tage: null });
        if (url.includes('/vorschau')) return json(testVorschau());
        if (url.includes('/api/settings/nummern'))
            return json({ regeln: [testRegel('AUFTRAG'), testRegel('DOKUMENT'), testRegel('ANFRAGE')] });
        return json({});
    });
    vi.stubGlobal('fetch', fetchMock);
    return fetchMock;
}

function renderConfigurator() {
    return render(
        <ToastProvider>
            <ConfirmProvider>
                <SystemSetupConfigurator />
            </ConfirmProvider>
        </ToastProvider>
    );
}

/**
 * Der offene Reiter steht in der Adresszeile. Ohne Zurücksetzen würde ein
 * Test, der auf „Dateien" wechselt, den nächsten Test dort starten lassen.
 */
function resetHash() {
    window.history.replaceState(null, '', '/');
}

/** Wechselt auf einen Reiter und wartet, bis dessen Inhalt geladen ist. */
async function oeffneReiter(name: RegExp) {
    fireEvent.click(await screen.findByRole('tab', { name }));
}

describe('SystemSetupConfigurator – Reiter', () => {
    afterEach(() => {
        vi.unstubAllGlobals();
        resetHash();
    });

    it('startet im E-Mail-Reiter und zeigt nur dessen Inhalt', async () => {
        stubFetch();
        renderConfigurator();

        expect(await screen.findByText('info@musterbetrieb.example')).toBeInTheDocument();
        expect(screen.getByRole('heading', { name: 'Postfächer' })).toBeInTheDocument();
        // Nur ein Thema: kein Verzeichnis, volle Breite.
        expect(screen.queryByRole('navigation')).not.toBeInTheDocument();
        // Der Datei-Ordner gehört in einen anderen Reiter und darf hier nicht auftauchen.
        expect(screen.queryByText(/Wo sollen Zeichnungen und Dateien liegen/i)).not.toBeInTheDocument();
    });

    it('wechselt den Reiter, wenn ein Link nur die Adresse ändert (#berechtigungen)', async () => {
        stubFetch();
        renderConfigurator();
        expect(await screen.findByText('info@musterbetrieb.example')).toBeInTheDocument();

        window.history.pushState(null, '', '/#unbekannt');
        window.dispatchEvent(new HashChangeEvent('hashchange'));
        expect(screen.getByRole('tab', { name: /E-Mail/ })).toHaveAttribute('aria-selected', 'true');

        window.history.pushState(null, '', '/#berechtigungen');
        window.dispatchEvent(new HashChangeEvent('hashchange'));
        await waitFor(() => expect(screen.getByRole('tab', { name: /Abteilungen & Rechte/ })).toHaveAttribute('aria-selected', 'true'));
        // Ohne Thema in der Adresse öffnet das erste, mit Thema genau dieses.
        expect(await screen.findByRole('heading', { name: 'Abteilungen' })).toBeInTheDocument();
        window.history.pushState(null, '', '/#berechtigungen/postfaecher');
        window.dispatchEvent(new HashChangeEvent('hashchange'));
        expect(await screen.findByRole('heading', { name: 'Wer sieht welches E-Mail-Postfach?' })).toBeInTheDocument();
        expect(screen.queryByRole('heading', { name: 'Abteilungen' })).not.toBeInTheDocument();
    });

    it('öffnet ein Thema direkt über die Adresse, Unbekanntes führt zum ersten Thema', async () => {
        stubFetch();
        window.history.replaceState(null, '', '/#dateien/oeffnen');
        const { unmount } = renderConfigurator();
        expect(await screen.findByRole('heading', { name: 'Dateien direkt am PC öffnen' })).toBeInTheDocument();
        expect(screen.getByRole('link', { name: /^Dateien am PC öffnen/ })).toHaveAttribute('aria-current', 'true');
        unmount();

        window.history.replaceState(null, '', '/#dateien/gibt-es-nicht');
        renderConfigurator();
        expect(await screen.findByRole('heading', { name: 'Wo sollen Zeichnungen und Dateien liegen?' })).toBeInTheDocument();
        fireEvent.click(screen.getByRole('link', { name: /^Dateien am PC öffnen/ }));
        expect(await screen.findByRole('heading', { name: 'Dateien direkt am PC öffnen' })).toBeInTheDocument();
        expect(window.location.hash).toBe('#dateien/oeffnen');
        // Klick auf den offenen Reiter ändert nichts.
        fireEvent.click(screen.getByRole('tab', { name: /Dateien/ }));
        expect(window.location.hash).toBe('#dateien/oeffnen');
    });

    it('merkt sich den offenen Reiter in der Adresszeile', async () => {
        stubFetch();
        renderConfigurator();

        await oeffneReiter(/KI-Funktionen/i);

        expect(await screen.findByRole('radiogroup', { name: 'KI-Anbieter wählen' })).toBeInTheDocument();
        expect(window.location.hash).toBe('#ki');
        fireEvent.click(screen.getByRole('link', { name: /^Webseiten-Anfragen/ }));
        expect(await screen.findByRole('heading', { name: 'Anfragen von der Webseite' })).toBeInTheDocument();
        expect(window.location.hash).toBe('#ki/webseite');
    });
});

describe('SystemSetupConfigurator – E-Mail', () => {
    afterEach(() => {
        vi.unstubAllGlobals();
        resetHash();
    });

    it('nutzt für die Postfächer nur noch /api/postfaecher, nicht die alten Einzel-Endpunkte', async () => {
        const fetchMock = stubFetch();
        renderConfigurator();
        await screen.findByText('info@musterbetrieb.example');
        const urls = fetchMock.mock.calls.map(([url]) => String(url));
        expect(urls).toContain('/api/postfaecher');
        expect(urls.some(url => /mail-from|dokument-mail|settings\/imap|email-account/.test(url))).toBe(false);
    });
});

describe('SystemSetupConfigurator – Gemeinsamer Datei-Ordner', () => {
    afterEach(() => {
        vi.unstubAllGlobals();
        resetHash();
    });

    it('zeigt den Bereich mit vorbelegtem Pfad', async () => {
        stubFetch();
        renderConfigurator();
        await oeffneReiter(/Dateien/i);

        expect(await screen.findByText(/Wo sollen Zeichnungen und Dateien liegen/i)).toBeInTheDocument();
        await waitFor(() =>
            expect(screen.getByPlaceholderText('C:\\Zeichnungen')).toHaveValue('C:\\Zeichnungen'));
    });

    it('Prüfen ruft den Test-Endpunkt auf und zeigt das Ergebnis', async () => {
        const fetchMock = stubFetch();
        renderConfigurator();
        await oeffneReiter(/Dateien/i);

        const pruefenButton = await screen.findByRole('button', { name: /Ordner prüfen/i });
        await waitFor(() => expect(pruefenButton).not.toBeDisabled());
        fireEvent.click(pruefenButton);
        await waitFor(() =>
            expect(fetchMock).toHaveBeenCalledWith(
                '/api/settings/datei-ordner/test',
                expect.objectContaining({ method: 'POST' })
            ));
        expect(await screen.findByText(/gefunden und beschreibbar/i)).toBeInTheDocument();
    });
});

describe('SystemSetupConfigurator – Telefon', () => {
    afterEach(() => {
        vi.unstubAllGlobals();
        resetHash();
    });

    it('hat einen eigenen Reiter "Telefon" für die FRITZ!Box', async () => {
        stubFetch();
        renderConfigurator();
        await oeffneReiter(/Telefon/);
        expect(await screen.findByText('Telefon (FRITZ!Box)')).toBeInTheDocument();
        expect(window.location.hash).toBe('#telefon');
    });
});

describe('SystemSetupConfigurator – Nummern & Belege', () => {
    afterEach(() => {
        vi.unstubAllGlobals();
        vi.mocked(useOptionalAuth).mockReturnValue(null);
        resetHash();
    });

    it('zeigt den Reiter nur Administratoren', () => {
        stubFetch();
        renderConfigurator();
        expect(screen.queryByRole('tab', { name: 'Nummern & Belege' })).not.toBeInTheDocument();
    });

    it('fragt beim Reiterwechsel nach, wenn Änderungen nicht gespeichert sind', async () => {
        vi.mocked(useOptionalAuth).mockReturnValue({ isAdmin: true } as ReturnType<typeof useOptionalAuth>);
        stubFetch();
        const router = createMemoryRouter([{ path: '/', element: <SystemSetupConfigurator /> }]);
        render(<ToastProvider><ConfirmProvider><RouterProvider router={router} /></ConfirmProvider></ToastProvider>);
        await oeffneReiter(/Nummern & Belege/);
        expect(window.location.hash).toBe('#nummern');
        fireEvent.click(await screen.findByRole('button', { name: 'Als eigenes Muster anpassen' }));

        await oeffneReiter(/Telefon/);
        expect(await screen.findByRole('dialog', { name: 'Änderungen verwerfen?' })).toBeInTheDocument();
        expect(screen.getByRole('tab', { name: /Nummern & Belege/ })).toHaveAttribute('aria-selected', 'true');
        fireEvent.click(screen.getByRole('button', { name: 'Verwerfen' }));
        expect(await screen.findByText('Telefon (FRITZ!Box)')).toBeInTheDocument();
    });

    it('fragt beim Themenwechsel genau einmal; „Abbrechen“ behält Thema und Eingabe', async () => {
        vi.mocked(useOptionalAuth).mockReturnValue({ isAdmin: true } as ReturnType<typeof useOptionalAuth>);
        stubFetch();
        window.history.replaceState(null, '', '/#nummern/auftraege');
        const router = createMemoryRouter([{ path: '/', element: <SystemSetupConfigurator /> }]);
        render(<ToastProvider><ConfirmProvider><RouterProvider router={router} /></ConfirmProvider></ToastProvider>);
        fireEvent.click(await screen.findByRole('button', { name: 'Als eigenes Muster anpassen' }));

        fireEvent.click(screen.getByRole('link', { name: /^Dokumente/ }));
        expect(await screen.findAllByRole('dialog', { name: 'Änderungen verwerfen?' })).toHaveLength(1);
        fireEvent.click(screen.getByRole('button', { name: 'Abbrechen' }));
        await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Änderungen verwerfen?' })).not.toBeInTheDocument());
        expect(window.location.hash).toBe('#nummern/auftraege');
        expect(screen.getByText('Ungespeicherte Änderungen')).toBeInTheDocument();

        fireEvent.click(screen.getByRole('link', { name: /^Dokumente/ }));
        fireEvent.click(await screen.findByRole('button', { name: 'Verwerfen' }));
        expect(await screen.findByRole('heading', { name: 'Nummern für Dokumente' })).toBeInTheDocument();
        expect(window.location.hash).toBe('#nummern/dokumente');
        expect(screen.queryByRole('dialog', { name: 'Änderungen verwerfen?' })).not.toBeInTheDocument();
    });
});
