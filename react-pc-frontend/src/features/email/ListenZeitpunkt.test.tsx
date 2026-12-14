import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { ListenZeitpunkt } from './ListenZeitpunkt';

describe('ListenZeitpunkt', () => {
    it('zeigt das volle Datum und darunter die Uhrzeit, rechtsbündig mit festen Ziffernbreiten', () => {
        render(<ListenZeitpunkt iso="2026-12-13T14:32:00" />);
        const datum = screen.getByText('13.12.2026');
        const uhrzeit = screen.getByText('14:32');
        expect(datum.compareDocumentPosition(uhrzeit) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
        const block = datum.parentElement!;
        expect(block).toHaveClass('text-right', 'tabular-nums', 'text-xs');
        expect(block.tagName).toBe('TIME');
        expect(block).toHaveAttribute('dateTime', '2026-12-13T14:32:00');
    });

    it('zeigt ohne Datum nur einen Strich', () => {
        const { container } = render(<ListenZeitpunkt iso={undefined} />);
        expect(container).toHaveTextContent(/^-$/);
        expect(container.querySelector('time')).toBeNull();
    });
});
