import { render, screen } from '@testing-library/react';
import { MemoryRouter, useLocation } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { useMitarbeiterAusLink } from './useMitarbeiterAusLink';

interface Person { id: number; name: string }

function Probe({ liste, oeffne }: { liste: Person[]; oeffne: (m: Person, feld: string | null) => void }) {
    useMitarbeiterAusLink(liste, oeffne);
    const ort = useLocation();
    return <p data-testid="suche">{ort.search}</p>;
}

function zeichne(adresse: string, liste: Person[], oeffne = vi.fn()) {
    const ergebnis = render(
        <ToastProvider>
            <MemoryRouter initialEntries={[adresse]}><Probe liste={liste} oeffne={oeffne} /></MemoryRouter>
        </ToastProvider>,
    );
    return { oeffne, ...ergebnis };
}

const max = { id: 3, name: 'Max Mustermann' };

describe('useMitarbeiterAusLink', () => {
    it('öffnet die Person aus dem Link genau einmal und nennt das Feld', () => {
        const { oeffne, rerender } = zeichne('/mitarbeiter?mitarbeiterId=3&feld=produktive-stunden', [max]);
        expect(oeffne).toHaveBeenCalledTimes(1);
        expect(oeffne).toHaveBeenCalledWith(max, 'produktive-stunden');
        expect(screen.getByTestId('suche')).toHaveTextContent(/^$/);
        rerender(
            <ToastProvider>
                <MemoryRouter initialEntries={['/mitarbeiter']}><Probe liste={[max]} oeffne={oeffne} /></MemoryRouter>
            </ToastProvider>,
        );
        expect(oeffne).toHaveBeenCalledTimes(1);
    });

    it('wartet, bis die Liste geladen ist', () => {
        const oeffne = vi.fn();
        const { rerender } = zeichne('/mitarbeiter?mitarbeiterId=3', [], oeffne);
        expect(oeffne).not.toHaveBeenCalled();
        rerender(
            <ToastProvider>
                <MemoryRouter initialEntries={['/mitarbeiter?mitarbeiterId=3']}><Probe liste={[max]} oeffne={oeffne} /></MemoryRouter>
            </ToastProvider>,
        );
        expect(oeffne).toHaveBeenCalledWith(max, null);
    });

    it('meldet eine unbekannte Person und nimmt den Link aus der Adresse', async () => {
        const { oeffne } = zeichne('/mitarbeiter?mitarbeiterId=99&feld=produktive-stunden', [max]);
        expect(oeffne).not.toHaveBeenCalled();
        expect(await screen.findByText('Diesen Mitarbeiter gibt es nicht mehr.')).toBeVisible();
        expect(screen.getByTestId('suche')).toHaveTextContent(/^$/);
    });

    it('tut ohne Link nichts', () => {
        const { oeffne } = zeichne('/mitarbeiter', [max]);
        expect(oeffne).not.toHaveBeenCalled();
        expect(screen.getByTestId('suche')).toHaveTextContent(/^$/);
    });
});
