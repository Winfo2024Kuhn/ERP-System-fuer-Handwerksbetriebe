import { fireEvent, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AnrufListe } from './AnrufListe';
import { anruf, antwort, aufrufe, seitenAntwort, STATUS, stubbeFetch } from './telefonTestdaten';
import { abfrageParameter, zeigeTelefonListe } from './telefonListenTest';

afterEach(() => vi.unstubAllGlobals());

const anrufe = (von: number, anzahl: number) => Array.from({ length: anzahl }, (_, i) => anruf({ id: von + i }));

describe('AnrufListe', () => {
    it('lädt 50 Anrufe und hängt mit „Mehr laden“ die nächste Seite an', async () => {
        const fetchMock = stubbeFetch((url) => {
            if (url.pathname !== '/api/telefon/anrufe') return undefined;
            return url.searchParams.get('seite') === '1' ? seitenAntwort(anrufe(51, 10), 60, 1) : seitenAntwort(anrufe(1, 50), 60, 0);
        });
        zeigeTelefonListe(<AnrufListe anrufbeantworter={STATUS.anrufbeantworter} aktualisierung={0} />, '/telefon/anrufe?art=VERPASST');

        expect(await screen.findByText('50 von 60 angezeigt')).toBeInTheDocument();
        const erste = abfrageParameter(fetchMock, '/api/telefon/anrufe', 0);
        expect(erste.get('groesse')).toBe('50');
        expect(erste.get('seite')).toBe('0');
        expect(erste.get('art')).toBe('VERPASST');
        expect(screen.getAllByRole('row')).toHaveLength(51);

        fireEvent.click(screen.getByRole('button', { name: 'Mehr laden' }));
        await waitFor(() => expect(screen.getByText('60 von 60 angezeigt')).toBeInTheDocument());
        expect(abfrageParameter(fetchMock, '/api/telefon/anrufe').get('seite')).toBe('1');
        expect(screen.getAllByRole('row')).toHaveLength(61);
        expect(screen.queryByRole('button', { name: 'Mehr laden' })).toBeNull();
    });

    it('springt bei neuer Suche zurück auf Seite 1', async () => {
        const fetchMock = stubbeFetch((url) => (url.pathname === '/api/telefon/anrufe'
            ? seitenAntwort(anrufe(url.searchParams.get('seite') === '1' ? 51 : 1, 50), 120, Number(url.searchParams.get('seite')))
            : undefined));
        zeigeTelefonListe(<AnrufListe anrufbeantworter={[]} aktualisierung={0} />, '/telefon/anrufe');
        await screen.findByText('50 von 120 angezeigt');
        fireEvent.click(screen.getByRole('button', { name: 'Mehr laden' }));
        await screen.findByText('100 von 120 angezeigt');

        fireEvent.change(screen.getByRole('textbox', { name: 'Anrufe durchsuchen' }), { target: { value: 'Mustermann' } });
        await waitFor(() => expect(abfrageParameter(fetchMock, '/api/telefon/anrufe').get('suche')).toBe('Mustermann'));
        expect(abfrageParameter(fetchMock, '/api/telefon/anrufe').get('seite')).toBe('0');
        expect(await screen.findByText('50 von 120 angezeigt')).toBeInTheDocument();
    });

    describe('Hervorhebung aus der Glocke (?anruf=)', () => {
        const ersteSeite = (url: URL) => (url.pathname === '/api/telefon/anrufe'
            ? (url.searchParams.get('seite') === '1' ? seitenAntwort([...anrufe(51, 9), anruf({ id: 90 })], 60, 1) : seitenAntwort(anrufe(1, 50), 60, 0))
            : undefined);

        it('holt nichts einzeln, wenn der Anruf auf der ersten Seite steht', async () => {
            const fetchMock = stubbeFetch(ersteSeite);
            zeigeTelefonListe(<AnrufListe anrufbeantworter={[]} aktualisierung={0} />, '/telefon/anrufe?anruf=7');

            await screen.findByText('50 von 60 angezeigt');
            const zeile = document.querySelector('[data-hervorgehoben]');
            expect(zeile).not.toBeNull();
            expect(aufrufe(fetchMock, /^\/api\/telefon\/anrufe\/\d+$/)).toHaveLength(0);
        });

        it('holt einen älteren Anruf einzeln und zeigt ihn oben hervorgehoben, ohne Doppel nach „Mehr laden“', async () => {
            const fetchMock = stubbeFetch(
                (url) => (url.pathname === '/api/telefon/anrufe/90'
                    ? antwort(anruf({ id: 90, nameFritzbox: 'Max Mustermann', nummer: '0931 999' })) : undefined),
                ersteSeite,
            );
            zeigeTelefonListe(<AnrufListe anrufbeantworter={[]} aktualisierung={0} />, '/telefon/anrufe?anruf=90');

            const zeilen = await waitFor(() => {
                const z = screen.getAllByRole('row').slice(1);
                expect(z[0]).toHaveAttribute('data-hervorgehoben');
                return z;
            });
            expect(zeilen[0]).toHaveTextContent('Max Mustermann');
            expect(zeilen[0]).toHaveClass('bg-rose-50');
            expect(aufrufe(fetchMock, '/api/telefon/anrufe/90')).toHaveLength(1);
            expect(screen.getByText('51 von 60 angezeigt')).toBeInTheDocument();

            fireEvent.click(screen.getByRole('button', { name: 'Mehr laden' }));
            await screen.findByText('60 von 60 angezeigt');
            expect(screen.getAllByRole('row')).toHaveLength(61);
            expect(document.querySelectorAll('[data-hervorgehoben]')).toHaveLength(1);
        });

        it('meldet einen gelöschten Anruf als Toast und zeigt die Liste normal', async () => {
            stubbeFetch(
                (url) => (url.pathname === '/api/telefon/anrufe/90' ? antwort({ message: 'Der Anruf wurde nicht gefunden.' }, 404) : undefined),
                ersteSeite,
            );
            zeigeTelefonListe(<AnrufListe anrufbeantworter={[]} aktualisierung={0} />, '/telefon/anrufe?anruf=90');

            expect(await screen.findByText('Der Anruf wurde nicht gefunden.')).toBeInTheDocument();
            expect(screen.getByText('50 von 60 angezeigt')).toBeInTheDocument();
            expect(document.querySelector('[data-hervorgehoben]')).toBeNull();
        });
    });
});
