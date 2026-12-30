import { createRef } from 'react';
import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { Textarea } from './textarea';

describe('Textarea', () => {
    it('reicht Beschriftung, Ref, Klasse und Attribute durch', () => {
        const ref = createRef<HTMLTextAreaElement>();
        render(<><label htmlFor="grund">Grund</label><Textarea id="grund" ref={ref} className="min-h-32" maxLength={50} defaultValue="Falsch gezählt" /></>);
        const feld = screen.getByLabelText('Grund');
        expect(ref.current).toBe(feld);
        expect(feld).toHaveClass('min-h-32', 'w-full');
        expect(feld).toHaveAttribute('maxlength', '50');
        expect(feld).toHaveValue('Falsch gezählt');
        expect(feld).toHaveAttribute('rows', '2');
    });

    it('zeigt einen Fehler am Rahmen', () => {
        const { rerender } = render(<Textarea aria-label="Grund" aria-invalid={false} />);
        expect(screen.getByRole('textbox')).not.toHaveClass('border-red-500');
        rerender(<Textarea aria-label="Grund" aria-invalid />);
        expect(screen.getByRole('textbox')).toHaveClass('border-red-500');
    });
});
