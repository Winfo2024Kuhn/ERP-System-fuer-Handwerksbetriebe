import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AnrufbeantworterListe } from './AnrufbeantworterListe';
import { antwort, aufrufe, nachricht, seitenAntwort, STATUS, stubbeFetch } from './telefonTestdaten';
import { abfrageParameter, zeigeTelefonListe } from './telefonListenTest';

afterEach(() => vi.unstubAllGlobals());

const nachrichten = (von: number, anzahl: number) =>
    Array.from({ length: anzahl }, (_, i) => nachricht({ id: von + i, zeitpunkt: `2026-09-29T${String(10 + (i % 10)).padStart(2, '0')}:00:00` }));

describe('AnrufbeantworterListe', () => {
    it('lädt 25 Nachrichten und hängt mit „Mehr laden“ die nächste Seite an', async () => {
        const fetchMock = stubbeFetch((url) => {
            if (url.pathname !== '/api/telefon/sprachnachrichten') return undefined;
            return url.searchParams.get('seite') === '1'
                ? seitenAntwort(nachrichten(126, 25), 60, 1, 25)
                : seitenAntwort(nachrichten(101, 25), 60, 0, 25);
        });
        zeigeTelefonListe(<AnrufbeantworterListe anrufbeantworter={STATUS.anrufbeantworter} aktualisierung={0} />, '/telefon/anrufbeantworter?ab=1');

        const liste = await screen.findByRole('list', { name: 'Nachrichten auf dem Anrufbeantworter' });
        expect(within(liste).getAllByRole('listitem').filter((li) => li.parentElement === liste)).toHaveLength(25);
        expect(screen.getByText('25 von 60 angezeigt')).toBeInTheDocument();
        const erste = abfrageParameter(fetchMock, '/api/telefon/sprachnachrichten', 0);
        expect(erste.get('seite')).toBe('0');
        expect(erste.get('groesse')).toBe('25');
        expect(erste.get('anrufbeantworter')).toBe('1');

        fireEvent.click(screen.getByRole('button', { name: 'Mehr laden' }));
        await waitFor(() => expect(screen.getByText('50 von 60 angezeigt')).toBeInTheDocument());
        expect(abfrageParameter(fetchMock, '/api/telefon/sprachnachrichten').get('seite')).toBe('1');
        expect(liste.querySelectorAll(':scope > li')).toHaveLength(50);
    });

    it('zeigt den Fehler mit „Erneut laden“ und lädt dann neu', async () => {
        let fehlschlag = true;
        stubbeFetch((url) => {
            if (url.pathname !== '/api/telefon/sprachnachrichten') return undefined;
            return fehlschlag ? antwort({ message: 'FRITZ!Box nicht erreichbar.' }, 500) : seitenAntwort([nachricht({ id: 11 })], 1);
        });
        zeigeTelefonListe(<AnrufbeantworterListe anrufbeantworter={[]} aktualisierung={0} />);
        const knopf = await screen.findByRole('button', { name: 'Erneut laden' });
        // Fehler steht in der Liste und als Meldung oben rechts.
        expect(screen.getAllByText('FRITZ!Box nicht erreichbar.')).toHaveLength(2);
        fehlschlag = false;
        fireEvent.click(knopf);
        expect(await screen.findByRole('list', { name: 'Nachrichten auf dem Anrufbeantworter' })).toBeInTheDocument();
        expect(screen.getByText('1 von 1 angezeigt')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Mehr laden' })).toBeNull();
    });

    it('lädt nach „Anrufe abrufen“ die erste Seite neu', async () => {
        const fetchMock = stubbeFetch((url) => (url.pathname === '/api/telefon/sprachnachrichten' ? seitenAntwort([nachricht({ id: 11 })], 1) : undefined));
        const { rerender } = zeigeTelefonListe(<AnrufbeantworterListe anrufbeantworter={[]} aktualisierung={0} />);
        await screen.findByRole('list', { name: 'Nachrichten auf dem Anrufbeantworter' });
        rerender(<AnrufbeantworterListe anrufbeantworter={[]} aktualisierung={1} />);
        await waitFor(() => expect(fetchMock.mock.calls.length).toBe(2));
    });

    describe('Hervorhebung aus der Glocke (?nachricht=)', () => {
        const ersteSeite = (url: URL) => (url.pathname === '/api/telefon/sprachnachrichten'
            ? seitenAntwort(nachrichten(101, 25), 60, 0, 25) : undefined);
        const eintraege = (liste: HTMLElement) => Array.from(liste.querySelectorAll(':scope > li'));

        it('holt nichts einzeln, wenn die Nachricht auf der ersten Seite steht', async () => {
            const fetchMock = stubbeFetch(ersteSeite);
            zeigeTelefonListe(<AnrufbeantworterListe anrufbeantworter={STATUS.anrufbeantworter} aktualisierung={0} />, '/telefon/anrufbeantworter?nachricht=105');

            const liste = await screen.findByRole('list', { name: 'Nachrichten auf dem Anrufbeantworter' });
            expect(eintraege(liste)).toHaveLength(25);
            expect(liste.querySelector('[data-hervorgehoben]')).not.toBeNull();
            expect(aufrufe(fetchMock, /^\/api\/telefon\/sprachnachrichten\/\d+$/)).toHaveLength(0);
        });

        it('holt eine ältere Nachricht einzeln und zeigt sie oben hervorgehoben', async () => {
            const fetchMock = stubbeFetch(
                (url) => (url.pathname === '/api/telefon/sprachnachrichten/7' ? antwort(nachricht({ id: 7 })) : undefined),
                ersteSeite,
            );
            zeigeTelefonListe(<AnrufbeantworterListe anrufbeantworter={STATUS.anrufbeantworter} aktualisierung={0} />, '/telefon/anrufbeantworter?nachricht=7');

            const liste = await screen.findByRole('list', { name: 'Nachrichten auf dem Anrufbeantworter' });
            await waitFor(() => expect(eintraege(liste)).toHaveLength(26));
            expect(eintraege(liste)[0]).toHaveAttribute('data-hervorgehoben');
            expect(aufrufe(fetchMock, '/api/telefon/sprachnachrichten/7')).toHaveLength(1);
        });

        it('meldet eine gelöschte Nachricht als Toast und zeigt die Liste normal', async () => {
            stubbeFetch(
                (url) => (url.pathname === '/api/telefon/sprachnachrichten/7' ? antwort({ message: 'Die Nachricht wurde nicht gefunden.' }, 404) : undefined),
                ersteSeite,
            );
            zeigeTelefonListe(<AnrufbeantworterListe anrufbeantworter={STATUS.anrufbeantworter} aktualisierung={0} />, '/telefon/anrufbeantworter?nachricht=7');

            expect(await screen.findByText('Die Nachricht wurde nicht gefunden.')).toBeInTheDocument();
            const liste = screen.getByRole('list', { name: 'Nachrichten auf dem Anrufbeantworter' });
            expect(eintraege(liste)).toHaveLength(25);
            expect(liste.querySelector('[data-hervorgehoben]')).toBeNull();
        });
    });
});
