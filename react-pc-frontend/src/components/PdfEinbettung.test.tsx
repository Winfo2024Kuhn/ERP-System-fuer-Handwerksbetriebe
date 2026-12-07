import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { PdfEinbettung } from './PdfEinbettung';

describe('PdfEinbettung', () => {
    it('bettet nur blob:-Adressen ein und springt auf die Seite', () => {
        const { rerender } = render(<PdfEinbettung url="blob:http://localhost/abc" fehler={null} />);
        expect(screen.getByTitle('PDF Vorschau')).toHaveAttribute('src', 'blob:http://localhost/abc');
        rerender(<PdfEinbettung url="blob:http://localhost/abc" fehler={null} seite={3} />);
        expect(screen.getByTitle('PDF Vorschau')).toHaveAttribute('src', 'blob:http://localhost/abc#page=3');
    });

    it('bettet keine fremden oder gefährlichen Adressen ein', () => {
        const { rerender } = render(<PdfEinbettung url="javascript:alert(1)" fehler={null} />);
        expect(screen.queryByTitle('PDF Vorschau')).not.toBeInTheDocument();
        rerender(<PdfEinbettung url="https://example.com/x.pdf" fehler={null} />);
        expect(screen.queryByTitle('PDF Vorschau')).not.toBeInTheDocument();
    });

    it('zeigt Laden und Fehler unterschiedlich', () => {
        const { rerender } = render(<PdfEinbettung url={null} fehler={null} />);
        expect(screen.getByText('PDF wird geladen …')).toBeVisible();
        rerender(<PdfEinbettung url={null} fehler="Die PDF konnte nicht geladen werden." />);
        expect(screen.getByRole('alert')).toHaveTextContent('Die PDF konnte nicht geladen werden.');
    });
});
