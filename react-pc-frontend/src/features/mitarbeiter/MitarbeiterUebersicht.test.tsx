import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { MitarbeiterUebersicht } from './MitarbeiterUebersicht';
import type { Mitarbeiter } from './mitarbeiterTypen';
import type { MitarbeiterSeiteStand } from './useMitarbeiterSeite';

const max = { id: 4, vorname: 'Max', nachname: 'Mustermann', abteilungNames: 'Werkstatt' } as Mitarbeiter;

const stand = (teil: Partial<MitarbeiterSeiteStand> = {}): MitarbeiterSeiteStand => ({
    eintraege: [max], gesamt: 57, seite: 1, suche: '', laedt: false, veraltet: false, fehler: null,
    setzeSeite: vi.fn(), setzeSuche: vi.fn(), neuLaden: vi.fn(), ...teil,
});

function zeichne(s: MitarbeiterSeiteStand) {
    const onOeffnen = vi.fn();
    const onNeu = vi.fn();
    render(<MitarbeiterUebersicht liste={s} onNeu={onNeu} onOeffnen={onOeffnen} />);
    return { onOeffnen, onNeu };
}

describe('MitarbeiterUebersicht', () => {
    it('zeigt die Seite mit Seitenleiste und öffnet einen Mitarbeiter', async () => {
        const s = stand();
        const { onOeffnen } = zeichne(s);
        expect(screen.getByText('Seite 2 von 3 · 57 Mitarbeiter')).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: 'Weiter' }));
        expect(s.setzeSeite).toHaveBeenCalledWith(2);
        await userEvent.click(screen.getByText('Mustermann'));
        expect(onOeffnen).toHaveBeenCalledWith(max);
    });

    it('sucht über das Suchfeld (entprellt) beim Server', async () => {
        const s = stand();
        zeichne(s);
        await userEvent.type(screen.getByRole('searchbox', { name: 'Mitarbeiter suchen' }), 'Muster');
        await vi.waitFor(() => expect(s.setzeSuche).toHaveBeenCalledWith('Muster'), { timeout: 1500 });
        expect(s.setzeSuche).toHaveBeenCalledTimes(1);
    });

    it('unterscheidet Laden, Fehler und leere Suche', async () => {
        const { unmount } = render(<MitarbeiterUebersicht liste={stand({ eintraege: [], laedt: true, gesamt: 0 })} onNeu={vi.fn()} onOeffnen={vi.fn()} />);
        expect(screen.getByRole('status', { name: 'Mitarbeiter werden geladen' })).toBeVisible();
        unmount();

        const fehler = stand({ eintraege: [], gesamt: 0, fehler: 'Mitarbeiter konnten nicht geladen werden.' });
        const { unmount: weg } = render(<MitarbeiterUebersicht liste={fehler} onNeu={vi.fn()} onOeffnen={vi.fn()} />);
        expect(screen.getByText('Mitarbeiter konnten nicht geladen werden.')).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: 'Erneut versuchen' }));
        expect(fehler.neuLaden).toHaveBeenCalled();
        weg();

        const leer = stand({ eintraege: [], gesamt: 0, seite: 0, suche: 'Zzz' });
        render(<MitarbeiterUebersicht liste={leer} onNeu={vi.fn()} onOeffnen={vi.fn()} />);
        expect(screen.getByText('Keine Mitarbeiter gefunden')).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: 'Suche leeren' }));
        expect(leer.setzeSuche).toHaveBeenCalledWith('');
    });
});
