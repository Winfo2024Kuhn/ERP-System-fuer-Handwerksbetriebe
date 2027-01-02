import { describe, expect, it, vi } from 'vitest';
import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { ToastProvider } from '../../components/ui/toast';
import { ProjektKopf, type ProjektKopfProps } from './ProjektKopf';

function zeige(teil: Partial<ProjektKopfProps> = {}) {
    const props: ProjektKopfProps = {
        projekt: { id: 5, bauvorhaben: 'Geländer Musterstraße', kunde: 'Max Mustermann', auftragsnummer: 'A-2026-0005', bezahlt: false },
        adresse: 'Musterstraße 1, 12345 Musterstadt',
        zahlen: { brutto: 1190, netto: 1000, nachkalkulation: { daten: { netto: 1000, arbeitskosten: 300, material: 200, kundenabzuege: 0, ergebnis: 500 }, laedt: false } },
        onBack: vi.fn(),
        onEdit: vi.fn(),
        onZusammenfuehren: vi.fn(),
        ...teil,
    };
    render(<ToastProvider><ProjektKopf {...props} /></ToastProvider>);
    return props;
}

describe('ProjektKopf', () => {
    it('zeigt Titel, Status, Kunde, Adresse, Auftragsnummer und alle Kennzahlen', () => {
        zeige();
        expect(screen.getByRole('heading', { level: 1, name: 'Geländer Musterstraße' })).toBeInTheDocument();
        expect(screen.getByText('Offen')).toBeInTheDocument();
        expect(screen.getByText('Max Mustermann')).toBeInTheDocument();
        expect(screen.getByText('Musterstraße 1, 12345 Musterstadt')).toBeInTheDocument();
        expect(screen.getByText('A-2026-0005')).toBeInTheDocument();
        for (const titel of ['Brutto', 'Netto', 'Arbeitskosten', 'Material', 'Ergebnis']) {
            expect(screen.getByText(titel)).toBeInTheDocument();
        }
        expect(screen.getByText(/1\.190,00\s€/)).toBeInTheDocument();
        expect(screen.getByText(/500,00\s€/)).toHaveClass('text-green-600');
    });

    it('zeigt negatives Ergebnis rot und bezahlte Projekte als „Bezahlt“', () => {
        zeige({
            projekt: { id: 5, bauvorhaben: 'X', bezahlt: true },
            zahlen: { brutto: 0, netto: 0, nachkalkulation: { daten: { netto: 0, arbeitskosten: 50, material: 0, kundenabzuege: 0, ergebnis: -50 }, laedt: false } },
        });
        expect(screen.getByText('Bezahlt')).toBeInTheDocument();
        expect(screen.getByText(/-50,00\s€/)).toHaveClass('text-red-600');
    });

    it('lässt fehlende Zeilen weg', () => {
        zeige({ projekt: { id: 5, bauvorhaben: 'X', bezahlt: false }, adresse: '' });
        expect(screen.queryByText('Max Mustermann')).not.toBeInTheDocument();
        expect(screen.queryByText('A-2026-0005')).not.toBeInTheDocument();
    });

    it('Knöpfe in der Reihenfolge Bearbeiten, Baustellenblatt, Zusammenführen und mit den richtigen Handlern', async () => {
        const props = zeige();
        const knopfblock = screen.getByRole('button', { name: 'Bearbeiten' }).parentElement!;
        const namen = within(knopfblock).getAllByRole('button').map(b => b.textContent?.trim());
        expect(namen).toEqual(['Bearbeiten', 'Baustellenblatt', 'mit Anfrage zusammenführen']);

        await userEvent.click(screen.getByRole('button', { name: 'Bearbeiten' }));
        await userEvent.click(screen.getByRole('button', { name: 'mit Anfrage zusammenführen' }));
        await userEvent.click(screen.getByRole('button', { name: 'Zurück zur Übersicht' }));
        expect(props.onEdit).toHaveBeenCalledTimes(1);
        expect(props.onZusammenfuehren).toHaveBeenCalledTimes(1);
        expect(props.onBack).toHaveBeenCalledTimes(1);
    });
});
