import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../ui/toast';
import { ConfirmProvider } from '../../ui/confirm-dialog';
import { BereichProbe } from '../testHilfen';
import { KiSettingsSection } from './KiSettingsSection';
import { antwort, aufrufe, stubbeFetch } from '../../../features/telefon/telefonTestdaten';
import { admin, antwortFunktion, bwaFunktion, funktion, gemini, kiEinstellungen, kiModellListe, mistral, textFunktion } from '../../../features/ki/kiTestdaten';
import { TEST_SCHLUESSEL, funktionsZeile, letzterBody, oeffne, stubbeServer, stubbeWechsel, zeige } from './ki/kiSectionTestHilfen';

afterEach(() => vi.unstubAllGlobals());

describe('KiSettingsSection – Statuskasten', () => {
    it('sagt ohne Schlüssel ruhig „KI-Funktionen sind aus“ und was wegfällt', async () => {
        stubbeServer();
        zeige();

        const titel = await screen.findByRole('heading', { name: 'KI-Funktionen sind aus' });
        const kasten = titel.closest('section')!;
        expect(kasten).toHaveClass('bg-slate-50');
        expect(within(kasten).getByText(/Das Programm funktioniert trotzdem vollständig/)).toBeInTheDocument();
        await userEvent.click(within(kasten).getByRole('button', { name: 'Was ohne Schlüssel wegfällt' }));
        expect(within(kasten).getByText('KI-Hilfe in der Menüleiste')).toBeInTheDocument();
        expect(within(kasten).getByText('Spracheingabe in der Handy-App')).toBeInTheDocument();
        expect(within(kasten).getByText(/von Hand eingetragen/)).toHaveTextContent('E-Rechnungen (ZUGFeRD, XRechnung) liest das Programm weiter selbst.');
        // Der Spam-Filter läuft über ein eigenes Sprachmodell – er fällt also nicht weg.
        expect(within(kasten).queryByText(/Spaß-Anfragen/)).not.toBeInTheDocument();
        expect(screen.getByText('Freiwillig.')).toBeInTheDocument();
    });

    it('zeigt grün „KI-Funktionen sind an“, wenn alles läuft – mit der Zahl je Anbieter', async () => {
        stubbeServer(kiEinstellungen({ anbieter: 'MISTRAL', anbieterListe: [mistral({ schluesselGesetzt: true }), gemini({ schluesselGesetzt: true })] }));
        zeige();

        const titel = await screen.findByRole('heading', { name: 'KI-Funktionen sind an' });
        const kasten = titel.closest('section')!;
        expect(kasten).toHaveClass('bg-emerald-50');
        expect(kasten).toHaveTextContent('Alle KI-Funktionen laufen: 1 über Mistral, 1 über Google Gemini.');
    });

    it('zeigt „teilweise an“, wenn einzelne Funktionen aus sind', async () => {
        stubbeServer(kiEinstellungen({ anbieter: 'MISTRAL', ersatzErlaubt: false, anbieterListe: [mistral({ schluesselGesetzt: true }), gemini({ schluesselGesetzt: true })] }));
        zeige();

        const titel = await screen.findByRole('heading', { name: 'KI-Funktionen sind teilweise an' });
        expect(titel.closest('section')).toHaveClass('bg-amber-50');
        expect(titel.closest('section')).toHaveTextContent('Eine eingeschaltete KI-Funktion läuft gerade nicht. Welche und warum, steht unter „Funktionen“.');
    });

    describe('mit nicht eingeschalteten Funktionen', () => {
        const mitMistral = { anbieter: 'MISTRAL', anbieterListe: [mistral({ schluesselGesetzt: true }), gemini({ schluesselGesetzt: true })] };
        const ueberMistral = { anbieter: 'MISTRAL', anbieterName: 'Mistral' };
        const ersatz = funktion({ funktion: 'SPRACHEINGABE', status: 'ERSATZ' });
        const gestoert = funktion({ funktion: 'SPRACHEINGABE', status: 'AUS' });
        const zeigeKasten = async (titel: string, funktionen: ReturnType<typeof funktion>[]) => {
            stubbeServer(kiEinstellungen({ ...mitMistral, funktionen }));
            zeige();
            return (await screen.findByRole('heading', { name: titel })).closest('section')!;
        };

        it('bleibt grün und nennt ihre Zahl', async () => {
            const kasten = await zeigeKasten('KI-Funktionen sind an', [funktion(ueberMistral), textFunktion({ zugestimmt: true, ...ueberMistral }), antwortFunktion(), bwaFunktion()]);
            expect(kasten).toHaveClass('bg-emerald-50');
            expect(kasten).toHaveTextContent('Alle eingeschalteten Funktionen laufen über Mistral. 2 sind nicht eingeschaltet. Mehr unter „Funktionen“.');
        });

        it('nennt daneben die Zahl je Anbieter, auch in der Einzahl', async () => {
            const kasten = await zeigeKasten('KI-Funktionen sind an', [funktion(ueberMistral), ersatz, bwaFunktion()]);
            expect(kasten).toHaveTextContent('Alle eingeschalteten Funktionen laufen: 1 über Mistral, 1 über Google Gemini. Eine ist nicht eingeschaltet. Mehr unter „Funktionen“.');
        });

        it('zählt eine Funktion mit eigener Wahl beim Anbieter, an den ihre Daten gehen', async () => {
            const eigene = funktion({ funktion: 'SPRACHEINGABE', eigeneWahl: { anbieter: 'GEMINI', modell: null } });
            const kasten = await zeigeKasten('KI-Funktionen sind an', [funktion(ueberMistral), eigene]);
            expect(kasten).toHaveTextContent('Alle KI-Funktionen laufen: 1 über Mistral, 1 über Google Gemini.');
        });

        it('zählt im gelben Kasten nur, was wirklich nicht läuft', async () => {
            const kasten = await zeigeKasten('KI-Funktionen sind teilweise an',
                [funktion(), gestoert, textFunktion({ zugestimmt: true, status: 'AUS' }), antwortFunktion(), bwaFunktion()]);
            expect(kasten).toHaveClass('bg-amber-50');
            expect(kasten).toHaveTextContent('2 eingeschaltete KI-Funktionen laufen gerade nicht.');
        });
    });

    it('sagt „aus“ mit Grund, wenn nur der nicht gewählte Anbieter einen Schlüssel hat und Ersatz aus ist', async () => {
        stubbeServer(kiEinstellungen({ anbieter: 'MISTRAL', ersatzErlaubt: false, anbieterListe: [mistral(), gemini({ schluesselGesetzt: true })] }));
        zeige();

        const titel = await screen.findByRole('heading', { name: 'KI-Funktionen sind aus' });
        expect(titel.closest('section')).toHaveTextContent('Für Mistral ist kein Schlüssel hinterlegt, und kein Ersatz springt ein.');
        expect(screen.queryByText('Was ohne Schlüssel wegfällt')).not.toBeInTheDocument();
    });

    it('erklärt per Info-Knopf anbieterneutral, was im Hintergrund passiert', async () => {
        stubbeServer();
        const user = userEvent.setup();
        zeige();

        await user.click(await screen.findByRole('button', { name: 'Mehr zu: KI-Funktionen' }));
        const info = screen.getByRole('dialog', { name: 'KI-Funktionen' });
        expect(info).toHaveTextContent('an den gewählten KI-Anbieter');
        expect(info).toHaveTextContent('Ohne Schlüssel verlässt nichts davon den Betrieb.');
        expect(info).toHaveTextContent('Der Kasten wird nur gelb, wenn eine eingeschaltete Funktion nicht läuft.');
    });
});

describe('KiSettingsSection – Anbieter und Modell je Funktion', () => {
    it('legt für eine Funktion Anbieter und Modell fest und zeigt die eigene Wahl', async () => {
        const mock = stubbeServer(kiEinstellungen({ anbieterListe: [mistral({ schluesselGesetzt: true }), gemini({ schluesselGesetzt: true })] }));
        const user = userEvent.setup();
        zeige('funktionen');

        await screen.findByRole('list', { name: 'KI-Funktionen' });
        const zeile = funktionsZeile('Rechnungen, Lieferscheine und Belege auslesen');
        expect(zeile).toHaveTextContent('Folgt dem Standard-Anbieter');
        await user.click(within(zeile).getByRole('button', { name: 'Bearbeiten: Rechnungen, Lieferscheine und Belege auslesen' }));

        const segmente = within(zeile).getByRole('radiogroup', { name: 'Anbieter für „Rechnungen, Lieferscheine und Belege auslesen“' });
        expect(within(segmente).getByRole('radio', { name: /Standard \(Google Gemini\)/ })).toHaveAttribute('aria-checked', 'true');
        expect(within(zeile).getByRole('button', { name: /Speichern/ })).toBeDisabled();

        await user.click(within(segmente).getByRole('radio', { name: /^Mistral/ }));
        const modell = within(zeile).getByLabelText('Modell von Mistral');
        expect(modell).toHaveTextContent('Standard-Modell von Mistral');
        await user.click(modell);
        await user.click(await within(zeile).findByRole('option', { name: /Mistral Large/ }));
        await user.click(within(zeile).getByRole('button', { name: /Speichern/ }));

        expect(await screen.findByText('„Rechnungen, Lieferscheine und Belege auslesen“ läuft jetzt über Mistral · mistral-large-latest.')).toBeInTheDocument();
        expect(letzterBody(mock, '/api/settings/ki/funktionen/DOKUMENT_ANALYSE', 'PUT')).toEqual({ anbieter: 'MISTRAL', modell: 'mistral-large-latest' });
        const neu = funktionsZeile('Rechnungen, Lieferscheine und Belege auslesen');
        expect(neu).toHaveTextContent('Eigene Wahl: Mistral · mistral-large-latest');
        expect(neu).toHaveTextContent('Läuft');
        expect(within(neu).queryByRole('radiogroup')).not.toBeInTheDocument();
        expect(within(neu).getByRole('button', { name: /^Bearbeiten:/ })).toHaveFocus();

        // Zurück auf Standard.
        await user.click(within(neu).getByRole('button', { name: /^Bearbeiten:/ }));
        await user.click(within(neu).getByRole('button', { name: /Auf Standard zurücksetzen/ }));
        await waitFor(() => expect(funktionsZeile('Rechnungen, Lieferscheine und Belege auslesen')).toHaveTextContent('Folgt dem Standard-Anbieter'));
        expect(letzterBody(mock, '/api/settings/ki/funktionen/DOKUMENT_ANALYSE', 'PUT')).toEqual({ anbieter: null, modell: null });
    });

    it('sagt nach dem Wechsel, dass eine eingeschaltete Funktion aus ist und neu eingeschaltet werden muss', async () => {
        const beide = { anbieterListe: [mistral({ schluesselGesetzt: true }), gemini({ schluesselGesetzt: true })] };
        stubbeWechsel(
            kiEinstellungen({ ...beide, funktionen: [funktion(), textFunktion({ zugestimmt: true })] }),
            kiEinstellungen({ ...beide, funktionen: [funktion(), textFunktion({ eigeneWahl: { anbieter: 'MISTRAL', modell: null } })] }),
        );
        const user = userEvent.setup();
        zeige('funktionen');

        await screen.findByRole('list', { name: 'KI-Funktionen' });
        const zeile = funktionsZeile('E-Mail-Texte verbessern');
        await user.click(within(zeile).getByRole('button', { name: /^Bearbeiten:/ }));
        await user.click(within(zeile).getByRole('radio', { name: /^Mistral/ }));
        await user.click(within(zeile).getByRole('button', { name: /Speichern/ }));

        expect(await screen.findByRole('alert')).toHaveTextContent('„E-Mail-Texte verbessern“ ist jetzt aus. Schalte die Funktion für Mistral neu ein.');
        expect(screen.queryByText(/läuft jetzt über/)).not.toBeInTheDocument();
    });

    it('warnt bei der Spracheingabe, wenn das Modell laut Anbieter keinen Ton versteht', async () => {
        const mistralMitTon = mistral({ schluesselGesetzt: true, faehigkeiten: ['TEXT', 'BILD', 'PDF', 'AUDIO', 'WERKZEUGE'] });
        const voxtral = { anbieter: 'MISTRAL' as const, anbieterName: 'Mistral', modell: 'voxtral-test-latest', name: 'Voxtral Test', bilder: false, ton: true };
        const liste = kiModellListe();
        stubbeServer(kiEinstellungen({ anbieterListe: [mistralMitTon, gemini({ schluesselGesetzt: true })] }),
            () => antwort({ ...liste, modelle: [...liste.modelle, voxtral] }));
        const user = userEvent.setup();
        zeige('funktionen');

        await screen.findByRole('list', { name: 'KI-Funktionen' });
        const zeile = funktionsZeile('Spracheingabe in der Handy-App');
        await user.click(within(zeile).getByRole('button', { name: /^Bearbeiten:/ }));
        await user.click(within(zeile).getByRole('radio', { name: /^Mistral/ }));
        await user.click(within(zeile).getByLabelText('Modell von Mistral'));

        // Ton nur in der Unterzeile, wenn der Anbieter es sagt.
        expect(await within(zeile).findByRole('option', { name: /Voxtral Test/ })).toHaveTextContent('versteht Ton');
        expect(within(zeile).getByRole('option', { name: /Mistral Large/ })).toHaveTextContent('kein Ton');
        expect(within(zeile).getByRole('option', { name: /Mistral Test Text/ })).not.toHaveTextContent('Ton');

        await user.click(within(zeile).getByRole('option', { name: /Mistral Large/ }));
        expect(zeile).toHaveTextContent('Dieses Modell kann laut Mistral keinen Ton verstehen, diese Funktion braucht das.');
        expect(zeile).not.toHaveTextContent('keine Bilder lesen');

        await user.click(within(zeile).getByLabelText('Modell von Mistral'));
        await user.click(await within(zeile).findByRole('option', { name: /Voxtral Test/ }));
        expect(zeile).not.toHaveTextContent('keinen Ton verstehen');
        // Bilder braucht die Spracheingabe nicht: kein Bild-Hinweis, obwohl Voxtral keine liest.
        expect(zeile).not.toHaveTextContent('keine Bilder lesen');
    });

    it('sperrt Anbieter, die die Funktion nicht können, und sagt warum', async () => {
        stubbeServer();
        const user = userEvent.setup();
        zeige('funktionen');

        await screen.findByRole('list', { name: 'KI-Funktionen' });
        const zeile = funktionsZeile('Spracheingabe in der Handy-App');
        await user.click(within(zeile).getByRole('button', { name: /^Bearbeiten:/ }));

        const mistralSegment = within(zeile).getByRole('radio', { name: /^Mistral/ });
        expect(mistralSegment).toHaveAttribute('aria-disabled', 'true');
        expect(mistralSegment).toHaveAttribute('title', 'Mistral kann das in diesem Programm noch nicht (Sprache).');
        expect(zeile).toHaveTextContent('Mistral kann das in diesem Programm noch nicht (Sprache).');
        await user.click(mistralSegment);
        expect(mistralSegment).toHaveAttribute('aria-checked', 'false');
        // Ohne Schlüssel bleibt Gemini wählbar, sagt es aber.
        expect(within(zeile).getByRole('radio', { name: /Google Gemini.*noch kein Schlüssel/ })).not.toHaveAttribute('aria-disabled');

        await user.click(within(zeile).getByRole('button', { name: 'Mehr zu: Anbieter je Funktion' }));
        const info = screen.getByRole('dialog', { name: 'Anbieter je Funktion' });
        expect(info).toHaveTextContent('„Standard“ heißt: die Funktion folgt dem gewählten KI-Anbieter.');
        await user.keyboard('{Escape}');

        await user.click(within(zeile).getByRole('button', { name: 'Abbrechen' }));
        expect(within(zeile).queryByRole('radiogroup')).not.toBeInTheDocument();
    });

    it('zeigt die Server-Meldung und lässt den Bereich offen, wenn die Wahl abgelehnt wird', async () => {
        stubbeFetch(
            (url) => (url.pathname === '/api/auth/me' ? antwort(admin()) : undefined),
            (url) => (url.pathname === '/api/settings/anfrage-funnel-spamfilter' ? antwort({ aktiv: true }) : undefined),
            (url) => (url.pathname === '/api/settings/ki' ? antwort(kiEinstellungen()) : undefined),
            (url) => (url.pathname.startsWith('/api/settings/ki/funktionen/')
                ? antwort({ message: 'Der Modellname „x y“ ist ungültig.' }, 400) : undefined),
        );
        const user = userEvent.setup();
        zeige('funktionen');

        await screen.findByRole('list', { name: 'KI-Funktionen' });
        const zeile = funktionsZeile('Rechnungen, Lieferscheine und Belege auslesen');
        await user.click(within(zeile).getByRole('button', { name: /^Bearbeiten:/ }));
        await user.click(within(zeile).getByRole('radio', { name: /^Mistral/ }));
        await user.click(within(zeile).getByRole('button', { name: /Speichern/ }));
        expect(await screen.findByText('Der Modellname „x y“ ist ungültig.')).toBeInTheDocument();
        expect(within(zeile).getByRole('radiogroup')).toBeInTheDocument();
    });
});

describe('KiSettingsSection – Funktionsliste', () => {
    it('zeigt Läuft, Ersatz und Aus mit Wort, Anbieter · Modell und Hinweis', async () => {
        stubbeServer(kiEinstellungen({
            funktionen: [
                funktion({ funktion: 'DOKUMENT_ANALYSE', anbieter: 'MISTRAL', anbieterName: 'Mistral', modell: 'mistral-medium-latest' }),
                funktion({
                    funktion: 'SPRACHEINGABE', name: 'Spracheingabe in der Handy-App', braucht: ['AUDIO'], status: 'ERSATZ',
                    hinweis: 'Mistral kann das in diesem Programm noch nicht (Sprache). Es springt Google Gemini ein.',
                }),
                funktion({
                    funktion: 'PROGRAMM_HILFE', name: 'KI-Hilfe in der Menüleiste', braucht: ['WERKZEUGE'], status: 'AUS',
                    anbieter: null, anbieterName: null, modell: null,
                    hinweis: 'Kein eingerichteter Anbieter kann das. Hinterlegen Sie einen Schlüssel für Google Gemini.',
                }),
            ],
        }));
        zeige('funktionen');

        const dokumente = await waitFor(() => funktionsZeile('Rechnungen, Lieferscheine und Belege auslesen'));
        expect(dokumente).toHaveTextContent('Läuft');
        expect(dokumente).toHaveTextContent('Mistral');
        expect(dokumente).toHaveTextContent('Modell mistral-medium-latest');
        expect(dokumente).toHaveTextContent('Braucht: PDF-Dokumente, Bilder');

        const sprache = funktionsZeile('Spracheingabe in der Handy-App');
        expect(sprache).toHaveTextContent('Ersatz');
        expect(sprache).toHaveTextContent('Braucht: Sprache');
        expect(sprache).toHaveTextContent('Es springt Google Gemini ein.');

        const hilfe = funktionsZeile('KI-Hilfe in der Menüleiste');
        expect(hilfe).toHaveTextContent('Aus');
        expect(hilfe).toHaveTextContent('Kein Anbieter');
        expect(hilfe).toHaveTextContent('Braucht: Nachschlagen im Programm');
        expect(hilfe).toHaveTextContent('Hinterlegen Sie einen Schlüssel für Google Gemini.');

        expect(screen.getByTestId('ki-funktionen-zusammenfassung')).toHaveTextContent('Läuft1 FunktionErsatz1 FunktionAus1 Funktion');
    });

    it('zeigt einen leeren Zustand, wenn der Server keine Funktionen meldet', async () => {
        stubbeServer(kiEinstellungen({ funktionen: [], anbieterListe: [] }));
        zeige('funktionen');

        expect(await screen.findByText('Der Server hat keine KI-Funktionen gemeldet.')).toBeInTheDocument();
        await oeffne('Anbieter');
        expect(screen.getByText('Der Server hat keine KI-Anbieter gemeldet.')).toBeInTheDocument();
    });
});

describe('KiSettingsSection – Laden', () => {
    it('zeigt einen Fehlerkasten mit der Server-Meldung und lädt auf Knopfdruck neu', async () => {
        let versuche = 0;
        stubbeFetch(
            (url) => (url.pathname === '/api/auth/me' ? antwort(admin()) : undefined),
            (url) => (url.pathname === '/api/settings/anfrage-funnel-spamfilter' ? antwort({ aktiv: true }) : undefined),
            (url) => {
                if (url.pathname !== '/api/settings/ki') return undefined;
                versuche += 1;
                return versuche === 1 ? antwort({ message: 'Nur Administratoren dürfen das.' }, 403) : antwort(kiEinstellungen());
            },
        );
        const user = userEvent.setup();
        zeige();

        const kasten = () => screen.getByRole('button', { name: 'Neu laden' }).closest<HTMLElement>('[role="alert"]')!;
        await screen.findByRole('button', { name: 'Neu laden' });
        expect(kasten()).toHaveTextContent('Nur Administratoren dürfen das.');
        // Der Spam-Filter hängt nicht an den KI-Anbietern und bleibt bedienbar.
        await oeffne('Webseiten-Anfragen');
        expect(screen.getByRole('checkbox', { name: /Spaß-Anfragen automatisch prüfen/ })).toBeEnabled();
        await oeffne('Anbieter');

        await user.click(within(kasten()).getByRole('button', { name: 'Neu laden' }));
        expect(await screen.findByRole('radiogroup', { name: 'KI-Anbieter wählen' })).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Neu laden' })).not.toBeInTheDocument();
    });

    it('funktioniert auch ohne Anmelde-Rahmen', async () => {
        const mock = stubbeServer();
        const user = userEvent.setup();
        render(<ToastProvider><ConfirmProvider><BereichProbe Bereich={KiSettingsSection} /></ConfirmProvider></ToastProvider>);

        const m = await screen.findByTestId('ki-anbieter-MISTRAL');
        await user.type(within(m).getByLabelText(/Schlüssel für Mistral/, { selector: 'input' }), TEST_SCHLUESSEL);
        await user.click(within(m).getByRole('button', { name: /Schlüssel speichern/ }));
        expect(await screen.findByText('Schlüssel für Mistral gespeichert.')).toBeInTheDocument();
        expect(aufrufe(mock, '/api/auth/me')).toHaveLength(0);
    });
});

describe('KiSettingsSection – Spam-Filter', () => {
    it('erklärt beim Spam-Filter, dass er ohne Gemini-Schlüssel läuft und keine Anfrage abweist', async () => {
        stubbeServer();
        zeige('webseite');

        await userEvent.click(await screen.findByRole('button', { name: 'Mehr zu: Anfragen von der Webseite' }));
        const beschreibung = screen.getByRole('dialog', { name: 'Anfragen von der Webseite' });
        expect(beschreibung).toHaveTextContent('prüft ein Sprachmodell jede neue Anfrage');
        expect(beschreibung).toHaveTextContent('Dafür braucht es keinen KI-Schlüssel');
        expect(beschreibung).toHaveTextContent('Die Anfrage wird trotzdem immer gespeichert');
        expect(beschreibung).toHaveTextContent('löschst du von Hand unter „Anfragen“');
        expect(screen.queryByText(/nicht gesendet werden konnte|blockiert/)).not.toBeInTheDocument();
    });

    it('speichert den Schalter sofort und springt bei einem Fehler zurück', async () => {
        let abgelehnt = false;
        stubbeFetch(
            (url) => (url.pathname === '/api/auth/me' ? antwort(admin()) : undefined),
            (url) => (url.pathname === '/api/settings/ki' ? antwort(kiEinstellungen()) : undefined),
            (url, init) => {
                if (url.pathname !== '/api/settings/anfrage-funnel-spamfilter') return undefined;
                return init?.method === 'PUT' && abgelehnt ? antwort({ message: 'Gerade nicht möglich.' }, 500) : antwort({ aktiv: true });
            },
        );
        zeige('webseite');
        const haken = await screen.findByRole('checkbox', { name: /Spaß-Anfragen automatisch prüfen/ });
        await userEvent.click(haken);
        expect(await screen.findByText('KI-Filter für Webseiten-Anfragen deaktiviert.')).toBeInTheDocument();
        expect(screen.getByRole('link', { name: /^Webseiten-Anfragen/ })).toHaveTextContent('werden nicht geprüft');
        abgelehnt = true;
        await userEvent.click(haken);
        expect(await screen.findByText('Gerade nicht möglich.')).toBeInTheDocument();
        await waitFor(() => expect(haken).not.toBeChecked());
    });
});
