import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { SignaturBereich } from './SignaturBereich';
import { antwort, aufrufe, gesendeterBody, ohneEigene, personSignatur, stubbeSignaturApi, zeigeMitUmgebung, type StubOptionen } from './signaturTestdaten';

/** Mitarbeiter ohne Admin-Rechte sehen genau „Meine Signatur“. */
const MEINE = '/api/email/signatures/meine';

function zeige(optionen: StubOptionen = {}) {
    const mock = stubbeSignaturApi(optionen);
    zeigeMitUmgebung(<SignaturBereich />);
    return mock;
}
const speichern = () => screen.getByRole('button', { name: 'Speichern' });
const vorschau = async () => (await screen.findByTitle<HTMLIFrameElement>('Vorschau der Signatur')).srcdoc;

describe('Meine Signatur', () => {
    afterEach(() => vi.unstubAllGlobals());

    it('zeigt nur die eigene Signatur mit Vorschau und woher die Angaben kommen', async () => {
        const mock = zeige();
        expect(await screen.findByRole('region', { name: 'Meine Signatur' })).toBeInTheDocument();
        expect(screen.queryByRole('radiogroup', { name: 'Bereich' })).toBeNull();
        expect(await screen.findByLabelText('Name')).toHaveValue('Max Mustermann');
        expect(screen.getByLabelText('Name')).toHaveAccessibleDescription('Aus den Mitarbeiterdaten');
        expect(screen.getByText('Automatisch: Postfach oder Firma')).toBeInTheDocument();
        expect(await vorschau()).toContain('Neue Vorschau');
        expect(speichern()).toBeDisabled();
        expect(aufrufe(mock, '/api/email/signatures/firmenstandard')).toHaveLength(0);

        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Meine Signatur' }));
        expect(screen.getByRole('dialog')).toHaveTextContent('Was du hier selbst einträgst, geht vor');
    });

    it('schickt eigene Werte, "" für bewusst leer und null für automatisch', async () => {
        const user = userEvent.setup();
        const mock = zeige();
        await user.type(await screen.findByLabelText('Position'), 'Metallbaumeister');
        await user.clear(screen.getByLabelText('Telefon'));
        expect(screen.getByLabelText('Telefon')).toHaveAccessibleDescription(/Bewusst leer gelassen/);
        await user.click(speichern());
        expect(await screen.findByText('Signatur gespeichert.')).toBeInTheDocument();
        expect(gesendeterBody(mock, MEINE)).toEqual({ ...ohneEigene(), position: 'Metallbaumeister', telefon: '' });
        await waitFor(() => expect(speichern()).toBeDisabled());
    });

    it('setzt einen geänderten Wert mit einem Klick auf den automatischen zurück', async () => {
        const user = userEvent.setup();
        const mock = zeige({ person: personSignatur({ eigene: { ...ohneEigene(), telefon: '0171 1111111' } }) });
        const telefon = await screen.findByLabelText('Telefon');
        expect(telefon).toHaveValue('0171 1111111');
        await user.click(screen.getByRole('button', { name: 'Telefon: automatischen Wert nehmen' }));
        expect(telefon).toHaveValue('0931 123456');
        expect(telefon).toHaveFocus();
        await user.click(speichern());
        await screen.findByText('Signatur gespeichert.');
        expect(gesendeterBody(mock, MEINE).telefon).toBeNull();
    });

    it('sperrt die Felder, solange gespeichert wird', async () => {
        const user = userEvent.setup();
        let fertig: () => void = () => {};
        zeige({ extra: (pfad, methode) => (pfad === MEINE && methode === 'PUT' ? new Promise<undefined>((resolve) => { fertig = () => resolve(undefined); }) : undefined) });
        await user.type(await screen.findByLabelText('Position'), 'Meister');
        await user.click(speichern());
        expect(screen.getByLabelText('Position')).toBeDisabled();
        fertig();
        await waitFor(() => expect(screen.getByLabelText('Position')).toBeEnabled());
    });

    it('halb getippter Foto-Link: keine Vorschau-Anfrage, Speichern gesperrt mit Grund', async () => {
        const user = userEvent.setup();
        const mock = zeige();
        await waitFor(() => expect(aufrufe(mock, `${MEINE}/vorschau`)).toHaveLength(1));
        await user.type(screen.getByLabelText('Foto: Link zum Bild'), 'https:/');
        await new Promise((r) => { setTimeout(r, 400); });
        expect(aufrufe(mock, `${MEINE}/vorschau`)).toHaveLength(1);
        expect(speichern()).toBeDisabled();
        expect(screen.getByText(/Der Link zum Foto stimmt noch nicht\./)).toBeInTheDocument();
    });

    it('bietet das Foto nur an, wenn der Aufbau eines zeigt', async () => {
        zeige({ person: personSignatur({ fotoMoeglich: false }) });
        await screen.findByLabelText('Name');
        expect(screen.queryByRole('group', { name: 'Foto' })).toBeNull();
    });

    it('sagt, wenn kein Mitarbeiter zugewiesen ist, ohne Link für Nicht-Admins', async () => {
        zeige({ person: personSignatur({ mitarbeiterZugewiesen: false }) });
        const hinweis = await screen.findByText(/Dir ist noch kein Mitarbeiter zugewiesen/);
        expect(within(hinweis.parentElement!).queryByRole('link')).toBeNull();
    });

    it('ohne Firmenstandard: erklärt, wer ihn anlegt, und zeigt die bisherige Signatur', async () => {
        zeige({ person: personSignatur({ firmenstandardVorhanden: false, html: '<p>Bisherige Signatur</p>' }) });
        expect(await screen.findByText('Dein Betrieb hat noch keinen Firmenstandard')).toBeInTheDocument();
        expect(screen.getByText(/Ein Admin legt ihn/)).toBeInTheDocument();
        expect(await vorschau()).toContain('Bisherige Signatur');
        expect(screen.queryByLabelText('Name')).toBeNull();
    });

    it('Fehler beim Speichern: Meldung des Servers, Eingaben bleiben', async () => {
        const user = userEvent.setup();
        zeige({ extra: (pfad, methode) => (pfad === MEINE && methode === 'PUT' ? antwort({ message: 'Das Foto ist zu groß.' }, 400) : undefined) });
        await user.type(await screen.findByLabelText('Position'), 'Meister');
        await user.click(speichern());
        expect(await screen.findByText('Das Foto ist zu groß.')).toBeInTheDocument();
        expect(screen.getByLabelText('Position')).toHaveValue('Meister');
    });

    it('Fehler beim Laden: eigener Zustand mit „Erneut versuchen“', async () => {
        const user = userEvent.setup();
        let kaputt = true;
        zeige({ extra: (pfad) => (pfad === MEINE && kaputt ? antwort({ message: 'Für dich gibt es kein Benutzerprofil.' }, 404) : undefined) });
        const knopf = await screen.findByRole('button', { name: 'Erneut versuchen' });
        expect(screen.getAllByText('Für dich gibt es kein Benutzerprofil.').length).toBeGreaterThan(0);
        kaputt = false;
        await user.click(knopf);
        expect(await screen.findByLabelText('Name')).toBeInTheDocument();
    });
});
