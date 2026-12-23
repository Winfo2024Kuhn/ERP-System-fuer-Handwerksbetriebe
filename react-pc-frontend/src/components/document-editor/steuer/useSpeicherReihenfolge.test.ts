import { act, renderHook } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { useSpeicherReihenfolge } from './useSpeicherReihenfolge';

/** Verspricht ein Ergebnis, das der Test selbst freigibt. */
function wartend<T>() {
    let fertig: (wert: T) => void = () => { };
    let scheitert: (grund: Error) => void = () => { };
    const lauf = new Promise<T>((ja, nein) => { fertig = ja; scheitert = nein; });
    return { lauf, fertig, scheitert };
}
const einmalDurch = () => act(async () => { await new Promise(weiter => setTimeout(weiter)); });

function starte(speichern: () => Promise<string>) {
    return renderHook(({ s }) => useSpeicherReihenfolge(s), { initialProps: { s: speichern } });
}

describe('useSpeicherReihenfolge', () => {
    it('speichert ohne laufendes Umstellen sofort', async () => {
        const { result } = starte(() => Promise.resolve('gespeichert'));
        expect(await result.current.speichern()).toBe('gespeichert');
    });

    it('hält das Speichern zurück, solange umgestellt wird, und speichert dann einmal den neuesten Stand', async () => {
        const alt = vi.fn(() => Promise.resolve('alt'));
        const neu = vi.fn(() => Promise.resolve('neu'));
        const { result, rerender } = starte(alt);
        const umstellen = wartend<void>();
        const lauf = result.current.ohneSpeichern(() => umstellen.lauf);
        await einmalDurch();
        expect(result.current.speichernWartet()).toBe(true);

        const ergebnisse = Promise.all([result.current.speichern(), result.current.speichern()]);
        rerender({ s: neu });
        await einmalDurch();
        expect(alt).not.toHaveBeenCalled();
        expect(neu).not.toHaveBeenCalled();

        umstellen.fertig();
        await lauf;
        expect(await ergebnisse).toEqual(['neu', 'neu']);
        expect(neu).toHaveBeenCalledTimes(1);
        expect(alt).not.toHaveBeenCalled();
        expect(result.current.speichernWartet()).toBe(false);
    });

    it('gibt das Speichern auch frei, wenn das Umstellen scheitert', async () => {
        const speichern = vi.fn(() => Promise.resolve('gespeichert'));
        const { result } = starte(speichern);
        const umstellen = wartend<void>();
        const lauf = expect(result.current.ohneSpeichern(() => umstellen.lauf)).rejects.toThrow('abgelehnt');
        await einmalDurch();
        const gespeichert = result.current.speichern();
        umstellen.scheitert(new Error('abgelehnt'));
        await lauf;
        expect(await gespeichert).toBe('gespeichert');
    });

    it('beginnt das Umstellen erst, wenn ein laufendes Speichern fertig ist', async () => {
        const speichern = wartend<string>();
        const { result } = starte(() => speichern.lauf);
        void result.current.speichern();
        const aufgabe = vi.fn(() => Promise.resolve());
        const lauf = result.current.ohneSpeichern(aufgabe);
        await einmalDurch();
        expect(aufgabe).not.toHaveBeenCalled();

        speichern.fertig('gespeichert');
        await lauf;
        expect(aufgabe).toHaveBeenCalledTimes(1);
    });
});
