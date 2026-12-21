import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import type { Eingangsrechnung } from '../eingangsrechnung';
import { BezahltDialog } from './BezahltDialog';

const rechnung = {
    id: 11, lieferantName: 'Musterstahl GmbH', dokumentNummer: 'ER-2026-011', betragBrutto: 1190,
    skontoProzent: 2, skontoFrist: '2026-12-28', skontoAbgelaufen: false, vorschlagGezahltBrutto: 1166.2, betragMitSkonto: 1166.2,
    tatsaechlichGezahlt: null, bezahlt: false, gezahltBestaetigen: false,
} as Eingangsrechnung;

function zeige(teil: Partial<Eingangsrechnung> = {}, modus: 'bezahlt' | 'aendern' = 'bezahlt') {
    const onSpeichern = vi.fn().mockResolvedValue(true);
    const onSchliessen = vi.fn();
    render(<BezahltDialog rechnung={{ ...rechnung, ...teil }} modus={modus} speichert={false} onSpeichern={onSpeichern} onSchliessen={onSchliessen} />);
    return { onSpeichern, onSchliessen, feld: () => screen.getByRole('textbox', { name: /Gezahlter Betrag/ }) };
}

describe('BezahltDialog', () => {
    it('ist mit dem Vorschlag belegt und zeigt Skonto mit Schnellwahl', async () => {
        const { onSpeichern, onSchliessen, feld } = zeige();
        expect(screen.getByRole('dialog', { name: 'Wie viel hast du bezahlt?' })).toBeInTheDocument();
        expect(feld()).toHaveValue('1166,20');
        expect(screen.getByText('Rechnungsbetrag 1.190,00 €', { normalizer: t => t.replace(/\s+/g, ' ').trim() }).parentElement).toHaveTextContent('Rechnungsbetrag 1.190,00 € · mit 2 % Skonto 1.166,20 €');
        expect(screen.getByRole('button', { name: /Mit Skonto/ })).toHaveAttribute('aria-pressed', 'true');

        await userEvent.click(screen.getByRole('button', { name: /Voller Betrag/ }));
        expect(feld()).toHaveValue('1190,00');
        expect(screen.getByRole('button', { name: /Voller Betrag/ })).toHaveAttribute('aria-pressed', 'true');

        await userEvent.click(screen.getByRole('button', { name: 'Als bezahlt markieren' }));
        expect(onSpeichern).toHaveBeenCalledWith(1190);
        expect(onSchliessen).toHaveBeenCalled();
    });

    it('speichert ohne Betrag nicht und sagt warum', async () => {
        const { onSpeichern, feld } = zeige();
        await userEvent.clear(feld());
        await userEvent.click(screen.getByRole('button', { name: 'Als bezahlt markieren' }));
        expect(screen.getByRole('alert')).toHaveTextContent('Bitte gib einen Betrag über 0 € ein.');
        expect(onSpeichern).not.toHaveBeenCalled();
        expect(feld()).toHaveFocus();
    });

    it('weist auf einen Betrag über dem Rechnungsbetrag hin und speichert trotzdem', async () => {
        const { onSpeichern, feld } = zeige();
        await userEvent.clear(feld());
        await userEvent.type(feld(), '1205,50');
        expect(screen.getByText(/Mehr als der Rechnungsbetrag/)).toBeInTheDocument();
        await userEvent.keyboard('{Enter}');
        expect(onSpeichern).toHaveBeenCalledWith(1205.5);
    });

    it('zeigt ohne Skonto keine Schnellwahl', () => {
        zeige({ skontoProzent: null, vorschlagGezahltBrutto: 1190 });
        expect(screen.queryByRole('button', { name: /Mit Skonto/ })).not.toBeInTheDocument();
    });

    it('ändert den Betrag einer bezahlten Rechnung und bittet bei Automatik um Bestätigung', async () => {
        const { onSpeichern, feld } = zeige({ bezahlt: true, tatsaechlichGezahlt: 1166.2, gezahltBestaetigen: true }, 'aendern');
        expect(feld()).toHaveValue('1166,20');
        expect(screen.getByText(/automatisch als bezahlt markiert/)).toBeInTheDocument();
        await userEvent.click(screen.getByRole('button', { name: 'Betrag bestätigen' }));
        expect(onSpeichern).toHaveBeenCalledWith(1166.2);
    });

    it('nennt beim abgelaufenen Skonto die Frist', () => {
        zeige({ skontoAbgelaufen: true, vorschlagGezahltBrutto: 1190 });
        expect(screen.getByText('Skontofrist ist am 28.12.2026 abgelaufen.')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: /Voller Betrag/ })).toHaveAttribute('aria-pressed', 'true');
    });
});
