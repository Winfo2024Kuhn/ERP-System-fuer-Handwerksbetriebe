import { describe, expect, it, vi } from 'vitest';
import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { ToastProvider } from '../../components/ui/toast';
import { AnfrageKopf, type AnfrageKopfProps } from './AnfrageKopf';

function zeige(teil: Partial<AnfrageKopfProps> = {}) {
    const props: AnfrageKopfProps = {
        anfrage: {
            id: 8, bauvorhaben: 'Vordach Musterweg', anfragesnummer: 'AN-2026-008', projektId: 12,
            kundenName: 'Max Mustermann', projektStrasse: 'Musterweg 2', projektPlz: '12345', projektOrt: 'Musterstadt',
            anlegedatum: '2026-03-02', betrag: 1190, betragNetto: 1000,
        },
        onBack: vi.fn(),
        onEdit: vi.fn(),
        onLoeschen: vi.fn(),
        ...teil,
    };
    render(<ToastProvider><AnfrageKopf {...props} /></ToastProvider>);
    return props;
}

describe('AnfrageKopf', () => {
    it('zeigt Titel, Schilder, Kunde, Adresse, Datum, Brutto und Netto', () => {
        zeige();
        expect(screen.getByRole('heading', { level: 1, name: 'Vordach Musterweg' })).toBeInTheDocument();
        expect(screen.getByText('Anfrage AN-2026-008')).toBeInTheDocument();
        expect(screen.getByText('Projekt #12')).toBeInTheDocument();
        expect(screen.getByText('Max Mustermann')).toBeInTheDocument();
        expect(screen.getByText('Musterweg 2, 12345, Musterstadt')).toBeInTheDocument();
        expect(screen.getByText(new Date('2026-03-02').toLocaleDateString('de-DE'))).toBeInTheDocument();
        expect(screen.getByText(/1\.190,00\s€/)).toBeInTheDocument();
        expect(screen.getByText(/1\.000,00\s€/)).toBeInTheDocument();
        expect(screen.getByRole('button', { name: /Betrag der Anfrage/ })).toBeInTheDocument();
    });

    it('zeigt ohne Umsatzsteuer nur den Preis', () => {
        zeige({ anfrage: { id: 8, bauvorhaben: 'X', betrag: 3200, betragNetto: 3200 } });
        expect(screen.getByText('Preis')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: /Betrag der Anfrage/ })).toBeInTheDocument();
        expect(screen.queryByText(/^(Brutto|Netto)$/)).not.toBeInTheDocument();
    });

    it('beschriftet eigene Anfragenummer und Angebotsnummer getrennt', () => {
        zeige({ anfrage: { id: 8, bauvorhaben: 'X', anfragenummer: 'ANF-2026-7', anfragesnummer: 'AG-2026-43' } });
        expect(screen.getByText('Anfragenummer ANF-2026-7')).toBeInTheDocument();
        expect(screen.getByText('Angebotsnummer AG-2026-43')).toBeInTheDocument();
    });

    it('zeigt die eigene Anfragenummer, solange es noch kein Angebot gibt', () => {
        zeige({ anfrage: { id: 8, bauvorhaben: 'X', anfragenummer: 'ANF-2026-7' } });
        expect(screen.getByText('Anfrage ANF-2026-7')).toBeInTheDocument();
    });

    it('lässt Schilder und Zeilen ohne Wert weg', () => {
        zeige({ anfrage: { id: 8, bauvorhaben: 'X' } });
        expect(screen.queryByText(/^Anfrage /)).not.toBeInTheDocument();
        expect(screen.queryByText(/^Projekt #/)).not.toBeInTheDocument();
        expect(screen.getAllByText(/0,00\s€/)).toHaveLength(1);
    });

    it('Knöpfe in der Reihenfolge Bearbeiten, Baustellenblatt, Löschen und mit den richtigen Handlern', async () => {
        const props = zeige();
        const knopfblock = screen.getByRole('button', { name: 'Bearbeiten' }).parentElement!;
        const namen = within(knopfblock).getAllByRole('button').map(b => b.textContent?.trim());
        expect(namen).toEqual(['Bearbeiten', 'Baustellenblatt', 'Löschen']);

        await userEvent.click(screen.getByRole('button', { name: 'Bearbeiten' }));
        await userEvent.click(screen.getByRole('button', { name: 'Löschen' }));
        await userEvent.click(screen.getByRole('button', { name: 'Zurück zur Übersicht' }));
        expect(props.onEdit).toHaveBeenCalledTimes(1);
        expect(props.onLoeschen).toHaveBeenCalledTimes(1);
        expect(props.onBack).toHaveBeenCalledTimes(1);
    });
});
