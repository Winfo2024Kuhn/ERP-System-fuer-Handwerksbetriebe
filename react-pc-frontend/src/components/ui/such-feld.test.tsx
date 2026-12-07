import { act, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { SUCHE_ENTPRELLT_MS, SuchFeld } from './such-feld';

afterEach(() => vi.useRealTimers());

describe('SuchFeld', () => {
    it('zeigt sofort, was getippt wird, meldet aber erst nach der Tipp-Pause', () => {
        vi.useFakeTimers();
        const onSuche = vi.fn();
        render(<SuchFeld wert="" onSuche={onSuche} beschriftung="Belege durchsuchen" />);
        const feld = screen.getByRole('searchbox', { name: 'Belege durchsuchen' });
        fireEvent.change(feld, { target: { value: 'Max' } });
        fireEvent.change(feld, { target: { value: 'Max Mustermann' } });
        expect(feld).toHaveValue('Max Mustermann');
        act(() => { vi.advanceTimersByTime(SUCHE_ENTPRELLT_MS - 1); });
        expect(onSuche).not.toHaveBeenCalled();
        act(() => { vi.advanceTimersByTime(1); });
        expect(onSuche).toHaveBeenCalledTimes(1);
        expect(onSuche).toHaveBeenCalledWith('Max Mustermann');
    });

    it('übernimmt einen neuen Wert von außen', () => {
        const { rerender } = render(<SuchFeld wert="alt" onSuche={vi.fn()} beschriftung="Suche" />);
        rerender(<SuchFeld wert="" onSuche={vi.fn()} beschriftung="Suche" />);
        expect(screen.getByRole('searchbox', { name: 'Suche' })).toHaveValue('');
    });

    it('begrenzt die Länge, wenn eine Grenze gesetzt ist', () => {
        render(<SuchFeld wert="" onSuche={vi.fn()} beschriftung="Suche" maxLaenge={100} />);
        expect(screen.getByRole('searchbox', { name: 'Suche' })).toHaveAttribute('maxLength', '100');
    });
});
