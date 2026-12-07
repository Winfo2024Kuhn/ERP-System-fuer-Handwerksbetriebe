import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, useLocation, useNavigate } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { Kundeneditor } from './Kundeneditor';
import { ToastProvider } from '../components/ui/toast';
import { ConfirmProvider } from '../components/ui/confirm-dialog';
import { setzeTelefonBerechtigungZurueck } from '../features/telefon/useTelefonBerechtigung';
import { anruf, antwort, KUNDE_MAX, seitenAntwort, STATUS, stubbeFetch } from '../features/telefon/telefonTestdaten';

/** Link `/kunden?kundeId=7&anruf=90` öffnet die Akte im Reiter „Anrufe“. Nur Dummy-Daten. */

afterEach(() => {
    vi.unstubAllGlobals();
    setzeTelefonBerechtigungZurueck();
});

function Adresse() {
    const navigate = useNavigate();
    return (
        <>
            <span data-testid="adresse">{useLocation().search}</span>
            <button type="button" onClick={() => navigate('/kunden?kundeId=7&anruf=90')}>Link öffnen</button>
        </>
    );
}

const AKTE = {
    id: 7, kundennummer: 'K-1007', name: 'Max Mustermann', strasse: 'Musterweg 1', plz: '12345', ort: 'Musterstadt',
    kundenEmails: [], emailAnzahl: 0, projekte: [], anfragen: [], geschaeftsdokumente: [], notizen: [],
};

function stubbeAkte() {
    return stubbeFetch(
        (url) => (url.pathname === '/api/kunden/7' ? antwort(AKTE) : undefined),
        (url) => (url.pathname === '/api/telefon/berechtigung' ? antwort({ darfTelefonSehen: true }) : undefined),
        (url) => (url.pathname === '/api/telefon/anrufe/90'
            ? antwort(anruf({ id: 90, zeitpunkt: '2026-06-01T08:00:00', nummer: '0931 999', kontakt: KUNDE_MAX })) : undefined),
        (url) => (url.pathname === '/api/telefon/anrufe'
            ? seitenAntwort([anruf({ id: 2, zeitpunkt: '2026-09-29T11:55:00', kontakt: KUNDE_MAX })], 60) : undefined),
        (url) => (url.pathname === '/api/telefon/sprachnachrichten' ? seitenAntwort([]) : undefined),
        (url) => (url.pathname === '/api/telefon/status' ? antwort(STATUS) : undefined),
        (url) => (url.pathname === '/api/kunden' ? antwort({ kunden: [], gesamt: 0 }) : undefined),
        (url) => (url.pathname.startsWith('/api/emails/') ? antwort({ eintraege: [], gesamt: 0, seite: 0, seitenGroesse: 25 }) : undefined),
    );
}

describe('Kundeneditor – verlinkter Anruf', () => {
    it('wechselt in den Reiter „Anrufe“, wenn der Link bei schon offenem Kunden kommt', async () => {
        stubbeAkte();
        render(
            <ToastProvider><ConfirmProvider>
                <MemoryRouter initialEntries={['/kunden?kundeId=7']}>
                    <Kundeneditor />
                    <Adresse />
                </MemoryRouter>
            </ConfirmProvider></ToastProvider>,
        );
        await screen.findByRole('button', { name: /^Anrufe/ });
        expect(screen.queryByRole('list', { name: 'Anrufe und Nachrichten' })).toBeNull();

        fireEvent.click(screen.getByRole('button', { name: 'Link öffnen' }));
        const liste = await screen.findByRole('list', { name: 'Anrufe und Nachrichten' });
        await waitFor(() => expect(liste.querySelector(':scope > li')).toHaveAttribute('data-hervorgehoben'));
    });

    it('öffnet den Reiter „Anrufe“ mit dem Anruf oben und nimmt die Hervorhebung beim Reiterwechsel aus der Adresse', async () => {
        stubbeFetch(
            (url) => (url.pathname === '/api/kunden/7' ? antwort(AKTE) : undefined),
            (url) => (url.pathname === '/api/telefon/berechtigung' ? antwort({ darfTelefonSehen: true }) : undefined),
            (url) => (url.pathname === '/api/telefon/anrufe/90'
                ? antwort(anruf({ id: 90, zeitpunkt: '2026-06-01T08:00:00', nummer: '0931 999', kontakt: KUNDE_MAX })) : undefined),
            (url) => (url.pathname === '/api/telefon/anrufe'
                ? seitenAntwort([anruf({ id: 2, zeitpunkt: '2026-09-29T11:55:00', kontakt: KUNDE_MAX })], 60) : undefined),
            (url) => (url.pathname === '/api/telefon/sprachnachrichten' ? seitenAntwort([]) : undefined),
            (url) => (url.pathname === '/api/telefon/status' ? antwort(STATUS) : undefined),
            (url) => (url.pathname === '/api/kunden' ? antwort({ kunden: [], gesamt: 0 }) : undefined),
        );
        render(
            <ToastProvider><ConfirmProvider>
                <MemoryRouter initialEntries={['/kunden?kundeId=7&anruf=90']}>
                    <Kundeneditor />
                    <Adresse />
                </MemoryRouter>
            </ConfirmProvider></ToastProvider>,
        );

        const liste = await screen.findByRole('list', { name: 'Anrufe und Nachrichten' });
        await waitFor(() => expect(liste.querySelector(':scope > li')).toHaveAttribute('data-hervorgehoben'));
        expect(liste.querySelector(':scope > li')).toHaveTextContent('0931 999');

        fireEvent.click(screen.getByRole('button', { name: /^Projekte/ }));
        await waitFor(() => expect(screen.getByTestId('adresse')).not.toHaveTextContent('anruf='));
        expect(screen.getByTestId('adresse')).toHaveTextContent('kundeId=7');
    });
});
