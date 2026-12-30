import { useState } from 'react';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { BelegSpalte } from './BelegSpalte';

const BELEGE = [{ id: 1, name: 'AB 1' }, { id: 2, name: 'AB 2' }, { id: 3, name: 'AB 3' }];

function Beispiel({ gesperrt = false }: { gesperrt?: boolean }) {
    const [aktiv, setAktiv] = useState(BELEGE[0]);
    return (
        <BelegSpalte titel="Neue AB" reiter={{ name: 'Welche?', belege: BELEGE, aktivId: aktiv.id, beschriftung: b => b.name, onWechsel: setAktiv, gesperrt }}>
            <p>Inhalt {aktiv.name}</p>
        </BelegSpalte>
    );
}
const tab = (name: string) => screen.getByRole('tab', { name });

describe('BelegSpalte mit Reitern', () => {
    it('Reiter und Inhalt verweisen aufeinander', async () => {
        render(<Beispiel />);
        expect(screen.getByRole('tabpanel', { name: 'AB 1' })).toHaveTextContent('Inhalt AB 1');
        expect(tab('AB 1')).toHaveAttribute('aria-controls', screen.getByRole('tabpanel').id);
        await userEvent.click(tab('AB 2'));
        expect(screen.getByRole('tabpanel', { name: 'AB 2' })).toHaveTextContent('Inhalt AB 2');
        expect(tab('AB 2')).toHaveAttribute('aria-controls', screen.getByRole('tabpanel').id);
    });

    it('Pfeiltasten, Pos1 und Ende wandern, nur der aktive Reiter liegt in der Tab-Reihenfolge', async () => {
        render(<Beispiel />);
        await userEvent.tab();
        for (const [taste, ziel] of [['{ArrowRight}', 'AB 2'], ['{End}', 'AB 3'], ['{ArrowRight}', 'AB 1'], ['{ArrowLeft}', 'AB 3'], ['{Home}', 'AB 1']]) {
            await userEvent.keyboard(taste);
            expect(tab(ziel)).toHaveFocus();
            expect(tab(ziel)).toHaveAttribute('aria-selected', 'true');
        }
        expect(screen.getAllByRole('tab').map(t => t.tabIndex)).toEqual([0, -1, -1]);
    });

    it('gesperrt lässt sich nichts umschalten', () => {
        render(<Beispiel gesperrt />);
        screen.getAllByRole('tab').forEach(t => expect(t).toBeDisabled());
    });

    it('ohne Reiter gibt es kein tabpanel', () => {
        render(<BelegSpalte titel="Alte AB">Inhalt</BelegSpalte>);
        expect(screen.queryByRole('tabpanel')).toBeNull();
    });
});
