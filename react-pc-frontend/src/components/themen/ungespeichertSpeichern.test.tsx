import { useEffect, useState } from 'react';
import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, Link, RouterProvider } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../ui/confirm-dialog';
import { KartenFuss } from './KartenFuss';
import { UngespeichertBereich } from './UngespeichertBereich';
import { useUngespeichert, useUngespeichertWache, type VerlassenArt } from './useUngespeichert';

// Verlassen, während eine Karte noch speichert: erst das Ende abwarten, dann weiter oder fragen.

const HINWEIS = 'Wird noch gespeichert. Danach geht es weiter.';
const verworfen = vi.fn();

/** Karte mit Speichern, das erst auf „Antwort …“ endet. */
function Karte() {
    const [geaendert, setGeaendert] = useState(true);
    const [speichert, setSpeichert] = useState(false);
    const ende = (gespeichert: boolean) => { if (gespeichert) setGeaendert(false); setSpeichert(false); };
    return (
        <>
            <KartenFuss geaendert={geaendert} speichert={speichert} onSpeichern={() => setSpeichert(true)} was="den Bankdaten"
                verwerfen={() => { verworfen(); setGeaendert(false); }} />
            <button onClick={() => ende(true)}>Antwort gut</button>
            <button onClick={() => ende(false)}>Antwort Fehler</button>
        </>
    );
}

function Zweite() {
    const [geaendert, setGeaendert] = useState(false);
    useUngespeichert(geaendert, { was: 'dem Ablageort', bleibtBeiThemenwechsel: true });
    return <button onClick={() => setGeaendert(true)}>Ablageort ändern</button>;
}

function Seite({ ergebnis }: { ergebnis: (art: VerlassenArt, weiter: boolean) => void }) {
    const wache = useUngespeichertWache();
    const verlasse = async (art: VerlassenArt) => ergebnis(art, await wache.darfVerlassen(art));
    return (
        <UngespeichertBereich wache={wache}>
            <Karte />
            <Zweite />
            <button onClick={() => void verlasse('thema')}>Thema</button>
            <button onClick={() => void verlasse('reiter')}>Reiter</button>
            <Link to="/weg">Weg</Link>
        </UngespeichertBereich>
    );
}

function zeige() {
    verworfen.mockClear();
    const ergebnis = vi.fn();
    const router = createMemoryRouter([{ path: '/', element: <Seite ergebnis={ergebnis} /> }, { path: '/weg', element: <p>Ziel</p> }]);
    render(<ConfirmProvider><RouterProvider router={router} /></ConfirmProvider>);
    return { ergebnis, router };
}
const klick = (name: string) => userEvent.click(screen.getByText(name));

describe('Verlassen während des Speicherns', () => {
    it('wartet sichtbar und geht nach Erfolg ohne Rückfrage weiter', async () => {
        const { ergebnis } = zeige();
        await klick('Speichern');
        await klick('Thema');
        expect(await screen.findByText(HINWEIS)).toBeVisible();
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
        expect(ergebnis).not.toHaveBeenCalled();
        await klick('Antwort gut');
        await waitFor(() => expect(ergebnis).toHaveBeenCalledWith('thema', true));
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
        await waitFor(() => expect(screen.queryByText(HINWEIS)).not.toBeInTheDocument());
        expect(verworfen).not.toHaveBeenCalled();
    });

    it('fragt nach einem Fehler, denn dann ist die Änderung noch offen', async () => {
        const { ergebnis } = zeige();
        await klick('Speichern');
        await klick('Thema');
        await klick('Antwort Fehler');
        expect(await screen.findByRole('dialog', { name: 'Änderungen verwerfen?' })).toHaveTextContent('Die Änderungen an den Bankdaten sind noch nicht gespeichert.');
        expect(screen.queryByText(HINWEIS)).not.toBeInTheDocument();
        await userEvent.click(screen.getByRole('button', { name: 'Verwerfen' }));
        await waitFor(() => expect(ergebnis).toHaveBeenCalledWith('thema', true));
        expect(verworfen).toHaveBeenCalledTimes(1);
    });

    it('„Hier bleiben“ beendet das Warten, das Speichern läuft weiter', async () => {
        const { ergebnis } = zeige();
        await klick('Speichern');
        await klick('Thema');
        await userEvent.click(await screen.findByRole('button', { name: 'Hier bleiben' }));
        await waitFor(() => expect(ergebnis).toHaveBeenCalledWith('thema', false));
        expect(screen.queryByText(HINWEIS)).not.toBeInTheDocument();
        expect(screen.getByText('Wird gespeichert …')).toBeVisible();
        await klick('Antwort gut');
        expect(ergebnis).toHaveBeenCalledTimes(1);
        await klick('Thema');
        await waitFor(() => expect(ergebnis).toHaveBeenLastCalledWith('thema', true));
    });

    it('hält den Seitenwechsel an und lässt ihn nach dem Speichern durch', async () => {
        const { router } = zeige();
        await klick('Speichern');
        await klick('Weg');
        expect(await screen.findByText(HINWEIS)).toBeVisible();
        expect(router.state.location.pathname).toBe('/');
        await klick('Antwort gut');
        expect(await screen.findByText('Ziel')).toBeInTheDocument();
    });

    it('beantwortet mehrere Auslöser gemeinsam und fragt nur einmal, nach dem weitesten Ziel', async () => {
        const { ergebnis } = zeige();
        await klick('Ablageort ändern');
        await klick('Speichern');
        await klick('Thema');
        await klick('Reiter');
        await klick('Antwort gut');
        expect(await screen.findByRole('dialog')).toHaveTextContent('Die Änderungen an dem Ablageort sind noch nicht gespeichert.');
        await userEvent.click(screen.getByRole('button', { name: 'Abbrechen' }));
        await waitFor(() => expect(ergebnis.mock.calls).toEqual([['thema', false], ['reiter', false]]));
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });

    it('lässt bei mehreren Auslösern nur den letzten weiter', async () => {
        const { ergebnis } = zeige();
        await klick('Speichern');
        await klick('Reiter');
        await klick('Thema');
        await klick('Antwort gut');
        await waitFor(() => expect(ergebnis.mock.calls).toEqual([['reiter', false], ['thema', true]]));
    });

    it('gibt auf, wenn die Seite während des Wartens verschwindet', async () => {
        const ergebnis = vi.fn();
        const router = createMemoryRouter([{ path: '/', element: <Seite ergebnis={ergebnis} /> }]);
        const { unmount } = render(<ConfirmProvider><RouterProvider router={router} /></ConfirmProvider>);
        await klick('Speichern');
        await klick('Thema');
        unmount();
        await waitFor(() => expect(ergebnis).toHaveBeenCalledWith('thema', false));
    });

    it('verwirft nach der Rückfrage nur, was dann noch offen ist', async () => {
        const ergebnis = vi.fn();
        function Offen() {
            const [geaendert, setGeaendert] = useState(true);
            useEffect(() => {
                const gespeichert = () => setGeaendert(false);
                window.addEventListener('antwort-kommt', gespeichert);
                return () => window.removeEventListener('antwort-kommt', gespeichert);
            }, []);
            useUngespeichert(geaendert, { verwerfen: verworfen });
            return null;
        }
        function Probe() {
            const wache = useUngespeichertWache();
            return (
                <UngespeichertBereich wache={wache}>
                    <Offen />
                    <button onClick={() => void Promise.resolve(wache.darfVerlassen('thema')).then(ergebnis)}>los</button>
                </UngespeichertBereich>
            );
        }
        verworfen.mockClear();
        render(<ConfirmProvider><RouterProvider router={createMemoryRouter([{ path: '/', element: <Probe /> }])} /></ConfirmProvider>);
        await klick('los');
        await screen.findByRole('dialog');
        act(() => { window.dispatchEvent(new Event('antwort-kommt')); });
        await userEvent.click(screen.getByRole('button', { name: 'Verwerfen' }));
        await waitFor(() => expect(ergebnis).toHaveBeenCalledWith(true));
        expect(verworfen).not.toHaveBeenCalled();
    });
});
