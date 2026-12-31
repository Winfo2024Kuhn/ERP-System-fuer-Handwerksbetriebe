import { cleanup, fireEvent, screen } from '@testing-library/react';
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

    it('zeigt bei Bargeld die Richtung am Betrag und öffnet das Bearbeiten', () => {
        const { onBearbeiten } = oeffne({ betragBrutto: 20 });
        expect(screen.getByText(/^−\s20,00\s€$/)).toBeVisible();
        fireEvent.click(screen.getByRole('button', { name: 'Bearbeiten' }));
        expect(onBearbeiten).toHaveBeenCalled();
    });
});
