import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { LieferantModal } from './LieferantModal';
import type { Lieferant } from '../../types';

const LIEFERANT = { id: 7, lieferantenname: 'Musterbedarf GmbH', vorauskasse: true } as unknown as Lieferant;

describe('LieferantModal – Haken „Wird immer im Voraus bezahlt“', () => {
    it('erklärt im Info-Knopf, dass nur neue Rechnungen betroffen sind', async () => {
        const user = userEvent.setup();
        render(<ToastProvider><LieferantModal lieferant={LIEFERANT} onClose={vi.fn()} onSave={vi.fn()} /></ToastProvider>);

        expect(screen.getByRole('checkbox', { name: /Wird immer im Voraus bezahlt/ })).toBeChecked();
        await user.click(screen.getByRole('button', { name: 'Mehr zu: Vorauskasse' }));

        const info = await screen.findByRole('dialog', { name: 'Vorauskasse' });
        expect(info).toHaveTextContent('beim Eingang automatisch als bezahlt markiert');
        expect(info).toHaveTextContent('Gilt nur für neue Rechnungen.');
        expect(screen.getByRole('checkbox', { name: /Wird immer im Voraus bezahlt/ })).toBeChecked();
    });
});
