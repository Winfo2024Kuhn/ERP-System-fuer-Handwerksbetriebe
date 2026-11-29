import { render, screen, within } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { BwaZeilenTabelle } from './BwaZeilenTabelle';
import { testPosition } from './bwaTestdaten';

describe('BwaZeilenTabelle', () => {
    it('zeigt abgezogenen Privatanteil mit Minus und gleich breiten Ziffern', () => {
        const privat = testPosition({
            id: 13, kontonummer: '8921', bezeichnung: 'Verwendung von Gegenständen (Kfz)', betragMonat: -120, betragKumuliert: -1080.5,
            kostengruppe: 'FAHRZEUG', kostengruppeName: 'Fahrzeuge',
        });
        render(<BwaZeilenTabelle positionen={[privat]} speichert={false} onGruppe={vi.fn()} onAendern={vi.fn()} onLoeschen={vi.fn()} />);
        const zeile = screen.getByRole('row', { name: /8921/ });
        const monat = within(zeile).getByText(/120,00/);
        expect(monat).toHaveTextContent(/^-120,00\s€$/);
        expect(monat).toHaveClass('tabular-nums');
        expect(within(zeile).getByText(/1\.080,50/)).toHaveTextContent(/^-1\.080,50\s€$/);
    });
});
