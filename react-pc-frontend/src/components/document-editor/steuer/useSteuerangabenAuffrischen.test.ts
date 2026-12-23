import { act, renderHook, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { AusgangsGeschaeftsDokument } from '../../../types';
import { useSteuerangabenAuffrischen } from './useSteuerangabenAuffrischen';

const gesperrt = { id: 3, betreff: 'Geländer', steuerart: 'REGEL', bauleistung: { aktiv: false, sperrgrund: 'Grund' } } as unknown as AusgangsGeschaeftsDokument;
const VOM_SERVER = { id: 3, betreff: 'anders', steuerart: 'REGEL', bauleistung: { aktiv: false, sperrgrund: null } };

function starte(dokument: AusgangsGeschaeftsDokument | null, aktiv = true) {
    const abruf = vi.fn(() => Promise.resolve(new Response(JSON.stringify(VOM_SERVER))));
    vi.stubGlobal('fetch', abruf);
    const setDokument = vi.fn<(neu: (d: AusgangsGeschaeftsDokument | null) => AusgangsGeschaeftsDokument | null) => void>();
    const { unmount } = renderHook(() => useSteuerangabenAuffrischen({ dokument, aktiv, setDokument }));
    return { abruf, setDokument, unmount };
}
const zurueckZumTab = () => act(() => { window.dispatchEvent(new Event('focus')); });

afterEach(() => vi.unstubAllGlobals());

describe('useSteuerangabenAuffrischen', () => {
    it('holt beim Zurückkommen nur die Umsatzsteuer, der Text bleibt', async () => {
        const { setDokument } = starte(gesperrt);
        zurueckZumTab();
        await waitFor(() => expect(setDokument).toHaveBeenCalledTimes(1));
        const neu = setDokument.mock.calls[0][0];
        expect(neu(gesperrt)).toMatchObject({ betreff: 'Geländer', bauleistung: { aktiv: false, sperrgrund: null } });
    });

    it('verwirft die Antwort, wenn das Dokument inzwischen gespeichert oder umgestellt wurde', async () => {
        const { setDokument } = starte(gesperrt);
        zurueckZumTab();
        await waitFor(() => expect(setDokument).toHaveBeenCalledTimes(1));
        const inzwischen = { ...gesperrt };
        expect(setDokument.mock.calls[0][0](inzwischen)).toBe(inzwischen);
    });

    it('fragt auch nach, wenn nur das Umstellen gesperrt ist (Kleinunternehmer ohne Schalter)', async () => {
        const { abruf } = starte({ ...gesperrt, bauleistung: null, steuerartSperrgrund: 'Grund' });
        zurueckZumTab();
        await waitFor(() => expect(abruf).toHaveBeenCalledTimes(1));
    });

    it.each([
        ['ohne Sperrgrund', { ...gesperrt, bauleistung: { aktiv: false, sperrgrund: null } }, true],
        ['ohne Schalter', { ...gesperrt, bauleistung: null }, true],
        ['beim reinen Lesen', gesperrt, false],
        ['ohne Dokument', null, true],
    ])('fragt %s nicht nach', (_, dokument, aktiv) => {
        const { abruf } = starte(dokument, aktiv);
        zurueckZumTab();
        expect(abruf).not.toHaveBeenCalled();
    });
});
