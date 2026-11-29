import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { ZahlFeld } from './ZahlFeld';

function zeichne(onUebernehmen = vi.fn().mockResolvedValue(true), startWert = '4200') {
    render(<><ZahlFeld startWert={startWert} beschriftung="Betrag pro Jahr für Fahrzeuge" einheit="€" onUebernehmen={onUebernehmen} /><button>daneben</button></>);
    return { feld: screen.getByRole('textbox', { name: 'Betrag pro Jahr für Fahrzeuge' }), onUebernehmen };
}

describe('ZahlFeld', () => {
    it('übernimmt bei Enter', async () => {
        const { feld, onUebernehmen } = zeichne();
        await userEvent.clear(feld);
        await userEvent.type(feld, '5100,5{Enter}');
        expect(onUebernehmen).toHaveBeenCalledTimes(1);
        expect(onUebernehmen).toHaveBeenCalledWith('5100,5');
    });

    it('übernimmt beim Verlassen', async () => {
        const { feld, onUebernehmen } = zeichne();
        await userEvent.clear(feld);
        await userEvent.type(feld, '10');
        await userEvent.click(screen.getByRole('button', { name: 'daneben' }));
        expect(onUebernehmen).toHaveBeenCalledWith('10');
    });

    it('verwirft mit Escape und sendet nichts', async () => {
        const { feld, onUebernehmen } = zeichne();
        await userEvent.clear(feld);
        await userEvent.type(feld, '99{Escape}');
        expect(feld).toHaveValue('4200');
        await userEvent.tab();
        expect(onUebernehmen).not.toHaveBeenCalled();
    });

    it('sendet nichts, wenn sich nichts geändert hat oder eine 0 nur durchlaufen wurde', async () => {
        const ohneAenderung = zeichne();
        await userEvent.click(ohneAenderung.feld);
        await userEvent.tab();
        expect(ohneAenderung.onUebernehmen).not.toHaveBeenCalled();
    });

    it('leert eine 0 beim Fokus und stellt sie beim Verlassen ohne Eingabe wieder her', async () => {
        const { feld, onUebernehmen } = zeichne(undefined, '0');
        await userEvent.click(feld);
        expect(feld).toHaveValue('');
        await userEvent.tab();
        expect(feld).toHaveValue('0');
        expect(onUebernehmen).not.toHaveBeenCalled();
    });

    it('behält eine abgelehnte Eingabe und markiert das Feld', async () => {
        const { feld } = zeichne(vi.fn().mockResolvedValue(false));
        await userEvent.clear(feld);
        await userEvent.type(feld, '12,{Enter}');
        expect(feld).toHaveValue('12,');
        expect(feld).toHaveAttribute('aria-invalid', 'true');
    });
});
