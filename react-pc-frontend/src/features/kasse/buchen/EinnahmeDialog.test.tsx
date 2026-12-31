import { cleanup, fireEvent, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { Sachkonto } from '../../../types';
import { stubbeKasse, zeige } from '../kasseTestdaten';
import { EinnahmeDialog } from './EinnahmeDialog';

const sachkonten = [{ id: 8, nummer: '8400', bezeichnung: 'Erlöse', kontoTyp: 'ERTRAG', aktiv: true, sortierung: 1 }] as Sachkonto[];
const PFAD = '/api/buchhaltung/kassenbuch/buchungen';

function oeffne(rechnungen: unknown[] = [{ id: 5, dokumentNummer: 'RE-2026-014', datum: '2026-12-01', bruttoBetrag: 119, kundeName: 'Max Mustermann' }]) {
    const anfragen = stubbeKasse((a) => a.pfad === PFAD ? { id: 9 }
        : a.pfad.endsWith('/offene-ausgangsrechnungen') ? rechnungen : undefined);
    const onGebucht = vi.fn();
    zeige(<EinnahmeDialog sachkonten={sachkonten} onClose={vi.fn()} onGebucht={onGebucht} />);
    return { onGebucht, gebucht: () => anfragen.filter((a) => a.pfad === PFAD) };
}
const speichern = () => screen.getByRole('button', { name: 'Speichern' });
const tippe = (name: string, value: string) => fireEvent.change(screen.getByLabelText(name), { target: { value } });

afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

describe('Geld eingenommen', () => {
    it('übernimmt den Betrag der bezahlten Rechnung', async () => {
        const { onGebucht, gebucht } = oeffne();
        expect(await screen.findByText('Wähl zuerst eine Rechnung oder „Ohne Rechnung“.')).toBeVisible();
        fireEvent.click(await screen.findByRole('radio', { name: /RE-2026-014/ }));
        expect(screen.getByLabelText('Von wem?')).toHaveValue('Max Mustermann');
        fireEvent.click(speichern());
        await waitFor(() => expect(onGebucht).toHaveBeenCalled());
        expect(gebucht()[0].inhalt).toMatchObject({ art: 'GELD_EINGENOMMEN', ausgangsrechnungId: 5, betragBrutto: 119, gegenpartei: 'Max Mustermann' });
        expect(await screen.findByText(/RE-2026-014 ist bezahlt\. Quittung liegt an der Buchung\./)).toBeVisible();
    });

    it('zeigt den Kunden an der Rechnung und findet sie über seinen Namen', async () => {
        oeffne([...Array(7)].map((_, i) => ({ id: i + 1, dokumentNummer: `RE-${i + 1}`, datum: '2026-12-01', bruttoBetrag: 10, kundeName: i === 3 ? 'Erika Beispiel' : null })));
        fireEvent.change(await screen.findByLabelText('Rechnung suchen'), { target: { value: 'erika' } });
        expect(screen.getByRole('radio', { name: /RE-4.*Erika Beispiel/ })).toBeVisible();
        expect(screen.queryByRole('radio', { name: /RE-1/ })).toBeNull();
    });

    it('fragt ohne Rechnung nach Betrag und Zweck', async () => {
        const { onGebucht, gebucht } = oeffne();
        fireEvent.click(await screen.findByRole('radio', { name: /Ohne Rechnung/ }));
        tippe('Wie viel hast du bekommen?', '50');
        expect(screen.getByText('Schreib dazu, wofür das Geld war.')).toBeVisible();
        tippe('Wofür?', 'Schrott verkauft');
        tippe('Von wem?', 'Schrotthandel Beispiel');
        fireEvent.click(speichern());
        await waitFor(() => expect(onGebucht).toHaveBeenCalled());
        expect(gebucht()[0].inhalt).toMatchObject({ betragBrutto: 50, beschreibung: 'Schrott verkauft', sachkontoId: 8, ausgangsrechnungId: null });
    });
});
