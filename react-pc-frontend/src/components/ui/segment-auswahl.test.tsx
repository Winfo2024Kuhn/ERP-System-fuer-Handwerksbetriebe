import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useState } from 'react';
import { describe, expect, it } from 'vitest';
import { LayoutGrid, List } from 'lucide-react';
import { SegmentAuswahl } from './segment-auswahl';
import type { SegmentOption } from './segment-auswahl';

const OPTIONEN: SegmentOption[] = [
    { wert: '', text: 'Standard', zusatz: 'folgt der Wahl oben' },
    { wert: 'A', text: 'Anbieter A', gesperrt: 'A kann das nicht.' },
    { wert: 'B', text: 'Anbieter B' },
];

function Probe({ start = '' }: { start?: string }) {
    const [wert, setWert] = useState(start);
    return <SegmentAuswahl beschriftung="Anbieter" optionen={OPTIONEN} wert={wert} onChange={setWert} />;
}

describe('SegmentAuswahl', () => {
    it('zeigt alle Werte als Radio-Gruppe, nur das gewählte liegt in der Tab-Reihenfolge', () => {
        render(<Probe />);
        const gruppe = screen.getByRole('radiogroup', { name: 'Anbieter' });
        expect(gruppe).toBeInTheDocument();
        expect(screen.getByRole('radio', { name: /Standard/ })).toHaveAttribute('aria-checked', 'true');
        expect(screen.getByRole('radio', { name: /Standard/ })).toHaveAttribute('tabindex', '0');
        expect(screen.getByRole('radio', { name: 'Anbieter B' })).toHaveAttribute('tabindex', '-1');
        expect(screen.getByText('folgt der Wahl oben')).toBeInTheDocument();
    });

    it('Klick wählt, gesperrte Werte bleiben sichtbar, sagen warum und lassen sich nicht wählen', async () => {
        const user = userEvent.setup();
        render(<Probe />);
        const a = screen.getByRole('radio', { name: 'Anbieter A' });
        expect(a).toHaveAttribute('aria-disabled', 'true');
        expect(a).toHaveAttribute('title', 'A kann das nicht.');
        await user.click(a);
        expect(a).toHaveAttribute('aria-checked', 'false');
        await user.click(screen.getByRole('radio', { name: 'Anbieter B' }));
        expect(screen.getByRole('radio', { name: 'Anbieter B' })).toHaveAttribute('aria-checked', 'true');
    });

    it('Pfeiltasten wandern und wählen, gesperrte werden übersprungen', async () => {
        const user = userEvent.setup();
        render(<Probe />);
        screen.getByRole('radio', { name: /Standard/ }).focus();
        await user.keyboard('{ArrowRight}');
        const b = screen.getByRole('radio', { name: 'Anbieter B' });
        expect(b).toHaveFocus();
        expect(b).toHaveAttribute('aria-checked', 'true');
        await user.keyboard('{ArrowRight}');
        expect(screen.getByRole('radio', { name: /Standard/ })).toHaveFocus();
        await user.keyboard('{ArrowLeft}');
        expect(b).toHaveFocus();
        await user.keyboard('{Enter}');
        expect(b).toHaveAttribute('aria-checked', 'true');
    });

    it('ohne gültige Wahl ist der erste nicht gesperrte Wert erreichbar', () => {
        render(<SegmentAuswahl beschriftung="X" optionen={[OPTIONEN[1], OPTIONEN[2]]} wert="Z" onChange={() => {}} />);
        expect(screen.getByRole('radio', { name: 'Anbieter B' })).toHaveAttribute('tabindex', '0');
    });

    it('zeigt ein Symbol vor dem Text, ohne den Namen zu ändern', () => {
        render(<SegmentAuswahl beschriftung="Ansicht" wert="liste" onChange={() => {}}
            optionen={[{ wert: 'liste', text: 'Liste', symbol: List }, { wert: 'vorschau', text: 'Vorschau', symbol: LayoutGrid }]} />);
        const liste = screen.getByRole('radio', { name: 'Liste' });
        const symbol = liste.querySelector('svg');
        expect(symbol?.getAttribute('class')).toContain('lucide-list');
        expect(symbol).toHaveAttribute('aria-hidden', 'true');
    });

    it('hält die kompakte Fassung einzeilig und kürzt nur, was gekürzt werden darf (voller Name im Tooltip)', () => {
        render(<SegmentAuswahl kompakt beschriftung="Wo suchen" wert="ordner" onChange={() => {}}
            optionen={[{ wert: 'ordner', text: 'Nicht zugeordnet', kuerzbar: true }, { wert: 'alle', text: 'Alle Ordner' }]} />);
        expect(screen.getByRole('radiogroup', { name: 'Wo suchen' })).toHaveClass('flex-nowrap');
        expect(screen.getByRole('radio', { name: 'Nicht zugeordnet' })).toHaveAttribute('title', 'Nicht zugeordnet');
        expect(screen.getByRole('radio', { name: 'Alle Ordner' })).toHaveClass('shrink-0');
    });

    it('kürzt bei einer Anzahl nur den Text davor; Name und Tooltip nennen beides ganz', () => {
        render(<SegmentAuswahl kompakt beschriftung="Lesestatus" wert="neu" onChange={() => {}}
            optionen={[{ wert: 'neu', text: 'Ungelesen', anzahl: '999+', kuerzbar: true }, { wert: 'alt', text: 'Gelesen' }]} />);
        const neu = screen.getByRole('radio', { name: 'Ungelesen 999+' });
        expect(neu).toHaveAttribute('title', 'Ungelesen 999+');
        expect(screen.getByText('999+')).toHaveClass('shrink-0');
        expect(screen.getByText('Ungelesen')).toHaveClass('truncate');
    });
});
