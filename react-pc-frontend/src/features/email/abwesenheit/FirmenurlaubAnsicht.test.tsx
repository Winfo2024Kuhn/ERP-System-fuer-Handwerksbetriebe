import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { abwesenheit, betrieb, gesendeterBody, INFO_POSTFACH, stubbeAbwesenheit, vorgaben, zeigeMitUmgebung, type AbwesenheitStub } from './abwesenheitTestdaten';
import { FirmenurlaubAnsicht } from './FirmenurlaubAnsicht';
import type { BetriebVorgaben } from './abwesenheitApi';

const BETRIEB = '/api/email/abwesenheit/betrieb';
const user = userEvent.setup();

function zeige(stub: AbwesenheitStub = {}, v: BetriebVorgaben = vorgaben()) {
    const mock = stubbeAbwesenheit({ admin: true, ...stub });
    zeigeMitUmgebung(<FirmenurlaubAnsicht vorgaben={v} />);
    return mock;
}

async function waehleDatum(feld: 'Von' | 'Bis', datum: string) {
    await user.click(screen.getByRole('button', { name: feld }));
    await user.type(within(await screen.findByRole('dialog', { name: `${feld} auswählen` })).getByLabelText('Datum eingeben'), `${datum}{Enter}`);
}

describe('FirmenurlaubAnsicht', () => {
    afterEach(() => vi.unstubAllGlobals());

    it('Admin: gilt von selbst für alle Postfächer, nur Von und Bis fehlen', async () => {
        const mock = zeige();
        await user.click(await screen.findByRole('button', { name: 'Neuer Firmenurlaub' }));
        expect(screen.getByRole('heading', { name: 'Wann habt ihr zu?' })).toBeInTheDocument();
        expect(screen.getByRole('radio', { name: 'Alle Postfächer' })).toBeChecked();
        await waehleDatum('Von', '23.12.2099');
        await waehleDatum('Bis', '06.01.2100');
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(gesendeterBody(mock, BETRIEB, 'POST')).toMatchObject({ id: null, titel: null, allePostfaecher: true, postfachIds: [], aktiv: true }));
        expect(await screen.findByText('Firmenurlaub gespeichert.')).toBeInTheDocument();
    });

    it('nur bestimmte Postfächer: ohne Auswahl gesperrt mit Grund am Feld', async () => {
        const mock = zeige();
        await user.click(await screen.findByRole('button', { name: 'Neuer Firmenurlaub' }));
        await waehleDatum('Von', '23.12.2099');
        await waehleDatum('Bis', '06.01.2100');
        await user.click(screen.getByRole('radio', { name: 'Nur bestimmte' }));
        expect(screen.getByRole('alert')).toHaveTextContent('Bitte wähl mindestens ein Postfach aus.');
        expect(screen.getByRole('button', { name: 'Speichern' })).toBeDisabled();
        await user.click(screen.getByRole('checkbox', { name: /info@example.com/ }));
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(gesendeterBody(mock, BETRIEB, 'POST')).toMatchObject({ allePostfaecher: false, postfachIds: [3] }));
    });

    it('ohne Admin-Recht: nur allgemeine Postfächer, das einzige ist schon gewählt', async () => {
        const mock = zeige({ admin: false }, vorgaben({ allePostfaecherErlaubt: false, postfaecher: [INFO_POSTFACH] }));
        await user.click(await screen.findByRole('button', { name: 'Neue Abwesenheit' }));
        expect(screen.queryByRole('radio', { name: 'Alle Postfächer' })).not.toBeInTheDocument();
        expect(screen.getByRole('checkbox', { name: /info@example.com/ })).toBeChecked();
        expect(mock).toHaveBeenCalled();
    });

    it('Karten sagen, wer antwortet; vergangene stehen darunter und liefern den Text', async () => {
        zeige({ betrieb: [
            betrieb(), betrieb({ id: 51, titel: 'Alt', allePostfaecher: false }), betrieb({ id: 52, titel: 'Messe', allePostfaecher: false, postfaecher: [INFO_POSTFACH] }),
            { ...betrieb({ id: 53, titel: 'Sommer' }), ...abwesenheit({ id: 53, von: '2025-08-01', bis: '2025-08-14', status: 'ABGELAUFEN', nachricht: '<p>Sommerpause</p>' }) },
        ] });
        expect(await screen.findByText('Weihnachten')).toBeInTheDocument();
        expect(screen.getByText('Alle Postfächer antworten')).toBeInTheDocument();
        expect(screen.getByText('Es antwortet: Standard-Konto')).toBeInTheDocument();
        expect(screen.getByText('Es antwortet: info@example.com')).toBeInTheDocument();
        await user.click(screen.getByRole('button', { name: 'Text übernehmen: 01.08.2025 bis 14.08.2025' }));
        expect(screen.getByRole('textbox', { name: 'Nachricht' })).toHaveTextContent('Sommerpause');
    });

    it('alter Eintrag ohne Postfach: lässt sich direkt ausschalten', async () => {
        const mock = zeige({ betrieb: [betrieb({ id: 51, allePostfaecher: false })] });
        await user.click(await screen.findByRole('switch', { name: 'Automatisch antworten' }));
        await waitFor(() => expect(gesendeterBody(mock, BETRIEB, 'POST')).toMatchObject({ id: 51, aktiv: false, allePostfaecher: false, postfachIds: [] }));
        expect(await screen.findByText('Automatische Antwort ausgeschaltet.')).toBeInTheDocument();
    });

    it('alter Eintrag ohne Postfach: lässt sich ohne Auswahl speichern und sagt, wer dann antwortet', async () => {
        const mock = zeige({ betrieb: [betrieb({ id: 51, allePostfaecher: false })] });
        await user.click(await screen.findByRole('button', { name: 'Bearbeiten' }));
        expect(screen.getByText('Ohne Auswahl antwortet wie bisher das Standard-Konto.')).toBeInTheDocument();
        expect(screen.queryByRole('alert')).not.toBeInTheDocument();
        await waehleDatum('Bis', '07.01.2100');
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(gesendeterBody(mock, BETRIEB, 'POST')).toMatchObject({ id: 51, bis: '2100-01-07', allePostfaecher: false, postfachIds: [] }));
    });

    it('ein Postfach, das schon am Eintrag hängt, bleibt wählbar, auch wenn es jemandem gehört', async () => {
        zeige({ betrieb: [betrieb({ allePostfaecher: false, postfaecher: [{ id: 77, emailAdresse: 'max@example.com', anzeigename: 'Max Mustermann' }] })] });
        await user.click(await screen.findByRole('button', { name: 'Bearbeiten' }));
        expect(screen.getByRole('checkbox', { name: /max@example.com/ })).toBeChecked();
        expect(screen.getByRole('checkbox', { name: /info@example.com/ })).not.toBeChecked();
    });

    it('Name steht nie in der Vorschau', async () => {
        zeige({ betrieb: [betrieb({ titel: 'Streng geheim' })] });
        await screen.findByText('Streng geheim');
        expect(screen.getByRole('region', { name: 'Vorschau' })).not.toHaveTextContent('Streng geheim');
    });
});
