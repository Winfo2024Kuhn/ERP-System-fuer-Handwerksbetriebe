import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { ListenGeruest, OeffnenZeile } from './listen-zeile';

describe('OeffnenZeile', () => {
    it('ist über den Namen per Tastatur zu öffnen und zeigt Unterzeile und Chips', async () => {
        const oeffnen = vi.fn();
        render(<ul><OeffnenZeile titel="Max Mustermann" zweck="Abwesenheit öffnen" unterzeile="max@example.com" onOeffnen={oeffnen}>Chip</OeffnenZeile></ul>);
        expect(screen.getByText('max@example.com')).toBeInTheDocument();
        screen.getByRole('button', { name: 'Max Mustermann: Abwesenheit öffnen' }).focus();
        await userEvent.keyboard('{Enter}');
        expect(oeffnen).toHaveBeenCalledOnce();
    });

    it('ListenGeruest meldet das Laden', () => {
        render(<ListenGeruest text="Benutzer werden geladen" />);
        expect(screen.getByRole('status', { name: 'Benutzer werden geladen' })).toBeInTheDocument();
    });
});
