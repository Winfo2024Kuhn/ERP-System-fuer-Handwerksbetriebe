import { act, renderHook, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { adresseVon, useReiterInAdresse } from './useReiterInAdresse';

const REITER = ['email', 'ki', 'nummern'] as const;
const adresse = (hash: string) => {
    window.history.replaceState(null, '', `/${hash}`);
    window.dispatchEvent(new HashChangeEvent('hashchange'));
};
const jaSofort = () => true;
const starte = (darf: (art: 'thema' | 'reiter') => boolean | Promise<boolean> = jaSofort) =>
    renderHook(() => useReiterInAdresse(REITER, 'email', darf));

describe('useReiterInAdresse', () => {
    afterEach(() => window.history.replaceState(null, '', '/'));

    it('baut Adressen für Reiter und Thema', () => {
        expect(adresseVon('ki')).toBe('#ki');
        expect(adresseVon('ki', 'anbieter')).toBe('#ki/anbieter');
    });

    it('wechselt ohne offene Änderungen sofort und merkt sich Reiter und Thema in der Adresse', () => {
        const { result } = starte();
        act(() => { expect(result.current.wechsle('ki')).toBe(true); });
        expect(result.current).toMatchObject({ aktiv: 'ki', thema: undefined });
        expect(window.location.hash).toBe('#ki');
        act(() => { result.current.wechsle('ki', 'funktionen'); });
        expect(result.current).toMatchObject({ aktiv: 'ki', thema: 'funktionen' });
        expect(window.location.hash).toBe('#ki/funktionen');
    });

    it('liest Reiter und Thema aus der Adresse, auch nachträglich', () => {
        window.history.replaceState(null, '', '/#nummern/protokoll');
        const { result } = starte();
        expect(result.current).toMatchObject({ aktiv: 'nummern', thema: 'protokoll' });
        act(() => adresse('#ki/anbieter'));
        expect(result.current).toMatchObject({ aktiv: 'ki', thema: 'anbieter' });
        act(() => adresse('#gibtsnicht/x'));
        expect(result.current).toMatchObject({ aktiv: 'ki', thema: 'anbieter' });
    });

    it('unterscheidet für die Rückfrage Themen- und Reiterwechsel', () => {
        const darf = vi.fn(() => true);
        const { result } = starte(darf);
        act(() => { result.current.wechsle('email', 'x'); });
        expect(darf).toHaveBeenLastCalledWith('thema');
        act(() => { result.current.wechsle('ki'); });
        expect(darf).toHaveBeenLastCalledWith('reiter');
    });

    it('bleibt im Reiter, wenn die Rückfrage abgelehnt wird, auch bei einem Wechsel über die Adresse', async () => {
        window.history.replaceState(null, '', '/#nummern/dokument');
        const fragen = vi.fn().mockResolvedValue(false);
        const { result } = starte(fragen);
        await act(async () => { expect(await result.current.wechsle('ki')).toBe(false); });
        expect(result.current.aktiv).toBe('nummern');
        await act(async () => adresse('#ki'));
        expect(fragen).toHaveBeenCalledTimes(2);
        expect(result.current).toMatchObject({ aktiv: 'nummern', thema: 'dokument' });
        expect(window.location.hash).toBe('#nummern/dokument');
    });

    it('wechselt nach Zustimmung und fragt beim selben Ziel nicht', async () => {
        window.history.replaceState(null, '', '/#nummern');
        const fragen = vi.fn().mockResolvedValue(true);
        const { result } = starte(fragen);
        act(() => { result.current.wechsle('nummern'); });
        expect(fragen).not.toHaveBeenCalled();
        act(() => { void result.current.wechsle('ki'); });
        await waitFor(() => expect(result.current.aktiv).toBe('ki'));
    });
});
