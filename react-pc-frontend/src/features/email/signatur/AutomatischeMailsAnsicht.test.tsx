import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { SignaturBereich } from './SignaturBereich';
import { automatisch, FIRMENDATEN, gesendeterBody, OHNE_STANDARD, stubbeSignaturApi, zeigeMitUmgebung, type StubOptionen } from './signaturTestdaten';

const PFAD = '/api/email/signatures/automatische-mails';

async function zeige(optionen: StubOptionen = {}) {
    const mock = stubbeSignaturApi({ admin: true, ...optionen });
    zeigeMitUmgebung(<SignaturBereich />);
    await userEvent.click(await screen.findByRole('radio', { name: 'Automatische E-Mails' }));
    return mock;
}

describe('Signatur für automatische E-Mails', () => {
    afterEach(() => vi.unstubAllGlobals());

    it('noch nicht eingerichtet: sagt, dass die E-Mails ohne Signatur rausgehen, und speichert auch den Vorschlag', async () => {
        const user = userEvent.setup();
        const mock = await zeige({ automatisch: automatisch({ eingerichtet: false, mitFormular: false, daten: FIRMENDATEN, html: null }) });
        expect(await screen.findByText(/^Noch nicht eingerichtet\. /)).toHaveTextContent('ohne Signatur');
        await user.type(screen.getByLabelText('Absenderzeile'), 'Ihr Team');
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        expect(await screen.findByText('Signatur für automatische E-Mails gespeichert.')).toBeInTheDocument();
        expect(gesendeterBody(mock, PFAD)).toMatchObject({ daten: { name: 'Ihr Team', firma: 'Mustermann Metallbau GmbH' } });
        expect(screen.queryByText(/^Noch nicht eingerichtet\. /)).toBeNull();
    });

    it('ältere Signatur ohne Formulardaten: zeigt die bisherige und erklärt das Ersetzen', async () => {
        await zeige({ automatisch: automatisch({ mitFormular: false, daten: FIRMENDATEN, html: '<p>Alte Signatur</p>' }) });
        expect(await screen.findByText(/Speichern ersetzt die bisherige Signatur/)).toBeInTheDocument();
        expect(screen.getByTitle<HTMLIFrameElement>('Vorschau der Signatur').srcdoc).toContain('Alte Signatur');
    });

    it('„Firmenstandard übernehmen“ füllt nur das Formular und behält die Absenderzeile', async () => {
        const user = userEvent.setup();
        const mock = await zeige({ automatisch: automatisch({ daten: { ...FIRMENDATEN, name: 'Ihr Team', firma: 'Alter Name' } }) });
        expect(await screen.findByLabelText('Firma')).toHaveValue('Alter Name');
        await user.click(screen.getByRole('button', { name: 'Firmenstandard übernehmen' }));
        expect(screen.getByLabelText('Firma')).toHaveValue('Mustermann Metallbau GmbH');
        expect(screen.getByLabelText('Absenderzeile')).toHaveValue('Ihr Team');
        expect(mock.mock.calls.some(([, init]) => init?.method === 'PUT')).toBe(false);
        expect(screen.getByText('Ungespeicherte Änderungen')).toBeInTheDocument();
    });

    it('„Firmenstandard übernehmen“ fragt nach, bevor ungespeicherte Eingaben verloren gehen', async () => {
        const user = userEvent.setup();
        await zeige();
        await user.click(await screen.findByRole('radio', { name: /Eigenes HTML/ }));
        await user.type(screen.getByLabelText('HTML der Signatur'), 'Mein HTML');
        const uebernehmen = async (antwort: string) => {
            await user.click(screen.getByRole('button', { name: 'Firmenstandard übernehmen' }));
            const dialog = within(await screen.findByRole('dialog', { name: 'Eingaben durch den Firmenstandard ersetzen?' }));
            expect(dialog.getByRole('button', { name: 'Abbrechen' })).toHaveFocus();
            await user.click(dialog.getByRole('button', { name: antwort }));
        };
        await uebernehmen('Abbrechen');
        expect(screen.getByLabelText('HTML der Signatur')).toHaveValue('Mein HTML');
        await uebernehmen('Ersetzen');
        await waitFor(() => expect(screen.queryByLabelText('HTML der Signatur')).toBeNull());
        expect(screen.getByRole('radio', { name: /Klassisch mit Foto/ })).toBeChecked();
    });

    it('„Firmenstandard übernehmen“ leert die Schritte mit der KI', async () => {
        const user = userEvent.setup();
        await zeige();
        const wunsch = await screen.findByLabelText('Wie soll die Signatur aussehen?');
        await user.type(wunsch, 'Name fett{Enter}');
        await screen.findByRole('button', { name: 'Rückgängig: Name fett' });
        await user.click(screen.getByRole('button', { name: 'Firmenstandard übernehmen' }));
        await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Ersetzen' }));
        await waitFor(() => expect(screen.queryByRole('button', { name: /^Rückgängig/ })).toBeNull());
        // Der nächste Schritt beginnt neu und lässt sich wieder zurücknehmen.
        await user.type(wunsch, 'Logo rechts{Enter}');
        await user.click(await screen.findByRole('button', { name: 'Rückgängig: Logo rechts' }));
        expect(screen.getByRole('radio', { name: /Klassisch mit Foto/ })).toBeChecked();
    });

    it('während die KI arbeitet, sind Übernehmen und Speichern gesperrt', async () => {
        const user = userEvent.setup();
        await zeige({ extra: (pfad) => (pfad === '/api/email/signatures/ki' ? new Promise<undefined>(() => {}) : undefined) });
        await user.type(await screen.findByLabelText('Absenderzeile'), '!');
        await user.type(await screen.findByLabelText('Wie soll die Signatur aussehen?'), 'Name fett{Enter}');
        expect(await screen.findByText(/Die KI arbeitet noch\./)).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Speichern' })).toBeDisabled();
        expect(screen.getByRole('button', { name: 'Firmenstandard übernehmen' })).toBeDisabled();
        await user.click(screen.getByRole('button', { name: 'Abbrechen' }));
        await waitFor(() => expect(screen.getByRole('button', { name: 'Speichern' })).toBeEnabled());
    });

    it('ohne Firmenstandard ist „Firmenstandard übernehmen“ mit Grund gesperrt', async () => {
        await zeige({ standard: OHNE_STANDARD });
        const knopf = await screen.findByRole('button', { name: 'Firmenstandard übernehmen' });
        await waitFor(() => expect(knopf).toBeDisabled());
        expect(knopf).toHaveAttribute('title', 'Es gibt noch keinen Firmenstandard.');
    });
});
