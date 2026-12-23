import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { BetragNettoBrutto } from './BetragNettoBrutto';

const ohneLeerzeichen = (text: string | null) => (text ?? '').replace(/\s/g, ' ');

describe('BetragNettoBrutto', () => {
    it('zeigt netto groß und brutto klein grau darunter (slate-500 wegen Kontrast)', () => {
        render(<BetragNettoBrutto netto={1_000} brutto={1_190} />);

        const netto = screen.getByText(/^1\.000,00\s€$/);
        expect(netto).toHaveClass('tabular-nums', 'font-semibold', 'text-slate-900');
        const brutto = screen.getByText(/1\.190,00\s€\sbrutto/);
        expect(brutto).toHaveClass('text-xs', 'text-slate-500', 'tabular-nums');
    });

    it('übernimmt negative Beträge (Gutschrift, Storno) mit Vorzeichen', () => {
        const { container } = render(<BetragNettoBrutto netto={-100} brutto={-119} />);

        expect(ohneLeerzeichen(container.textContent)).toBe('-100,00 €-119,00 € brutto');
    });

    it('zeigt ohne Nettobetrag den Bruttobetrag als Hauptwert und kennzeichnet ihn als brutto', () => {
        const { container } = render(<BetragNettoBrutto netto={null} brutto={119} />);

        expect(ohneLeerzeichen(container.textContent)).toBe('119,00 € brutto');
        expect(screen.getByText(/^119,00\s€$/)).toHaveClass('font-semibold');
    });

    it('zeigt ohne Bruttobetrag nur netto', () => {
        const { container } = render(<BetragNettoBrutto netto={100} brutto={undefined} />);

        expect(ohneLeerzeichen(container.textContent)).toBe('100,00 €');
    });

    it('zeigt einen Betrag ohne Umsatzsteuer nur einmal, ohne den Zusatz „brutto“', () => {
        const { container, rerender } = render(<BetragNettoBrutto netto={3_200} brutto={3_200} />);
        expect(ohneLeerzeichen(container.textContent)).toBe('3.200,00 €');

        // Summe aus vielen Beträgen: gleich auf den Cent genügt.
        rerender(<BetragNettoBrutto netto={0.1 + 0.2} brutto={0.3} groesse="gross" />);
        expect(ohneLeerzeichen(container.textContent)).toBe('0,30 €');

        rerender(<BetragNettoBrutto netto={-50} brutto={-50} />);
        expect(ohneLeerzeichen(container.textContent)).toBe('-50,00 €');
    });

    it('zeigt einen Strich, wenn beide Beträge fehlen', () => {
        const { container } = render(<BetragNettoBrutto netto={null} brutto={null} />);

        expect(container.textContent).toBe('–');
    });

    it('lässt sich größer darstellen, z. B. in einer Kachel', () => {
        render(<BetragNettoBrutto netto={5} brutto={5.95} groesse="gross" />);

        expect(screen.getByText(/^5,00\s€$/)).toHaveClass('text-base', 'font-bold');
    });
});
