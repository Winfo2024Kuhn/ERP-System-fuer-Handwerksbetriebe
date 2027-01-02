import { act, fireEvent, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { verkleinereMusterbild } from './musterBild';
import { SignaturBereich } from './SignaturBereich';
import { antwort, aufrufe, gesendeterBody, stubbeSignaturApi, zeigeMitUmgebung, type StubOptionen } from './signaturTestdaten';

vi.mock('./musterBild', async (original) => ({ ...await original<typeof import('./musterBild')>(), verkleinereMusterbild: vi.fn() }));

const KI = '/api/email/signatures/ki';
const STAND = `${KI}/stand`;
const VORSCHLAG = 'Gestalte die Signatur so wie auf dem Bild.';
const DATEN_URI = 'data:image/png;base64,AAAA';
const bild = (name = 'vorbild.png') => new File(['x'], name, { type: 'image/png' });

async function zeige(optionen: StubOptionen = {}) {
    const mock = stubbeSignaturApi({ admin: true, ...optionen });
    zeigeMitUmgebung(<SignaturBereich />);
    await screen.findByLabelText('Wie soll die Signatur aussehen?');
    return mock;
}
const wunsch = () => screen.getByLabelText('Wie soll die Signatur aussehen?');
const knopf = () => screen.getByRole('button', { name: 'Bild hinzufügen' });
const eingabe = () => screen.getByLabelText<HTMLInputElement>('Musterbild auswählen');
const bilder = () => screen.queryAllByRole('img', { name: /^Musterbild/ });

describe('Musterbilder für die KI', () => {
    beforeEach(() => { vi.mocked(verkleinereMusterbild).mockReset().mockImplementation(async (datei) => ({ name: datei.name, dataUri: DATEN_URI })); });
    afterEach(() => vi.unstubAllGlobals());

    it('schickt die Bilder bei jedem Schritt mit, bis sie entfernt sind', async () => {
        const user = userEvent.setup();
        const mock = await zeige();
        await waitFor(() => expect(knopf()).toBeEnabled());
        expect(screen.queryByRole('button', { name: 'So wie auf dem Bild' })).toBeNull();
        expect(screen.getByText(/gehen vollständig an den KI-Anbieter, mit allem, was darauf zu sehen ist/)).toBeInTheDocument();

        await user.upload(eingabe(), bild());
        expect(await screen.findByRole('img', { name: 'Musterbild vorbild.png' })).toHaveAttribute('src', DATEN_URI);
        expect(screen.getByText(/gelten für die ganze Unterhaltung/)).toBeInTheDocument();
        expect(wunsch()).toHaveValue(VORSCHLAG);

        await user.click(screen.getByRole('button', { name: 'Entwurf ändern' }));
        await screen.findByText(`Erledigt: ${VORSCHLAG}`);
        expect(gesendeterBody(mock, KI, 'POST')).toMatchObject({ bilder: [{ name: 'vorbild.png', dataUri: DATEN_URI }] });

        await user.click(screen.getByRole('button', { name: 'So wie auf dem Bild' }));
        expect(wunsch()).toHaveValue(VORSCHLAG);
        await user.clear(wunsch());
        await user.type(wunsch(), 'Farben wie im Bild{Enter}');
        await screen.findByText('Erledigt: Farben wie im Bild');
        expect(gesendeterBody(mock, KI, 'POST')).toMatchObject({ bilder: [{ name: 'vorbild.png', dataUri: DATEN_URI }] });

        await user.click(screen.getByRole('button', { name: 'vorbild.png entfernen' }));
        expect(bilder()).toHaveLength(0);
        await user.type(wunsch(), 'Name fett{Enter}');
        await screen.findByText('Erledigt: Name fett');
        expect(gesendeterBody(mock, KI, 'POST')).toMatchObject({ bilder: [] });
    });

    it('überschreibt einen angefangenen Wunsch nicht und nimmt nur den eigenen Vorschlag wieder weg', async () => {
        const user = userEvent.setup();
        await zeige();
        await waitFor(() => expect(knopf()).toBeEnabled());
        await user.type(wunsch(), 'Nur die Farben');
        await user.upload(eingabe(), bild());
        await screen.findByRole('img', { name: 'Musterbild vorbild.png' });
        expect(wunsch()).toHaveValue('Nur die Farben');
        await user.click(screen.getByRole('button', { name: 'vorbild.png entfernen' }));
        expect(wunsch()).toHaveValue('Nur die Farben');

        await user.clear(wunsch());
        await user.upload(eingabe(), bild());
        await waitFor(() => expect(wunsch()).toHaveValue(VORSCHLAG));
        await user.click(screen.getByRole('button', { name: 'vorbild.png entfernen' }));
        expect(wunsch()).toHaveValue('');
    });

    it('nimmt Screenshots aus der Zwischenablage und abgelegte Bilder', async () => {
        await zeige();
        await waitFor(() => expect(knopf()).toBeEnabled());
        fireEvent.paste(wunsch(), { clipboardData: { files: [bild('image.png')], getData: () => '' } });
        expect(await screen.findByRole('img', { name: 'Musterbild image.png' })).toBeInTheDocument();
        // Die Ablage am Dokument bekommt ihren neuen Stand erst per Effekt, kurz nachdem das Bild zu sehen ist.
        await act(async () => {});
        fireEvent.drop(document.body, { dataTransfer: { types: ['Files'], files: [bild('briefpapier.png')] } });
        expect(await screen.findByRole('img', { name: 'Musterbild briefpapier.png' })).toBeInTheDocument();
        // Aus Word oder Excel kommt Text mit Bild zusammen: dann ist der Text gemeint.
        expect(fireEvent.paste(wunsch(), { clipboardData: { files: [bild('word.png')], getData: () => 'Text' } })).toBe(true);
        expect(bilder()).toHaveLength(2);
    });

    it('höchstens drei Bilder, Fehler einzelner Bilder als Meldung', async () => {
        const user = userEvent.setup();
        await zeige();
        await waitFor(() => expect(knopf()).toBeEnabled());
        await user.upload(eingabe(), [bild('a.png'), bild('b.png'), bild('c.png'), bild('d.png')]);
        await waitFor(() => expect(bilder()).toHaveLength(3));
        expect(await screen.findByText('Es gehen höchstens 3 Bilder. Nicht dabei: d.png')).toBeInTheDocument();
        expect(knopf()).toBeDisabled();
        await user.click(screen.getByRole('button', { name: 'a.png entfernen' }));
        vi.mocked(verkleinereMusterbild).mockRejectedValueOnce(new Error('„e.png“ konnte nicht gelesen werden.'));
        await user.upload(eingabe(), bild('e.png'));
        expect(await screen.findByText('„e.png“ konnte nicht gelesen werden.')).toBeInTheDocument();
        expect(bilder()).toHaveLength(2);
    });

    it('ohne Bildfähigkeit ist nur der Bildknopf gesperrt, mit Grund', async () => {
        const mock = await zeige({ extra: (pfad) => (pfad === STAND ? antwort({ verfuegbar: true, bilderMoeglich: false, hinweis: 'Der eingestellte KI-Anbieter kann keine Bilder lesen.' }) : undefined) });
        expect(await screen.findByText('Der eingestellte KI-Anbieter kann keine Bilder lesen.')).toBeInTheDocument();
        expect(knopf()).toBeDisabled();
        fireEvent.paste(wunsch(), { clipboardData: { files: [bild()], getData: () => '' } });
        expect(verkleinereMusterbild).not.toHaveBeenCalled();
        await userEvent.type(wunsch(), 'Name fett{Enter}');
        await screen.findByText('Erledigt: Name fett');
        expect(aufrufe(mock, STAND)).toHaveLength(1);
    });

});
