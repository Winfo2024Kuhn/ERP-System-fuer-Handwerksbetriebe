import { useState } from 'react';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, Link, RouterProvider } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../ui/confirm-dialog';
import { KartenFuss } from './KartenFuss';
import { UngespeichertBereich } from './UngespeichertBereich';
import { useUngespeichert, useUngespeichertWache, type VerlassenArt } from './useUngespeichert';

const verworfen = vi.fn();

function Karte({ bleibt }: { bleibt: boolean }) {
    const [geaendert, setGeaendert] = useState(false);
    useUngespeichert(geaendert, { was: 'der Adresse', bleibtBeiThemenwechsel: bleibt, verwerfen: () => { verworfen(); setGeaendert(false); } });
    return <button onClick={() => setGeaendert(true)}>ändern</button>;
}

function Seite({ bleibt = false, ergebnis }: { bleibt?: boolean; ergebnis: (weiter: boolean) => void }) {
    const wache = useUngespeichertWache();
    const verlasse = async (art: VerlassenArt) => ergebnis(await wache.darfVerlassen(art));
    return (
        <UngespeichertBereich wache={wache}>
            <Karte bleibt={bleibt} />
            <button onClick={() => void verlasse('thema')}>Thema</button>
            <button onClick={() => void verlasse('reiter')}>Reiter</button>
            <Link to="/weg">Weg</Link>
            <Link to="/?reiter=2">Gleiche Seite</Link>
        </UngespeichertBereich>
    );
}

function zeige(bleibt = false) {
    verworfen.mockClear();
    const ergebnis = vi.fn();
    const router = createMemoryRouter([{ path: '/', element: <Seite bleibt={bleibt} ergebnis={ergebnis} /> }, { path: '/weg', element: <p>Ziel</p> }]);
    render(<ConfirmProvider><RouterProvider router={router} /></ConfirmProvider>);
    return { ergebnis, router };
}
const klick = (name: string) => userEvent.click(screen.getByText(name));

describe('Ungespeichertes', () => {
    it('lässt ohne Änderungen jeden Wechsel ohne Rückfrage durch', async () => {
        const { ergebnis } = zeige();
        await klick('Thema');
        expect(ergebnis).toHaveBeenCalledWith(true);
        await klick('Weg');
        expect(await screen.findByText('Ziel')).toBeInTheDocument();
    });

    it('fragt vor dem Themenwechsel: Abbrechen bleibt, Verwerfen räumt den Entwurf weg', async () => {
        const { ergebnis } = zeige();
        await klick('ändern');
        await klick('Thema');
        const dialog = await screen.findByRole('dialog', { name: 'Änderungen verwerfen?' });
        expect(dialog).toHaveTextContent('Die Änderungen an der Adresse sind noch nicht gespeichert.');
        await klick('Abbrechen');
        await waitFor(() => expect(ergebnis).toHaveBeenLastCalledWith(false));
        expect(verworfen).not.toHaveBeenCalled();
        await klick('Thema');
        await userEvent.click(await screen.findByRole('button', { name: 'Verwerfen' }));
        await waitFor(() => expect(ergebnis).toHaveBeenLastCalledWith(true));
        expect(verworfen).toHaveBeenCalledTimes(1);
    });

    it('fragt beim Thema nicht, wenn der Entwurf dabei erhalten bleibt, beim Reiter schon', async () => {
        const { ergebnis } = zeige(true);
        await klick('ändern');
        await klick('Thema');
        await waitFor(() => expect(ergebnis).toHaveBeenCalledWith(true));
        await klick('Reiter');
        expect(await screen.findByRole('dialog')).toBeInTheDocument();
    });

    it('hält den Seitenwechsel an und lässt ihn nach „Verwerfen“ durch, Wechsel auf derselben Seite fragen nicht', async () => {
        const { router } = zeige();
        await klick('ändern');
        await klick('Gleiche Seite');
        await waitFor(() => expect(router.state.location.search).toBe('?reiter=2'));
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
        await klick('Weg');
        await userEvent.click(await screen.findByRole('button', { name: 'Abbrechen' }));
        expect(router.state.location.pathname).toBe('/');
        await klick('Weg');
        await userEvent.click(await screen.findByRole('button', { name: 'Verwerfen' }));
        expect(await screen.findByText('Ziel')).toBeInTheDocument();
    });

    it('warnt beim Schließen des Fensters nur, solange etwas offen ist', async () => {
        zeige();
        const schliessen = () => {
            const e = new Event('beforeunload', { cancelable: true });
            window.dispatchEvent(e);
            return e.defaultPrevented;
        };
        expect(schliessen()).toBe(false);
        await klick('ändern');
        expect(schliessen()).toBe(true);
    });

    it('meldet sich über die Karten-Fußzeile von selbst an', async () => {
        const ergebnis = vi.fn();
        function Probe() {
            const wache = useUngespeichertWache();
            return (
                <UngespeichertBereich wache={wache}>
                    <KartenFuss geaendert speichert={false} onSpeichern={vi.fn()} />
                    <button onClick={() => void Promise.resolve(wache.darfVerlassen('thema')).then(ergebnis)}>los</button>
                </UngespeichertBereich>
            );
        }
        const router = createMemoryRouter([{ path: '/', element: <Probe /> }]);
        render(<ConfirmProvider><RouterProvider router={router} /></ConfirmProvider>);
        await klick('los');
        expect(await screen.findByRole('dialog', { name: 'Änderungen verwerfen?' })).toHaveTextContent('Deine Änderungen sind noch nicht gespeichert.');
    });
});
