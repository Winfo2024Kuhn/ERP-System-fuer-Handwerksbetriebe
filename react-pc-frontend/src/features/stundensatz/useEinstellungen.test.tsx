import type { ReactNode } from 'react';
import { act, renderHook, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import * as api from './stundensatzApi';
import { testErgebnis } from './stundensatzTestdaten';
import { useEinstellungen } from './useEinstellungen';
import type { StundensatzErgebnis } from './stundensatzTypen';

const wrapper = ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>;

function zeichne() {
    const speichere = vi.fn(async (anfrage: () => Promise<StundensatzErgebnis>) => { await anfrage(); return true; });
    const { result } = renderHook(() => useEinstellungen(testErgebnis(), speichere), { wrapper });
    return { result, speichere };
}

afterEach(() => vi.restoreAllMocks());

describe('useEinstellungen', () => {
    it('schickt beim Abschluss einer Eingabe alle Einstellungen gesammelt', async () => {
        const put = vi.spyOn(api, 'speichereEinstellungen').mockResolvedValue(testErgebnis());
        const { result } = zeichne();
        let ok = false;
        await act(async () => { ok = await result.current.uebernimm({ wagnis: '4,5' }); });
        expect(ok).toBe(true);
        expect(put).toHaveBeenCalledWith(2026, {
            interneQuoteProzent: 5, gewinnProzent: 20, wagnisProzent: 4.5, abteilungAufschlaege: [{ abteilungId: 2, aufschlagEuro: 4.5 }],
        });
    });

    it('übernimmt einen Aufschlag einer Abteilung zusammen mit den übrigen Werten', async () => {
        const put = vi.spyOn(api, 'speichereEinstellungen').mockResolvedValue(testErgebnis());
        const { result } = zeichne();
        await act(async () => { await result.current.uebernimm({ aufschlag: { abteilungId: 2, entwurf: '-3' } }); });
        expect(put.mock.calls[0][1].abteilungAufschlaege).toEqual([{ abteilungId: 2, aufschlagEuro: -3 }]);
    });

    it('meldet ungültige Werte und sendet nichts', async () => {
        const put = vi.spyOn(api, 'speichereEinstellungen');
        const { result, speichere } = zeichne();
        let ok = true;
        await act(async () => { ok = await result.current.uebernimm({ wagnis: '60' }); });
        expect(ok).toBe(false);
        expect(await screen.findByText('Wagnis darf höchstens 50 sein.')).toBeVisible();
        expect(put).not.toHaveBeenCalled();
        expect(speichere).not.toHaveBeenCalled();
    });

    it('sendet nichts, wenn der Wert gleich bleibt', async () => {
        const { result, speichere } = zeichne();
        await act(async () => { await result.current.uebernimm({ gewinn: '20,00' }); });
        expect(speichere).not.toHaveBeenCalled();
    });
});
