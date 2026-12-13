import { render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../../ui/toast';
import { ConfirmProvider } from '../../../ui/confirm-dialog';
import { KiFunktionenListe } from './KiFunktionenListe';
import { bwaFunktion, funktion, kiEinstellungen, spamFunktion } from '../../../../features/ki/kiTestdaten';
import type { KiModellListeZustand } from '../../../../features/ki/useKiModellListe';
import { antwort } from '../../../../features/telefon/telefonTestdaten';

const modellListe: KiModellListeZustand = { status: 'leer', modelle: [], hinweise: [], fehler: null, laden: vi.fn(), verwerfen: vi.fn() };

function zeichne() {
    const einstellungen = kiEinstellungen({ funktionen: [funktion(), bwaFunktion(), spamFunktion({ zugestimmt: true })] });
    render(<MemoryRouter><ToastProvider><ConfirmProvider>
        <KiFunktionenListe einstellungen={einstellungen} modellListe={modellListe} onAenderung={vi.fn()} />
    </ConfirmProvider></ToastProvider></MemoryRouter>);
}

afterEach(() => vi.unstubAllGlobals());

describe('KiFunktionenListe – Spam-Prüfung', () => {
    it('zeigt nur an der Spam-Prüfung Tagesgrenze, Verbrauch und Auswertung', async () => {
        vi.stubGlobal('fetch', vi.fn(async () => antwort({ tage: 30, istSpamVonHand: 1, keinSpamVonHand: 0, automatischSpam: 3, kiPruefungen: 2, vielleichtSpamOffen: 0 })));
        zeichne();
        const spam = screen.getByRole('listitem', { name: 'Unklare E-Mails auf Spam prüfen' });
        expect(within(spam).getByRole('switch', { name: 'Einschalten' })).toHaveAttribute('aria-checked', 'true');
        expect(within(spam).getByRole('textbox', { name: 'Höchstens so viele Prüfungen pro Tag' })).toHaveValue('200');
        expect(within(spam).getByText('Heute geprüft: 12 von 200')).toBeInTheDocument();
        expect(await within(spam).findByRole('list', { name: 'Erkennung in den letzten 30 Tagen' })).toBeInTheDocument();

        const bwa = screen.getByRole('listitem', { name: 'Steuerberater-Auswertungen (BWA) auslesen' });
        expect(within(bwa).getByRole('switch', { name: 'Einschalten' })).toBeInTheDocument();
        expect(within(bwa).queryByRole('textbox')).toBeNull();
        expect(screen.getAllByTestId('spam-auswertung')).toHaveLength(1);
    });
});
