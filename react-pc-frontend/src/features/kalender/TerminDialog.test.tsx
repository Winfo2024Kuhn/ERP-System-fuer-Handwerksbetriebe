import { render, screen, within } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { TerminDialog } from './TerminDialog';

vi.mock('../../components/ui/toast', () => ({ useToast: () => ({ success: vi.fn(), error: vi.fn() }) }));

const MITARBEITER = Array.from({ length: 6 }, (_, i) => ({ id: i + 1, vorname: 'Max', nachname: `Mustermann ${i + 1}`, aktiv: true }));

function zeige() {
    render(<TerminDialog datum="2026-10-07" termin={null} mitarbeiter={MITARBEITER} eigeneMitarbeiterId={1} onSchliessen={vi.fn()} onGespeichert={vi.fn()} />);
    return screen.getByRole('dialog', { name: 'Neuer Termin' });
}

describe('TerminDialog – Aufbau', () => {
    it('teilt den Inhalt in „Was und wann“ und „Mit wem und wozu“', () => {
        const dialog = zeige();
        const wasWann = within(dialog).getByRole('group', { name: 'Was und wann' });
        const mitWem = within(dialog).getByRole('group', { name: 'Mit wem und wozu' });
        expect(within(wasWann).getByLabelText(/Titel/)).toBeInTheDocument();
        expect(within(wasWann).getByRole('textbox', { name: 'Von' })).toBeInTheDocument();
        expect(within(wasWann).getByRole('group', { name: 'Farbe' })).toBeInTheDocument();
        expect(within(wasWann).getByLabelText('Beschreibung')).toBeInTheDocument();
        expect(within(mitWem).getByRole('group', { name: /Verknüpfungen/ })).toBeInTheDocument();
        expect(within(mitWem).getByRole('group', { name: /Teilnehmer einladen/ })).toBeInTheDocument();
    });

    it('scrollt nur den Inhaltsbereich zwischen Kopf und Fuß, nie den Fuß weg', () => {
        const dialog = zeige();
        const inhalt = within(dialog).getByTestId('termin-dialog-inhalt');
        expect(inhalt).toHaveClass('min-h-0', 'flex-1', 'overflow-y-auto');
        expect(inhalt).not.toContainElement(within(dialog).getByRole('button', { name: 'Speichern' }));
    });

    it('begrenzt die Teilnehmerliste in der Höhe, damit nur sie bei vielen Mitarbeitern scrollt', () => {
        const dialog = zeige();
        const liste = within(dialog).getByTestId('teilnehmer-liste');
        expect(liste).toHaveClass('overflow-y-auto');
        expect(liste.className).toMatch(/max-h-/);
        expect(within(liste).getAllByRole('checkbox')).toHaveLength(6);
    });

    it('zeigt den Uhrzeit-Hinweis kompakt statt als eigene Zeile', () => {
        zeige();
        for (const hinweis of screen.getAllByText('HH:mm, z. B. 11, 11:30 oder 09:05')) expect(hinweis).toHaveClass('sr-only');
    });
});
