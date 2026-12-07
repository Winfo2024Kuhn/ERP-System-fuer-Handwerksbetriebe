import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../../components/ui/confirm-dialog';
import { ToastProvider } from '../../components/ui/toast';
import { KontaktAnrufeTab } from './KontaktAnrufeTab';
import { anruf, antwort, aufrufe, KUNDE_MAX, nachricht, seitenAntwort, STATUS, stubbeFetch } from './telefonTestdaten';
import { WeitereRufnummern } from './WeitereRufnummern';

function zeige(element: React.ReactElement) {
    return render(
        <MemoryRouter>
            <ConfirmProvider><ToastProvider>{element}</ToastProvider></ConfirmProvider>
        </MemoryRouter>,
    );
}

describe('KontaktAnrufeTab', () => {
    beforeEach(() => {
        Object.defineProperty(HTMLMediaElement.prototype, 'play', { configurable: true, value: vi.fn().mockResolvedValue(undefined) });
        Object.defineProperty(HTMLMediaElement.prototype, 'pause', { configurable: true, value: vi.fn() });
    });
    afterEach(() => vi.unstubAllGlobals());

    it('listet Anrufe und Nachrichten eines Kunden chronologisch und spielt Nachrichten ab', async () => {
        const fetchMock = stubbeFetch(
            (url) => (url.pathname === '/api/telefon/anrufe'
                ? seitenAntwort([
                    anruf({ id: 2, zeitpunkt: '2026-09-29T11:55:00', art: 'ANRUFBEANTWORTER', anrufbeantworter: 1, sprachnachrichtId: 11, kontakt: KUNDE_MAX }),
                    anruf({ id: 1, zeitpunkt: '2026-09-28T09:00:00', kontakt: KUNDE_MAX }),
                ])
                : undefined),
            (url) => (url.pathname === '/api/telefon/sprachnachrichten'
                ? seitenAntwort([nachricht({ id: 12, zeitpunkt: '2026-09-29T15:00:00', neu: false }), nachricht({ id: 11, anrufbeantworter: 1 })])
                : undefined),
            (url) => (url.pathname === '/api/telefon/status' ? antwort(STATUS) : undefined),
            (url, init) => (url.pathname === '/api/telefon/sprachnachrichten/11' && init?.method === 'PATCH'
                ? antwort(nachricht({ id: 11, anrufbeantworter: 1, neu: false, abgehoertAm: '2026-09-29T12:04:00', abgehoertVon: 'Max Mustermann' }))
                : undefined),
        );
        zeige(<KontaktAnrufeTab typ="KUNDE" kontaktId={7} />);
        const liste = await screen.findByRole('list', { name: 'Anrufe und Nachrichten' });
        expect(new URL(String(aufrufe(fetchMock, '/api/telefon/anrufe')[0][0]), 'http://localhost').searchParams.get('kundeId')).toBe('7');

        // Neueste zuerst: Einzelnachricht (15:00), dann Anruf mit Nachricht (11:55), dann Anruf vom Vortag.
        const eintraege = liste.querySelectorAll(':scope > li');
        expect(eintraege).toHaveLength(3);
        expect(eintraege[0].id).toBe('nachricht-12');
        expect(eintraege[1].querySelector('#nachricht-11')).not.toBeNull();
        expect(screen.getAllByText(/AB Nacht/).length).toBeGreaterThan(0);

        fireEvent.click(screen.getAllByRole('button', { name: /^Abspielen:/ })[1]);
        await waitFor(() => expect(aufrufe(fetchMock, '/api/telefon/sprachnachrichten/11', 'PATCH')).toHaveLength(1));
        expect(await screen.findByText(/^Abgehört von Max Mustermann/)).toBeInTheDocument();
    });

    it('fragt bei Lieferanten mit lieferantId und zeigt den leeren Zustand', async () => {
        const fetchMock = stubbeFetch(
            (url) => (url.pathname === '/api/telefon/anrufe' ? seitenAntwort([]) : undefined),
            (url) => (url.pathname === '/api/telefon/sprachnachrichten' ? seitenAntwort([]) : undefined),
            (url) => (url.pathname === '/api/telefon/status' ? antwort(STATUS) : undefined),
        );
        zeige(<KontaktAnrufeTab typ="LIEFERANT" kontaktId={3} />);
        expect(await screen.findByText('Noch keine Anrufe von diesem Kontakt.')).toBeInTheDocument();
        const nachrichtenParameter = new URL(String(aufrufe(fetchMock, '/api/telefon/sprachnachrichten')[0][0]), 'http://localhost').searchParams;
        expect(nachrichtenParameter.get('lieferantId')).toBe('3');
        // Auch die Nachrichten kommen seitenweise, nie alle auf einmal.
        expect(nachrichtenParameter.get('seite')).toBe('0');
        expect(nachrichtenParameter.get('groesse')).toBe('50');
    });

    it('lädt mehr als eine Seite Anrufe per Knopf nach und hält ältere Nachrichten bis dahin zurück', async () => {
        const fetchMock = stubbeFetch(
            (url) => {
                if (url.pathname !== '/api/telefon/anrufe') return undefined;
                return url.searchParams.get('seite') === '1'
                    ? seitenAntwort([anruf({ id: 2, zeitpunkt: '2026-09-01T08:00:00', kontakt: KUNDE_MAX })], 2, 1)
                    : seitenAntwort([anruf({ id: 1, zeitpunkt: '2026-09-28T09:00:00', kontakt: KUNDE_MAX })], 2, 0);
            },
            (url) => (url.pathname === '/api/telefon/sprachnachrichten'
                ? seitenAntwort([nachricht({ id: 12, zeitpunkt: '2026-08-15T10:00:00', neu: false })])
                : undefined),
            (url) => (url.pathname === '/api/telefon/status' ? antwort(STATUS) : undefined),
        );
        zeige(<KontaktAnrufeTab typ="KUNDE" kontaktId={7} />);
        const liste = await screen.findByRole('list', { name: 'Anrufe und Nachrichten' });
        const erste = new URL(String(aufrufe(fetchMock, '/api/telefon/anrufe')[0][0]), 'http://localhost').searchParams;
        expect(erste.get('groesse')).toBe('50');
        expect(erste.get('seite')).toBe('0');
        expect(liste.querySelectorAll(':scope > li')).toHaveLength(1);
        expect(screen.getByText('1 von 2 Anrufen')).toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', { name: 'Mehr laden' }));

        await waitFor(() => expect(liste.querySelectorAll(':scope > li')).toHaveLength(3));
        expect(liste.querySelectorAll(':scope > li')[2].id).toBe('nachricht-12');
        expect(screen.getByText('2 von 2 Anrufen')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Mehr laden' })).toBeNull();
    });

    it('lädt auch weitere Nachrichten nach, wenn nur die Nachrichten mehr haben', async () => {
        const fetchMock = stubbeFetch(
            (url) => (url.pathname === '/api/telefon/anrufe' ? seitenAntwort([anruf({ id: 1, zeitpunkt: '2026-09-28T09:00:00', kontakt: KUNDE_MAX })]) : undefined),
            (url) => {
                if (url.pathname !== '/api/telefon/sprachnachrichten') return undefined;
                return url.searchParams.get('seite') === '1'
                    ? seitenAntwort([nachricht({ id: 13, zeitpunkt: '2026-08-01T10:00:00', neu: false })], 2, 1)
                    : seitenAntwort([nachricht({ id: 12, zeitpunkt: '2026-09-29T10:00:00', neu: false })], 2, 0);
            },
            (url) => (url.pathname === '/api/telefon/status' ? antwort(STATUS) : undefined),
        );
        zeige(<KontaktAnrufeTab typ="KUNDE" kontaktId={7} />);
        const liste = await screen.findByRole('list', { name: 'Anrufe und Nachrichten' });
        // Der Anruf vom 28.09. ist älter als die älteste geladene Nachricht: er wartet aufs Nachladen.
        expect(liste.querySelectorAll(':scope > li')).toHaveLength(1);
        fireEvent.click(screen.getByRole('button', { name: 'Mehr laden' }));
        await waitFor(() => expect(liste.querySelectorAll(':scope > li')).toHaveLength(3));
        expect(aufrufe(fetchMock, '/api/telefon/anrufe')).toHaveLength(1);
        expect(screen.queryByRole('button', { name: 'Mehr laden' })).toBeNull();
    });
});

describe('WeitereRufnummern', () => {
    afterEach(() => vi.unstubAllGlobals());

    it('zeigt nichts, wenn keine Nummern gemerkt sind', async () => {
        const fetchMock = stubbeFetch(() => antwort([]));
        const { container } = zeige(<WeitereRufnummern typ="KUNDE" kontaktId={7} darfLoeschen />);
        await waitFor(() => expect(fetchMock).toHaveBeenCalled());
        expect(container.textContent).toBe('');
    });

    it('zeigt gemerkte Nummern für alle, aber Entfernen nur mit Recht', async () => {
        stubbeFetch(() => antwort([{ id: 5, nummer: '0931 1234567' }]));
        zeige(<WeitereRufnummern typ="KUNDE" kontaktId={7} darfLoeschen={false} />);
        expect(await screen.findByText('0931 1234567')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /entfernen/ })).toBeNull();
    });

    it('entfernt eine Nummer nach Rückfrage', async () => {
        const fetchMock = stubbeFetch(
            (url, init) => (url.pathname === '/api/telefon/kontakt-rufnummern/5' && init?.method === 'DELETE' ? new Response(null, { status: 204 }) : undefined),
            (url) => (url.pathname === '/api/telefon/kontakt-rufnummern' ? antwort([{ id: 5, nummer: '0931 1234567' }]) : undefined),
        );
        zeige(<WeitereRufnummern typ="LIEFERANT" kontaktId={3} darfLoeschen />);
        fireEvent.click(await screen.findByRole('button', { name: 'Rufnummer 0931 1234567 entfernen' }));
        fireEvent.click(await screen.findByRole('button', { name: 'Entfernen' }));
        await waitFor(() => expect(screen.queryByText('0931 1234567')).toBeNull());
        expect(aufrufe(fetchMock, '/api/telefon/kontakt-rufnummern/5', 'DELETE')).toHaveLength(1);
        expect(new URL(String(aufrufe(fetchMock, '/api/telefon/kontakt-rufnummern')[0][0]), 'http://localhost').searchParams.get('lieferantId')).toBe('3');
    });
});
