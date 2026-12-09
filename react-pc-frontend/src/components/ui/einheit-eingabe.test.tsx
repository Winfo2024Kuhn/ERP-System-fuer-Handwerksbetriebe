import { useState } from 'react';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { EinheitEingabe } from './einheit-eingabe';

function Rahmen({ start = '', onAendern }: { start?: string; onAendern?: (wert: string) => void }) {
    const [wert, setWert] = useState(start);
    return (
        <>
            <label htmlFor="einheit">Einheit</label>
            <EinheitEingabe id="einheit" value={wert} onChange={(neu) => { setWert(neu); onAendern?.(neu); }} />
            <button type="button">Weiter</button>
        </>
    );
}

describe('EinheitEingabe', () => {
    it('ist ein Textfeld mit Vorschlagsliste, Platzhalter und Grenze von 20 Zeichen', () => {
        render(<Rahmen />);
        const feld = screen.getByRole('combobox', { name: 'Einheit' });
        expect(feld.tagName).toBe('INPUT');
        expect(feld).toHaveAttribute('maxLength', '20');
        expect(feld).toHaveAttribute('placeholder', 'z. B. m, Std, km');
        expect(feld).toHaveAttribute('aria-autocomplete', 'list');
        expect(feld).toHaveAttribute('aria-expanded', 'false');
    });

    it('nimmt eine eigene Einheit an, die in keiner Liste steht', async () => {
        const user = userEvent.setup();
        const onAendern = vi.fn();
        render(<Rahmen onAendern={onAendern} />);
        const feld = screen.getByRole('combobox', { name: 'Einheit' });
        await user.type(feld, 'Sack');
        expect(feld).toHaveValue('Sack');
        expect(onAendern).toHaveBeenLastCalledWith('Sack');
        // Kein Treffer: keine leere Liste stehen lassen.
        expect(screen.queryByRole('listbox')).toBeNull();
        await user.tab();
        expect(feld).toHaveValue('Sack');
    });

    it('zeigt beim Klick alle Vorschläge mit Beschreibung und übernimmt einen per Maus', async () => {
        const user = userEvent.setup();
        render(<Rahmen start="m" />);
        const feld = screen.getByRole('combobox', { name: 'Einheit' });
        await user.click(feld);
        expect(feld).toHaveAttribute('aria-expanded', 'true');
        const liste = screen.getByRole('listbox', { name: 'Vorschläge für die Einheit' });
        expect(liste.querySelectorAll('[role="option"]')).toHaveLength(13);
        expect(screen.getByRole('option', { name: 'm – Laufende Meter' })).toHaveAttribute('aria-selected', 'true');
        await user.click(screen.getByRole('option', { name: 'km – Kilometer' }));
        expect(feld).toHaveValue('km');
        expect(screen.queryByRole('listbox')).toBeNull();
        expect(feld).toHaveFocus();
    });

    it('filtert beim Tippen und übernimmt per Pfeiltaste und Enter', async () => {
        const user = userEvent.setup();
        const onAendern = vi.fn();
        render(<Rahmen onAendern={onAendern} />);
        const feld = screen.getByRole('combobox', { name: 'Einheit' });
        await user.type(feld, 'st');
        expect(screen.getAllByRole('option').map((o) => o.textContent)).toEqual(['Stk – Stück', 'Std – Stunde']);
        await user.keyboard('{ArrowDown}{ArrowDown}');
        expect(feld.getAttribute('aria-activedescendant')).toBe(screen.getByRole('option', { name: 'Std – Stunde' }).id);
        await user.keyboard('{Enter}');
        expect(feld).toHaveValue('Std');
        expect(onAendern).toHaveBeenLastCalledWith('Std');
        expect(screen.queryByRole('listbox')).toBeNull();
    });

    it('Enter ohne gewählten Vorschlag lässt den getippten Text stehen', async () => {
        const user = userEvent.setup();
        render(<Rahmen />);
        const feld = screen.getByRole('combobox', { name: 'Einheit' });
        await user.type(feld, 'st{Enter}');
        expect(feld).toHaveValue('st');
    });

    it('Pfeil nach unten öffnet die Liste, Escape schließt sie ohne Änderung', async () => {
        const user = userEvent.setup();
        render(<Rahmen start="kg" />);
        const feld = screen.getByRole('combobox', { name: 'Einheit' });
        feld.focus();
        await user.keyboard('{ArrowDown}');
        expect(screen.getByRole('listbox')).toBeInTheDocument();
        expect(feld.getAttribute('aria-activedescendant')).toBe(screen.getByRole('option', { name: 'kg – Kilogramm' }).id);
        await user.keyboard('{ArrowUp}{Escape}');
        expect(screen.queryByRole('listbox')).toBeNull();
        expect(feld).toHaveValue('kg');
    });

    it('Escape bei geschlossener Liste geht an die Umgebung weiter (z. B. Dialog schließen)', async () => {
        const user = userEvent.setup();
        const aussen = vi.fn();
        render(<div onKeyDown={(e) => { if (e.key === 'Escape') aussen(); }}><Rahmen /></div>);
        screen.getByRole('combobox', { name: 'Einheit' }).focus();
        await user.keyboard('{Escape}');
        expect(aussen).toHaveBeenCalledTimes(1);
    });

    it('zeigt Fehler am Feld und meldet ihn über aria-invalid', () => {
        render(<EinheitEingabe id="e" aria-label="Einheit" value="" onChange={() => {}} error="Bitte geben Sie eine Einheit an." />);
        const feld = screen.getByRole('combobox', { name: 'Einheit' });
        expect(feld).toHaveAttribute('aria-invalid', 'true');
        expect(feld).toHaveAccessibleDescription('Bitte geben Sie eine Einheit an.');
    });

    it('gesperrt öffnet keine Liste', async () => {
        const user = userEvent.setup();
        render(<EinheitEingabe aria-label="Einheit" value="m" onChange={() => {}} disabled />);
        await user.click(screen.getByRole('combobox', { name: 'Einheit' }));
        expect(screen.queryByRole('listbox')).toBeNull();
    });
});
