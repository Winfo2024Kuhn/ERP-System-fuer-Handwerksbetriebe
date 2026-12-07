import { screen, waitFor } from '@testing-library/react';
import { useLocation } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { KontaktAnrufeTab } from './KontaktAnrufeTab';
import { anruf, antwort, aufrufe, KUNDE_ERIKA, KUNDE_MAX, nachricht, seitenAntwort, STATUS, stubbeFetch } from './telefonTestdaten';
import { zeigeTelefonListe } from './telefonListenTest';

/** Reiter „Anrufe“ der Kundenakte mit verlinktem Anruf (`?anruf=`). Nur Dummy-Daten. */

afterEach(() => vi.unstubAllGlobals());

function Adresse() {
    return <span data-testid="adresse">{useLocation().search}</span>;
}

const ersteSeite = [
    anruf({ id: 2, zeitpunkt: '2026-09-29T11:55:00', kontakt: KUNDE_MAX }),
    anruf({ id: 1, zeitpunkt: '2026-09-28T09:00:00', kontakt: KUNDE_MAX }),
];

function stubbe(einzeln?: (url: URL) => Response | undefined) {
    return stubbeFetch(
        (url) => einzeln?.(url),
        (url) => (url.pathname === '/api/telefon/anrufe' ? seitenAntwort(ersteSeite, 60) : undefined),
        (url) => (url.pathname === '/api/telefon/sprachnachrichten' ? seitenAntwort([]) : undefined),
        (url) => (url.pathname === '/api/telefon/status' ? antwort(STATUS) : undefined),
    );
}

const zeige = (adresse: string) => zeigeTelefonListe(<><KontaktAnrufeTab typ="KUNDE" kontaktId={7} /><Adresse /></>, adresse);
const zeilen = (liste: HTMLElement) => Array.from(liste.querySelectorAll(':scope > li'));

describe('KontaktAnrufeTab – verlinkter Anruf', () => {
    it('hebt einen Anruf der ersten Seite hervor, ohne ihn einzeln zu holen', async () => {
        const fetchMock = stubbe();
        zeige('/kunden?kundeId=7&anruf=1');

        const liste = await screen.findByRole('list', { name: 'Anrufe und Nachrichten' });
        await waitFor(() => expect(zeilen(liste)[1]).toHaveAttribute('data-hervorgehoben'));
        expect(zeilen(liste)[1]).toHaveClass('bg-rose-50');
        expect(zeilen(liste)[0]).not.toHaveAttribute('data-hervorgehoben');
        expect(aufrufe(fetchMock, /^\/api\/telefon\/anrufe\/\d+$/)).toHaveLength(0);
    });

    it('holt einen älteren Anruf dieses Kunden einzeln und zeigt ihn oben hervorgehoben', async () => {
        const fetchMock = stubbe((url) => (url.pathname === '/api/telefon/anrufe/90'
            ? antwort(anruf({ id: 90, zeitpunkt: '2026-06-01T08:00:00', nummer: '0931 999', kontakt: KUNDE_MAX })) : undefined));
        zeige('/kunden?kundeId=7&anruf=90');

        const liste = await screen.findByRole('list', { name: 'Anrufe und Nachrichten' });
        await waitFor(() => expect(zeilen(liste)).toHaveLength(3));
        expect(zeilen(liste)[0]).toHaveAttribute('data-hervorgehoben');
        expect(zeilen(liste)[0]).toHaveTextContent('0931 999');
        expect(aufrufe(fetchMock, '/api/telefon/anrufe/90')).toHaveLength(1);
        expect(screen.getByTestId('adresse')).toHaveTextContent('anruf=90');
    });

    it('fügt einen Anruf eines anderen Kontakts nicht ein, meldet nichts und nimmt die Hervorhebung aus der Adresse', async () => {
        const fetchMock = stubbe((url) => (url.pathname === '/api/telefon/anrufe/90'
            ? antwort(anruf({ id: 90, zeitpunkt: '2026-06-01T08:00:00', kontakt: KUNDE_ERIKA })) : undefined));
        zeige('/kunden?kundeId=7&anruf=90');

        await waitFor(() => expect(screen.getByTestId('adresse')).not.toHaveTextContent('anruf='));
        expect(screen.getByTestId('adresse')).toHaveTextContent('kundeId=7');
        const liste = screen.getByRole('list', { name: 'Anrufe und Nachrichten' });
        expect(zeilen(liste)).toHaveLength(2);
        expect(liste.querySelector('[data-hervorgehoben]')).toBeNull();
        expect(screen.queryByRole('alert')).toBeNull();
        expect(aufrufe(fetchMock, '/api/telefon/anrufe/90')).toHaveLength(1);
    });

    it('meldet einen gelöschten Anruf als Toast', async () => {
        stubbe((url) => (url.pathname === '/api/telefon/anrufe/90' ? antwort({ message: 'Der Anruf wurde nicht gefunden.' }, 404) : undefined));
        zeige('/kunden?kundeId=7&anruf=90');
        expect(await screen.findByText('Der Anruf wurde nicht gefunden.')).toBeInTheDocument();
    });

    it('holt die Nachricht eines älteren Anrufs dazu, damit sie sich abspielen lässt', async () => {
        const fetchMock = stubbe((url) => {
            if (url.pathname === '/api/telefon/anrufe/90') {
                return antwort(anruf({ id: 90, zeitpunkt: '2026-06-01T08:00:00', art: 'ANRUFBEANTWORTER', anrufbeantworter: 1, sprachnachrichtId: 13, kontakt: KUNDE_MAX }));
            }
            if (url.pathname === '/api/telefon/sprachnachrichten/13') return antwort(nachricht({ id: 13, zeitpunkt: '2026-06-01T08:01:00', anrufbeantworter: 1 }));
            return undefined;
        });
        zeige('/kunden?kundeId=7&anruf=90');

        const liste = await screen.findByRole('list', { name: 'Anrufe und Nachrichten' });
        await waitFor(() => expect(zeilen(liste)[0].querySelector('#nachricht-13')).not.toBeNull());
        expect(zeilen(liste)[0]).toHaveAttribute('data-hervorgehoben');
        expect(aufrufe(fetchMock, '/api/telefon/sprachnachrichten/13')).toHaveLength(1);
    });
});
