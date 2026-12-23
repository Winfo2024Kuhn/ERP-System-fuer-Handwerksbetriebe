import { act, renderHook, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { AusgangsGeschaeftsDokument } from '../../../types';
import { ToastProvider } from '../../ui/toast';
import { BAULEISTUNG, DOKUMENT_MIT_STEUER } from './steuerTestHilfe';
import { useSteuerartUmstellen } from './useSteuerartUmstellen';

const dokument = { id: 7, ...DOKUMENT_MIT_STEUER } as unknown as AusgangsGeschaeftsDokument;
const MIT_13B = { id: 7, steuerart: BAULEISTUNG.steuerart, mwstSatz: 0, steuerHinweis: BAULEISTUNG.hinweis };

const antwort = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'content-type': 'application/json' } });

function starte(fetchMock: () => Promise<Response>, dok: AusgangsGeschaeftsDokument | null = dokument, sichern = vi.fn().mockResolvedValue({ ok: true, dokument: null })) {
    const abruf = vi.fn<(url: string, init?: RequestInit) => Promise<Response>>(fetchMock);
    vi.stubGlobal('fetch', abruf);
    const onUmgestellt = vi.fn();
    const reihe: string[] = [];
    const ohneSpeichern = async <T,>(aufgabe: () => Promise<T>) => {
        reihe.push('zu');
        try { return await aufgabe(); } finally { reihe.push('auf'); }
    };
    abruf.mockImplementation((...args) => { reihe.push(args[0]); return fetchMock(); });
    sichern.mockImplementation(((alt = sichern.getMockImplementation()) => (...args: unknown[]) => { reihe.push('sichern'); return alt?.(...args); })());
    onUmgestellt.mockImplementation(() => { reihe.push('übernommen'); });
    const { result } = renderHook(() => useSteuerartUmstellen({ dokument: dok, sichern, ohneSpeichern, onUmgestellt }), { wrapper: ToastProvider });
    return { result, abruf, onUmgestellt, sichern, reihe };
}

afterEach(() => vi.unstubAllGlobals());

describe('useSteuerartUmstellen', () => {
    it('sichert zuerst, schickt dann die gewünschte Steuerart und übernimmt das Dokument', async () => {
        const { result, abruf, onUmgestellt, sichern } = starte(() => Promise.resolve(antwort(MIT_13B)));
        await act(() => result.current.umstellen('BAULEISTUNG_13B'));

        expect(abruf).toHaveBeenCalledExactlyOnceWith('/api/ausgangs-dokumente/7/steuerart', expect.objectContaining({ method: 'PUT', body: '{"steuerart":"BAULEISTUNG_13B"}' }));
        expect(sichern.mock.invocationCallOrder[0]).toBeLessThan(abruf.mock.invocationCallOrder[0]);
        expect(onUmgestellt).toHaveBeenCalledExactlyOnceWith(MIT_13B);
        expect(screen.getByText('Umsatzsteuer umgestellt. Das Dokument rechnet jetzt ohne Umsatzsteuer.')).toBeInTheDocument();
        expect(result.current.stelltUm).toBe(false);
    });

    it('sperrt das Speichern erst nach dem eigenen Sichern und bis das Dokument übernommen ist', async () => {
        const { result, reihe } = starte(() => Promise.resolve(antwort(MIT_13B)));
        await act(() => result.current.umstellen('BAULEISTUNG_13B'));
        expect(reihe).toEqual(['sichern', 'zu', '/api/ausgangs-dokumente/7/steuerart', 'übernommen', 'auf']);
    });

    it('stellt nicht um, wenn das Sichern scheitert', async () => {
        const { result, abruf } = starte(() => Promise.resolve(antwort(MIT_13B)), dokument, vi.fn().mockResolvedValue({ ok: false }));
        await act(() => result.current.umstellen('BAULEISTUNG_13B'));
        expect(abruf).not.toHaveBeenCalled();
        expect(result.current.stelltUm).toBe(false);
    });

    it('macht ohne gespeichertes Dokument nichts', async () => {
        const { result, abruf, sichern } = starte(() => Promise.resolve(antwort(MIT_13B)), null);
        await act(() => result.current.umstellen('BAULEISTUNG_13B'));
        expect(sichern).not.toHaveBeenCalled();
        expect(abruf).not.toHaveBeenCalled();
    });

    it('zeigt den Text des Servers und übernimmt nichts', async () => {
        const { result, onUmgestellt } = starte(() => Promise.resolve(antwort({ message: 'Wähl zuerst einen Kunden aus.' }, 400)));
        await act(() => result.current.umstellen('BAULEISTUNG_13B'));
        expect(screen.getByText('Wähl zuerst einen Kunden aus.')).toBeInTheDocument();
        expect(onUmgestellt).not.toHaveBeenCalled();
        expect(result.current.stelltUm).toBe(false);
    });

    it('meldet sich als beschäftigt und nimmt solange keinen zweiten Klick an', async () => {
        let freigeben: (r: Response) => void = () => { };
        const { result, abruf } = starte(() => new Promise<Response>(fertig => { freigeben = fertig; }));
        let lauf = Promise.resolve();
        await act(async () => { lauf = result.current.umstellen('BAULEISTUNG_13B'); await Promise.resolve(); });
        expect(result.current.stelltUm).toBe(true);
        await act(() => result.current.umstellen('REGEL'));
        await act(async () => { freigeben(antwort(MIT_13B)); await lauf; });
        expect(abruf).toHaveBeenCalledTimes(1);
        expect(result.current.stelltUm).toBe(false);
    });
});
