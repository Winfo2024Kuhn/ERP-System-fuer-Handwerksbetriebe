import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { SignaturBereich } from './SignaturBereich';
import { antwort, aufrufe, FIRMENDATEN, gesendeterBody, standard, stubbeSignaturApi, zeigeMitUmgebung, type StubOptionen } from './signaturTestdaten';

const PRUEFEN = '/api/email/signatures/eigenes-html/pruefen';

async function zeige(optionen: StubOptionen = {}) {
    const mock = stubbeSignaturApi({ admin: true, ...optionen });
    zeigeMitUmgebung(<SignaturBereich />);
    await userEvent.click(await screen.findByRole('radio', { name: /Eigenes HTML/ }));
    return mock;
}
const mitHtml = (eigenesHtml: string) => standard({ daten: { ...FIRMENDATEN, vorlage: 'eigenes-html', eigenesHtml } });
const feld = () => screen.getByLabelText<HTMLTextAreaElement>('HTML der Signatur');

describe('Eigenes HTML', () => {
    afterEach(() => vi.unstubAllGlobals());

    it('ohne HTML gesperrtes Speichern mit Grund; „Aufbau als HTML laden“ füllt das Feld', async () => {
        const user = userEvent.setup();
        const mock = await zeige();
        expect(screen.getByRole('button', { name: 'Speichern' })).toBeDisabled();
        expect(screen.getByText(/Es fehlt noch das HTML/)).toBeInTheDocument();
        await user.click(screen.getByRole('button', { name: 'Aufbau als HTML laden' }));
        await waitFor(() => expect(feld()).toHaveValue('<p>klassisch-foto {{NAME}}</p>'));
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        await screen.findByText(/Firmenstandard gespeichert/);
        expect(gesendeterBody(mock, '/api/email/signatures/firmenstandard')).toMatchObject({ daten: { vorlage: 'eigenes-html', eigenesHtml: '<p>klassisch-foto {{NAME}}</p>' } });
    });

    it('fragt nach, bevor vorhandenes HTML ersetzt wird', async () => {
        const user = userEvent.setup();
        await zeige({ standard: mitHtml('<p>Meins {{NAME}}</p>') });
        await user.click(screen.getByRole('button', { name: 'Aufbau als HTML laden' }));
        await user.click(within(await screen.findByRole('dialog', { name: 'Eigenes HTML ersetzen?' })).getByRole('button', { name: 'Abbrechen' }));
        expect(feld()).toHaveValue('<p>Meins {{NAME}}</p>');
    });

    it('lädt eine Datei hoch, übernimmt das bereinigte HTML und zeigt die Hinweise', async () => {
        const user = userEvent.setup();
        const mock = await zeige({
            extra: (pfad) => (pfad === PRUEFEN ? antwort({ html: '<p>Sauber</p>', hinweise: ['Skripte wurden entfernt.', '{{NAME}} fehlt: In der Signatur steht dann kein Name.'] }) : undefined),
        });
        await user.upload(screen.getByLabelText('HTML-Datei auswählen', { selector: 'input' }), new File(['<p>Sauber</p><script>x</script>'], 'signatur.html', { type: 'text/html' }));
        await waitFor(() => expect(feld()).toHaveValue('<p>Sauber</p>'));
        const hinweise = within(screen.getByRole('status', { name: 'Hinweise zum HTML' }));
        expect(hinweise.getByText('Skripte wurden entfernt.')).toBeInTheDocument();
        expect(hinweise.getByText(/{{NAME}} fehlt/)).toBeInTheDocument();
        expect(aufrufe(mock, PRUEFEN)).toHaveLength(1);
    });

    it('sperrt HTML, Aufbau, KI und Speichern, solange eine Datei geladen wird', async () => {
        const user = userEvent.setup();
        let fertig: (r: Response) => void = () => {};
        let halten = false;
        await zeige({ standard: mitHtml(''), extra: (pfad) => (pfad === PRUEFEN && halten ? new Promise<Response>((r) => { fertig = r; }) : undefined) });
        await user.type(await screen.findByLabelText('Wie soll die Signatur aussehen?'), 'Name fett');
        halten = true;
        await user.upload(screen.getByLabelText('HTML-Datei auswählen', { selector: 'input' }), new File(['<p>{{NAME}}</p>'], 'signatur.html', { type: 'text/html' }));
        await waitFor(() => expect(feld()).toBeDisabled());
        expect(screen.getByRole('radio', { name: /Schlicht/ })).toBeDisabled();
        expect(screen.getByRole('button', { name: 'Entwurf ändern' })).toBeDisabled();
        expect(screen.getByRole('button', { name: 'Speichern' })).toBeDisabled();
        fertig(antwort({ html: '<p>{{NAME}}</p>', hinweise: [] }));
        await waitFor(() => expect(feld()).toHaveValue('<p>{{NAME}}</p>'));
        await waitFor(() => expect(feld()).toBeEnabled());
        for (const element of [feld(), screen.getByRole('radio', { name: /Schlicht/ }), screen.getByRole('button', { name: 'Entwurf ändern' }), screen.getByRole('button', { name: 'Speichern' })]) expect(element).toBeEnabled();
    });

    it('nimmt während des Speicherns keine abgelegte Datei an', async () => {
        const user = userEvent.setup();
        const mock = await zeige({ standard: mitHtml('<p>{{NAME}}</p>'), extra: (pfad, methode) => (pfad.endsWith('/firmenstandard') && methode === 'PUT' ? new Promise<undefined>(() => {}) : undefined) });
        await waitFor(() => expect(aufrufe(mock, PRUEFEN)).toHaveLength(1));
        await user.type(screen.getByLabelText('Slogan'), 'x');
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        fireEvent.drop(document.body, { dataTransfer: { types: ['Files'], files: [new File(['<p>Neu</p>'], 'neu.html', { type: 'text/html' })] } });
        await new Promise((r) => { setTimeout(r, 50); });
        expect(screen.queryByRole('dialog')).toBeNull();
        expect(feld()).toHaveValue('<p>{{NAME}}</p>');
    });

    it('prüft beim Tippen nach und setzt Platzhalter an der Schreibmarke ein', async () => {
        const user = userEvent.setup();
        await zeige({ standard: mitHtml('<p></p>') });
        expect(await screen.findByText(/{{NAME}} fehlt/)).toBeInTheDocument();
        feld().focus();
        feld().setSelectionRange(3, 3);
        await user.click(screen.getByRole('button', { name: /{{NAME}} einfügen/ }));
        expect(feld()).toHaveValue('<p>{{NAME}}</p>');
        expect(feld()).toHaveFocus();
        await waitFor(() => expect(screen.queryByText(/{{NAME}} fehlt/)).toBeNull());
    });

    it('Prüfung lehnt ab: Grund steht am Feld, das HTML bleibt', async () => {
        await zeige({ standard: mitHtml('<p>zu lang</p>'), extra: (pfad) => (pfad === PRUEFEN ? antwort({ message: 'Das HTML ist zu lang.' }, 400) : undefined) });
        expect(await screen.findByText('Das HTML ist zu lang.')).toBeInTheDocument();
        expect(feld()).toHaveValue('<p>zu lang</p>');
    });

    it('erklärt Angaben, die das HTML nicht nutzt; Zurückwechseln verliert nichts', async () => {
        const user = userEvent.setup();
        await zeige({ standard: mitHtml('<p>{{NAME}} {{FIRMA}}</p>') });
        expect(screen.getByText(/Dein HTML nutzt {{TELEFON}}, {{EMAIL}}, {{WEBSITE}}, {{ADRESSE}} nicht/)).toBeInTheDocument();
        await user.click(screen.getByRole('radio', { name: /Schlicht/ }));
        expect(screen.queryByLabelText('HTML der Signatur')).toBeNull();
        await user.click(screen.getByRole('radio', { name: /Eigenes HTML/ }));
        expect(feld()).toHaveValue('<p>{{NAME}} {{FIRMA}}</p>');
    });
});
