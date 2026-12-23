import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { PreisKennzahlen } from './PreisKennzahlen';

describe('PreisKennzahlen', () => {
    it('zeigt Brutto und Netto, wie sie vom Server kommen', () => {
        render(<PreisKennzahlen brutto={1190} netto={1000} info={<i>Info</i>} />);
        expect(screen.getByText('Brutto')).toHaveTextContent('Info');
        expect(screen.getByText('Netto').parentElement).toHaveTextContent(/1\.000,00\s€/);
    });

    it('zeigt ohne Umsatzsteuer nur den „Preis“, mit dem Info-Knopf', () => {
        render(<PreisKennzahlen brutto={3200} netto={3200} info={<i>Info</i>} />);
        expect(screen.getByText('Preis')).toHaveTextContent('Info');
        expect(screen.getAllByText(/3\.200,00\s€/)).toHaveLength(1);
        expect(screen.queryByText(/Brutto|Netto/)).not.toBeInTheDocument();
    });

    it('rechnet einen fehlenden Nettobetrag nicht selbst aus', () => {
        render(<PreisKennzahlen brutto={1190} netto={null} />);
        expect(screen.getByText('Brutto')).toBeInTheDocument();
        expect(screen.queryByText('Netto')).not.toBeInTheDocument();
    });

    it.each([[undefined, undefined], [0, 0], [0, null]])('zeigt ohne Preis nur „Preis“ mit 0,00 € (%s/%s)', (brutto, netto) => {
        render(<PreisKennzahlen brutto={brutto} netto={netto} info={<i>Info</i>} />);
        expect(screen.getByText('Preis')).toHaveTextContent('Info');
        expect(screen.getAllByText(/0,00\s€/)).toHaveLength(1);
        expect(screen.queryByText(/Brutto|Netto/)).not.toBeInTheDocument();
    });
});
