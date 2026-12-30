import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { MitarbeiterUebersicht } from './MitarbeiterUebersicht';
import type { Mitarbeiter } from './mitarbeiterTypen';
import type { MitarbeiterSeiteStand } from './useMitarbeiterSeite';

const max = { id: 4, vorname: 'Max', nachname: 'Mustermann', abteilungNames: 'Werkstatt', aktiv: true } as Mitarbeiter;
const erika = { id: 5, vorname: 'Erika', nachname: 'Musterfrau', abteilungNames: 'Büro', aktiv: false } as Mitarbeiter;
const abteilungen = [{ id: 2, name: 'Werkstatt' }, { id: 3, name: 'Büro' }];

const stand = (teil: Partial<MitarbeiterSeiteStand> = {}): MitarbeiterSeiteStand => ({
    eintraege: [max], gesamt: 57, seite: 1, suche: '', abteilungId: null, status: 'aktiv', filterGesetzt: false, nurNichtAktive: false, prueftNichtAktive: false,
    laedt: false, veraltet: false, fehler: null,
    setzeSeite: vi.fn(), setzeSuche: vi.fn(), setzeFilter: vi.fn(), filterZuruecksetzen: vi.fn(), neuLaden: vi.fn(), ...teil,
});

function zeichne(s: MitarbeiterSeiteStand, darfAendern = true) {
    const onOeffnen = vi.fn();
    const onNeu = vi.fn();
    const ergebnis = render(<MitarbeiterUebersicht liste={s} abteilungen={abteilungen} darfAendern={darfAendern} onNeu={onNeu} onOeffnen={onOeffnen} />, { wrapper: MemoryRouter });
    return { onOeffnen, onNeu, ...ergebnis };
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

    it('öffnet das Organigramm für alle in einem neuen Tab', () => {
        zeichne(stand(), false);
        const knopf = screen.getByRole('link', { name: 'Organigramm' });
        expect(knopf).toHaveAttribute('href', '/organigramm-editor');
        expect(knopf).toHaveAttribute('target', '_blank');
    });

    it('zeigt bei künftigem Austritt „bis …“, sonst nichts', () => {
        zeichne(stand({ eintraege: [{ ...max, austrittsdatum: '2099-01-31' }] }));
        expect(screen.getByText('bis 31.01.2099')).toBeVisible();
        expect(screen.queryByText('Nicht aktiv', { selector: 'span' })).not.toBeInTheDocument();
    });

    it('sucht über das Suchfeld (entprellt) beim Server', async () => {
        const s = stand();
        zeichne(s);
        await userEvent.type(screen.getByRole('searchbox', { name: 'Mitarbeiter suchen' }), 'Muster');
        await vi.waitFor(() => expect(s.setzeSuche).toHaveBeenCalledWith('Muster'), { timeout: 1500 });
        expect(s.setzeSuche).toHaveBeenCalledTimes(1);
    });

    it('unterscheidet Laden und Fehler', async () => {
        const { unmount } = zeichne(stand({ eintraege: [], laedt: true, gesamt: 0 }));
        expect(screen.getByRole('status', { name: 'Mitarbeiter werden geladen' })).toBeVisible();
        unmount();

        const fehler = stand({ eintraege: [], gesamt: 0, fehler: 'Ungültige Abteilung.', abteilungId: 99, filterGesetzt: true });
        zeichne(fehler);
        expect(screen.getByText('Ungültige Abteilung.')).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: 'Erneut versuchen' }));
        expect(fehler.neuLaden).toHaveBeenCalled();
        await userEvent.click(screen.getByRole('button', { name: 'Filter zurücksetzen' }));
        expect(fehler.filterZuruecksetzen).toHaveBeenCalled();
    });

    it('filtert nach Abteilung und Status', async () => {
        const s = stand();
        zeichne(s);
        await userEvent.click(screen.getByRole('combobox', { name: 'Abteilung' }));
        await userEvent.click(screen.getByRole('option', { name: 'Werkstatt' }));
        expect(s.setzeFilter).toHaveBeenCalledWith({ abteilungId: 2 });

        expect(screen.getByRole('combobox', { name: 'Status' })).toHaveTextContent('Aktiv');
        await userEvent.click(screen.getByRole('combobox', { name: 'Status' }));
        await userEvent.click(screen.getByRole('option', { name: 'Nicht aktiv' }));
        expect(s.setzeFilter).toHaveBeenCalledWith({ status: 'nicht-aktiv' });
        expect(screen.getByRole('button', { name: /Aktiv und nicht aktiv/ })).toBeVisible();
    });

    it('stellt „Alle Abteilungen“ wieder ein', async () => {
        const s = stand({ abteilungId: 2, filterGesetzt: true });
        zeichne(s);
        expect(screen.getByRole('combobox', { name: 'Abteilung' })).toHaveTextContent('Werkstatt');
        await userEvent.click(screen.getByRole('combobox', { name: 'Abteilung' }));
        await userEvent.click(screen.getByRole('option', { name: 'Alle Abteilungen' }));
        expect(s.setzeFilter).toHaveBeenCalledWith({ abteilungId: null });
    });

    it('kennzeichnet nicht aktive Mitarbeiter mit Text, aktive nicht', () => {
        zeichne(stand({ eintraege: [max, erika], status: 'alle', filterGesetzt: true }));
        const karten = screen.getAllByRole('button', { name: /Mustermann|Musterfrau/ });
        expect(karten).toHaveLength(2);
        expect(karten[0]).not.toHaveTextContent('Nicht aktiv');
        expect(karten[1]).toHaveTextContent('Nicht aktiv');
    });

    it('zeigt bei Filter ohne Treffer, was gefiltert ist, und setzt alles zurück', async () => {
        const s = stand({ eintraege: [], gesamt: 0, seite: 0, suche: 'must', abteilungId: 2, filterGesetzt: true });
        zeichne(s);
        expect(screen.getByText('Keine Mitarbeiter gefunden')).toBeVisible();
        expect(screen.getByText('Gefiltert nach: Abteilung „Werkstatt“, nur aktive, Suche „must“.')).toBeVisible();
        expect(screen.getAllByRole('button', { name: 'Neuer Mitarbeiter' })).toHaveLength(1);
        await userEvent.click(screen.getByRole('button', { name: 'Filter zurücksetzen' }));
        expect(s.filterZuruecksetzen).toHaveBeenCalled();
    });

    it('bietet ohne Admin-Recht nirgends „Neuer Mitarbeiter“ an', () => {
        const { unmount } = zeichne(stand(), false);
        expect(screen.queryByRole('button', { name: 'Neuer Mitarbeiter' })).toBeNull();
        unmount();

        zeichne(stand({ eintraege: [], gesamt: 0, seite: 0 }), false);
        expect(screen.getByText('Noch keine Mitarbeiter')).toBeVisible();
        expect(screen.getByText('Neue Mitarbeiter legt ein Admin an.')).toBeVisible();
        expect(screen.queryByRole('button', { name: 'Neuer Mitarbeiter' })).toBeNull();
    });

    it('bietet ohne aktive, aber mit nicht aktiven Mitarbeitern „Nicht aktive anzeigen“ an', async () => {
        const s = stand({ eintraege: [], gesamt: 0, seite: 0, nurNichtAktive: true });
        zeichne(s);
        expect(screen.getByText('Keine aktiven Mitarbeiter')).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: 'Nicht aktive anzeigen' }));
        expect(s.setzeFilter).toHaveBeenCalledWith({ status: 'nicht-aktiv' });
    });

    it('zeigt Platzhalter statt „Noch keine Mitarbeiter“, solange die Prüfung auf nicht aktive läuft', () => {
        zeichne(stand({ eintraege: [], gesamt: 0, seite: 0, prueftNichtAktive: true }));
        expect(screen.getByRole('status', { name: 'Mitarbeiter werden geladen' })).toBeVisible();
        expect(screen.queryByText('Noch keine Mitarbeiter')).toBeNull();
    });

    it('zeigt ohne jeden Mitarbeiter „Noch keine Mitarbeiter“ mit „Neuer Mitarbeiter“', async () => {
        const { onNeu } = zeichne(stand({ eintraege: [], gesamt: 0, seite: 0 }));
        expect(screen.getByText('Noch keine Mitarbeiter')).toBeVisible();
        const knoepfe = screen.getAllByRole('button', { name: 'Neuer Mitarbeiter' });
        expect(knoepfe).toHaveLength(2);
        await userEvent.click(knoepfe[1]);
        expect(onNeu).toHaveBeenCalled();
    });
});
