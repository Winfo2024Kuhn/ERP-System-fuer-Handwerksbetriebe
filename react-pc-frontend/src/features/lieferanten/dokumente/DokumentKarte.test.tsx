import { render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../../components/ui/toast';
import type { LieferantDokument } from '../../../types';
import { DokumentKarte } from './DokumentKarte';

const dokument = (teil: Partial<LieferantDokument>): LieferantDokument => ({
    id: 42, typ: 'RECHNUNG', originalDateiname: 'RE-4711.xml', uploadDatum: '2026-11-02T08:00:00',
    geschaeftsdaten: { dokumentNummer: 'RE-4711', dokumentDatum: '2026-11-01', betragBrutto: 119 },
    projektAnteile: [], verknuepfteDokumente: [], ...teil,
} as LieferantDokument);

const zeige = (dok: LieferantDokument) => render(
    <ToastProvider><DokumentKarte dokument={dok} onBearbeiten={vi.fn()} onNavigate={vi.fn()} suchbegriff="" /></ToastProvider>,
);

describe('DokumentKarte – E-Rechnung', () => {
    it('kennzeichnet einen Beleg mit Lesefassung und bietet die Original-XML an', () => {
        zeige(dokument({ originalXmlUrl: '/api/lieferanten/7/dokumente/42/original-xml', lesefassung: true }));
        expect(screen.getByText('E-Rechnung · Lesefassung')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Original-XML zu Rechnung RE-4711 herunterladen' })).toBeInTheDocument();
    });

    it('zeigt bei Belegen ohne XML und bei alten Antworten ohne die Felder kein Kennzeichen', () => {
        zeige(dokument({}));
        expect(screen.queryByText(/E-Rechnung/)).not.toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /Original-XML/ })).not.toBeInTheDocument();
    });
});
