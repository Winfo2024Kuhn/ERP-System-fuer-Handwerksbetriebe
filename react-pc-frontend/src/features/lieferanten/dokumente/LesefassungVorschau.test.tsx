import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { LesefassungVorschau } from './LesefassungVorschau';

const stand = (teil: Partial<Parameters<typeof LesefassungVorschau>[0]['stand']>) => ({ aktiv: true, laedt: false, url: null, fehler: null, ...teil });

describe('LesefassungVorschau', () => {
    it('zeigt beim Laden einen Platzhalter mit Text', () => {
        render(<LesefassungVorschau stand={stand({ laedt: true })} />);
        expect(screen.getByRole('status')).toHaveTextContent('Lesefassung wird erzeugt …');
        expect(screen.queryByTitle('PDF Vorschau')).not.toBeInTheDocument();
        expect(screen.getByText('E-Rechnung · Lesefassung')).toBeInTheDocument();
    });

    it('sagt bei einem Fehler, dass es keine Vorschau gibt', () => {
        render(<LesefassungVorschau stand={stand({ fehler: 'Die Datei ist keine lesbare E-Rechnung.' })} />);
        expect(screen.getByRole('alert')).toHaveTextContent('Für diese Datei gibt es keine Vorschau.');
        expect(screen.queryByRole('status')).not.toBeInTheDocument();
        expect(screen.queryByText('E-Rechnung · Lesefassung')).not.toBeInTheDocument();
    });

    it('bettet die fertige Lesefassung ein, aber nur als blob:-Adresse', () => {
        const { rerender } = render(<LesefassungVorschau stand={stand({ url: 'blob:http://localhost/abc' })} />);
        expect(screen.getByTitle('PDF Vorschau')).toHaveAttribute('src', 'blob:http://localhost/abc');
        expect(screen.queryByRole('status')).not.toBeInTheDocument();
        rerender(<LesefassungVorschau stand={stand({ url: 'javascript:alert(1)' })} />);
        expect(screen.queryByTitle('PDF Vorschau')).not.toBeInTheDocument();
        rerender(<LesefassungVorschau stand={stand({ url: 'https://fremd.invalid/x.pdf' })} />);
        expect(screen.queryByTitle('PDF Vorschau')).not.toBeInTheDocument();
    });
});
