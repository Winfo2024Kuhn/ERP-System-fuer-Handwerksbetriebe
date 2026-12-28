import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { bankWeg } from './bankWeg';
import type { Eingangsrechnung } from './eingangsrechnung';
import { EingangsrechnungZeile } from './EingangsrechnungZeile';

const NEU = 'Neue Bankverbindung – bitte beim Lieferanten telefonisch prüfen';
const rechnung = {
    id: 11, dokumentId: 21, lieferantId: 31, lieferantName: 'Musterstahl GmbH', dokumentNummer: 'ER-2026-011',
    dokumentDatum: '2026-12-01', zahlungsziel: '2026-12-31', betragNetto: 100, betragBrutto: 119, bezahlt: false,
    genehmigt: true, darfGenehmigen: true, ueberweisungSperrgrund: null, fehlendeAngaben: [],
} as unknown as Eingangsrechnung;

function zeige(teil: Partial<Eingangsrechnung>) {
    render(
        <MemoryRouter><table><tbody>
            <EingangsrechnungZeile
                item={{ ...rechnung, ...teil }} inArbeit={false} canApprove oeffnet={false}
                onLieferant={vi.fn()} onOeffnen={vi.fn()} onBezahlt={vi.fn()} onGenehmigt={vi.fn()} onGezahltAendern={vi.fn()}
                auswahl={{ gewaehlt: false, onUmschalten: vi.fn() }}
            />
        </tbody></table></MemoryRouter>,
    );
}
const link = (name: string) => screen.getByRole('link', { name: `${name} (Musterstahl GmbH)` });

describe('bankWeg', () => {
    it.each([
        ['Keine Bankverbindung beim Lieferanten', 'Bankverbindung hinterlegen'],
        ['Bankverbindung noch nicht bestätigt', 'Bankverbindung prüfen'],
        ['Rechnung nennt eine deaktivierte Bankverbindung', 'Bankverbindung prüfen'],
        ['Mehrere Bankverbindungen – bitte eine als Standard festlegen', 'Standard festlegen'],
    ])('zeigt „%s“ in der Zeile mit dem Weg „%s“', (grund, aktion) => {
        expect(bankWeg({ ...rechnung, ueberweisungSperrgrund: grund })).toEqual({ grund, aktion });
    });

    it('bietet ohne Bank-Thema, bei bezahlten Rechnungen und ohne Lieferant nichts an', () => {
        expect(bankWeg(rechnung)).toBeNull();
        expect(bankWeg({ ...rechnung, ueberweisungSperrgrund: 'Noch nicht genehmigt', fehlendeAngaben: ['Zahlungsziel fehlt'] })).toBeNull();
        expect(bankWeg({ ...rechnung, bezahlt: true, fehlendeAngaben: [NEU] })).toBeNull();
        expect(bankWeg({ ...rechnung, lieferantId: null as unknown as number, fehlendeAngaben: [NEU] })).toBeNull();
    });
});

describe('Zeile der Eingangsrechnung', () => {
    it('führt bei neuer IBAN zu den Bankdaten des Lieferanten, ohne den Grund doppelt zu nennen', () => {
        zeige({ fehlendeAngaben: [NEU], ueberweisungSperrgrund: 'Bankverbindung noch nicht bestätigt' });
        expect(link('Bankverbindung prüfen')).toHaveAttribute('href', '/lieferanten?lieferantId=31&tab=bankverbindungen');
        expect(screen.getByText(NEU)).toBeInTheDocument();
        // Nur noch für Screenreader am Haken, nicht ein zweites Mal sichtbar.
        expect(screen.getByText('Bankverbindung noch nicht bestätigt')).toHaveClass('sr-only');
    });

    it('macht den Sperrgrund in der Zeile lesbar', () => {
        zeige({ ueberweisungSperrgrund: 'Keine Bankverbindung beim Lieferanten' });
        expect(screen.getAllByText('Keine Bankverbindung beim Lieferanten').some(e => !e.classList.contains('sr-only'))).toBe(true);
        expect(link('Bankverbindung hinterlegen')).toBeInTheDocument();
    });

    it('zeigt ohne Bank-Thema keinen Link', () => {
        zeige({ ueberweisungSperrgrund: 'Noch nicht genehmigt' });
        expect(screen.queryByRole('link')).not.toBeInTheDocument();
    });
});
