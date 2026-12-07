import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { ToastProvider } from '../../../components/ui/toast';
import type { LieferantDokument } from '../../../types';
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

    it('zeigt über dem PDF einer E-Rechnung das Kennzeichen und den Download der Original-XML', () => {
        const dokument = {
            id: 42, typ: 'RECHNUNG', originalDateiname: 'RE-4711.xml', uploadDatum: '2026-11-02T08:00:00',
            projektAnteile: [], verknuepfteDokumente: [],
            originalXmlUrl: '/api/lieferanten/7/dokumente/42/original-xml', lesefassung: true,
        } as LieferantDokument;
        render(<ToastProvider><DokumentVorschau pdfBlobUrl="blob:http://localhost/abc" pdfFehler={null} dokument={dokument} /></ToastProvider>);
        expect(screen.getByText('E-Rechnung · Lesefassung')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Original-XML herunterladen' })).toHaveTextContent('Original-XML herunterladen');
        expect(screen.getByTitle('PDF Vorschau')).toBeInTheDocument();
    });

    it('zeigt bei einem Beleg ohne XML kein Kennzeichen', () => {
        const dokument = { id: 42, typ: 'RECHNUNG', originalDateiname: 'RE-4711.pdf', uploadDatum: '2026-11-02T08:00:00', projektAnteile: [], verknuepfteDokumente: [] } as LieferantDokument;
        render(<DokumentVorschau pdfBlobUrl="blob:http://localhost/abc" pdfFehler={null} dokument={dokument} />);
        expect(screen.queryByText(/E-Rechnung/)).not.toBeInTheDocument();
    });
});
