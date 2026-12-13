import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../../ui/toast';
import { SpamAuswertung } from './SpamAuswertung';
import { antwort } from '../../../../features/telefon/telefonTestdaten';

const DATEN = { tage: 30, istSpamVonHand: 4, keinSpamVonHand: 1, automatischSpam: 1234, kiPruefungen: 23, vielleichtSpamOffen: 2 };

function zeichne() {
    return render(<MemoryRouter><ToastProvider><SpamAuswertung /></ToastProvider></MemoryRouter>);
}

afterEach(() => vi.unstubAllGlobals());

describe('SpamAuswertung – Erkennung in den letzten 30 Tagen', () => {
    it('lädt die Zahlen der letzten 30 Tage und zeigt sie mit Bezeichnung', async () => {
        const fetchMock = vi.fn(async () => antwort(DATEN));
        vi.stubGlobal('fetch', fetchMock);
        zeichne();
        expect(screen.getByTestId('spam-auswertung-laedt')).toBeInTheDocument();
        const liste = await screen.findByRole('list', { name: 'Erkennung in den letzten 30 Tagen' });
        expect(fetchMock).toHaveBeenCalledWith('/api/emails/spam-auswertung?tage=30', expect.anything());
        const zeilen = within(liste).getAllByRole('listitem').map(zeile => zeile.textContent);
        expect(zeilen).toEqual([
            'Von Hand als „Ist Spam“ markiert4',
            'Von Hand als „Kein Spam“ markiert1',
            'Automatisch aussortiert1.234',
            'Von der KI geprüft23',
            'Offen als „Vielleicht Spam“2ansehen',
        ]);
        expect(within(liste).getByRole('link', { name: '2 offene E-Mails mit „Vielleicht Spam“ ansehen' }))
            .toHaveAttribute('href', '/emails/inbox?verdacht=true');
    });

    it('sagt, wenn es noch nichts zu zählen gab', async () => {
        vi.stubGlobal('fetch', vi.fn(async () => antwort({ ...DATEN, istSpamVonHand: 0, keinSpamVonHand: 0, automatischSpam: 0, kiPruefungen: 0, vielleichtSpamOffen: 0 })));
        zeichne();
        expect(await screen.findByText('In den letzten 30 Tagen gab es noch nichts zu zählen.')).toBeInTheDocument();
    });

    it('zeigt bei einem Fehler einen Hinweis mit „Erneut laden“ und lädt neu', async () => {
        const fetchMock = vi.fn()
            .mockResolvedValueOnce(antwort({ message: 'Die Auswertung konnte nicht geladen werden.' }, 500))
            .mockResolvedValueOnce(antwort(DATEN));
        vi.stubGlobal('fetch', fetchMock);
        zeichne();
        expect(await screen.findByRole('alert')).toHaveTextContent('Die Auswertung konnte nicht geladen werden.');
        await userEvent.click(screen.getByRole('button', { name: 'Erneut laden' }));
        expect(await screen.findByRole('list', { name: 'Erkennung in den letzten 30 Tagen' })).toBeInTheDocument();
    });

    it('zeigt ohne Admin-Recht (403) gar nichts', async () => {
        const fetchMock = vi.fn(async () => antwort({ message: 'Kein Zugriff.' }, 403));
        vi.stubGlobal('fetch', fetchMock);
        const { container } = zeichne();
        await vi.waitFor(() => expect(fetchMock).toHaveBeenCalled());
        await vi.waitFor(() => expect(container.querySelector('[data-testid="spam-auswertung"]')).toBeNull());
        expect(screen.queryByRole('alert')).toBeNull();
    });

    it('erklärt per Info-Knopf, was gezählt wird und wie man die Zahlen liest', async () => {
        vi.stubGlobal('fetch', vi.fn(async () => antwort(DATEN)));
        zeichne();
        await userEvent.click(await screen.findByRole('button', { name: 'Mehr zu: Erkennung in den letzten 30 Tagen' }));
        const popover = await screen.findByRole('dialog', { name: 'Erkennung in den letzten 30 Tagen' });
        expect(popover).toHaveTextContent('Das Programm zählt, wie oft in den letzten 30 Tagen jemand im Betrieb von Hand „Ist Spam“ oder „Kein Spam“ geklickt hat.');
        expect(popover).toHaveTextContent('Je kleiner diese Zahlen, desto besser trifft die Erkennung. Viele Klicks auf „Ist Spam“ heißen: Es rutscht zu viel durch.');
    });
});
