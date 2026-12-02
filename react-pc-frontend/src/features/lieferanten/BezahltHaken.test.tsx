import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { BezahltHaken } from './BezahltHaken';

describe('BezahltHaken', () => {
    it('meldet das Setzen und Entfernen des Hakens', async () => {
        const user = userEvent.setup();
        const onChange = vi.fn();
        render(<BezahltHaken bezahlt={false} onChange={onChange} />);

        await user.click(screen.getByRole('checkbox', { name: 'Bereits bezahlt' }));

        expect(onChange).toHaveBeenCalledWith(true);
    });

    it('erklärt im Info-Knopf, was der Haken mit den Offenen Posten macht', async () => {
        const user = userEvent.setup();
        render(<BezahltHaken bezahlt={false} onChange={vi.fn()} />);

        await user.click(screen.getByRole('button', { name: 'Mehr zu: Bereits bezahlt' }));

        const info = await screen.findByRole('dialog', { name: 'Bereits bezahlt' });
        expect(info).toHaveTextContent('steht die Rechnung nicht in den Offenen Posten');
        expect(info).toHaveTextContent('erscheint die Rechnung wieder in den Offenen Posten');
        expect(info).toHaveTextContent('bereits eingegangene bleiben, wie sie sind');
        expect(info).toHaveTextContent('Auch ein erneutes Auslesen setzt ihn nicht wieder.');
    });

    it('nennt die erkannte Zahlungsart, wenn das Programm den Haken gesetzt hat', () => {
        render(<BezahltHaken bezahlt automatischErkannt zahlungsart="VORAUSKASSE" onChange={vi.fn()} />);

        expect(screen.getByText('Beim Eingang als bezahlt markiert (Zahlungsart: Vorauskasse)')).toBeInTheDocument();
    });

    it('sagt nur „Beim Eingang als bezahlt markiert“, wenn keine Zahlungsart bekannt ist', () => {
        render(<BezahltHaken bezahlt automatischErkannt zahlungsart={null} onChange={vi.fn()} />);

        expect(screen.getByText('Beim Eingang als bezahlt markiert')).toBeInTheDocument();
    });

    it('zeigt keinen Hinweis, sobald der Haken raus ist', () => {
        render(<BezahltHaken bezahlt={false} automatischErkannt zahlungsart="PAYPAL" onChange={vi.fn()} />);

        expect(screen.queryByText(/Beim Eingang als bezahlt markiert/)).not.toBeInTheDocument();
    });

    it('zeigt keinen Hinweis bei einem von Hand gesetzten Haken', () => {
        render(<BezahltHaken bezahlt zahlungsart="UEBERWEISUNG" onChange={vi.fn()} />);

        expect(screen.queryByText(/Beim Eingang als bezahlt markiert/)).not.toBeInTheDocument();
    });
});
