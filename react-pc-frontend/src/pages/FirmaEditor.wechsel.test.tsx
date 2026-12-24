import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../components/ui/confirm-dialog';
import { ToastProvider } from '../components/ui/toast';
import FirmaEditor from './FirmaEditor';

// Mehrere Wechsel, während noch gespeichert wird: Genau einer darf laufen. Der Themenwechsel der Firma geht über den Router.

const FIRMA = { id: 1, firmenname: 'Mustermann Metallbau', iban: 'DE-ALT' };
const HINWEIS = 'Wird noch gespeichert. Danach geht es weiter.';

afterEach(() => vi.unstubAllGlobals());

/** Firma mit geänderter IBAN; mit `speichern` läuft das Speichern und endet erst mit `antworte`. */
async function zeige({ speichern = true } = {}) {
    const user = userEvent.setup();
    let antwortet: (r: Response) => void = () => {};
    vi.stubGlobal('fetch', vi.fn((url: string, init?: RequestInit) => init?.method === 'PUT'
        ? new Promise<Response>(resolve => { antwortet = resolve; })
        : Promise.resolve(new Response(JSON.stringify(url === '/api/firma' ? FIRMA : []), { status: 200 }))));
    const router = createMemoryRouter(
        [{ path: '/firma', element: <FirmaEditor /> }, { path: '/weg', element: <p>Andere Seite</p> }, { path: '/vorher', element: <p>Vorherige Seite</p> }],
        { initialEntries: ['/vorher', '/firma?reiter=firma&unterreiter=bank'], initialIndex: 1 },
    );
    render(<ToastProvider><ConfirmProvider><RouterProvider router={router} /></ConfirmProvider></ToastProvider>);
    const iban = await screen.findByRole('textbox', { name: 'IBAN' });
    await user.clear(iban);
    await user.type(iban, 'DE-NEU');
    if (speichern) await user.click(screen.getByRole('button', { name: 'Speichern' }));
    return {
        user, router,
        thema: (name: RegExp) => user.click(screen.getByRole('link', { name })),
        gehe: (ziel: string | number) => act(async () => { await router.navigate(ziel as string); }),
        antworte: () => act(async () => antwortet(new Response(JSON.stringify({ ...FIRMA, iban: 'DE-NEU' }), { status: 200 }))),
    };
}

function warntBeimSchliessen() {
    const e = new Event('beforeunload', { cancelable: true });
    window.dispatchEvent(e);
    return e.defaultPrevented;
}

describe('Firma: mehrere Wechsel während des Speicherns', () => {
    it('Seite, dann Thema: Die Seite wird verlassen', async () => {
        const { gehe, thema, antworte } = await zeige();
        await gehe('/weg');
        await thema(/^Kontakt/);
        await antworte();
        expect(await screen.findByText('Andere Seite')).toBeVisible();
        expect(warntBeimSchliessen()).toBe(false);
    });

    it('Thema, dann Seite: Die Seite wird verlassen', async () => {
        const { gehe, thema, antworte } = await zeige();
        await thema(/^Kontakt/);
        await gehe('/weg');
        await antworte();
        expect(await screen.findByText('Andere Seite')).toBeVisible();
        expect(warntBeimSchliessen()).toBe(false);
    });

    it('Zurück-Knopf wartet und geht dann zurück, auch nach einem Klick auf ein Thema', async () => {
        const { gehe, thema, antworte } = await zeige();
        await thema(/^Kontakt/);
        await gehe(-1);
        expect(await screen.findByText(HINWEIS)).toBeVisible();
        await antworte();
        expect(await screen.findByText('Vorherige Seite')).toBeVisible();
    });

    it('zwei Themen nacheinander: Nur das zuletzt gewählte öffnet sich', async () => {
        const { router, thema, antworte } = await zeige();
        const orte: string[] = [];
        router.subscribe(({ location }) => { orte.push(location.search); });
        await thema(/^Kontakt/);
        await thema(/^Mahnverfahren/);
        await antworte();
        expect(await screen.findByRole('switch', { name: 'Automatisch mahnen' })).toBeVisible();
        expect(orte.some(o => o.includes('kontakt'))).toBe(false);
        expect(router.state.location.search).toBe('?reiter=firma&unterreiter=mahnverfahren');
        expect(warntBeimSchliessen()).toBe(false);
    });

    it('Link auf ein Thema dieser Seite, dann eine andere Seite: Die Seite wird verlassen', async () => {
        const { router, gehe, antworte } = await zeige();
        await gehe('/firma?reiter=firma&unterreiter=kontakt');
        await waitFor(() => expect(router.state.location.search).toBe('?reiter=firma&unterreiter=bank'));
        await gehe('/weg');
        await antworte();
        expect(await screen.findByText('Andere Seite')).toBeVisible();
    });

    it('andere Seite, dann Link auf ein Thema dieser Seite: Der Router hat den Seitenwechsel aufgegeben, das Thema öffnet sich', async () => {
        const { gehe, antworte } = await zeige();
        await gehe('/weg');
        await gehe('/firma?reiter=firma&unterreiter=kontakt');
        await antworte();
        expect(await screen.findByRole('textbox', { name: 'Telefon' })).toBeVisible();
        expect(warntBeimSchliessen()).toBe(false);
    });

    it('ohne Speichern: Thema und Zurück ergeben eine Rückfrage, danach läuft nur der Seitenwechsel', async () => {
        const { user, gehe, thema } = await zeige({ speichern: false });
        await thema(/^Kontakt/);
        await screen.findByRole('dialog', { name: 'Änderungen verwerfen?' });
        await gehe(-1);
        await user.click(screen.getByRole('button', { name: 'Verwerfen' }));
        expect(await screen.findByText('Vorherige Seite')).toBeVisible();
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });
});
