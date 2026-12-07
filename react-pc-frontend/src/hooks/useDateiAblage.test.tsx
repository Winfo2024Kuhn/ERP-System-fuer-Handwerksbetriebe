import { act, fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { useDateiAblage } from './useDateiAblage';

function Probe({ aktiv = true, gesperrt = false, onDatei }: { aktiv?: boolean; gesperrt?: boolean; onDatei: (datei: File) => void }) {
    const { drueber } = useDateiAblage({ aktiv, gesperrt, onDatei });
    return <p data-testid="stand">{drueber ? 'drüber' : 'ruhig'}</p>;
}

const pdf = new File(['%PDF'], 'sammel.pdf', { type: 'application/pdf' });
const mitDatei = (dateien: File[] = [pdf]) => ({ dataTransfer: { types: ['Files'], files: dateien, dropEffect: 'none' } });

describe('useDateiAblage', () => {
    it('hebt beim Darüberziehen hervor und gibt die erste abgelegte Datei weiter', () => {
        const onDatei = vi.fn();
        render(<Probe onDatei={onDatei} />);
        expect(screen.getByTestId('stand')).toHaveTextContent('ruhig');

        fireEvent.dragOver(document.body, mitDatei());
        expect(screen.getByTestId('stand')).toHaveTextContent('drüber');

        const ablegen = fireEvent.drop(document.body, mitDatei([pdf, new File(['x'], 'zweite.pdf')]));
        expect(ablegen).toBe(false); // Browser öffnet die Datei nicht selbst
        expect(onDatei).toHaveBeenCalledExactlyOnceWith(pdf);
        expect(screen.getByTestId('stand')).toHaveTextContent('ruhig');
    });

    it('beendet die Hervorhebung, wenn die Datei das Fenster wieder verlässt', () => {
        render(<Probe onDatei={vi.fn()} />);
        fireEvent.dragOver(document.body, mitDatei());
        act(() => { document.body.dispatchEvent(new Event('dragleave', { bubbles: true })); });
        expect(screen.getByTestId('stand')).toHaveTextContent('ruhig');
    });

    it('reagiert nicht auf gezogenen Text', () => {
        const onDatei = vi.fn();
        render(<Probe onDatei={onDatei} />);
        fireEvent.dragOver(document.body, { dataTransfer: { types: ['text/plain'], files: [] } });
        expect(screen.getByTestId('stand')).toHaveTextContent('ruhig');
    });

    it('verhindert beim Sperren, dass der Browser die Datei öffnet, nimmt aber nichts an', () => {
        const onDatei = vi.fn();
        render(<Probe gesperrt onDatei={onDatei} />);
        fireEvent.dragOver(document.body, mitDatei());
        expect(fireEvent.drop(document.body, mitDatei())).toBe(false);
        expect(onDatei).not.toHaveBeenCalled();
        expect(screen.getByTestId('stand')).toHaveTextContent('ruhig');
    });

    it('hört ohne „aktiv“ gar nicht zu', () => {
        const onDatei = vi.fn();
        render(<Probe aktiv={false} onDatei={onDatei} />);
        fireEvent.dragOver(document.body, mitDatei());
        fireEvent.drop(document.body, mitDatei());
        expect(onDatei).not.toHaveBeenCalled();
        expect(screen.getByTestId('stand')).toHaveTextContent('ruhig');
    });
});
