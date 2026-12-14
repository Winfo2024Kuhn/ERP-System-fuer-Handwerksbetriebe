import { render } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { MonatsWoche } from './MonatsWoche';
import type { AbwesenheitBlock } from './kalenderTypen';

const TAGE = ['2026-10-05', '2026-10-06', '2026-10-07', '2026-10-08', '2026-10-09', '2026-10-10', '2026-10-11'];

function zeige(bloecke: AbwesenheitBlock[]) {
    const { container } = render(
        <MonatsWoche tage={TAGE} monat="2026-10" heute="2026-10-07" gewaehlt="2026-10-07" bloecke={bloecke}
            termine={new Map()} feiertage={new Map()} onOeffnen={vi.fn()} onTagZeigen={vi.fn()} onNeu={vi.fn()} />,
    );
    return container.firstElementChild as HTMLElement;
}

const urlaub: AbwesenheitBlock = {
    key: 'u', art: 'URLAUB', mitarbeiterId: 2, mitarbeiterName: 'Max Mustermann', von: '2026-10-05', bis: '2026-10-09',
    tage: 5, urlaubsantragId: null, antragStatus: null, notiz: null,
};

describe('MonatsWoche', () => {
    it('hat ohne Balken ein gültiges Zeilenraster, damit die Tagesflächen bis unten reichen', () => {
        // `repeat(0, …)` ist ungültiges CSS: der Browser verwirft dann die ganze Vorlage.
        expect(zeige([]).style.gridTemplateRows).toBe('auto 1fr');
    });

    it('legt je Balkenspur eine eigene Zeile an', () => {
        expect(zeige([urlaub]).style.gridTemplateRows).toBe('auto 1.625rem 1fr');
    });
});
