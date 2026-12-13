import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import type { EmailItem } from './emailCenterModel';
import { SpamVerdachtHinweis } from './SpamVerdachtHinweis';

const mail = (teil: Partial<EmailItem> = {}): EmailItem => ({
    id: 3, type: 'EMAIL', direction: 'IN', fromAddress: 'Sparkasse <info@example.com>',
    spamVerdacht: true, spamVerdachtGrund: 'Der Absendername passt nicht zur Adresse.', ...teil,
});

describe('SpamVerdachtHinweis', () => {
    it('zeigt nichts, wenn die Mail keinen Verdacht trägt', () => {
        const { container } = render(<SpamVerdachtHinweis email={mail({ spamVerdacht: false })} onEinordnen={vi.fn()} />);
        expect(container).toBeEmptyDOMElement();
    });

    it('zeigt „Vielleicht Spam“ mit dem Grund des Servers und beiden Knöpfen', () => {
        render(<SpamVerdachtHinweis email={mail()} onEinordnen={vi.fn()} />);
        const hinweis = screen.getByRole('note', { name: 'Vielleicht Spam' });
        expect(hinweis).toHaveTextContent('Vielleicht Spam');
        expect(hinweis).toHaveTextContent('Der Absendername passt nicht zur Adresse.');
        expect(screen.getByRole('button', { name: 'Ist Spam' })).toBeEnabled();
        expect(screen.getByRole('button', { name: 'Kein Spam' })).toBeEnabled();
    });

    it('kommt ohne Grund aus', () => {
        render(<SpamVerdachtHinweis email={mail({ spamVerdachtGrund: null })} onEinordnen={vi.fn()} />);
        expect(screen.getByRole('note', { name: 'Vielleicht Spam' })).toHaveTextContent(/^Vielleicht Spam/);
    });

    it('zeigt HTML im Grund nur als Text', () => {
        const { container } = render(<SpamVerdachtHinweis
            email={mail({ spamVerdachtGrund: '<img src=x onerror=alert(1)><script>alert(2)</script>' })} onEinordnen={vi.fn()} />);
        expect(container.querySelector('img')).toBeNull();
        expect(container.querySelector('script')).toBeNull();
        expect(screen.getByText('<img src=x onerror=alert(1)><script>alert(2)</script>')).toBeInTheDocument();
    });

    it('„Ist Spam“ ordnet als Spam ein, „Kein Spam“ verwirft nur den Hinweis', async () => {
        const onEinordnen = vi.fn();
        render(<SpamVerdachtHinweis email={mail()} onEinordnen={onEinordnen} />);
        await userEvent.click(screen.getByRole('button', { name: 'Ist Spam' }));
        expect(onEinordnen).toHaveBeenLastCalledWith('spam');
        await userEvent.click(screen.getByRole('button', { name: 'Kein Spam' }));
        expect(onEinordnen).toHaveBeenLastCalledWith('verdachtVerwerfen');
    });

    it('sperrt beide Knöpfe, solange eine Entscheidung läuft', async () => {
        let fertig: () => void = () => {};
        const onEinordnen = vi.fn(() => new Promise<void>(resolve => { fertig = resolve; }));
        render(<SpamVerdachtHinweis email={mail()} onEinordnen={onEinordnen} />);
        await userEvent.click(screen.getByRole('button', { name: 'Kein Spam' }));
        expect(screen.getByRole('button', { name: 'Ist Spam' })).toBeDisabled();
        expect(screen.getByRole('button', { name: 'Kein Spam' })).toBeDisabled();
        await userEvent.click(screen.getByRole('button', { name: 'Ist Spam' }));
        expect(onEinordnen).toHaveBeenCalledTimes(1);
        fertig();
        expect(await screen.findByRole('button', { name: 'Ist Spam' })).toBeEnabled();
    });

    it('erklärt per Info-Knopf, was im Hintergrund passiert und was die Knöpfe bewirken', async () => {
        render(<SpamVerdachtHinweis email={mail()} onEinordnen={vi.fn()} />);
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Vielleicht Spam' }));
        const popover = await screen.findByRole('dialog', { name: 'Vielleicht Spam' });
        expect(popover).toHaveTextContent('Das Programm war sich bei dieser E-Mail nicht sicher. Sie bleibt deshalb im Posteingang, damit nichts Wichtiges verloren geht.');
        expect(popover).toHaveTextContent('„Ist Spam“ verschiebt die E-Mail in den Spam-Ordner. „Kein Spam“ entfernt nur den Hinweis. '
            + 'Gelöscht wird in beiden Fällen nichts.');
    });
});
