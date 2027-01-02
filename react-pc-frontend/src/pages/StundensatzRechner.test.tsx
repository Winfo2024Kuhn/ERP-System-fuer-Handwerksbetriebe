import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../components/ui/toast';
import { ConfirmProvider } from '../components/ui/confirm-dialog';
import StundensatzRechner from './StundensatzRechner';
import { testErgebnis } from '../features/stundensatz/stundensatzTestdaten';

function antwort(body: unknown, status = 200): Response {
    return { ok: status < 400, status, json: () => Promise.resolve(body) } as Response;
}

function Adresse() {
    const ort = useLocation();
    return <output data-testid="adresse">{ort.search}</output>;
}

function zeichne(start: string) {
    render(
        <ToastProvider><ConfirmProvider>
            <MemoryRouter initialEntries={[start]}>
                <Routes><Route path="/stundensatz-rechner" element={<><StundensatzRechner /><Adresse /></>} /></Routes>
            </MemoryRouter>
        </ConfirmProvider></ToastProvider>,
    );
}

afterEach(() => vi.unstubAllGlobals());

describe('StundensatzRechner', () => {
    it('liest Jahr und Schritt aus der Adresse und zeigt die Zusammenfassung', async () => {
        const fetchMock = vi.fn().mockResolvedValue(antwort(testErgebnis({ jahr: 2025, bwaStand: null, gemeinkostenQuelle: 'BELEGE' })));
        vi.stubGlobal('fetch', fetchMock);
        zeichne('/stundensatz-rechner?jahr=2025&schritt=kosten');
        expect(await screen.findByRole('heading', { name: 'Laufende Kosten' })).toBeVisible();
        expect(fetchMock.mock.calls[0][0]).toBe('/api/verrechnungslohn?jahr=2025');
        expect(screen.getByRole('button', { name: 'Schritt 2: Laufende Kosten' })).toHaveAttribute('aria-current', 'step');
        const zusammenfassung = screen.getByRole('complementary', { name: 'Zusammenfassung' });
        expect(zusammenfassung).toHaveTextContent('34,02');
        expect(zusammenfassung).toHaveTextContent('41,84');
    });

    it('wechselt mit „Weiter“ und über die Schrittleiste und schreibt den Schritt in die Adresse', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(antwort(testErgebnis())));
        zeichne('/stundensatz-rechner?jahr=2026');
        expect(await screen.findByRole('heading', { name: 'Lohnkosten pro Jahr' })).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: /Weiter: Laufende Kosten/ }));
        expect(screen.getByTestId('adresse')).toHaveTextContent('schritt=kosten');
        await userEvent.click(screen.getByRole('button', { name: 'Schritt 5: Ergebnis' }));
        expect(await screen.findByRole('button', { name: 'Auf alle Arbeitsgänge für 2026 übernehmen' })).toBeVisible();
        expect(screen.queryByRole('button', { name: /Weiter/ })).toBeNull();
    });

    it('zeigt bei einem Ladefehler die Meldung und „Erneut versuchen“', async () => {
        const fetchMock = vi.fn()
            .mockResolvedValueOnce(antwort({ message: 'Der Stundensatz konnte nicht berechnet werden.' }, 500))
            .mockResolvedValueOnce(antwort(testErgebnis()));
        vi.stubGlobal('fetch', fetchMock);
        zeichne('/stundensatz-rechner?jahr=2026');
        await userEvent.click(await screen.findByRole('button', { name: 'Erneut versuchen' }));
        expect(await screen.findByRole('heading', { name: 'Lohnkosten pro Jahr' })).toBeVisible();
    });
});
