import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { SignaturBereich } from './SignaturBereich';
import { antwort, aufrufe, gesendeterBody, OHNE_STANDARD, standard, stubbeSignaturApi, zeigeMitUmgebung, type StubOptionen } from './signaturTestdaten';

const PFAD = '/api/email/signatures/firmenstandard';
const KI = '/api/email/signatures/ki';
const VORSCHAU = '/api/email/signatures/vorschau';

function zeige(optionen: StubOptionen = {}) {
    const mock = stubbeSignaturApi({ admin: true, ...optionen });
    const router = zeigeMitUmgebung(<SignaturBereich />);
    return { mock, router };
}
const speichern = () => screen.getByRole('button', { name: 'Speichern' });

describe('Firmenstandard', () => {
    afterEach(() => vi.unstubAllGlobals());

    it('zeigt den Zusammenhang mit echtem Stand und die vier Bereiche in Arbeitsreihenfolge', async () => {
        zeige();
        expect(await screen.findByText('Gespeichert am 12.12.2026 von Erika Admin')).toBeInTheDocument();
        const bereiche = within(screen.getByRole('radiogroup', { name: 'Bereich' })).getAllByRole('radio').map((r) => r.textContent);
        expect(bereiche).toEqual(['Firmenstandard', 'Mitarbeiter', 'Automatische E-Mails', 'Meine Signatur']);
    });

    it('Vorschau: Beispielperson geht mit, klar als Beispiel bezeichnet', async () => {
        const { mock } = zeige();
        expect(await screen.findByText('Beispiel mit Max Mustermann')).toBeInTheDocument();
        await waitFor(() => expect(aufrufe(mock, VORSCHAU)).toHaveLength(1));
        expect(gesendeterBody(mock, VORSCHAU, 'POST').daten).toMatchObject({ name: 'Max Mustermann', mobil: '' });
        await userEvent.click(screen.getByRole('switch', { name: 'Handynummer' }));
        await waitFor(() => expect(gesendeterBody(mock, VORSCHAU, 'POST').daten).toMatchObject({ mobil: '0171 1234567' }));
    });

    it('erstes Speichern: Rückfrage nennt die Folgen, danach Toast mit der Zahl', async () => {
        const user = userEvent.setup();
        const { mock } = zeige({ standard: OHNE_STANDARD });
        expect((await screen.findAllByText('Noch kein Firmenstandard')).length).toBeGreaterThan(0);
        await user.click(speichern());
        const dialog = await screen.findByRole('dialog', { name: 'Firmenstandard für alle einführen?' });
        expect(dialog).toHaveTextContent('Selbst gestaltete Signaturen werden nicht mehr verwendet.');
        await user.click(within(dialog).getByRole('button', { name: 'Abbrechen' }));
        expect(aufrufe(mock, PFAD, 'PUT')).toHaveLength(0);

        await user.click(speichern());
        await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Speichern' }));
        expect(await screen.findByText('Firmenstandard gespeichert. 4 Signaturen neu erstellt.')).toBeInTheDocument();
        expect(gesendeterBody(mock, PFAD)).toMatchObject({ version: null, handyAusMitarbeiter: false, daten: { name: '', firma: 'Mustermann Metallbau GmbH' } });
        expect(screen.queryByText('Noch kein Firmenstandard')).toBeNull();
        await waitFor(() => expect(speichern()).toBeDisabled());
    });

    it('der Firmenname ist Pflicht: Hinweis am Feld, Speichern gesperrt mit Grund', async () => {
        const user = userEvent.setup();
        zeige();
        const firma = await screen.findByRole('textbox', { name: /^Firma/ });
        expect(firma).toBeRequired();
        await user.clear(firma);
        expect(firma).toHaveAccessibleDescription('Trag den Firmennamen ein. Er steht in jeder Signatur.');
        expect(speichern()).toBeDisabled();
        expect(screen.getByText(/Der Firmenname fehlt noch\./)).toBeInTheDocument();
        await user.type(firma, 'Beispiel GmbH');
        expect(speichern()).toBeEnabled();
    });

    it('halb getippter Bild-Link: Hinweis am Feld, aber keine Vorschau-Anfrage und kein Fehler', async () => {
        const user = userEvent.setup();
        const ungueltig = (body: Record<string, unknown> | null) => { const url = (body?.daten as { logoUrl?: string } | undefined)?.logoUrl; return !!url && !url.startsWith('https://e'); };
        const { mock } = zeige({ extra: (pfad, _, body) => (pfad === VORSCHAU && ungueltig(body) ? antwort({ message: 'Der Link zum Logo geht so nicht.' }, 400) : undefined) });
        await waitFor(() => expect(aufrufe(mock, VORSCHAU)).toHaveLength(1));
        const link = screen.getByLabelText('Logo: Link zum Bild');
        await user.type(link, 'http://example.com/logo.png');
        expect(screen.getByText(/Nur Links, die mit https/)).toBeInTheDocument();
        await new Promise((r) => { setTimeout(r, 400); });
        expect(aufrufe(mock, VORSCHAU)).toHaveLength(1);
        expect(screen.queryByText('Der Link zum Logo geht so nicht.')).toBeNull();
        expect(speichern()).toBeDisabled();
        expect(screen.getByText(/Der Link zum Logo stimmt noch nicht\./)).toBeInTheDocument();

        await user.clear(link);
        await user.type(link, 'https://example.com/logo.png');
        await waitFor(() => expect(gesendeterBody(mock, VORSCHAU, 'POST').daten).toMatchObject({ logoUrl: 'https://example.com/logo.png' }));
        expect(speichern()).toBeEnabled();
    });

    it('späteres Speichern fragt nicht nach und schickt alle Änderungen', async () => {
        const user = userEvent.setup();
        const { mock } = zeige();
        await user.click(await screen.findByRole('radio', { name: /Mit Banner/ }));
        expect(screen.getByRole('group', { name: 'Banner' })).toBeInTheDocument();
        await user.type(screen.getByLabelText('Slogan'), 'Metallbau seit 1980');
        await user.click(screen.getByRole('switch', { name: 'Festnetznummer' }));
        await user.click(speichern());
        await screen.findByText(/Firmenstandard gespeichert/);
        expect(gesendeterBody(mock, PFAD)).toMatchObject({ festnetzAusMitarbeiter: true, version: 3, daten: { vorlage: 'banner', slogan: 'Metallbau seit 1980' } });
    });

    it('409: Eingaben bleiben stehen, „Trotzdem speichern“ nimmt den neuen Stand als Grundlage', async () => {
        const user = userEvent.setup();
        let puts = 0;
        const { mock } = zeige({
            extra: (pfad, methode) => {
                if (pfad !== PFAD) return undefined;
                if (methode === 'PUT') return (puts += 1) === 1 ? antwort({ message: 'Jemand anderes hat den Firmenstandard geändert.' }, 409) : undefined;
                return puts > 0 ? antwort(standard({ version: 8, daten: { ...standard().daten, slogan: 'Vom Kollegen' } })) : undefined;
            },
        });
        await user.type(await screen.findByLabelText('Slogan'), 'Mein Text');
        await user.click(speichern());
        const hinweis = await screen.findByRole('alert', { name: 'Firmenstandard inzwischen geändert' });
        expect(hinweis).toHaveTextContent('Jemand anderes hat den Firmenstandard geändert.');
        expect(screen.getByLabelText('Slogan')).toHaveValue('Mein Text');
        await user.click(within(hinweis).getByRole('button', { name: 'Trotzdem speichern' }));
        await screen.findByText(/Firmenstandard gespeichert/);
        expect(gesendeterBody(mock, PFAD)).toMatchObject({ version: 8, daten: { slogan: 'Mein Text' } });
        expect(screen.queryByRole('alert', { name: 'Firmenstandard inzwischen geändert' })).toBeNull();
    });

    it('409: „Neu laden“ verwirft die Eingaben und zeigt den Stand des Kollegen', async () => {
        const user = userEvent.setup();
        let konflikt = false;
        zeige({
            extra: (pfad, methode) => {
                if (pfad !== PFAD) return undefined;
                if (methode === 'PUT') { konflikt = true; return antwort({ message: 'Veraltet.' }, 409); }
                return konflikt ? antwort(standard({ version: 8, daten: { ...standard().daten, slogan: 'Vom Kollegen' } })) : undefined;
            },
        });
        await user.type(await screen.findByLabelText('Slogan'), 'Mein Text');
        await user.click(speichern());
        await user.click(within(await screen.findByRole('alert', { name: 'Firmenstandard inzwischen geändert' })).getByRole('button', { name: 'Neu laden' }));
        await waitFor(() => expect(screen.getByLabelText('Slogan')).toHaveValue('Vom Kollegen'));
    });

    /** Speichern endet mit 409; danach steht der Hinweis mit „Neu laden“ und „Trotzdem speichern“ da. */
    async function mitKonflikt(user: ReturnType<typeof userEvent.setup>, extra?: StubOptionen['extra']) {
        let konflikt = false;
        zeige({
            extra: (pfad, methode, body) => {
                if (pfad !== PFAD) return extra?.(pfad, methode, body);
                if (methode === 'PUT') { konflikt = true; return antwort({ message: 'Veraltet.' }, 409); }
                return konflikt ? antwort(standard({ version: 8, daten: { ...standard().daten, slogan: 'Vom Kollegen' } })) : undefined;
            },
        });
        await user.type(await screen.findByLabelText('Slogan'), 'Mein Text');
        await user.click(speichern());
        const hinweis = within(await screen.findByRole('alert', { name: 'Firmenstandard inzwischen geändert' }));
        return { neuLaden: hinweis.getByRole('button', { name: 'Neu laden' }), trotzdem: hinweis.getByRole('button', { name: 'Trotzdem speichern' }) };
    }

    it('409: „Trotzdem speichern“ ist aus denselben Gründen gesperrt wie „Speichern“', async () => {
        const user = userEvent.setup();
        const { neuLaden, trotzdem } = await mitKonflikt(user);
        await waitFor(() => expect(trotzdem).toBeEnabled());
        await user.type(screen.getByLabelText('Logo: Link zum Bild'), 'http:/');
        expect(trotzdem).toBeDisabled();
        expect(trotzdem).toHaveAttribute('title', 'Der Link zum Logo stimmt noch nicht.');
        expect(neuLaden).toBeEnabled();
        await user.clear(screen.getByLabelText('Logo: Link zum Bild'));
        await waitFor(() => expect(trotzdem).toBeEnabled());
        await user.clear(screen.getByRole('textbox', { name: /^Firma/ }));
        expect(trotzdem).toBeDisabled();
        expect(trotzdem).toHaveAttribute('title', 'Der Firmenname fehlt noch.');
    });

    it('409: „Neu laden“ und „Trotzdem speichern“ warten, solange die KI arbeitet', async () => {
        const user = userEvent.setup();
        const { neuLaden, trotzdem } = await mitKonflikt(user, (pfad) => (pfad === KI ? new Promise<undefined>(() => {}) : undefined));
        await user.type(await screen.findByLabelText('Wie soll die Signatur aussehen?'), 'Name fett{Enter}');
        await waitFor(() => expect(neuLaden).toBeDisabled());
        expect(trotzdem).toBeDisabled();
        await user.click(screen.getByRole('button', { name: 'Abbrechen' }));
        await waitFor(() => expect(neuLaden).toBeEnabled());
    });

    it('409: „Neu laden“ leert die Schritte mit der KI', async () => {
        const user = userEvent.setup();
        const { neuLaden } = await mitKonflikt(user);
        await user.type(await screen.findByLabelText('Wie soll die Signatur aussehen?'), 'Name fett{Enter}');
        await screen.findByRole('button', { name: 'Rückgängig: Name fett' });
        await user.click(neuLaden);
        await waitFor(() => expect(screen.getByLabelText('Slogan')).toHaveValue('Vom Kollegen'));
        expect(screen.queryByRole('button', { name: /^Rückgängig/ })).toBeNull();
    });

    it('fragt beim Bereichs- und Seitenwechsel nach ungespeicherten Änderungen', async () => {
        const user = userEvent.setup();
        const { router } = zeige();
        await user.type(await screen.findByLabelText('Slogan'), 'Neu');
        await user.click(screen.getByRole('radio', { name: 'Mitarbeiter' }));
        const dialog = await screen.findByRole('dialog', { name: 'Änderungen verwerfen?' });
        expect(dialog).toHaveTextContent('Die Änderungen an dem Firmenstandard sind noch nicht gespeichert.');
        await user.click(within(dialog).getByRole('button', { name: 'Abbrechen' }));
        expect(screen.getByLabelText('Slogan')).toHaveValue('Neu');

        void router.navigate('/andere');
        await user.click(within(await screen.findByRole('dialog', { name: 'Änderungen verwerfen?' })).getByRole('button', { name: 'Verwerfen' }));
        expect(await screen.findByText('Andere Seite')).toBeInTheDocument();
    });

    it('Ladefehler: eigener Zustand, die anderen Bereiche bleiben erreichbar', async () => {
        const user = userEvent.setup();
        zeige({ extra: (pfad) => (pfad === PFAD ? antwort({}, 500) : undefined) });
        expect(await screen.findByRole('button', { name: 'Erneut versuchen' })).toBeInTheDocument();
        await user.click(screen.getByRole('radio', { name: 'Mitarbeiter' }));
        expect(await screen.findByText('Moritz Muster')).toBeInTheDocument();
    });
});
