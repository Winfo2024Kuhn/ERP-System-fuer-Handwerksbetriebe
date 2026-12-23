import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { FooterSummen } from './FooterSummen';
import { KLEINUNTERNEHMER, REGEL } from './steuerTestHilfe';

describe('FooterSummen', () => {
    it('nennt bei 0 % Umsatzsteuer Netto, MwSt und Brutto wie das PDF', () => {
        render(<FooterSummen nettosumme={1000} steuer={{ ...REGEL, satz: 0 }} steuerFehler={false} />);
        expect(screen.getByText('Netto:')).toBeInTheDocument();
        expect(screen.getByText(/^MwSt 0\s%:$/)).toBeInTheDocument();
        expect(screen.getByText('Brutto:')).toBeInTheDocument();
        expect(screen.queryByText('Gesamt:')).not.toBeInTheDocument();
    });

    it('zeigt als Kleinunternehmer nur den Gesamtbetrag', () => {
        render(<FooterSummen nettosumme={1000} steuer={KLEINUNTERNEHMER} steuerFehler={false} />);
        expect(screen.getByText('Gesamt:')).toBeInTheDocument();
        expect(screen.queryByText('Netto:')).not.toBeInTheDocument();
    });
});
