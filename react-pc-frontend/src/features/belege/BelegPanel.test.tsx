import { cleanup, fireEvent, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { Beleg } from '../../types';
import { stubbeKasse, zeige } from '../kasse/kasseTestdaten';
import { BelegPanel } from './BelegPanel';
import { beleg } from './belegTestdaten';

function oeffne(teil: Partial<Beleg>) {
    stubbeKasse(() => undefined);
    const rufe = { onClose: vi.fn(), onBearbeiten: vi.fn(), onGeaendert: vi.fn() };
    zeige(<BelegPanel beleg={beleg({ belegKategorie: 'KASSE_AUSGABE', status: 'VALIDIERT', beschreibung: 'Schrauben', ...teil })} {...rufe} />);
    return rufe;
}
const da = (name: string) => screen.queryByRole('button', { name }) !== null;

afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

describe('Seitenfenster einer Buchung', () => {
    it.each([
        ['noch offen', {}, { Bearbeiten: true, Verwerfen: true, Stornieren: false }, null],
        ['fest gebucht', { festgeschrieben: true }, { Bearbeiten: true, Verwerfen: false, Stornieren: true }, 'Fest gebucht'],
        ['storniert', { festgeschrieben: true, storniertDurchBelegId: 8 }, { Bearbeiten: true, Verwerfen: false, Stornieren: false }, 'Storniert'],
        ['Gegenbuchung', { festgeschrieben: true, stornoFuerBelegId: 7 }, { Bearbeiten: true, Verwerfen: false, Stornieren: false }, 'Gegenbuchung'],
        ['verworfen', { status: 'VERWORFEN' }, { Bearbeiten: false, Verwerfen: false, Stornieren: false }, 'Verworfen'],
    ] as [string, Partial<Beleg>, Record<string, boolean>, string | null][])('%s: zeigt genau die Knöpfe, die gehen', (_, teil, knoepfe, stand) => {
        oeffne(teil);
        expect(Object.fromEntries(Object.keys(knoepfe).map((name) => [name, da(name)]))).toEqual(knoepfe);
        if (stand) expect(screen.getByText(stand)).toBeVisible();
    });

    it.each([
        ['mit Hinweis als Warnung', 'Die Rechnung RE-2027-001 bleibt bezahlt, weil dort eine andere Zahlung steht. Prüf sie in den Offenen Posten.'],
        ['ohne Hinweis nur die Erfolgsmeldung', null],
    ])('Storno: %s', async (_, hinweis) => {
        const { onGeaendert } = oeffne({ festgeschrieben: true });
        stubbeKasse(({ methode, pfad }) => methode === 'POST' && pfad.endsWith('/storno') ? { id: 8, hinweis } : undefined);
        fireEvent.click(screen.getByRole('button', { name: 'Stornieren' }));
        fireEvent.click(screen.getByRole('button', { name: 'Doppelt eingetragen' }));
        fireEvent.click(screen.getByRole('button', { name: 'Buchung stornieren' }));
        expect(await screen.findByText(/^Buchung storniert\./)).toBeVisible();
        await waitFor(() => expect(onGeaendert).toHaveBeenCalledWith(true));
        if (hinweis) expect(screen.getByRole('alert')).toHaveTextContent(hinweis);
        else expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    });

    it.each([
        ['mit Kundenrechnung', { belegKategorie: 'KASSE_EINNAHME', ausgangsrechnungId: 5 }, true],
        ['ohne Kundenrechnung', { belegKategorie: 'KASSE_EINNAHME' }, false],
    ] as [string, Partial<Beleg>, boolean][])('Verwerfen %s', (_, teil, wiederOffen) => {
        oeffne(teil);
        fireEvent.click(screen.getByRole('button', { name: 'Verwerfen' }));
        expect(screen.queryByText('Die Kundenrechnung dazu ist danach wieder offen, außer sie ist inzwischen anders erledigt.') !== null).toBe(wiederOffen);
    });

    it('zeigt bei Bargeld die Richtung am Betrag und öffnet das Bearbeiten', () => {
        const { onBearbeiten } = oeffne({ betragBrutto: 20 });
        expect(screen.getByText(/^−\s20,00\s€$/)).toBeVisible();
        fireEvent.click(screen.getByRole('button', { name: 'Bearbeiten' }));
        expect(onBearbeiten).toHaveBeenCalled();
    });
});
