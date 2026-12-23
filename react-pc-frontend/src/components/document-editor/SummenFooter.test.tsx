import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { SummenFooter } from './SummenFooter';
import { KLEINUNTERNEHMER, REGEL } from './steuer/steuerTestHilfe';

const basis = { nettosumme: 100, blockCount: 1, dokumentTypLabel: 'Gutschrift', datum: '2026-10-20', isLocked: true, steuer: REGEL };

describe('SummenFooter', () => {
    it('weist bei einer Gutschrift darauf hin, dass sie als Minus gebucht wird – die Summe bleibt positiv', () => {
        render(<SummenFooter {...basis} istGutschrift />);
        expect(screen.getByText('Wird als Gutschrift (Minus) gebucht')).toBeInTheDocument();
        expect(screen.getByText('Gutschrift')).toBeInTheDocument();
        expect(screen.getByText(/^100,00 €$/)).toBeInTheDocument();
    });

    it('zeigt den Hinweis bei anderen Dokumenten nicht', () => {
        render(<SummenFooter {...basis} dokumentTypLabel="Rechnung" />);
        expect(screen.queryByText('Wird als Gutschrift (Minus) gebucht')).not.toBeInTheDocument();
    });

    it('mit Umsatzsteuer: Netto, MwSt und Brutto, auf Cent gerundet wie im PDF', () => {
        render(<SummenFooter {...basis} nettosumme={42.5} />);
        expect(screen.getByTestId('summenzeile')).toHaveTextContent(/Netto:42,50 €MwSt 19\s%:8,08 €Brutto:50,58 €/);
    });

    it.each([
        [0.16, /MwSt 16\s%:16,00 €Brutto:116,00 €/],
        [0.1353, /MwSt 13,53\s%:13,53 €Brutto:113,53 €/],
    ])('nennt bei alten Belegen den echten Satz (%s)', (satz, text) => {
        render(<SummenFooter {...basis} steuer={{ ...REGEL, satz }} />);
        expect(screen.getByTestId('summenzeile')).toHaveTextContent(text);
    });

    it('Kleinunternehmer: nur „Gesamt“ mit dem kurzen Vermerk, 3.200 € bleiben 3.200 €', () => {
        render(<SummenFooter {...basis} nettosumme={3200} steuer={KLEINUNTERNEHMER} />);
        const zeile = screen.getByTestId('summenzeile');
        expect(zeile).toHaveTextContent(/Gesamt:3\.200,00 €/);
        expect(zeile).toHaveTextContent('ohne Umsatzsteuer (§ 19 UStG)');
        expect(zeile).not.toHaveTextContent(/Netto|MwSt|Brutto/);
    });

    it('Kleinunternehmer mit Rabatt: Summe, Rabatt und Gesamt nach Rabatt', () => {
        render(<SummenFooter {...basis} nettosumme={1000} globalRabatt={10} steuer={KLEINUNTERNEHMER} />);
        expect(screen.getByTestId('summenzeile')).toHaveTextContent(/Summe:1\.000,00 €−10%Gesamt:900,00 €/);
    });

    it('zeigt keine Beträge, solange die Umsatzsteuer lädt oder nicht geladen werden konnte', () => {
        const { rerender } = render(<SummenFooter {...basis} steuer={null} />);
        expect(screen.getByText('Summe wird geladen …')).toBeInTheDocument();
        expect(screen.getByTestId('summenzeile')).not.toHaveTextContent('€');

        rerender(<SummenFooter {...basis} steuer={null} steuerFehler />);
        expect(screen.getByText('Summe fehlt: Umsatzsteuer nicht geladen')).toBeInTheDocument();
    });

    describe('Leistungsdatum', () => {
        it('steht nur da, wenn der Editor es übergibt', () => {
            render(<SummenFooter {...basis} />);
            expect(screen.queryByText('Leistungsdatum:')).not.toBeInTheDocument();
        });

        it('öffnet auf Klick die Auswahl an seiner Stelle', async () => {
            const onOeffnen = vi.fn();
            render(<SummenFooter {...basis} isLocked={false} leistung={{ wert: { von: '2026-12-01', bis: '2026-12-15' }, onOeffnen }} />);
            await userEvent.click(screen.getByRole('button', { name: 'Leistungsdatum: 01.12.2026 bis 15.12.2026' }));
            expect(onOeffnen).toHaveBeenCalledWith(expect.objectContaining({ bottom: expect.any(Number) }));
        });

        it('ohne Eintrag: „Datum wählen“', () => {
            render(<SummenFooter {...basis} leistung={{ wert: { von: null, bis: null }, onOeffnen: vi.fn() }} />);
            expect(screen.getByRole('button', { name: 'Leistungsdatum: Datum wählen' })).toBeInTheDocument();
        });

        it('gesperrt: nur Text', () => {
            const { rerender } = render(<SummenFooter {...basis} leistung={{ wert: { von: '2026-12-15', bis: null } }} />);
            expect(screen.getByText('15.12.2026')).toBeInTheDocument();
            expect(screen.queryByRole('button', { name: /Leistungsdatum/ })).not.toBeInTheDocument();
            rerender(<SummenFooter {...basis} leistung={{ wert: { von: null, bis: null } }} />);
            expect(screen.getByText('nicht eingetragen')).toBeInTheDocument();
        });
    });
});
