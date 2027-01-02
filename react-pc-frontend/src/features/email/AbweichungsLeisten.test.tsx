import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { AeltesteZuerstLeiste, VerdachtFilterLeiste } from './AbweichungsLeisten';

describe('Leisten für Abweichungen über der Mail-Liste', () => {
    it('sagt beim Filter „Vielleicht Spam“, was gezeigt wird, und führt zurück zu allen E-Mails', async () => {
        const onAus = vi.fn();
        render(<VerdachtFilterLeiste onAus={onAus} />);
        expect(screen.getByRole('status')).toHaveTextContent('Nur E-Mails mit „Vielleicht Spam“');
        await userEvent.click(screen.getByRole('button', { name: 'Alle E-Mails zeigen' }));
        expect(onAus).toHaveBeenCalledTimes(1);
    });

    it('sagt bei umgedrehter Reihenfolge, dass die ältesten oben stehen, und dreht sie zurück', async () => {
        const onNeueste = vi.fn();
        render(<AeltesteZuerstLeiste onNeueste={onNeueste} />);
        expect(screen.getByRole('status')).toHaveTextContent('Älteste E-Mails zuerst');
        await userEvent.click(screen.getByRole('button', { name: 'Neueste zuerst' }));
        expect(onNeueste).toHaveBeenCalledTimes(1);
    });

    it('verspricht nicht mehr, als geladen ist', () => {
        render(<AeltesteZuerstLeiste nurGeladene onNeueste={vi.fn()} />);
        expect(screen.getByRole('status')).toHaveTextContent('Älteste der geladenen E-Mails zuerst');
        // In der schmalen Spalte gekürzt, der Tooltip nennt den ganzen Satz.
        expect(screen.getByTitle('Älteste der geladenen E-Mails zuerst')).toBeInTheDocument();
    });
});
