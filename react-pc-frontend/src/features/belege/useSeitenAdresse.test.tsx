import { act, renderHook } from '@testing-library/react';
import { createMemoryRouter, RouterProvider, useLocation, useNavigate } from 'react-router-dom';
import type { ReactNode } from 'react';
import { afterEach, describe, expect, it } from 'vitest';
import { useSeitenAdresse } from './useSeitenAdresse';

afterEach(() => sessionStorage.clear());

function starte(adresse: string) {
    let inhalt: ReactNode = null;
    const Huelle = () => <>{inhalt}</>;
    const router = createMemoryRouter([{ path: '*', element: <Huelle /> }], { initialEntries: [adresse] });
    const { result, unmount } = renderHook(() => ({ adresse: useSeitenAdresse('kasse', ['monat', 'suche']), ort: useLocation(), gehe: useNavigate() }), {
        wrapper: ({ children }) => { inhalt = children; return <RouterProvider router={router} />; },
    });
    return { result, unmount };
}

describe('Adresse von Kasse und Belege', () => {
    it('schreibt in die Adresse, und „Zurück“ macht das Öffnen rückgängig', async () => {
        const { result } = starte('/kasse?monat=2026-11');
        await act(async () => result.current.adresse.setze({ belegId: 5 }));
        expect(result.current.ort.search).toBe('?monat=2026-11&belegId=5');
        await act(async () => result.current.adresse.schliesse('belegId'));
        expect(result.current.ort.search).toBe('?monat=2026-11');
        expect(result.current.adresse.wert('belegId')).toBeNull();
    });

    it('schließt auch dann sauber, wenn die Seite direkt mit offenem Beleg aufging', async () => {
        const { result } = starte('/kasse?belegId=5&pruefen=bar');
        await act(async () => result.current.adresse.schliesse('belegId', 'pruefen'));
        expect(result.current.ort.search).toBe('');
    });

    it('merkt sich Monat und Suche beim Wechsel auf eine andere Seite und zurück', async () => {
        const erste = starte('/kasse');
        await act(async () => erste.result.current.adresse.setze({ monat: '2026-10', suche: 'Bau', belegId: 3 }));
        erste.unmount();
        const { result } = starte('/kasse');
        await act(async () => undefined);
        expect(result.current.adresse.wert('monat')).toBe('2026-10');
        expect(result.current.ort.search).toBe('?monat=2026-10&suche=Bau');
    });

    it('behält den neuen Monat, wenn die entprellte Suche sich erst danach meldet', async () => {
        const { result } = starte('/kasse?suche=Bau');
        const vomSuchfeld = result.current.adresse.setze;
        await act(async () => result.current.adresse.setze({ monat: '2026-11' }));
        await act(async () => vomSuchfeld({ suche: '' }, { ersetzen: true }));
        expect(result.current.ort.search).toBe('?monat=2026-11');
    });

    it('lässt einer Adresse mit eigenen Angaben den Vortritt', async () => {
        sessionStorage.setItem('seiten-adresse-kasse', 'monat=2026-10');
        const { result } = starte('/kasse?belegId=9');
        await act(async () => undefined);
        expect(result.current.adresse.wert('monat')).toBeNull();
    });
});
