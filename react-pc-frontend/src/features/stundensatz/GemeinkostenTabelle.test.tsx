import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { GemeinkostenTabelle } from './GemeinkostenTabelle';
import * as api from './stundensatzApi';
import { testErgebnis } from './stundensatzTestdaten';
import type { StundensatzErgebnis } from './stundensatzTypen';

function zeichne(ergebnis: StundensatzErgebnis = testErgebnis()) {
    const speichere = vi.fn(async (anfrage: () => Promise<StundensatzErgebnis>) => { await anfrage(); return true; });
    render(<ToastProvider><GemeinkostenTabelle ergebnis={ergebnis} speichere={speichere} /></ToastProvider>);
    return speichere;
}

afterEach(() => vi.restoreAllMocks());

describe('GemeinkostenTabelle', () => {
    it('zeigt Quelle, Betrag, „Fehlt hier was?“ und die Vergleichszahl der Belege', () => {
        zeichne();
        const fahrzeuge = screen.getByRole('row', { name: /Fahrzeuge/ });
        expect(within(fahrzeuge).getByText('aus BWA')).toBeVisible();
        expect(within(fahrzeuge).getByText('Fehlt hier was?')).toBeVisible();
        expect(screen.getByText(/Zum Vergleich: Belege im Programm/)).toHaveTextContent('3.100,00');
        expect(screen.getByRole('button', { name: 'Mehr zu: Betrag pro Jahr' })).toBeVisible();
    });

    it('überschreibt einen Betrag mit Enter und prüft ihn vorher', async () => {
        const put = vi.spyOn(api, 'speichereGemeinkosten').mockResolvedValue(testErgebnis());
        zeichne();
        const feld = screen.getByRole('textbox', { name: 'Betrag pro Jahr für Versicherungen & Beiträge' });
        await userEvent.clear(feld);
        await userEvent.type(feld, '-5{Enter}');
        expect(await screen.findByText('Betrag pro Jahr muss mindestens 0 sein.')).toBeVisible();
        expect(put).not.toHaveBeenCalled();
        await userEvent.clear(feld);
        await userEvent.type(feld, '5100{Enter}');
        expect(put).toHaveBeenCalledWith(2026, 'BWA:VERSICHERUNG_BEITRAG', 5100);
    });

    it('verwirft mit Escape', async () => {
        const put = vi.spyOn(api, 'speichereGemeinkosten').mockResolvedValue(testErgebnis());
        zeichne();
        const feld = screen.getByRole('textbox', { name: 'Betrag pro Jahr für Versicherungen & Beiträge' });
        await userEvent.clear(feld);
        await userEvent.type(feld, '1{Escape}');
        await userEvent.tab();
        expect(feld).toHaveValue('4200');
        expect(put).not.toHaveBeenCalled();
    });

    it('nimmt bei einem eigenen Wert auf Knopfdruck wieder den automatischen', async () => {
        const put = vi.spyOn(api, 'speichereGemeinkosten').mockResolvedValue(testErgebnis());
        const eigen = testErgebnis({
            gemeinkostenZeilen: [{ schluessel: 'BWA:RAUM', bezeichnung: 'Miete, Strom & Werkstatt', betragAutomatisch: 9000, betragEigen: 9600, betrag: 9600, quelle: 'EIGEN', gestreckt: false, fehltVermutlich: false }],
        });
        zeichne(eigen);
        expect(screen.getByText('selbst eingetragen')).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: 'Automatischen Wert nehmen für Miete, Strom & Werkstatt' }));
        expect(put).toHaveBeenCalledWith(2026, 'BWA:RAUM', null);
    });

    it('kennzeichnet die Abschreibung aus dem Vorjahr', () => {
        zeichne(testErgebnis({
            gemeinkostenZeilen: [{ schluessel: 'BWA:ABSCHREIBUNG', bezeichnung: 'Abschreibungen (große Anschaffungen)', betragAutomatisch: 8000, betragEigen: null, betrag: 8000, quelle: 'BWA_VORJAHR', gestreckt: false, fehltVermutlich: false }],
        }));
        expect(within(screen.getByRole('row', { name: /Abschreibungen/ })).getByText('aus BWA Vorjahr')).toBeVisible();
    });

    it('kennzeichnet Beträge aus den festen Kosten', () => {
        zeichne(testErgebnis({
            gemeinkostenZeilen: [{ schluessel: 'BWA:RAUM', bezeichnung: 'Miete, Strom & Werkstatt', betragAutomatisch: 14400, betragEigen: null, betrag: 14400, quelle: 'FESTE_KOSTEN', gestreckt: false, fehltVermutlich: false }],
        }));
        expect(within(screen.getByRole('row', { name: /Miete, Strom & Werkstatt/ })).getByText('aus deinen festen Kosten')).toBeVisible();
    });

    it('erklärt den Privatanteil an Fahrzeugen und Telefon', () => {
        zeichne(testErgebnis({
            gemeinkostenZeilen: [
                ...testErgebnis().gemeinkostenZeilen,
                { schluessel: 'BWA:BUERO_TELEFON', bezeichnung: 'Büro, Telefon & Software', betragAutomatisch: 900, betragEigen: null, betrag: 900, quelle: 'BWA', gestreckt: false, fehltVermutlich: false },
            ],
        }));
        expect(within(screen.getByRole('row', { name: /Fahrzeuge/ })).getByRole('button', { name: 'Mehr zu: Privatanteil' })).toBeVisible();
        expect(within(screen.getByRole('row', { name: /Büro, Telefon/ })).getByRole('button', { name: 'Mehr zu: Privatanteil' })).toBeVisible();
        expect(within(screen.getByRole('row', { name: /Versicherungen/ })).queryByRole('button', { name: 'Mehr zu: Privatanteil' })).toBeNull();
    });

    it('zeigt ohne BWA keine Vergleichszahl', () => {
        zeichne(testErgebnis({ gemeinkostenQuelle: 'BELEGE', bwaStand: null }));
        expect(screen.queryByText(/Zum Vergleich/)).toBeNull();
    });
});
