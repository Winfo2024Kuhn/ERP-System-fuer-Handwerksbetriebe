import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { DokumentBetrag } from './DokumentBetrag';

describe('DokumentBetrag', () => {
    it('zeigt netto und brutto', () => {
        const { container } = render(<DokumentBetrag dokument={{ betragNetto: 1000, betragBrutto: 1190, mwstSatz: 0.19 }} />);
        expect(container).toHaveTextContent(/1\.000,00\s€netto1\.190,00\s€brutto/);
    });

    it('zeigt ohne Umsatzsteuer nur den einen Betrag', () => {
        const { container } = render(<DokumentBetrag dokument={{ betragNetto: 3200, betragBrutto: 3200, mwstSatz: 0 }} />);
        expect(container).toHaveTextContent(/^3\.200,00\s€ohne Umsatzsteuer$/);
        expect(screen.queryByText('netto')).not.toBeInTheDocument();
    });

    it('bleibt ohne Betrag leer', () => {
        const { container } = render(<DokumentBetrag dokument={{}} />);
        expect(container).toBeEmptyDOMElement();
    });
});
