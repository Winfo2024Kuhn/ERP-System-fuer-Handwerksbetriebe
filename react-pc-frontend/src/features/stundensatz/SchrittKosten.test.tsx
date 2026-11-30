import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { ConfirmProvider } from '../../components/ui/confirm-dialog';
import { SchrittKosten } from './SchrittKosten';
import { testErgebnis } from './stundensatzTestdaten';
import type { GemeinkostenZeile, StundensatzErgebnis } from './stundensatzTypen';

const HINWEIS = /Abschreibungen fehlen noch/;

const abschreibung: GemeinkostenZeile = {
    schluessel: 'BWA:ABSCHREIBUNG', bezeichnung: 'Abschreibungen (große Anschaffungen)', betragAutomatisch: 0,
    betragEigen: null, betrag: 0, quelle: 'BWA', gestreckt: false, fehltVermutlich: true,
};

function zeichne(teil: Partial<StundensatzErgebnis>) {
    const ergebnis = testErgebnis({ gemeinkostenZeilen: [...testErgebnis().gemeinkostenZeilen, abschreibung], ...teil });
    const speichere = vi.fn(async () => true);
    render(<ToastProvider><ConfirmProvider><SchrittKosten ergebnis={ergebnis} speichere={speichere} neuLaden={vi.fn()} /></ConfirmProvider></ToastProvider>);
}

describe('SchrittKosten', () => {
    it('zeigt den Abschreibungs-Hinweis nur, wenn die Abschreibung fehlt', () => {
        zeichne({ abschreibungFehlt: false });
        expect(screen.queryByText(HINWEIS)).toBeNull();
    });

    it('warnt oben vor fehlender Abschreibung, ohne die Zeile doppelt zu markieren', () => {
        zeichne({ abschreibungFehlt: true });
        expect(screen.getByText(HINWEIS)).toBeVisible();
        expect(screen.getByRole('button', { name: 'Mehr zu: Abschreibungen' })).toBeVisible();
        const zeile = screen.getByRole('row', { name: 'Abschreibungen (große Anschaffungen)' });
        expect(within(zeile).queryByText('Fehlt hier was?')).toBeNull();
        expect(within(screen.getByRole('row', { name: 'Fahrzeuge' })).getByText('Fehlt hier was?')).toBeVisible();
    });

    it('springt mit „Betrag eintragen“ in das Betragsfeld der Abschreibung', async () => {
        zeichne({ abschreibungFehlt: true });
        await userEvent.click(screen.getByRole('button', { name: 'Betrag eintragen' }));
        expect(screen.getByRole('textbox', { name: 'Betrag pro Jahr für Abschreibungen (große Anschaffungen)' })).toHaveFocus();
    });
});
