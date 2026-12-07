import { render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, useLocation } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import type { Mitarbeiter } from './mitarbeiterTypen';
import { useMitarbeiterAusLink } from './useMitarbeiterAusLink';

function Probe({ oeffne }: { oeffne: (m: Mitarbeiter, feld: string | null) => void }) {
    useMitarbeiterAusLink(oeffne);
    const ort = useLocation();
    return <p data-testid="suche">{ort.search}</p>;
}

function zeichne(adresse: string, oeffne = vi.fn()) {
    const ergebnis = render(
        <ToastProvider>
            <MemoryRouter initialEntries={[adresse]}><Probe oeffne={oeffne} /></MemoryRouter>
        </ToastProvider>,
    );
    return { oeffne, ...ergebnis };
}

const max = { id: 3, vorname: 'Max', nachname: 'Mustermann' };
let geladen: string[];

beforeEach(() => {
    geladen = [];
    global.fetch = vi.fn((url: string) => {
        geladen.push(url);
        return Promise.resolve(url === '/api/mitarbeiter/3'
            ? new Response(JSON.stringify(max), { status: 200 })
            : new Response(null, { status: 404 }));
    }) as unknown as typeof fetch;
});
afterEach(() => vi.restoreAllMocks());

describe('useMitarbeiterAusLink', () => {
    it('lädt die Person aus dem Link einzeln (auch wenn sie nicht auf der aktuellen Seite steht) und nennt das Feld', async () => {
        const { oeffne } = zeichne('/mitarbeiter?mitarbeiterId=3&feld=produktive-stunden&seite=2');
        await waitFor(() => expect(oeffne).toHaveBeenCalledTimes(1));
        expect(oeffne).toHaveBeenCalledWith(max, 'produktive-stunden');
        expect(geladen).toEqual(['/api/mitarbeiter/3']);
        // Nur der Link fällt weg, die Seite der Übersicht bleibt.
        await waitFor(() => expect(screen.getByTestId('suche')).toHaveTextContent(/^\?seite=2$/));
    });

    it('meldet eine unbekannte Person und nimmt den Link aus der Adresse', async () => {
        const { oeffne } = zeichne('/mitarbeiter?mitarbeiterId=99&feld=produktive-stunden');
        expect(await screen.findByText('Diesen Mitarbeiter gibt es nicht mehr.')).toBeVisible();
        expect(oeffne).not.toHaveBeenCalled();
        await waitFor(() => expect(screen.getByTestId('suche')).toHaveTextContent(/^$/));
    });

    it('tut ohne Link nichts', () => {
        const { oeffne } = zeichne('/mitarbeiter');
        expect(oeffne).not.toHaveBeenCalled();
        expect(geladen).toEqual([]);
    });
});
