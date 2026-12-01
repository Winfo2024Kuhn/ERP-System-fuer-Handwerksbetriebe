import { fireEvent, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { ErsatzHinweis } from './ErsatzHinweis';

// Nur Dummy-Daten: Belegnummern, keine Personen.

describe('ErsatzHinweis', () => {
    it('zeigt an der neuen Rechnung „Ersatz für …“ mit Info und öffnet die stornierte Rechnung', async () => {
        const onOeffnen = vi.fn();
        render(<ErsatzHinweis dok={{ ersatzFuerId: 14, ersatzFuerNummer: 'RE-2026-014' }} onOeffnen={onOeffnen} />);

        expect(screen.getByText(/Ersatz für/)).toBeInTheDocument();
        await userEvent.click(screen.getByRole('button', { name: 'RE-2026-014 im Editor öffnen' }));
        expect(onOeffnen).toHaveBeenCalledWith(14);

        await userEvent.click(screen.getByRole('button', { name: /Neue Rechnung aus stornierter Rechnung/ }));
        expect(await screen.findByText(/Es entsteht ein neuer Rechnungsentwurf mit eigener Nummer/)).toBeInTheDocument();
        expect(screen.getByText(/Wird der Entwurf gelöscht, lässt sich die stornierte Rechnung wieder als Vorlage nutzen/)).toBeInTheDocument();
    });

    it('zeigt an der stornierten Rechnung „Ersetzt durch …“ ohne Info', async () => {
        const onOeffnen = vi.fn();
        render(<ErsatzHinweis dok={{ ersetztDurchId: 20, ersetztDurchNummer: 'RE-2026-020' }} onOeffnen={onOeffnen} />);

        expect(screen.getByText(/Ersetzt durch/)).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /Neue Rechnung aus stornierter Rechnung/ })).not.toBeInTheDocument();
        await userEvent.click(screen.getByRole('button', { name: 'RE-2026-020 im Editor öffnen' }));
        expect(onOeffnen).toHaveBeenCalledWith(20);
    });

    it('zeigt nichts ohne Ersatz-Bezug', () => {
        const { container } = render(<ErsatzHinweis dok={{ ersatzFuerId: null, ersetztDurchId: null }} onOeffnen={vi.fn()} />);
        expect(container).toBeEmptyDOMElement();
    });

    it('gibt Klicks nicht an die Karte weiter (dort öffnen sie das Aktionsmenü)', () => {
        const karteKlick = vi.fn();
        const karteDoppel = vi.fn();
        render(
            <div onClick={karteKlick} onDoubleClick={karteDoppel}>
                <ErsatzHinweis dok={{ ersetztDurchId: 20, ersetztDurchNummer: 'RE-2026-020' }} onOeffnen={vi.fn()} />
            </div>,
        );
        const knopf = screen.getByRole('button', { name: 'RE-2026-020 im Editor öffnen' });
        fireEvent.click(knopf);
        fireEvent.doubleClick(knopf);

        expect(karteKlick).not.toHaveBeenCalled();
        expect(karteDoppel).not.toHaveBeenCalled();
    });
});
