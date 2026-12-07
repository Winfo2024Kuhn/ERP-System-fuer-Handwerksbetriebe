import { fireEvent, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AnrufListe } from './AnrufListe';
import { anruf, seitenAntwort, STATUS, stubbeFetch } from './telefonTestdaten';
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
});
