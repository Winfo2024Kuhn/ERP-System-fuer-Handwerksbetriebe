import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { ConfirmProvider } from '../../components/ui/confirm-dialog';
import { SchrittErgebnis, UebernehmenAktion } from './SchrittErgebnis';
import * as api from './stundensatzApi';
import { testErgebnis, testSatz } from './stundensatzTestdaten';
import type { StundensatzErgebnis } from './stundensatzTypen';

function zeichne(ergebnis: StundensatzErgebnis = testErgebnis(), onUebernommen = vi.fn()) {
    render(<ToastProvider><ConfirmProvider><SchrittErgebnis ergebnis={ergebnis} /><UebernehmenAktion ergebnis={ergebnis} onUebernommen={onUebernommen} /></ConfirmProvider></ToastProvider>);
    return onUebernommen;
}

const mitZuNiedrigen = () => testErgebnis({
    satzVergleich: [
        testSatz({ arbeitsgangId: 1, bezeichnung: 'Schweißen', zuNiedrig: true }),
        testSatz({ arbeitsgangId: 2, bezeichnung: 'Aufmaß', zuNiedrig: true }),
        testSatz({ arbeitsgangId: 3, bezeichnung: 'Treppenbau', zuNiedrig: false }),
    ],
    anzahlZuNiedrig: 2,
});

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
        const onUebernommen = zeichne();
        await userEvent.click(screen.getByRole('button', { name: 'Auf alle Arbeitsgänge für 2026 übernehmen' }));
        expect(await screen.findByText(/41,84 € pro Stunde/)).toBeVisible();
        expect(post).not.toHaveBeenCalled();
        await userEvent.click(screen.getByRole('button', { name: 'Stundensatz übernehmen' }));
        expect(post).toHaveBeenCalledWith(2026, false);
        expect(await screen.findByText('Stundensatz 41,84 € für 14 Arbeitsgänge in 2026 eingetragen.')).toBeVisible();
        expect(onUebernommen).toHaveBeenCalledTimes(1);
    });

    it('erhöht auf Wunsch nur die zu niedrigen Sätze und nennt vorher die Zahl', async () => {
        const post = vi.spyOn(api, 'uebernehmeStundensatz').mockResolvedValue({ aktualisierteArbeitsgaenge: 2, jahr: 2026, satz: 41.84 });
        const onUebernommen = zeichne(mitZuNiedrigen());
        const nurErhoehen = screen.getByRole('button', { name: 'Nur zu niedrige Sätze erhöhen' });
        expect(nurErhoehen).not.toHaveClass('bg-white');
        expect(screen.getByRole('button', { name: 'Auf alle Arbeitsgänge für 2026 übernehmen' })).toHaveClass('bg-white');
        await userEvent.click(nurErhoehen);
        const frage = await screen.findByRole('dialog', { name: 'Zu niedrige Sätze erhöhen' });
        expect(frage).toHaveTextContent('2 Arbeitsgänge bekommen für 2026 den vorgeschlagenen Satz. Höhere Sätze bleiben stehen.');
        await userEvent.click(within(frage).getByRole('button', { name: 'Sätze erhöhen' }));
        expect(post).toHaveBeenCalledWith(2026, true);
        expect(await screen.findByText('2 Sätze für 2026 erhöht.')).toBeVisible();
        expect(onUebernommen).toHaveBeenCalledTimes(1);
    });

    it('bietet „Nur zu niedrige Sätze erhöhen“ nur an, wenn welche zu niedrig sind', () => {
        zeichne(testErgebnis({ satzVergleich: [testSatz({ zuNiedrig: false })], anzahlZuNiedrig: 0 }));
        expect(screen.queryByRole('button', { name: 'Nur zu niedrige Sätze erhöhen' })).toBeNull();
        expect(screen.getByRole('button', { name: 'Auf alle Arbeitsgänge für 2026 übernehmen' })).toBeEnabled();
    });

    it('zeigt den Vergleich der Sätze unter dem Rechenweg', () => {
        zeichne(mitZuNiedrigen());
        expect(screen.getByRole('heading', { name: 'Deine Sätze im Vergleich' })).toBeVisible();
    });

    it('sperrt das Übernehmen ohne verkaufbare Stunden und nennt den Grund', () => {
        zeichne(testErgebnis({ verkaeuflicheStundenGesamt: 0 }));
        const knopf = screen.getByRole('button', { name: 'Auf alle Arbeitsgänge für 2026 übernehmen' });
        expect(knopf).toBeDisabled();
        expect(screen.getByText('Es gibt noch keine verkaufbaren Stunden für 2026. Bitte zuerst Arbeitszeiten hinterlegen.')).toBeVisible();
    });
});
