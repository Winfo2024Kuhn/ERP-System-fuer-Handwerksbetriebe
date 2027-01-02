import { fireEvent, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { OffenerPosten } from '../../../types';
import { KundenzahlungDialog } from './KundenzahlungDialog';

const rechnung: OffenerPosten = {
    id: 7, rechnungsnummer: 'RE-2027-001', rechnungsdatum: '2027-01-02', rechnungsbetrag: 1190, offenerBetrag: 1190,
    bezahlt: false, mahnung: false, projektKunde: 'Max Mustermann',
    skontoProzent: 2, skontoTage: 10, skontoFrist: '2027-01-12', betragMitSkonto: 1166.2,
};

function zeige(teil: Partial<OffenerPosten> = {}) {
    const onSpeichern = vi.fn(() => Promise.resolve(true));
    const onSchliessen = vi.fn();
    render(<KundenzahlungDialog rechnung={{ ...rechnung, ...teil }} speichert={false} onSpeichern={onSpeichern} onSchliessen={onSchliessen} />);
    return { onSpeichern, onSchliessen };
}

/** Datum über das Textfeld im Kalender setzen. */
function setzeDatum(deutsch: string) {
    fireEvent.click(screen.getByLabelText('Bezahlt am'));
    const feld = screen.getByPlaceholderText(/TT\.MM\.JJJJ/);
    fireEvent.change(feld, { target: { value: deutsch } });
    fireEvent.keyDown(feld, { key: 'Enter' });
}

beforeEach(() => vi.useFakeTimers({ toFake: ['Date'], now: new Date(2027, 0, 11, 9) }));
afterEach(() => vi.useRealTimers());

describe('KundenzahlungDialog', () => {
    it('zeigt in der Frist den Betrag mit Skonto und speichert ihn mit einem Klick', async () => {
        const { onSpeichern, onSchliessen } = zeige();
        expect(screen.getByLabelText('Bezahlt am')).toHaveFocus();
        expect(screen.getByLabelText('Bezahlt am')).toHaveTextContent('11.01.2027');
        expect(screen.getByText('So viel muss auf dem Konto sein')).toBeVisible();
        expect(screen.getByTestId('erwarteter-betrag')).toHaveTextContent('1.166,20 €');
        expect(screen.getByText(/Rechnung 1\.190,00\s€ − 2\s% Skonto 23,80\s€, Frist bis 12\.01\.2027/)).toBeVisible();
        expect(screen.queryByLabelText('Eingegangener Betrag')).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', { name: 'Stimmt, als bezahlt markieren' }));
        expect(onSpeichern).toHaveBeenCalledWith({ bezahltAm: '2027-01-11', gezahltBrutto: 1166.2, restErlassen: false });
        expect(onSchliessen).toHaveBeenCalled();
    });

    it('rechnet nach der Frist mit dem vollen Betrag', () => {
        vi.setSystemTime(new Date(2027, 0, 20, 9));
        zeige();
        expect(screen.getByTestId('erwarteter-betrag')).toHaveTextContent('1.190,00 €');
        expect(screen.getByText('Voller Betrag, die Skontofrist ist am 12.01.2027 abgelaufen.')).toBeVisible();
        setzeDatum('12.01.2027');
        expect(screen.getByTestId('erwarteter-betrag')).toHaveTextContent('1.166,20 €');
    });

    it('nennt ohne Skonto den Rechnungsbetrag und nach einer Gutschrift den Rest', () => {
        const ohne = { skontoProzent: null, skontoTage: null, skontoFrist: null, betragMitSkonto: null };
        zeige({ ...ohne, offenerBetrag: 1071, gutgeschrieben: 119 });
        expect(screen.getByTestId('erwarteter-betrag')).toHaveTextContent('1.071,00 €');
        expect(screen.getByText('Rest nach Gutschrift')).toBeVisible();
    });

    it('verlangt bei zu wenig Geld die Zusage, den Rest zu erlassen', async () => {
        vi.setSystemTime(new Date(2027, 0, 20, 9));
        const { onSpeichern } = zeige();
        await userEvent.click(screen.getByRole('button', { name: 'Anderer Betrag eingegangen' }));
        expect(screen.getByLabelText('Eingegangener Betrag')).toHaveValue('1190,00');
        await userEvent.click(screen.getByRole('button', { name: 'Mit Skonto' }));
        expect(screen.getByText(/Die Skontofrist ist am 12\.01\.2027 abgelaufen\. Es fehlen 23,80\s€\./)).toBeVisible();
        const speichern = screen.getByRole('button', { name: 'Als bezahlt markieren' });
        expect(speichern).toBeDisabled();
        expect(screen.getByText('Sonst lass die Rechnung offen.')).toBeVisible();

        await userEvent.click(screen.getByRole('checkbox', { name: 'Den Rest verlange ich nicht mehr' }));
        await userEvent.click(speichern);
        expect(onSpeichern).toHaveBeenCalledWith({ bezahltAm: '2027-01-20', gezahltBrutto: 1166.2, restErlassen: true });
    });

    it('nimmt die Zusage zurück, sobald sich der Betrag ändert', async () => {
        zeige();
        await userEvent.click(screen.getByRole('button', { name: 'Anderer Betrag eingegangen' }));
        const feld = screen.getByLabelText('Eingegangener Betrag');
        fireEvent.change(feld, { target: { value: '1000' } });
        await userEvent.click(screen.getByRole('checkbox', { name: 'Den Rest verlange ich nicht mehr' }));
        fireEvent.change(feld, { target: { value: '100' } });
        expect(screen.getByRole('checkbox', { name: 'Den Rest verlange ich nicht mehr' })).not.toBeChecked();
        expect(screen.getByText(/Es fehlen 1\.090,00\s€\./)).toBeVisible();
    });

    it('speichert bei einem falschen Betrag keinen Teil der Eingabe', async () => {
        const { onSpeichern } = zeige();
        await userEvent.click(screen.getByRole('button', { name: 'Anderer Betrag eingegangen' }));
        const feld = screen.getByLabelText('Eingegangener Betrag');
        await userEvent.clear(feld);
        await userEvent.type(feld, '1190,005');
        await userEvent.click(screen.getByRole('button', { name: 'Als bezahlt markieren' }));
        expect(onSpeichern).not.toHaveBeenCalled();
    });

    it('weist auf mehr Geld hin und speichert trotzdem', async () => {
        const { onSpeichern } = zeige();
        await userEvent.click(screen.getByRole('button', { name: 'Anderer Betrag eingegangen' }));
        fireEvent.change(screen.getByLabelText('Eingegangener Betrag'), { target: { value: '1195' } });
        expect(screen.getByText(/Mehr als der offene Betrag \(1\.190,00\s€\)/)).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: 'Als bezahlt markieren' }));
        expect(onSpeichern).toHaveBeenCalledWith({ bezahltAm: '2027-01-11', gezahltBrutto: 1195, restErlassen: false });
    });

    it('öffnet beim Bearbeiten das Betragsfeld nur bei Abweichung und zeigt den Abzug aufgeteilt', () => {
        zeige({
            bezahlt: true, bezahltAm: '2027-01-05', gezahltBrutto: 1100,
            abzugBrutto: 90, abzugNetto: 75.63, abzugSteuer: 14.37, abzugArt: 'NACHLASS',
        });
        expect(screen.getByRole('dialog', { name: 'Zahlung bearbeiten' })).toBeVisible();
        expect(screen.getByLabelText('Eingegangener Betrag')).toHaveValue('1100,00');
        expect(screen.getByRole('checkbox', { name: 'Den Rest verlange ich nicht mehr' })).toBeChecked();
        expect(screen.getByText(/Gespeichert: Nachlass 90,00\s€, davon Netto 75,63\s€ und Umsatzsteuer 14,37\s€\./)).toBeVisible();
        expect(screen.getByRole('button', { name: 'Speichern' })).toBeEnabled();
    });

    describe('nur das Datum einer gespeicherten Zahlung ändern', () => {
        beforeEach(() => vi.setSystemTime(new Date(2027, 0, 20, 9)));

        it('auf nach der Frist: der echte Geldeingang bleibt, der Rest muss erlassen werden', async () => {
            const { onSpeichern } = zeige({ bezahlt: true, bezahltAm: '2027-01-11', gezahltBrutto: 1166.2, abzugBrutto: 23.8, abzugArt: 'SKONTO' });
            expect(screen.queryByLabelText('Eingegangener Betrag')).not.toBeInTheDocument();
            setzeDatum('15.01.2027');
            expect(screen.getByLabelText('Eingegangener Betrag')).toHaveValue('1166,20');
            expect(screen.getByText(/Es fehlen 23,80\s€\./)).toBeVisible();
            expect(screen.getByRole('button', { name: 'Speichern' })).toBeDisabled();
            await userEvent.click(screen.getByRole('checkbox', { name: 'Den Rest verlange ich nicht mehr' }));
            await userEvent.click(screen.getByRole('button', { name: 'Speichern' }));
            expect(onSpeichern).toHaveBeenCalledWith({ bezahltAm: '2027-01-15', gezahltBrutto: 1166.2, restErlassen: true });
        });

        it('zurück in die Frist: der volle Betrag bleibt und der Unterschied steht da', async () => {
            const { onSpeichern } = zeige({ bezahlt: true, bezahltAm: '2027-01-15', gezahltBrutto: 1190 });
            setzeDatum('11.01.2027');
            expect(screen.getByLabelText('Eingegangener Betrag')).toHaveValue('1190,00');
            expect(screen.getByText(/^23,80\s€ mehr, als mit Skonto nötig war\.$/)).toBeVisible();
            await userEvent.click(screen.getByRole('button', { name: 'Speichern' }));
            expect(onSpeichern).toHaveBeenCalledWith({ bezahltAm: '2027-01-11', gezahltBrutto: 1190, restErlassen: false });
        });

        it('ohne gespeicherten Betrag gilt weiter der berechnete', () => {
            zeige({ bezahlt: true, bezahltAm: null, gezahltBrutto: null });
            setzeDatum('11.01.2027');
            expect(screen.getByTestId('erwarteter-betrag')).toHaveTextContent('1.166,20 €');
            expect(screen.queryByLabelText('Eingegangener Betrag')).not.toBeInTheDocument();
        });
    });

    it('speichert ein Zahldatum vor dem Rechnungsdatum aus der Kasse unverändert', async () => {
        const { onSpeichern } = zeige({ bezahlt: true, bezahltAm: '2026-12-30', gezahltBrutto: 1166.2 });
        await userEvent.click(screen.getByRole('button', { name: 'Speichern' }));
        expect(onSpeichern).toHaveBeenCalledWith({ bezahltAm: '2026-12-30', gezahltBrutto: 1166.2, restErlassen: false });
    });

    it('rät kein Datum, wenn es unbekannt ist', async () => {
        const { onSpeichern } = zeige({ bezahlt: true, bezahltAm: null, gezahltBrutto: null });
        await userEvent.click(screen.getByRole('button', { name: 'Speichern' }));
        expect(screen.getByText('Trag ein, wann das Geld gekommen ist.')).toBeVisible();
        expect(onSpeichern).not.toHaveBeenCalled();
    });

    it('fragt ohne bekannten Rechnungsbetrag gleich nach dem Betrag', () => {
        zeige({ rechnungsbetrag: undefined, offenerBetrag: null });
        expect(screen.getByLabelText('Eingegangener Betrag')).toHaveValue('');
        expect(screen.queryByTestId('erwarteter-betrag')).not.toBeInTheDocument();
    });
});
