import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { seitenAnzahl } from '../../lib/seitenAnzahl';
import { SeitenLeiste } from './seiten-leiste';

describe('seitenAnzahl', () => {
    it('rundet auf und hat mindestens eine Seite', () => {
        expect(seitenAnzahl(57, 24)).toBe(3);
        expect(seitenAnzahl(48, 24)).toBe(2);
        expect(seitenAnzahl(0, 24)).toBe(1);
    });
});

describe('SeitenLeiste', () => {
    it('zeigt Seite, Seitenzahl und Gesamtzahl und blättert', async () => {
        const onSeite = vi.fn();
        render(<SeitenLeiste seite={1} seitenGroesse={24} gesamt={57} einheit="Mitarbeiter" onSeite={onSeite} />);
        expect(screen.getByText('Seite 2 von 3 · 57 Mitarbeiter')).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: 'Zurück' }));
        expect(onSeite).toHaveBeenLastCalledWith(0);
        await userEvent.click(screen.getByRole('button', { name: 'Weiter' }));
        expect(onSeite).toHaveBeenLastCalledWith(2);
    });

    it('sperrt Zurück auf der ersten und Weiter auf der letzten Seite und beim Laden', () => {
        const { rerender } = render(<SeitenLeiste seite={0} seitenGroesse={24} gesamt={57} einheit="Mitarbeiter" onSeite={vi.fn()} />);
        expect(screen.getByRole('button', { name: 'Zurück' })).toBeDisabled();
        expect(screen.getByRole('button', { name: 'Weiter' })).toBeEnabled();
        rerender(<SeitenLeiste seite={2} seitenGroesse={24} gesamt={57} einheit="Mitarbeiter" onSeite={vi.fn()} />);
        expect(screen.getByRole('button', { name: 'Weiter' })).toBeDisabled();
        rerender(<SeitenLeiste seite={1} seitenGroesse={24} gesamt={57} einheit="Mitarbeiter" laedt onSeite={vi.fn()} />);
        expect(screen.getByRole('button', { name: 'Zurück' })).toBeDisabled();
        expect(screen.getByRole('button', { name: 'Weiter' })).toBeDisabled();
    });

    it('blendet die Knöpfe aus, wenn alles auf eine Seite passt', () => {
        render(<SeitenLeiste seite={0} seitenGroesse={24} gesamt={3} einheit="Mitarbeiter" onSeite={vi.fn()} />);
        expect(screen.getByText('Seite 1 von 1 · 3 Mitarbeiter')).toBeVisible();
        expect(screen.queryByRole('button')).toBeNull();
    });
});
