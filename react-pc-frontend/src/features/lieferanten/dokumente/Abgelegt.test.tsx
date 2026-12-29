import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { expect, it } from 'vitest';
import { AbgelegtInfo } from './Abgelegt';

it('„Abgelegt“ verspricht „Vergangene“ nur, wenn an der Bestellung nichts mehr zu tun ist', async () => {
    render(<AbgelegtInfo />);
    await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Abgelegt' }));
    expect(await screen.findByText('Der Beleg bleibt vollständig erhalten und zählt weiter. Ist an der Bestellung nichts mehr zu tun, steht sie unter „Vergangene“.')).toBeInTheDocument();
});
