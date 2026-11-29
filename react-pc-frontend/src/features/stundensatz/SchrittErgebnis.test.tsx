import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { ConfirmProvider } from '../../components/ui/confirm-dialog';
import { SchrittErgebnis, UebernehmenAktion } from './SchrittErgebnis';
import * as api from './stundensatzApi';
import { testErgebnis } from './stundensatzTestdaten';
import type { StundensatzErgebnis } from './stundensatzTypen';

function zeichne(ergebnis: StundensatzErgebnis = testErgebnis()) {
    render(<ToastProvider><ConfirmProvider><SchrittErgebnis ergebnis={ergebnis} /><UebernehmenAktion ergebnis={ergebnis} /></ConfirmProvider></ToastProvider>);
}

afterEach(() => vi.restoreAllMocks());

describe('SchrittErgebnis', () => {
    it('zeigt den Rechenweg vom Jahr bis zum Verkaufspreis und den Endsatz je Abteilung', () => {
        zeichne();
        const weg = screen.getByRole('list', { name: 'Rechenweg' });
        expect(within(weg).getByText('Kosten im Jahr')).toBeVisible();
        expect(weg).toHaveTextContent('53.620,32');
        expect(weg).toHaveTextContent('1.576');
        expect(weg).toHaveTextContent('34,02');
        expect(weg).toHaveTextContent('41,84');
        expect(screen.getByRole('row', { name: /Montage/ })).toHaveTextContent('46,34');
        expect(screen.getByRole('button', { name: 'Mehr zu: Auf alle Arbeitsgänge übernehmen' })).toBeVisible();
    });

    it('fragt mit Satz und Jahr nach und meldet, wie viele Arbeitsgänge geändert wurden', async () => {
        const post = vi.spyOn(api, 'uebernehmeStundensatz').mockResolvedValue({ aktualisierteArbeitsgaenge: 14, jahr: 2026, satz: 41.84 });
        zeichne();
        await userEvent.click(screen.getByRole('button', { name: 'Auf alle Arbeitsgänge für 2026 übernehmen' }));
        expect(await screen.findByText(/41,84 € pro Stunde/)).toBeVisible();
        expect(post).not.toHaveBeenCalled();
        await userEvent.click(screen.getByRole('button', { name: 'Stundensatz übernehmen' }));
        expect(post).toHaveBeenCalledWith(2026);
        expect(await screen.findByText('Stundensatz 41,84 € für 14 Arbeitsgänge in 2026 eingetragen.')).toBeVisible();
    });

    it('sperrt das Übernehmen ohne verkaufbare Stunden und nennt den Grund', () => {
        zeichne(testErgebnis({ verkaeuflicheStundenGesamt: 0 }));
        const knopf = screen.getByRole('button', { name: 'Auf alle Arbeitsgänge für 2026 übernehmen' });
        expect(knopf).toBeDisabled();
        expect(screen.getByText('Es gibt noch keine verkaufbaren Stunden für 2026. Bitte zuerst Arbeitszeiten hinterlegen.')).toBeVisible();
    });
});
