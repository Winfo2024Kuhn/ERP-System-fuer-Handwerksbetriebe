import { render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { EmailThreadBubble } from './EmailThreadBubble';
import type { EmailThreadEntry } from './threadTypes';

vi.mock('../../../components/EmailContentFrame', () => ({
    EmailContentFrame: () => <div data-testid="email-content-frame" />,
}));
vi.mock('../../../lib/scrollInDenBlick', () => ({ scrolleMittigInDenBlick: vi.fn() }));

beforeEach(() => { window.HTMLElement.prototype.scrollIntoView = vi.fn(); });

/** Dummy-Daten (DSGVO): Max Mustermann, eigener Betrieb „Handwerk GmbH“. */
function nachricht(direction: 'IN' | 'OUT'): EmailThreadEntry {
    return {
        id: direction === 'IN' ? 1 : 2,
        fromAddress: direction === 'IN' ? '"Max Mustermann" <max@example.com>' : '"Handwerk GmbH" <info@handwerk-test.example.com>',
        sentAt: '2026-11-04T10:00:00',
        direction,
        snippet: 'Guten Tag',
        attachments: [],
    };
}

function blase(direction: 'IN' | 'OUT', isFocused = false) {
    return render(<EmailThreadBubble entry={nachricht(direction)} isFocused={isFocused} showAvatar showSenderName isLast={false} />);
}

describe('EmailThreadBubble – Richtungsfarben', () => {
    it('zeigt eigene, ausgehende Mails in Slate statt Grün', () => {
        const { container } = blase('OUT');
        expect(container.innerHTML).not.toContain('emerald');
        expect(screen.getByText('Handwerk GmbH')).toHaveClass('text-slate-700');
        expect(screen.getByText('H')).toHaveClass('bg-slate-600');
    });

    it('zeigt auch die aufgeklappte ausgehende Mail ohne Grün', () => {
        const { container } = blase('OUT', true);
        expect(container.innerHTML).not.toContain('emerald');
        expect(screen.getByText('H')).toHaveClass('bg-slate-600');
    });

    it('lässt eingehende Mails in Rose', () => {
        blase('IN');
        expect(screen.getByText('Max Mustermann')).toHaveClass('text-rose-700');
        expect(screen.getByText('M')).toHaveClass('bg-rose-500');
    });
});

describe('EmailThreadBubble – Absender', () => {
    const eigeneMail: EmailThreadEntry = { ...nachricht('OUT'), fromAddress: 'info@example.com' };

    function zeige(entry: EmailThreadEntry, isFocused: boolean) {
        return render(<EmailThreadBubble entry={entry} isFocused={isFocused} showAvatar showSenderName isLast={false} />);
    }
    const vonZeile = () => screen.getByText('Von:').parentElement;

    it('zeigt bei eigenen Mails den Absendernamen, mit dem die Mail rausging', () => {
        zeige({ ...eigeneMail, fromAnzeigename: 'Firma Mustermann' }, true);
        expect(screen.getByText('Firma Mustermann')).toBeInTheDocument();
        expect(vonZeile()).toHaveTextContent(/^Von: Firma Mustermann <info@example\.com>$/);
        expect(screen.getByRole('button', { name: 'Nachricht von Firma Mustermann einklappen' })).toBeInTheDocument();
        expect(screen.getByText('F')).toHaveClass('bg-slate-600');
    });

    it.each([null, undefined, '  ', 'info@example.com'])('zeigt die Adresse eigener Mails ohne echten Namen (%j) nur einmal', fromAnzeigename => {
        zeige({ ...eigeneMail, fromAnzeigename }, true);
        expect(vonZeile()).toHaveTextContent(/^Von: info@example\.com$/);
    });

    it('lässt den gelieferten Namen bei eingehenden Mails außer Acht', () => {
        zeige({ ...nachricht('IN'), fromAnzeigename: 'Firma Mustermann' }, true);
        expect(screen.queryByText(/Firma Mustermann/)).not.toBeInTheDocument();
        expect(vonZeile()).toHaveTextContent(/^Von: Max Mustermann <max@example\.com>$/);
    });

    it('zeigt den Absendernamen auch eingeklappt, samt Kürzel', () => {
        zeige({ ...eigeneMail, fromAnzeigename: 'Firma Mustermann' }, false);
        expect(screen.getByText('Firma Mustermann')).toHaveClass('text-slate-700');
        expect(screen.getByText('F')).toHaveClass('bg-slate-600');
        expect(screen.getByRole('button', { name: 'Nachricht von Firma Mustermann öffnen' })).toBeInTheDocument();
    });

    it('zeigt HTML im Absendernamen nur als Text', () => {
        const { container } = zeige({ ...eigeneMail, fromAnzeigename: '<img src=x onerror=alert(1)>' }, true);
        expect(container.querySelector('img')).toBeNull();
        expect(screen.getByText('<img src=x onerror=alert(1)>')).toBeInTheDocument();
    });
});
