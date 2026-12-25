import { describe, expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { KundeDetail, KundeStatistik } from '../../types';
import { KundenDetailKopf } from './KundenDetailKopf';

function zeige(statistik: Partial<KundeStatistik>) {
    const kunde = {
        id: 7, name: 'Max Mustermann', kundennummer: 'K-7', strasse: 'Musterstraße 1', plz: '12345', ort: 'Musterstadt',
        statistik: { projektAnzahl: 1, anfrageAnzahl: 0, emailAdresseAnzahl: 0, gesamtUmsatz: 11_900, ...statistik },
    } as unknown as KundeDetail;
    render(<KundenDetailKopf kunde={kunde} onBack={vi.fn()} onEdit={vi.fn()} istAdmin={false} onGeloescht={vi.fn()} onGesperrt={vi.fn()} />);
}

describe('KundenDetailKopf, Kennzahlen', () => {
    it('nennt den Umsatz brutto und die kalkulierte Zahl „Ergebnis“', () => {
        zeige({ gesamtErgebnis: 4_000 });
        expect(screen.getByText('Gesamtumsatz (brutto)').parentElement).toHaveTextContent(/11\.900,00\s€/);
        expect(screen.getByText(/^4\.000,00\s€/)).toHaveClass('text-emerald-900');
        expect(screen.getByText('Ergebnis')).toBeInTheDocument();
        expect(screen.queryByText('Gewinn')).toBeNull();
    });

    it('zeigt ein negatives Ergebnis rot', () => {
        zeige({ gesamtErgebnis: -250 });
        expect(screen.getByText(/-250,00\s€/)).toHaveClass('text-red-700');
    });

    it('zeigt „–“ statt 0 €, wenn das Ergebnis fehlt', () => {
        zeige({});
        expect(screen.getByText('Ergebnis').parentElement).toHaveTextContent('–');
    });

    it('erklärt den Unterschied zu Gesamtumsatz und Erfolgsanalyse', async () => {
        zeige({ gesamtErgebnis: 4_000 });
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Ergebnis' }));
        const info = await screen.findByRole('dialog', { name: 'Ergebnis' });
        expect(info).toHaveTextContent('Der Gesamtumsatz daneben ist brutto, das Ergebnis rechnet netto.');
        expect(info).toHaveTextContent('In der Erfolgsanalyse zählen nur fertige Projekte');
    });
});
