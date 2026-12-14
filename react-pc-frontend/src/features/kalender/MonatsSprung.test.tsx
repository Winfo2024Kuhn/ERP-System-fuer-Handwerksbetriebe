import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { MonatsSprung } from './MonatsSprung';

function zeige(onSprung = vi.fn()) {
    render(
        <div>
            <MonatsSprung stichtag={new Date(2026, 11, 14)} onSprung={onSprung}>Dezember 2026</MonatsSprung>
            <p>Daneben</p>
        </div>,
    );
    return { onSprung, knopf: screen.getByRole('button', { name: /Dezember 2026/ }) };
}

describe('MonatsSprung', () => {
    it('öffnet per Knopf eine Auswahl mit Jahr und zwölf Monaten', () => {
        const { knopf } = zeige();
        expect(knopf).toHaveAttribute('aria-expanded', 'false');
        expect(knopf).toHaveAttribute('aria-haspopup', 'dialog');
        fireEvent.click(knopf);
        expect(knopf).toHaveAttribute('aria-expanded', 'true');
        const auswahl = screen.getByRole('dialog', { name: 'Monat wählen' });
        expect(auswahl).toHaveTextContent('2026');
        expect(screen.getAllByRole('button', { name: /^(Januar|Februar|März|April|Mai|Juni|Juli|August|September|Oktober|November|Dezember)$/ })).toHaveLength(12);
        expect(screen.getByRole('button', { name: 'Dezember' })).toHaveAttribute('aria-current', 'true');
    });

    it('springt nach Jahreswechsel in den gewählten Monat und schließt', () => {
        const { knopf, onSprung } = zeige();
        fireEvent.click(knopf);
        fireEvent.click(screen.getByRole('button', { name: 'Nächstes Jahr' }));
        expect(screen.getByRole('dialog', { name: 'Monat wählen' })).toHaveTextContent('2027');
        expect(screen.getByRole('button', { name: 'Dezember' })).not.toHaveAttribute('aria-current');
        fireEvent.click(screen.getByRole('button', { name: 'März' }));
        expect(onSprung).toHaveBeenCalledWith(2027, 2);
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
        expect(knopf).toHaveFocus();
    });

    it('Vorheriges Jahr blättert zurück', () => {
        const { knopf, onSprung } = zeige();
        fireEvent.click(knopf);
        fireEvent.click(screen.getByRole('button', { name: 'Vorheriges Jahr' }));
        fireEvent.click(screen.getByRole('button', { name: 'Januar' }));
        expect(onSprung).toHaveBeenCalledWith(2025, 0);
    });

    it('Escape schließt ohne Sprung und gibt den Fokus an den Knopf zurück', () => {
        const { knopf, onSprung } = zeige();
        fireEvent.click(knopf);
        fireEvent.keyDown(screen.getByRole('dialog', { name: 'Monat wählen' }), { key: 'Escape' });
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
        expect(knopf).toHaveFocus();
        expect(onSprung).not.toHaveBeenCalled();
    });

    it('ein Klick daneben schließt', () => {
        const { knopf } = zeige();
        fireEvent.click(knopf);
        fireEvent.mouseDown(screen.getByText('Daneben'));
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });

    it('beginnt beim erneuten Öffnen wieder im Jahr des Stichtags', () => {
        const { knopf } = zeige();
        fireEvent.click(knopf);
        fireEvent.click(screen.getByRole('button', { name: 'Nächstes Jahr' }));
        fireEvent.click(knopf);
        fireEvent.click(knopf);
        expect(screen.getByRole('dialog', { name: 'Monat wählen' })).toHaveTextContent('2026');
    });
});
