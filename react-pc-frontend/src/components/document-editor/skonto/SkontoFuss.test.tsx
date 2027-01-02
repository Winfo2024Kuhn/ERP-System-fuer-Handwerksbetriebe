import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import type { SkontoWerte } from '../../../lib/skonto';
import { SkontoFuss } from './SkontoFuss';

const WERTE: SkontoWerte = { prozent: 2, tage: 10 };

describe('SkontoFuss', () => {
    it('nennt Prozent und Tage und öffnet die Auswahl', async () => {
        const onOeffnen = vi.fn();
        render(<SkontoFuss wert={WERTE} onOeffnen={onOeffnen} />);
        await userEvent.click(screen.getByRole('button', { name: /^Skonto: 2\s% in 10\sTagen$/ }));
        expect(onOeffnen).toHaveBeenCalledTimes(1);
    });

    it('ohne Skonto steht „aus“, gebucht ist es nur Text', () => {
        const { rerender } = render(<SkontoFuss wert={null} onOeffnen={vi.fn()} />);
        expect(screen.getByRole('button', { name: 'Skonto: aus' })).toBeInTheDocument();
        rerender(<SkontoFuss wert={WERTE} />);
        expect(screen.queryByRole('button')).not.toBeInTheDocument();
        expect(screen.getByText(/2\s% in 10\sTagen/)).toBeInTheDocument();
    });
});
