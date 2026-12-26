import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { SignaturBereich } from './SignaturBereich';
import { antwort, aufrufe, gesendeterBody, stubbeSignaturApi, zeigeMitUmgebung, type StubOptionen } from './signaturTestdaten';

const KI = '/api/email/signatures/ki';

async function zeige(optionen: StubOptionen = {}) {
    const mock = stubbeSignaturApi({ admin: true, ...optionen });
    zeigeMitUmgebung(<SignaturBereich />);
    await screen.findByRole('heading', { name: 'Mit KI gestalten' });
    if (!optionen.kiAus && !optionen.extra?.('/api/email/signatures/ki/stand', 'GET', null)) await screen.findByLabelText('Wie soll die Signatur aussehen?');
    return mock;
}
const wunsch = () => screen.getByLabelText('Wie soll die Signatur aussehen?');
const senden = () => screen.getByRole('button', { name: 'Entwurf ändern' });

describe('Mit KI gestalten', () => {
    afterEach(() => vi.unstubAllGlobals());

    it('ändert nur den Entwurf, schickt den Verlauf mit und macht Schritte rückgängig', async () => {
        const user = userEvent.setup();
        const mock = await zeige();
        expect(screen.getByText(/Gespeichert wird erst mit „Speichern“/)).toBeInTheDocument();
        await user.click(screen.getByRole('button', { name: 'Logo nach rechts' }));
        expect(wunsch()).toHaveValue('Logo nach rechts');
        await user.click(senden());
        expect(await screen.findByText('Erledigt: Logo nach rechts')).toBeInTheDocument();
        expect(screen.getByRole('radio', { name: /Eigenes HTML/ })).toBeChecked();
        expect(wunsch()).toHaveValue('');
        expect(mock.mock.calls.some(([, init]) => init?.method === 'PUT')).toBe(false);

        await user.type(wunsch(), 'Name fett{Enter}');
        await screen.findByText('Erledigt: Name fett');
        expect(gesendeterBody(mock, KI, 'POST')).toMatchObject({ verlauf: [{ wunsch: 'Logo nach rechts', antwort: 'Erledigt: Logo nach rechts' }], daten: { eigenesHtml: '<p>{{NAME}} Logo nach rechts</p>' } });

        await user.click(screen.getByRole('button', { name: 'Rückgängig: Name fett' }));
        expect(screen.queryByText('Erledigt: Name fett')).toBeNull();
        expect(screen.getByLabelText('HTML der Signatur')).toHaveValue('<p>{{NAME}} Logo nach rechts</p>');
        await user.click(screen.getByRole('button', { name: 'Rückgängig: Logo nach rechts' }));
        expect(screen.getByRole('radio', { name: /Klassisch mit Foto/ })).toBeChecked();
        expect(screen.getByText('Alles gespeichert')).toBeInTheDocument();
    });

    it('Fehler: Toast, Wunschtext und Aufbau bleiben', async () => {
        const user = userEvent.setup();
        await zeige({ extra: (pfad) => (pfad === KI ? antwort({ message: 'Die KI ist gerade nicht erreichbar.' }, 503) : undefined) });
        await user.type(wunsch(), 'Alles in einer Zeile');
        await user.click(senden());
        expect(await screen.findByText('Die KI ist gerade nicht erreichbar.')).toBeInTheDocument();
        expect(wunsch()).toHaveValue('Alles in einer Zeile');
        expect(screen.getByRole('radio', { name: /Klassisch mit Foto/ })).toBeChecked();
    });

    it('Abbrechen und Verlassen brechen die Anfrage ab, der Wunsch bleibt', async () => {
        const user = userEvent.setup();
        const mock = await zeige({ extra: (pfad) => (pfad === KI ? new Promise<undefined>(() => {}) : undefined) });
        const signale = () => aufrufe(mock, KI).map(([, init]) => init?.signal?.aborted);
        await user.type(wunsch(), 'Name größer');
        await user.click(senden());
        await user.click(await screen.findByRole('button', { name: 'Abbrechen' }));
        expect(signale()).toEqual([true]);
        expect(wunsch()).toHaveValue('Name größer');
        await user.click(senden());
        await user.click(screen.getByRole('radio', { name: 'Mitarbeiter' }));
        await waitFor(() => expect(signale()).toEqual([true, true]));
    });

    it('nicht verfügbar: Grund des Servers mit Weg zu den Einstellungen, alles andere geht weiter', async () => {
        const user = userEvent.setup();
        await zeige({ kiAus: true });
        expect(await screen.findByText(/Für den gewählten KI-Anbieter ist kein Schlüssel hinterlegt\./)).toBeInTheDocument();
        expect(screen.queryByLabelText('Wie soll die Signatur aussehen?')).toBeNull();
        await user.click(screen.getByRole('radio', { name: /Eigenes HTML/ }));
        expect(screen.getByLabelText('HTML der Signatur')).toBeEnabled();
        expect(screen.getByRole('link', { name: 'Zu den KI-Funktionen' })).toHaveAttribute('href', '/einstellungen#ki/funktionen');
    });

    it('Stand nicht geladen: Hinweis mit „Erneut versuchen“', async () => {
        let kaputt = true;
        await zeige({ extra: (pfad) => (pfad === `${KI}/stand` && kaputt ? antwort({ message: 'Der Server ist gerade nicht erreichbar.' }, 500) : undefined) });
        const erneut = await screen.findByRole('button', { name: 'Erneut versuchen' });
        kaputt = false;
        await userEvent.click(erneut);
        expect(await screen.findByLabelText('Wie soll die Signatur aussehen?')).toBeInTheDocument();
    });

    it('erklärt, was an die KI geht', async () => {
        await zeige();
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Mit KI gestalten' }));
        const dialog = within(screen.getByRole('dialog'));
        expect(dialog.getByText(/Namen und anderer fest eingetippter Text gehen mit/)).toHaveTextContent('Firmenangaben, Nummern, Adressen und Bilder ersetzt das Programm vorher, soweit es sie erkennt.');
        expect(dialog.getByText(/Musterbilder, die du hinzufügst, gehen vollständig an den KI-Anbieter/)).toHaveTextContent('Das Programm speichert sie nicht.');
    });
});
