import { cleanup, fireEvent, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { json, stubbeKasse, zeige } from '../kasse/kasseTestdaten';
import { KostenzielFeld } from './KostenzielFeld';
import type { Kostenziel } from './kostenziel';

const NAME = 'Für welches Projekt oder welche Kostenstelle?';

function oeffne(wert: Kostenziel | null, kaputt = false) {
    const anfragen = stubbeKasse((a) => a.pfad.endsWith('/kostenstellen') ? (kaputt ? json({ message: 'Server nicht erreichbar.' }, 500) : [{ id: 2, bezeichnung: 'Büro', nummer: '20' }])
        : a.pfad === '/api/projekte/simple' ? [{ id: 5, bauvorhaben: 'Musterhaus', auftragsnummer: '2026/12', kunde: 'Max Mustermann' }] : undefined);
    const onChange = vi.fn();
    zeige(<KostenzielFeld wert={wert} onChange={onChange} />);
    return { anfragen, onChange };
}

afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

describe('Projekt oder Kostenstelle', () => {
    it('bietet beides in einer Liste an und liefert Art, Nummer und Namen', async () => {
        const { anfragen, onChange } = oeffne(null);
        fireEvent.click(screen.getByRole('button', { name: NAME }));
        expect(await screen.findByRole('option', { name: /Büro/ })).toBeVisible();
        fireEvent.click(screen.getByRole('option', { name: /Musterhaus/ }));
        expect(onChange).toHaveBeenCalledWith({ art: 'projekt', id: 5, name: 'Musterhaus' });
        expect(anfragen.find((a) => a.pfad === '/api/projekte/simple')?.url.searchParams.get('size')).toBe('20');
    });

    it('meldet einen Ladefehler, die bisherige Wahl bleibt', async () => {
        const { onChange } = oeffne({ art: 'projekt', id: 5, name: 'Musterhaus' }, true);
        fireEvent.click(screen.getByRole('button', { name: NAME }));
        await waitFor(() => expect(screen.getByText('Server nicht erreichbar.')).toBeVisible());
        expect(screen.getByText('Musterhaus')).toBeVisible();
        expect(onChange).not.toHaveBeenCalled();
    });

    it('entfernt die Zuordnung', () => {
        const { onChange } = oeffne({ art: 'kostenstelle', id: 2, name: 'Büro' });
        fireEvent.click(screen.getByRole('button', { name: 'Zuordnung entfernen' }));
        expect(onChange).toHaveBeenCalledWith(null);
    });
});
