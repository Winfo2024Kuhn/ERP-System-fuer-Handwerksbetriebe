import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { Schrittleiste } from './schrittleiste';

const SCHRITTE = [
    { id: 'a', titel: 'Meine Leute' },
    { id: 'b', titel: 'Laufende Kosten' },
    { id: 'c', titel: 'Ergebnis' },
];

describe('Schrittleiste', () => {
    it('markiert den aktuellen Schritt mit aria-current und frühere als erledigt', () => {
        render(<Schrittleiste schritte={SCHRITTE} aktiv="b" onWaehle={vi.fn()} />);
        const aktuell = screen.getByRole('button', { name: /Laufende Kosten/ });
        expect(aktuell).toHaveAttribute('aria-current', 'step');
        expect(screen.getByRole('button', { name: /Meine Leute/ })).toHaveAccessibleName('Schritt 1: Meine Leute, erledigt');
        expect(screen.getByRole('button', { name: /Ergebnis/ })).not.toHaveAttribute('aria-current');
        expect(screen.getByRole('navigation', { name: 'Schritte' })).toBeInTheDocument();
    });

    it('wählt per Klick und per Enter', async () => {
        const onWaehle = vi.fn();
        render(<Schrittleiste schritte={SCHRITTE} aktiv="a" onWaehle={onWaehle} />);
        await userEvent.click(screen.getByRole('button', { name: /Ergebnis/ }));
        expect(onWaehle).toHaveBeenLastCalledWith('c');
        screen.getByRole('button', { name: /Laufende Kosten/ }).focus();
        await userEvent.keyboard('{Enter}');
        expect(onWaehle).toHaveBeenLastCalledWith('b');
    });

    it('wandert mit den Pfeiltasten, Pos1 und Ende zwischen den Schritten', async () => {
        render(<Schrittleiste schritte={SCHRITTE} aktiv="a" onWaehle={vi.fn()} />);
        screen.getByRole('button', { name: /Meine Leute/ }).focus();
        await userEvent.keyboard('{ArrowRight}');
        expect(screen.getByRole('button', { name: /Laufende Kosten/ })).toHaveFocus();
        await userEvent.keyboard('{End}');
        expect(screen.getByRole('button', { name: /Ergebnis/ })).toHaveFocus();
        await userEvent.keyboard('{ArrowRight}');
        expect(screen.getByRole('button', { name: /Ergebnis/ })).toHaveFocus();
        await userEvent.keyboard('{Home}');
        expect(screen.getByRole('button', { name: /Meine Leute/ })).toHaveFocus();
    });

    it('zeigt ohne onWaehle nur an, ohne Knöpfe', () => {
        render(<Schrittleiste schritte={SCHRITTE} aktiv="b" />);
        expect(screen.queryAllByRole('button')).toHaveLength(0);
        expect(screen.getByText('Laufende Kosten').closest('li')).toHaveAttribute('aria-current', 'step');
    });

    it('nimmt je Schritt einen eigenen Stand und Zusatz, auch „übersprungen“', () => {
        render(<Schrittleiste schritte={[
            { id: 'a', titel: 'Eins', zustand: 'erledigt' },
            { id: 'b', titel: 'Zwei', zustand: 'uebersprungen', hinweis: 'nicht nötig' },
            { id: 'c', titel: 'Drei', zustand: 'aktiv' },
        ]} />);
        const zeile = (titel: string) => screen.getByText(titel).closest('li')!;
        expect(zeile('Eins')).toHaveTextContent('erledigt');
        expect(zeile('Zwei')).toHaveTextContent('nicht nötig');
        expect(zeile('Zwei')).not.toHaveTextContent('erledigt');
        expect(zeile('Drei')).toHaveAttribute('aria-current', 'step');
        expect(zeile('Eins')).not.toHaveAttribute('aria-current');
    });
});
