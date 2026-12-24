import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { Aufklappbar } from './aufklappbar';

describe('Aufklappbar', () => {
    it('ist zu, öffnet auf Klick und sagt es Screenreadern', () => {
        render(<Aufklappbar titel="Andere Wege"><p>Anleitung</p></Aufklappbar>);
        const knopf = screen.getByRole('button', { name: 'Andere Wege' });
        expect(knopf).toHaveAttribute('aria-expanded', 'false');
        expect(screen.queryByText('Anleitung')).not.toBeInTheDocument();
        fireEvent.click(knopf);
        expect(knopf).toHaveAttribute('aria-expanded', 'true');
        expect(screen.getByText('Anleitung')).toBeInTheDocument();
        expect(document.getElementById(knopf.getAttribute('aria-controls') ?? '')).toHaveTextContent('Anleitung');
    });

    it('kann offen starten', () => {
        render(<Aufklappbar titel="So geht’s" startOffen><p>Anleitung</p></Aufklappbar>);
        expect(screen.getByText('Anleitung')).toBeInTheDocument();
    });
});
