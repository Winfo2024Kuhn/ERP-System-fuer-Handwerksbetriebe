import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import type { Eingangsrechnung } from './eingangsrechnung';
import { GezahltAnzeige } from './bezahlt/GezahltAnzeige';
import { AuswahlHaken, KopfAuswahlHaken } from './sammelueberweisung/AuswahlHaken';

const bezahlt = { id: 1, dokumentNummer: 'ER-1', bezahlt: true, betragBrutto: 1190, tatsaechlichGezahlt: 1166.2, gezahltBestaetigen: false } as Eingangsrechnung;

describe('GezahltAnzeige', () => {
    it('zeigt den abweichenden Betrag als Knopf zum Ändern', async () => {
        const onAendern = vi.fn();
        render(<GezahltAnzeige item={bezahlt} gesperrt={false} onAendern={onAendern} />);
        await userEvent.click(screen.getByRole('button', { name: /Gezahlten Betrag bearbeiten/ }));
        expect(screen.getByText(/gezahlt: 1\.166,20/)).toBeInTheDocument();
        expect(onAendern).toHaveBeenCalled();
    });

    it('bittet auffällig um Bestätigung bei automatisch bezahlten Rechnungen mit Skonto', () => {
        render(<GezahltAnzeige item={{ ...bezahlt, gezahltBestaetigen: true }} gesperrt={false} onAendern={vi.fn()} />);
        const knopf = screen.getByRole('button', { name: /Betrag bestätigen/ });
        expect(knopf).toHaveAttribute('title', expect.stringContaining('Weil Skonto möglich war'));
    });

    it('zeigt nichts bei vollem Betrag oder offener Rechnung', () => {
        const { container, rerender } = render(<GezahltAnzeige item={{ ...bezahlt, tatsaechlichGezahlt: 1190 }} gesperrt={false} onAendern={vi.fn()} />);
        expect(container).toBeEmptyDOMElement();
        rerender(<GezahltAnzeige item={{ ...bezahlt, bezahlt: false }} gesperrt={false} onAendern={vi.fn()} />);
        expect(container).toBeEmptyDOMElement();
    });

    it('zeigt bei Gutschriften weder „gezahlt“ noch „Betrag bestätigen“', () => {
        const gutschrift = { ...bezahlt, typ: 'GUTSCHRIFT', betragBrutto: -119, tatsaechlichGezahlt: -100, gezahltBestaetigen: true };
        const { container } = render(<GezahltAnzeige item={gutschrift} gesperrt={false} onAendern={vi.fn()} />);
        expect(container).toBeEmptyDOMElement();
    });
});

describe('AuswahlHaken', () => {
    it('lässt überweisbare Rechnungen ankreuzen', async () => {
        const onUmschalten = vi.fn();
        render(<AuswahlHaken nummer="ER-1" sperrgrund={null} gewaehlt={false} onUmschalten={onUmschalten} />);
        await userEvent.click(screen.getByRole('checkbox', { name: 'ER-1 für Überweisung auswählen' }));
        expect(onUmschalten).toHaveBeenCalled();
    });

    it('sperrt mit Grund', () => {
        render(<AuswahlHaken nummer="ER-2" sperrgrund="Noch nicht genehmigt" gewaehlt={false} onUmschalten={vi.fn()} />);
        const haken = screen.getByRole('checkbox', { name: 'ER-2 für Überweisung auswählen' });
        expect(haken).toBeDisabled();
        expect(haken).toHaveAccessibleDescription('Noch nicht genehmigt');
    });

    it('Kopf-Haken zeigt Teilauswahl und sperrt ohne überweisbare Rechnungen', () => {
        const { rerender } = render(<KopfAuswahlHaken zustand="teil" ueberweisbar={3} onUmschalten={vi.fn()} />);
        const kopf = screen.getByRole('checkbox', { name: 'Alle überweisbaren Rechnungen auswählen' });
        expect((kopf as HTMLInputElement).indeterminate).toBe(true);
        rerender(<KopfAuswahlHaken zustand="keine" ueberweisbar={0} onUmschalten={vi.fn()} />);
        expect(kopf).toBeDisabled();
        expect(kopf).toHaveAccessibleDescription('Keine Rechnung kann gerade überwiesen werden.');
    });
});
