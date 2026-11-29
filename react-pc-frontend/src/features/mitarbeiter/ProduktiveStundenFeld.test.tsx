import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useState } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { ProduktiveStundenFeld, PRODUKTIVE_STUNDEN_FELD_ID } from './ProduktiveStundenFeld';

function Rahmen({ start, onAenderung }: { start: string; onAenderung?: (wert: string) => void }) {
    const [wert, setWert] = useState(start);
    return <ProduktiveStundenFeld wert={wert} onChange={neu => { setWert(neu); onAenderung?.(neu); }} />;
}

describe('ProduktiveStundenFeld', () => {
    it('zeigt Feld, Einheit und Info-Knopf', () => {
        render(<Rahmen start="30" />);
        const feld = screen.getByRole('textbox', { name: /Produktive Stunden pro Woche/ });
        expect(feld).toHaveValue('30');
        expect(feld).toHaveAttribute('id', PRODUKTIVE_STUNDEN_FELD_ID);
        expect(screen.getByRole('button', { name: 'Mehr zu: Produktive Stunden pro Woche' })).toBeVisible();
    });

    it('meldet jede Eingabe als Text mit Dezimalkomma', async () => {
        const onAenderung = vi.fn();
        render(<Rahmen start="" onAenderung={onAenderung} />);
        await userEvent.type(screen.getByRole('textbox', { name: /Produktive Stunden pro Woche/ }), '37,5');
        expect(onAenderung).toHaveBeenLastCalledWith('37,5');
    });

    it('erklärt ein leeres Feld', () => {
        render(<Rahmen start="" />);
        expect(screen.getByText(/Leer lassen: Der Stundensatz-Rechner nimmt 8 Std\. pro Werktag/)).toBeVisible();
    });

    it('setzt den Fokus, wenn ein Link auf das Feld zeigt', () => {
        const scroll = vi.fn();
        Element.prototype.scrollIntoView = scroll;
        const erledigt = vi.fn();
        render(<ProduktiveStundenFeld wert="" onChange={vi.fn()} fokus onFokusGesetzt={erledigt} />);
        expect(screen.getByRole('textbox', { name: /Produktive Stunden pro Woche/ })).toHaveFocus();
        expect(scroll).toHaveBeenCalled();
        expect(erledigt).toHaveBeenCalledTimes(1);
    });
});
