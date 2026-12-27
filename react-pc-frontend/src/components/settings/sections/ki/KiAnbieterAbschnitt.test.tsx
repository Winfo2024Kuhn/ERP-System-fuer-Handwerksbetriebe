import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { antwort, aufrufe, stubbeFetch } from '../../../../features/telefon/telefonTestdaten';
import { admin, antwortFunktion, bwaFunktion, funktion, gemini, kiEinstellungen, kiModellListe, mistral, textFunktion } from '../../../../features/ki/kiTestdaten';
import { TEST_SCHLUESSEL, funktionsZeile, karte, letzterBody, oeffne, stubbeServer, stubbeWechsel, zeige } from './kiSectionTestHilfen';

afterEach(() => vi.unstubAllGlobals());

describe('KiSettingsSection – Anbieter anzeigen', () => {
    it('zeigt je Anbieter Datenstandort, Fähigkeiten, Schlüsselstatus und die Wahl als Radio', async () => {
        stubbeServer(kiEinstellungen({ anbieterListe: [mistral(), gemini({ schluesselGesetzt: true })] }));
        zeige();

        const gruppe = await screen.findByRole('radiogroup', { name: 'KI-Anbieter wählen' });
        expect(within(gruppe).getByRole('radio', { name: 'Mistral' })).toHaveAttribute('aria-checked', 'false');
        expect(within(gruppe).getByRole('radio', { name: 'Google Gemini' })).toHaveAttribute('aria-checked', 'true');

        const m = karte('MISTRAL');
        expect(m).toHaveTextContent('Daten in der EU');
        expect(m).toHaveTextContent('Kein Schlüssel');
        expect(m).toHaveTextContent('Kann: Text, Bilder, PDF-Dokumente');
        expect(m).toHaveTextContent('Kann in diesem Programm noch nicht: Sprache, Nachschlagen im Programm, Internet-Suche');

        const g = karte('GEMINI');
        expect(g).toHaveTextContent('Daten auch außerhalb der EU');
        expect(g).toHaveTextContent('Schlüssel hinterlegt');
        expect(g).toHaveTextContent('Gewählt');
        expect(g).not.toHaveTextContent('Kann in diesem Programm noch nicht');
        // Wording: kein „API Key“.
        expect(screen.queryByText(/API Key|API testen|Gemini Key/)).not.toBeInTheDocument();
    });

    it('warnt, wenn ein gespeicherter Schlüssel sich nicht entschlüsseln lässt – ohne stillen Ersatz', async () => {
        stubbeServer(kiEinstellungen({
            anbieter: 'MISTRAL',
            anbieterListe: [mistral({ schluesselNichtLesbar: true }), gemini({ schluesselGesetzt: true })],
        }));
        zeige();

        const m = await screen.findByTestId('ki-anbieter-MISTRAL');
        expect(m).toHaveTextContent('Schlüssel nicht lesbar');
        expect(m).not.toHaveTextContent('Kein Schlüssel');
        expect(within(m).getByRole('alert')).toHaveTextContent(/nicht entschlüsseln/);
        expect(within(m).getByRole('alert')).toHaveTextContent(/kein anderer Anbieter springt dafür ein/);
    });

    it('hat alle Info-Knöpfe mit „Hintergrund“ und „Bewirkt“', async () => {
        stubbeServer();
        const user = userEvent.setup();
        zeige();
        await screen.findByRole('radiogroup');

        const erwartet: [string, string][] = [
            ['KI-Anbieter', 'Der Wechsel gilt sofort für alle neuen Anfragen, ohne Neustart.'],
            ['Ersatz-Anbieter', 'Aus: Es geht nichts an andere Anbieter'],
            ['Ersatz-Anbieter', 'Für Funktionen mit dem Schalter „Einschalten“ springt nie ein Ersatz ein.'],
            ['Modelle von Mistral', 'Ein leeres Feld nimmt das Standard-Modell des Programms.'],
            ['Schlüssel für Mistral', 'Der Schlüssel wird verschlüsselt gespeichert und danach nie wieder angezeigt.'],
            ['Welche Funktion nutzt was?', '„Ersatz“: Dein Anbieter kann das noch nicht, ein anderer springt ein.'],
            ['Welche Funktion nutzt was?', 'dein Anbieter kann sie gerade nicht übernehmen und kein Ersatz springt ein.'],
        ];
        for (const [titel, text] of erwartet) {
            if (titel === 'Welche Funktion nutzt was?') await oeffne('Funktionen');
            await user.click(screen.getByRole('button', { name: `Mehr zu: ${titel}` }));
            const info = screen.getByRole('dialog', { name: titel });
            expect(info).toHaveTextContent('Was passiert im Hintergrund?');
            expect(info).toHaveTextContent('Was bewirkt das?');
            expect(info).toHaveTextContent(text);
            await user.keyboard('{Escape}');
        }
        // Gemini speichert den Schlüssel (noch) nicht verschlüsselt – dort kein Versprechen.
        await oeffne('Anbieter');
        expect(screen.queryByRole('button', { name: 'Mehr zu: Schlüssel für Google Gemini' })).not.toBeInTheDocument();
    });

    it('zeigt unbekannte Anbieter und Fähigkeiten roh statt gar nicht', async () => {
        stubbeServer(kiEinstellungen({
            anbieter: 'NEU',
            anbieterListe: [
                mistral(),
                { ...gemini(), typ: 'NEU', name: 'Neuer Anbieter', datenstandort: 'MOND', faehigkeiten: ['TEXT', 'VIDEO'], modelle: [] },
            ],
            funktionen: [funktion({ status: 'UNBEKANNT', anbieterName: 'Neuer Anbieter', modell: null })],
        }));
        zeige();

        const neu = await screen.findByRole('radio', { name: 'Neuer Anbieter' });
        expect(neu).toHaveAttribute('aria-checked', 'true');
        expect(karte('NEU')).toHaveTextContent('Kann: Text, VIDEO');
        expect(karte('NEU')).not.toHaveTextContent('Daten in der EU');
        // Mistral kann VIDEO nicht – das steht auch dort.
        expect(karte('MISTRAL')).toHaveTextContent('VIDEO');
        await oeffne('Funktionen');
        expect(funktionsZeile('Rechnungen, Lieferscheine und Belege auslesen')).toHaveTextContent('UNBEKANNT');
    });
});

describe('KiSettingsSection – Anbieter wählen und Ersatz', () => {
    it('speichert die Wahl sofort, zeichnet aus der Antwort neu und frischt die Anmeldung auf', async () => {
        const mock = stubbeServer(kiEinstellungen({ anbieterListe: [mistral({ schluesselGesetzt: true }), gemini({ schluesselGesetzt: true })] }));
        const user = userEvent.setup();
        zeige();

        await screen.findByRole('radio', { name: 'Mistral' });
        await waitFor(() => expect(aufrufe(mock, '/api/auth/me')).toHaveLength(1));
        await oeffne('Funktionen');
        expect(funktionsZeile('Spracheingabe in der Handy-App')).toHaveTextContent('Läuft');
        await oeffne('Anbieter');

        await user.click(screen.getByRole('radio', { name: 'Mistral' }));

        await waitFor(() => expect(screen.getByRole('radio', { name: 'Mistral' })).toHaveAttribute('aria-checked', 'true'));
        expect(screen.getByRole('link', { name: /^Anbieter/ })).toHaveTextContent('Mistral');
        expect(letzterBody(mock, '/api/settings/ki', 'PUT')).toEqual({ anbieter: 'MISTRAL', ersatzErlaubt: true });
        expect(await screen.findByText('Mistral ist jetzt der KI-Anbieter. Das gilt ab sofort.')).toBeInTheDocument();

        await oeffne('Funktionen');
        const dokumente = funktionsZeile('Rechnungen, Lieferscheine und Belege auslesen');
        expect(dokumente).toHaveTextContent('Läuft');
        expect(dokumente).toHaveTextContent('Mistral');
        expect(dokumente).toHaveTextContent('mistral-medium-latest');
        const sprache = funktionsZeile('Spracheingabe in der Handy-App');
        expect(sprache).toHaveTextContent('Ersatz');
        expect(sprache).toHaveTextContent('Google Gemini');
        expect(sprache).toHaveTextContent('Mistral kann das in diesem Programm noch nicht. Es springt Google Gemini ein.');
        await waitFor(() => expect(aufrufe(mock, '/api/auth/me')).toHaveLength(2));
    });

    it.each([
        ['eine Funktion', [textFunktion({ zugestimmt: true }), antwortFunktion()], 'Eine Funktion ist dadurch aus. Schalte sie unter „Funktionen“ für Mistral neu ein.'],
        ['mehrere Funktionen', [textFunktion({ zugestimmt: true }), antwortFunktion({ zugestimmt: true })], '2 Funktionen sind dadurch aus. Schalte sie unter „Funktionen“ für Mistral neu ein.'],
    ])('sagt beim Wechsel, wenn %s neu einzuschalten ist', async (_was, eingeschaltet, satz) => {
        const beide = { anbieterListe: [mistral({ schluesselGesetzt: true }), gemini({ schluesselGesetzt: true })] };
        stubbeWechsel(
            kiEinstellungen({ ...beide, funktionen: [funktion(), ...eingeschaltet, bwaFunktion()] }),
            kiEinstellungen({ ...beide, anbieter: 'MISTRAL', funktionen: [funktion({ anbieter: 'MISTRAL', anbieterName: 'Mistral' }), textFunktion(), antwortFunktion(), bwaFunktion()] }),
        );
        const user = userEvent.setup();
        zeige();

        await user.click(await screen.findByRole('radio', { name: 'Mistral' }));

        expect(await screen.findByRole('alert')).toHaveTextContent(`Mistral ist jetzt der KI-Anbieter. ${satz}`);
        // Der Kasten selbst bleibt grün, deshalb muss es die Meldung sagen.
        expect(screen.getByRole('heading', { name: 'KI-Funktionen sind an' })).toBeInTheDocument();
    });

    it('weist deutlich darauf hin, wenn der gewählte Anbieter noch keinen Schlüssel hat', async () => {
        stubbeServer(kiEinstellungen({ anbieter: 'MISTRAL', anbieterListe: [mistral(), gemini({ schluesselGesetzt: true })] }));
        zeige();

        const hinweis = await screen.findByRole('note');
        expect(hinweis).toHaveTextContent('Für Mistral ist noch kein Schlüssel hinterlegt.');
        expect(hinweis).toHaveTextContent('steht unter „Funktionen“');
    });

    it('zeigt die Server-Meldung, wenn die Wahl abgelehnt wird, und lässt die Anzeige stehen', async () => {
        stubbeFetch(
            (url) => (url.pathname === '/api/auth/me' ? antwort(admin()) : undefined),
            (url) => (url.pathname === '/api/settings/anfrage-funnel-spamfilter' ? antwort({ aktiv: true }) : undefined),
            (url, init) => {
                if (url.pathname !== '/api/settings/ki') return undefined;
                if (init?.method === 'PUT') return antwort({ message: 'Diesen KI-Anbieter gibt es nicht.' }, 400);
                return antwort(kiEinstellungen());
            },
        );
        const user = userEvent.setup();
        zeige();

        await user.click(await screen.findByRole('radio', { name: 'Mistral' }));
        expect(await screen.findByText('Diesen KI-Anbieter gibt es nicht.')).toBeInTheDocument();
        expect(screen.getByRole('radio', { name: 'Google Gemini' })).toHaveAttribute('aria-checked', 'true');
        expect(screen.getByRole('radio', { name: 'Mistral' })).toHaveAttribute('aria-checked', 'false');
    });

    it('ist per Tastatur bedienbar: Pfeil wandert ohne zu speichern, Leertaste wählt', async () => {
        const mock = stubbeServer();
        const user = userEvent.setup();
        zeige();

        const geminiRadio = await screen.findByRole('radio', { name: 'Google Gemini' });
        const mistralRadio = screen.getByRole('radio', { name: 'Mistral' });
        // Nur der gewählte Anbieter liegt in der Tab-Reihenfolge.
        expect(geminiRadio).toHaveAttribute('tabindex', '0');
        expect(mistralRadio).toHaveAttribute('tabindex', '-1');

        geminiRadio.focus();
        await user.keyboard('{ArrowDown}');
        expect(mistralRadio).toHaveFocus();
        await user.keyboard('{ArrowUp}');
        expect(geminiRadio).toHaveFocus();
        await user.keyboard('{Home}');
        expect(mistralRadio).toHaveFocus();
        await user.keyboard('{End}');
        expect(geminiRadio).toHaveFocus();
        await user.keyboard('{ArrowRight}');
        expect(mistralRadio).toHaveFocus();
        expect(aufrufe(mock, '/api/settings/ki', 'PUT')).toHaveLength(0);

        await user.keyboard(' ');
        await waitFor(() => expect(mistralRadio).toHaveAttribute('aria-checked', 'true'));
        expect(aufrufe(mock, '/api/settings/ki', 'PUT')).toHaveLength(1);
    });

    it('der Ersatz-Schalter speichert sofort und die Liste zeigt danach „Aus“ mit Hinweis', async () => {
        const mock = stubbeServer(kiEinstellungen({ anbieter: 'MISTRAL', anbieterListe: [mistral({ schluesselGesetzt: true }), gemini({ schluesselGesetzt: true })] }));
        const user = userEvent.setup();
        zeige();

        const schalter = await screen.findByRole('switch', { name: 'Ersatz-Anbieter erlauben' });
        expect(schalter).toHaveAttribute('aria-checked', 'true');
        expect(schalter).toHaveAccessibleDescription(/springt ein anderer Anbieter mit Schlüssel ein/);
        expect(screen.getByRole('link', { name: /^Funktionen/ })).toHaveTextContent('alle laufen');

        await user.click(schalter);

        await waitFor(() => expect(schalter).toHaveAttribute('aria-checked', 'false'));
        expect(letzterBody(mock, '/api/settings/ki', 'PUT')).toEqual({ anbieter: 'MISTRAL', ersatzErlaubt: false });
        expect(await screen.findByText('Ersatz-Anbieter ausgeschaltet.')).toBeInTheDocument();
        expect(schalter).toHaveAccessibleDescription(/Es geht nichts an andere Anbieter/);
        await oeffne('Funktionen');
        const sprache = funktionsZeile('Spracheingabe in der Handy-App');
        expect(sprache).toHaveTextContent('Aus');
        expect(sprache).toHaveTextContent('Kein Anbieter');
        expect(sprache).toHaveTextContent('kein Ersatz ist erlaubt');
    });
});

describe('KiSettingsSection – Schlüssel', () => {
    it('speichert den Schlüssel beim richtigen Anbieter und zeigt danach „Schlüssel hinterlegt“', async () => {
        const mock = stubbeServer();
        const user = userEvent.setup();
        zeige();

        const m = await screen.findByTestId('ki-anbieter-MISTRAL');
        const speichern = within(m).getByRole('button', { name: /Schlüssel speichern/ });
        expect(speichern).toBeDisabled();
        await user.type(within(m).getByLabelText(/Schlüssel für Mistral/, { selector: 'input' }), TEST_SCHLUESSEL);
        await user.click(speichern);

        expect(await screen.findByText('Schlüssel für Mistral gespeichert.')).toBeInTheDocument();
        expect(letzterBody(mock, '/api/settings/ki/anbieter/MISTRAL/schluessel', 'PUT')).toEqual({ apiKey: TEST_SCHLUESSEL });
        expect(karte('MISTRAL')).toHaveTextContent('Schlüssel hinterlegt');
        expect(within(karte('MISTRAL')).getByLabelText(/Schlüssel für Mistral/, { selector: 'input' })).toHaveValue('');
        // „kiAktiv“ ändert sich – Anmeldung wird neu geholt.
        await waitFor(() => expect(aufrufe(mock, '/api/auth/me')).toHaveLength(2));
    });

    it('testet mit dem eingetippten Schlüssel oder – leer – mit dem gespeicherten', async () => {
        const mock = stubbeServer(kiEinstellungen({ anbieterListe: [mistral({ schluesselGesetzt: true }), gemini()] }));
        const user = userEvent.setup();
        zeige();

        const m = await screen.findByTestId('ki-anbieter-MISTRAL');
        await user.click(within(m).getByRole('button', { name: /Verbindung testen/ }));
        expect(await within(m).findByRole('status')).toHaveTextContent('Verbindung klappt. Alle Modelle gibt es bei Mistral.');
        expect(letzterBody(mock, '/api/settings/ki/anbieter/MISTRAL/test', 'POST')).toEqual({ apiKey: null });

        await user.type(within(m).getByLabelText(/Schlüssel für Mistral/, { selector: 'input' }), 'falsch');
        await user.click(within(m).getByRole('button', { name: /Verbindung testen/ }));
        expect(await within(m).findByText('Der Schlüssel wurde abgelehnt.', { selector: '[role="status"]' })).toBeInTheDocument();
        expect(letzterBody(mock, '/api/settings/ki/anbieter/MISTRAL/test', 'POST')).toEqual({ apiKey: 'falsch' });

        // Gemini ohne Schlüssel: Testen erst nach dem Eintragen.
        expect(within(karte('GEMINI')).getByRole('button', { name: /Verbindung testen/ })).toBeDisabled();
    });

    it('fragt beim Entfernen nach und schaltet den Anbieter erst nach „Ja“ ab', async () => {
        const mock = stubbeServer(kiEinstellungen({ anbieterListe: [mistral(), gemini({ schluesselGesetzt: true })] }));
        const user = userEvent.setup();
        zeige();

        await screen.findByRole('heading', { name: 'KI-Funktionen sind an' });
        await user.click(screen.getByRole('button', { name: 'Schlüssel für Google Gemini löschen' }));
        const rueckfrage = await screen.findByRole('dialog', { name: 'Schlüssel für Google Gemini löschen?' });
        expect(rueckfrage).toHaveTextContent('Schon ausgelesene Daten bleiben erhalten.');
        await user.click(within(rueckfrage).getByRole('button', { name: 'Abbrechen' }));
        expect(aufrufe(mock, '/api/settings/ki/anbieter/GEMINI/schluessel', 'DELETE')).toHaveLength(0);

        await user.click(screen.getByRole('button', { name: 'Schlüssel für Google Gemini löschen' }));
        await user.click(within(await screen.findByRole('dialog', { name: 'Schlüssel für Google Gemini löschen?' })).getByRole('button', { name: 'Schlüssel löschen' }));

        expect(await screen.findByText('Schlüssel für Google Gemini gelöscht.')).toBeInTheDocument();
        expect(aufrufe(mock, '/api/settings/ki/anbieter/GEMINI/schluessel', 'DELETE')).toHaveLength(1);
        expect(screen.getByRole('heading', { name: 'KI-Funktionen sind aus' })).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Schlüssel für Google Gemini löschen' })).not.toBeInTheDocument();
    });

    it('sperrt verschlüsselte Schlüssel, solange der Server dafür nicht eingerichtet ist', async () => {
        stubbeServer(kiEinstellungen({ verschluesselungBereit: false }));
        const user = userEvent.setup();
        zeige();

        const m = await screen.findByTestId('ki-anbieter-MISTRAL');
        expect(m).toHaveTextContent('Der Server ist noch nicht für verschlüsselte Zugangsdaten eingerichtet. Bitte den Betreuer des Programms fragen.');
        const feld = within(m).getByLabelText(/Schlüssel für Mistral/, { selector: 'input' });
        expect(feld).toBeDisabled();
        expect(feld).toHaveAccessibleDescription(/noch nicht für verschlüsselte Zugangsdaten eingerichtet/);
        expect(within(m).getByRole('button', { name: /Schlüssel speichern/ })).toBeDisabled();

        // Gemini speichert unverschlüsselt und bleibt bedienbar.
        const g = karte('GEMINI');
        expect(g).not.toHaveTextContent('verschlüsselte Zugangsdaten');
        await user.type(within(g).getByLabelText(/Schlüssel für Google Gemini/, { selector: 'input' }), TEST_SCHLUESSEL);
        expect(within(g).getByRole('button', { name: /Schlüssel speichern/ })).toBeEnabled();
    });

    it('zeigt die Server-Meldung, wenn das Speichern abgelehnt wird', async () => {
        stubbeFetch(
            (url) => (url.pathname === '/api/auth/me' ? antwort(admin()) : undefined),
            (url) => (url.pathname === '/api/settings/anfrage-funnel-spamfilter' ? antwort({ aktiv: true }) : undefined),
            (url) => (url.pathname === '/api/settings/ki' ? antwort(kiEinstellungen()) : undefined),
            (url) => (url.pathname.endsWith('/schluessel') ? antwort({ message: 'Bitte einen Schlüssel eintragen.' }, 400) : undefined),
        );
        const user = userEvent.setup();
        zeige();

        const m = await screen.findByTestId('ki-anbieter-MISTRAL');
        await user.type(within(m).getByLabelText(/Schlüssel für Mistral/, { selector: 'input' }), '   x');
        await user.click(within(m).getByRole('button', { name: /Schlüssel speichern/ }));
        expect(await screen.findByText('Bitte einen Schlüssel eintragen.')).toBeInTheDocument();
        expect(m).toHaveTextContent('Kein Schlüssel');
    });
});

describe('KiSettingsSection – Standard-Modelle je Anbieter', () => {
    it('lädt die Modelle erst beim Öffnen, wählt per Suche und speichert – leer heißt Standard', async () => {
        const mock = stubbeServer();
        const user = userEvent.setup();
        zeige();

        const m = await screen.findByTestId('ki-anbieter-MISTRAL');
        expect(m).toHaveTextContent('Standard-Modelle des Programms');
        await user.click(within(m).getByRole('button', { name: 'Erweitert: Standard-Modelle' }));
        expect(aufrufe(mock, '/api/settings/ki/modelle')).toHaveLength(0);
        expect(within(m).getByRole('button', { name: /Modelle speichern/ })).toBeDisabled();
        expect(within(m).getByRole('button', { name: /Standard wiederherstellen/ })).toBeDisabled();

        const standard = within(m).getByLabelText('Standard');
        expect(standard).toHaveTextContent('Standard (mistral-medium-latest)');
        await user.click(standard);
        const liste = await within(m).findByRole('listbox');
        // Nur Modelle dieses Anbieters, mit Hinweis auf Bilder.
        expect(within(liste).getAllByRole('option')).toHaveLength(4);
        expect(within(liste).getByRole('option', { name: /Mistral Small/ })).toHaveTextContent('keine Bilder');
        await user.type(within(m).getByRole('combobox'), 'large');
        await user.click(within(liste).getByRole('option', { name: /Mistral Large/ }));
        expect(standard).toHaveTextContent('Mistral Large (mistral-large-latest)');

        await user.click(within(m).getByRole('button', { name: /Modelle speichern/ }));
        expect(await screen.findByText(/Modelle für Mistral gespeichert/)).toBeInTheDocument();
        expect(letzterBody(mock, '/api/settings/ki/anbieter/MISTRAL/modelle', 'PUT'))
            .toEqual({ SCHNELL: '', STANDARD: 'mistral-large-latest', GRUENDLICH: '' });
        expect(m).toHaveTextContent('Eigene Modelle eingetragen');
        // Die Liste wird nur einmal je Seite geholt.
        expect(aufrufe(mock, '/api/settings/ki/modelle')).toHaveLength(1);

        await user.click(within(m).getByRole('button', { name: /Standard wiederherstellen/ }));
        expect(await screen.findByText('Standard-Modelle für Mistral wiederhergestellt.')).toBeInTheDocument();
        expect(letzterBody(mock, '/api/settings/ki/anbieter/MISTRAL/modelle', 'PUT'))
            .toEqual({ SCHNELL: '', STANDARD: '', GRUENDLICH: '' });
        expect(within(m).getByLabelText('Standard')).toHaveTextContent('Standard (mistral-medium-latest)');
    });

    it('nimmt einen frei eingetragenen Namen, prüft ihn aber vorher', async () => {
        stubbeServer();
        const user = userEvent.setup();
        zeige();

        const m = await screen.findByTestId('ki-anbieter-MISTRAL');
        await user.click(within(m).getByRole('button', { name: 'Erweitert: Standard-Modelle' }));
        const schnell = within(m).getByLabelText('Schnell');
        await user.click(schnell);
        expect(await within(m).findByText('Modell nicht in der Liste? Namen ins Suchfeld tippen und hier übernehmen.')).toBeInTheDocument();

        await user.type(within(m).getByRole('combobox'), 'mistral klein');
        await user.click(within(m).getByRole('button', { name: '„mistral klein“ als Modellnamen übernehmen' }));
        expect(within(m).getByRole('alert')).toHaveTextContent('Der Modellname „mistral klein“ ist ungültig.');

        await user.clear(within(m).getByRole('combobox'));
        await user.type(within(m).getByRole('combobox'), 'mistral-eigen-1{Enter}');
        expect(within(m).queryByRole('listbox')).not.toBeInTheDocument();
        expect(schnell).toHaveTextContent('mistral-eigen-1');
        expect(schnell).toHaveFocus();
    });

    it('merkt sich den Filter „Nur Modelle, die Bilder lesen“ seitenweit und über das Schließen hinaus', async () => {
        stubbeServer();
        const user = userEvent.setup();
        zeige();

        const m = await screen.findByTestId('ki-anbieter-MISTRAL');
        await user.click(within(m).getByRole('button', { name: 'Erweitert: Standard-Modelle' }));
        await user.click(within(m).getByLabelText('Schnell'));
        const filter = await within(m).findByRole('button', { name: 'Nur Modelle, die Bilder lesen' });
        expect(filter).toHaveAttribute('aria-pressed', 'false');
        await within(m).findByText('4 von 4 Modellen');
        await user.click(filter);
        expect(filter).toHaveAttribute('aria-pressed', 'true');
        expect(within(m).getByText('2 von 4 Modellen')).toBeInTheDocument();
        expect(within(m).queryByRole('option', { name: /Mistral Small/ })).not.toBeInTheDocument();
        await user.keyboard('{Escape}');

        // Eine andere Modellsuche zeigt denselben Filter.
        await user.click(within(m).getByLabelText('Gründlich'));
        expect(await within(m).findByRole('button', { name: 'Nur Modelle, die Bilder lesen' })).toHaveAttribute('aria-pressed', 'true');
        expect(JSON.parse(localStorage.getItem('erp.gemerkt.ki-modellsuche-filter')!)).toEqual({ nurBilder: true });
    });

    it('zeigt Ladefehler und Hinweise der Modellliste und lädt auf Knopfdruck neu', async () => {
        let versuche = 0;
        const mock = stubbeServer(kiEinstellungen(), () => {
            versuche += 1;
            return versuche === 1
                ? antwort({ message: 'Mistral hat nicht geantwortet.' }, 502)
                : antwort(kiModellListe({ hinweise: ['Google Gemini: Für diesen Anbieter ist noch kein Schlüssel hinterlegt – seine Modelle erscheinen erst danach.'] }));
        });
        const user = userEvent.setup();
        zeige();

        const m = await screen.findByTestId('ki-anbieter-MISTRAL');
        await user.click(within(m).getByRole('button', { name: 'Erweitert: Standard-Modelle' }));
        await user.click(within(m).getByLabelText('Schnell'));
        const fehler = await within(m).findByRole('alert');
        expect(fehler).toHaveTextContent('Mistral hat nicht geantwortet.');
        expect(within(m).getByText('Keine Liste vom Anbieter. Trag den Namen unten selbst ein.')).toBeInTheDocument();

        await user.click(within(fehler).getByRole('button', { name: /Neu laden/ }));
        expect(await within(m).findByText(/seine Modelle erscheinen erst danach/)).toBeInTheDocument();
        expect(within(m).getAllByRole('option')).toHaveLength(4);
        expect(aufrufe(mock, '/api/settings/ki/modelle')).toHaveLength(2);
    });
});
