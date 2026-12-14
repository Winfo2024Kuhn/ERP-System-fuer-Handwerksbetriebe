import { fireEvent, render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it } from 'vitest';
import { KalenderLegende } from './KalenderLegende';
import { FILTER_SCHLUESSEL, useKalenderFilter } from './useKalenderFilter';

function MitFilter() {
    const { ausgeblendet, umschalten } = useKalenderFilter();
    return <KalenderLegende ausgeblendet={ausgeblendet} onUmschalten={umschalten} />;
}

beforeEach(() => localStorage.clear());

describe('Legende als Filter', () => {
    it('zeigt jede Art als Schalter, anfangs alle an', () => {
        render(<MitFilter />);
        for (const name of ['Termin', 'Urlaub', 'Krankheit', 'Abwesend', 'Fortbildung', 'Zeitausgleich', 'Feiertag']) {
            expect(screen.getByRole('button', { name })).toHaveAttribute('aria-pressed', 'true');
        }
    });

    it('blendet eine Art aus und wieder ein und merkt sich das im Browser', () => {
        render(<MitFilter />);
        const urlaub = screen.getByRole('button', { name: 'Urlaub' });
        fireEvent.click(urlaub);
        expect(urlaub).toHaveAttribute('aria-pressed', 'false');
        expect(urlaub).toHaveAttribute('title', 'Urlaub einblenden');
        expect(JSON.parse(localStorage.getItem(FILTER_SCHLUESSEL) ?? '[]')).toEqual(['URLAUB']);

        fireEvent.click(urlaub);
        expect(urlaub).toHaveAttribute('aria-pressed', 'true');
        expect(urlaub).toHaveAttribute('title', 'Urlaub ausblenden');
        expect(JSON.parse(localStorage.getItem(FILTER_SCHLUESSEL) ?? '[]')).toEqual([]);
    });

    it('übernimmt die gemerkte Auswahl und ignoriert Unsinn im Speicher', () => {
        localStorage.setItem(FILTER_SCHLUESSEL, JSON.stringify(['FEIERTAG', 'GIBTSNICHT']));
        const { unmount } = render(<MitFilter />);
        expect(screen.getByRole('button', { name: 'Feiertag' })).toHaveAttribute('aria-pressed', 'false');
        expect(screen.getByRole('button', { name: 'Termin' })).toHaveAttribute('aria-pressed', 'true');
        unmount();

        localStorage.setItem(FILTER_SCHLUESSEL, '{kaputt');
        render(<MitFilter />);
        expect(screen.getByRole('button', { name: 'Feiertag' })).toHaveAttribute('aria-pressed', 'true');
    });

    it('erklärt per Info-Knopf, woher die Einträge kommen und was der Filter bewirkt', () => {
        render(<MitFilter />);
        fireEvent.click(screen.getByRole('button', { name: 'Mehr zu: Legende' }));
        const info = screen.getByRole('dialog', { name: 'Legende' });
        expect(info).toHaveTextContent('Feiertage aus dem eingestellten Bundesland');
        expect(info).toHaveTextContent('Das merkt sich nur dieser Browser');
    });
});
