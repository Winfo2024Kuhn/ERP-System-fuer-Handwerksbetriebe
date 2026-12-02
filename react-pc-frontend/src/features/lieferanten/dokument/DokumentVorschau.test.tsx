import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { DokumentVorschau } from './DokumentVorschau';

describe('DokumentVorschau', () => {
    it('bettet nur blob:-Adressen ein', () => {
        render(<DokumentVorschau pdfBlobUrl="blob:http://localhost/abc" pdfFehler={null} />);
        expect(screen.getByTitle('PDF Vorschau')).toHaveAttribute('src', 'blob:http://localhost/abc');
    });

    it('bettet keine fremden oder gefährlichen Adressen ein', () => {
        const { rerender } = render(<DokumentVorschau pdfBlobUrl="javascript:alert(1)" pdfFehler={null} />);
        expect(screen.queryByTitle('PDF Vorschau')).not.toBeInTheDocument();
        rerender(<DokumentVorschau pdfBlobUrl="https://example.com/x.pdf" pdfFehler={null} />);
        expect(screen.queryByTitle('PDF Vorschau')).not.toBeInTheDocument();
    });
});
