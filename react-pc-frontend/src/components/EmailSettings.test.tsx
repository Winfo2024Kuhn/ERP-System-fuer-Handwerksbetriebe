import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { act } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { aufrufe, stubbeAbwesenheit, zeigeMitUmgebung } from '../features/email/abwesenheit/abwesenheitTestdaten';
import { antwort, personSignatur } from '../features/email/signatur/signaturTestdaten';
import EmailSettings from './EmailSettings';

const user = userEvent.setup();
const VORGABEN = '/api/email/abwesenheit/betrieb/vorgaben';

function zeige(adresse = '/') {
    const mock = stubbeAbwesenheit({ extra: (pfad) => {
        if (pfad === '/api/email/signatures/meine') return antwort(personSignatur());
        return pfad.endsWith('/vorschau') ? antwort({ html: '<p>Signatur</p>' }) : undefined;
    } });
    const router = zeigeMitUmgebung(<EmailSettings />, adresse);
    return { mock, router };
}
const reiter = (name: string) => screen.getByRole('tab', { name });

describe('EmailSettings', () => {
    afterEach(() => vi.unstubAllGlobals());

    it('beginnt mit den Signaturen, die Abwesenheit lädt erst beim Öffnen und steht in der Adresse', async () => {
        const { mock, router } = zeige();
        expect(await screen.findByLabelText('Position')).toBeInTheDocument();
        expect(aufrufe(mock, VORGABEN)).toHaveLength(0);
        await user.click(reiter('Abwesenheit'));
        expect(await screen.findByText('Keine Abwesenheit eingestellt')).toBeInTheDocument();
        expect(router.state.location.search).toBe('?reiter=abwesenheit');
    });

    it('Eingaben überstehen den Reiterwechsel, auch die Nachricht (früher war das Feld danach leer)', async () => {
        zeige();
        await user.type(await screen.findByLabelText('Position'), 'Meister');
        await user.click(reiter('Abwesenheit'));
        await user.click(await screen.findByRole('button', { name: 'Neue Abwesenheit' }));
        expect(screen.getByLabelText('Position')).not.toBeVisible();
        await user.click(reiter('Signaturen'));
        expect(screen.getByLabelText('Position')).toHaveValue('Meister');
        await user.click(reiter('Abwesenheit'));
        expect(screen.getByRole('textbox', { name: 'Nachricht' })).toHaveTextContent('Ich bin vom Beginn bis Ende nicht erreichbar.');
    });

    it('Link der Glocke öffnet das ausgefüllte Formular und räumt die Adresse auf', async () => {
        const { router } = zeige('/?reiter=abwesenheit&von=2099-12-23&bis=2100-01-10');
        expect(await screen.findByText('Aus deinem genehmigten Urlaub übernommen')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Von' })).toHaveTextContent('23.12.2099');
        await waitFor(() => expect(router.state.location.search).toBe('?reiter=abwesenheit'));
    });

    it('derselbe Link wirkt auch, wenn die Seite schon offen ist, zweimal hintereinander', async () => {
        const { router } = zeige();
        await screen.findByLabelText('Position');
        const link = '/?reiter=abwesenheit&von=2099-12-23&bis=2100-01-10';
        await act(() => router.navigate(link));
        expect(await screen.findByText('Aus deinem genehmigten Urlaub übernommen')).toBeVisible();
        await user.click(screen.getByRole('button', { name: 'Abbrechen' }));
        expect(await screen.findByText('Keine Abwesenheit eingestellt')).toBeInTheDocument();
        await act(() => router.navigate(link));
        expect(await screen.findByText('Aus deinem genehmigten Urlaub übernommen')).toBeInTheDocument();
    });

    it('Link bei offenem, geändertem Formular fragt erst nach', async () => {
        const { router } = zeige('/?reiter=abwesenheit');
        await user.click(await screen.findByRole('button', { name: 'Neue Abwesenheit' }));
        await user.click(screen.getByRole('button', { name: /Mehr Einstellungen/ }));
        await user.type(screen.getByRole('textbox', { name: 'Betreff' }), ' Eigenes');
        await act(() => router.navigate('/?reiter=abwesenheit&von=2099-12-23&bis=2100-01-10'));
        await user.click(await screen.findByRole('button', { name: 'Verwerfen' }));
        expect(await screen.findByText('Aus deinem genehmigten Urlaub übernommen')).toBeInTheDocument();
    });

    it('Signatur und Abwesenheit zugleich ungespeichert: Beim Verlassen der Seite kommt eine einzige Rückfrage', async () => {
        const warnung = vi.spyOn(console, 'warn').mockImplementation(() => {});
        const { router } = zeige();
        await user.type(await screen.findByLabelText('Position'), 'Meister');
        await user.click(reiter('Abwesenheit'));
        await user.click(await screen.findByRole('button', { name: 'Neue Abwesenheit' }));
        await user.click(screen.getByRole('button', { name: /Mehr Einstellungen/ }));
        await user.type(screen.getByRole('textbox', { name: 'Betreff' }), ' Eigenes');
        await act(() => router.navigate('/woanders'));
        expect(await screen.findAllByRole('dialog')).toHaveLength(1);
        expect(screen.getByRole('dialog')).toHaveTextContent('Deine Änderungen sind noch nicht gespeichert.');
        expect(router.state.location.pathname).toBe('/');
        await user.click(screen.getByRole('button', { name: 'Verwerfen' }));
        await waitFor(() => expect(router.state.location.pathname).toBe('/woanders'));
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
        expect(warnung).not.toHaveBeenCalled();
        warnung.mockRestore();
    });

    it('ungültige Daten im Link werden übergangen', async () => {
        const { router } = zeige('/?reiter=abwesenheit&von=2100-01-10&bis=2099-12-23');
        expect(await screen.findByText('Keine Abwesenheit eingestellt')).toBeInTheDocument();
        await waitFor(() => expect(router.state.location.search).toBe('?reiter=abwesenheit'));
    });
});
