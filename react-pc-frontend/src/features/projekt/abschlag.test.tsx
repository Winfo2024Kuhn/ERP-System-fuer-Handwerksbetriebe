import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { AbschlagEingabe } from './AbschlagEingabe';
import { abschlagNetto } from './abschlagRechnung';

describe('abschlagNetto', () => {
    it('nimmt Netto, rechnet Brutto mit dem Satz der nächsten Rechnung und Prozent von der Auftragssumme', () => {
        expect(abschlagNetto('netto', '1000', 5000, 0.19)).toBe(1000);
        expect(abschlagNetto('brutto', '1190', 5000, 0.19)).toBeCloseTo(1000, 6);
        expect(abschlagNetto('brutto', '1000', 5000, 0)).toBe(1000);
        expect(abschlagNetto('prozent', '30', 5000, 0.19)).toBe(1500);
    });

    it('ist 0, solange nichts Gültiges dasteht oder der Satz für Brutto fehlt', () => {
        expect(abschlagNetto('netto', '', 5000, 0.19)).toBe(0);
        expect(abschlagNetto('netto', '-5', 5000, 0.19)).toBe(0);
        expect(abschlagNetto('brutto', '1190', 5000, undefined)).toBe(0);
    });
});

describe('AbschlagEingabe', () => {
    const basis = { modus: 'netto' as const, eingabe: '', netto: 0, steuersatz: 0.19, restbetrag: 5000, onModus: vi.fn(), onEingabe: vi.fn() };
    const knoepfe = () => screen.getAllByRole('button').map(b => b.textContent);

    it('bietet mit Umsatzsteuer Netto, Brutto und Prozent an', async () => {
        const onModus = vi.fn();
        render(<AbschlagEingabe {...basis} onModus={onModus} modus="prozent" eingabe="30" netto={1500} />);
        expect(knoepfe()).toEqual(['Netto absolut', 'Brutto absolut', 'Prozentual']);
        expect(screen.getByText(/= 1\.500,00\s€ netto/)).toBeInTheDocument();
        await userEvent.click(screen.getByRole('button', { name: 'Brutto absolut' }));
        expect(onModus).toHaveBeenCalledWith('brutto');
    });

    it('bietet ohne Umsatzsteuer nur Betrag und Prozent an', () => {
        render(<AbschlagEingabe {...basis} steuersatz={0} modus="prozent" eingabe="30" netto={960} />);
        expect(knoepfe()).toEqual(['Betrag', 'Prozentual']);
        expect(screen.getByText(/^= 960,00\s€$/)).toBeInTheDocument();
        expect(screen.queryByText(/netto|brutto/i)).not.toBeInTheDocument();
    });

    it('lässt „Brutto“ weg, wenn der Satz nicht geladen ist', () => {
        render(<AbschlagEingabe {...basis} steuersatz={undefined} />);
        expect(knoepfe()).toEqual(['Netto absolut', 'Prozentual']);
    });

    it('warnt, wenn der Betrag über dem Restbetrag liegt', () => {
        render(<AbschlagEingabe {...basis} eingabe="6000" netto={6000} />);
        expect(screen.getByText(/übersteigt den verfügbaren Restbetrag/)).toBeInTheDocument();
    });
});
