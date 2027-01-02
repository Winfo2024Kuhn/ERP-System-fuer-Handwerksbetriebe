import { render, screen } from '@testing-library/react';
import { expect, it } from 'vitest';
import { SkontoZelle } from './SkontoZelle';

const basis = { prozent: 2.5, verbleibendeTage: 4, abgelaufen: false, bezahlt: false, genutzt: false };

it('zeigt Prozent und Restzeit', () => {
    const { rerender } = render(<SkontoZelle {...basis} />);
    expect(screen.getByText(/2,5\s%/)).toBeVisible();
    expect(screen.getByText('noch 4 Tage')).toBeVisible();
    rerender(<SkontoZelle {...basis} verbleibendeTage={1} />);
    expect(screen.getByText('noch 1 Tag')).toBeVisible();
    rerender(<SkontoZelle {...basis} verbleibendeTage={0} />);
    expect(screen.getByText('nur noch heute')).toBeVisible();
});

it('zeigt „abgelaufen“, „genutzt“ und ohne Skonto einen Strich', () => {
    const { rerender } = render(<SkontoZelle {...basis} abgelaufen />);
    expect(screen.getByText('abgelaufen')).toBeVisible();
    rerender(<SkontoZelle {...basis} bezahlt genutzt />);
    expect(screen.getByText('genutzt')).toBeVisible();
    rerender(<SkontoZelle {...basis} prozent={null} />);
    expect(screen.getByText('–')).toBeVisible();
});
