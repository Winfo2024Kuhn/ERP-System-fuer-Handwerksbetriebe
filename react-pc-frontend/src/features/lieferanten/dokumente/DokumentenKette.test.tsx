import { render, screen, within } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../../components/ui/toast';
import { ConfirmProvider } from '../../../components/ui/confirm-dialog';
import type { LieferantDokument, LieferantDokumentenKette } from '../../../types';
import { DokumentenKette } from './DokumentenKette';

const XML_URL = '/api/lieferanten/7/dokumente/42/original-xml';

const dokument = (teil: Partial<LieferantDokument>): LieferantDokument => ({
    id: 42, typ: 'RECHNUNG', originalDateiname: 'RE-4711.pdf', uploadDatum: '2026-11-02T08:00:00',
    geschaeftsdaten: { dokumentNummer: 'RE-4711', dokumentDatum: '2026-11-01', betragBrutto: 119 },
    projektAnteile: [], verknuepfteDokumente: [], ...teil,
} as LieferantDokument);

const lieferschein = dokument({
    id: 41, typ: 'LIEFERSCHEIN', originalDateiname: 'LS-100.pdf',
    geschaeftsdaten: { dokumentNummer: 'LS-100', dokumentDatum: '2026-10-28' },
    verknuepfteDokumente: [{ id: 42, typ: 'RECHNUNG', dokumentNummer: 'RE-4711' }],
} as Partial<LieferantDokument>);

const zeige = (rechnung: LieferantDokument) => {
    const kette: LieferantDokumentenKette = { id: 'k1', dokumente: [lieferschein, rechnung], hauptDokumentNummer: 'RE-4711' };
    const onBearbeiten = vi.fn();
    render(
        <ToastProvider>
            <ConfirmProvider>
                <DokumentenKette
                    kette={kette}
                    onBearbeiten={onBearbeiten}
                    onNavigate={vi.fn()}
                    onDokumentHinzufuegen={vi.fn()}
                    positionsTreffer={new Map()}
                    suchbegriff=""
                />
            </ConfirmProvider>
        </ToastProvider>,
    );
    return { onBearbeiten, liste: screen.getByRole('list', { name: 'Belege der Kette RE-4711' }) };
};

describe('DokumentenKette – E-Rechnung in der Zeile', () => {
    it('zeigt an der E-Rechnung Kennzeichen und XML-Download, ohne das Dokument zu öffnen', () => {
        const { liste, onBearbeiten } = zeige(dokument({ originalXmlUrl: XML_URL, lesefassung: true }));

        expect(within(liste).getByText('E-Rechnung · Lesefassung')).toBeInTheDocument();
        const download = within(liste).getByRole('button', { name: 'Original-XML zu Rechnung RE-4711 herunterladen' });
        // Der Knopf liegt außerhalb der Klickfläche der Zeile (kein Knopf im Knopf).
        expect(download.parentElement?.closest('button')).toBeNull();
        expect(onBearbeiten).not.toHaveBeenCalled();
        // Nur die E-Rechnung bekommt das Kennzeichen, der Lieferschein nicht.
        expect(within(liste).getAllByText(/E-Rechnung/)).toHaveLength(1);
    });

    it('nennt eine E-Rechnung mit PDF ohne das Wort Lesefassung', () => {
        const { liste } = zeige(dokument({ originalXmlUrl: XML_URL, lesefassung: false }));

        expect(within(liste).getByText('E-Rechnung')).toBeInTheDocument();
        expect(within(liste).queryByText(/Lesefassung/)).not.toBeInTheDocument();
    });

    it('zeigt ohne XML kein Kennzeichen', () => {
        const { liste } = zeige(dokument({ originalXmlUrl: null }));

        expect(within(liste).queryByText(/E-Rechnung/)).not.toBeInTheDocument();
        expect(within(liste).queryByRole('button', { name: /Original-XML/ })).not.toBeInTheDocument();
    });
});
