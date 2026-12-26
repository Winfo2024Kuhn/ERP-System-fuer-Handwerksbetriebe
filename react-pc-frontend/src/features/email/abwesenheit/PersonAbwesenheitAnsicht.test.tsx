import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { abwesenheit, antwort, aufrufe, gesendeterBody, person, stubbeAbwesenheit, VORSCHLAG, zeigeMitUmgebung, type AbwesenheitStub } from './abwesenheitTestdaten';
import { PersonAbwesenheitAnsicht } from './PersonAbwesenheitAnsicht';

const MEINE = '/api/email/abwesenheit/meine';
const user = userEvent.setup();

async function zeige(stub: AbwesenheitStub = {}, props: Partial<Parameters<typeof PersonAbwesenheitAnsicht>[0]> = {}) {
    const mock = stubbeAbwesenheit(stub);
    zeigeMitUmgebung(<PersonAbwesenheitAnsicht ziel="meine" {...props} />);
    return mock;
}

async function waehleDatum(feld: 'Von' | 'Bis', datum: string) {
    await user.click(screen.getByRole('button', { name: feld }));
    const kalender = await screen.findByRole('dialog', { name: `${feld} auswählen` });
    await user.type(within(kalender).getByLabelText('Datum eingeben'), `${datum}{Enter}`);
}

const speichern = () => screen.getByRole('button', { name: 'Speichern' });

describe('PersonAbwesenheitAnsicht', () => {
    afterEach(() => vi.unstubAllGlobals());

    it('leer: ein Knopf, danach nur Von und Bis, dann Speichern', async () => {
        const mock = await zeige();
        expect(await screen.findByText('Keine Abwesenheit eingestellt')).toBeInTheDocument();
        await user.click(screen.getByRole('button', { name: 'Neue Abwesenheit' }));

        expect(screen.getByRole('heading', { name: 'Wann bist du weg?' })).toBeInTheDocument();
        expect(screen.getByRole('heading', { name: 'Was sollen die Leute lesen?' })).toBeInTheDocument();
        expect(speichern()).toBeDisabled();
        expect(speichern()).toHaveAttribute('title', 'Bitte gib an, von wann bis wann du abwesend bist.');

        await waehleDatum('Von', '23.12.2099');
        await waehleDatum('Bis', '10.01.2100');
        expect(screen.getByText('19 Tage, ab 11.01.2100 bist du wieder da')).toBeInTheDocument();
        await user.click(speichern());

        expect(await screen.findByText('Antwortet automatisch vom 23.12.2099 bis 10.01.2100')).toBeInTheDocument();
        expect(screen.getByText('Abwesenheit gespeichert.')).toBeInTheDocument();
        expect(gesendeterBody(mock, MEINE, 'POST')).toEqual({
            id: null, von: '2099-12-23', bis: '2100-01-10', aktiv: true, ...VORSCHLAG, signaturAnhaengen: true,
        });
    });

    it('Vorschau zeigt echte Daten, das Feld lesbare Chips, nirgends steht Code', async () => {
        await zeige({}, { vorbelegung: { von: '2099-12-23', bis: '2100-01-10' } });
        const feld = await screen.findByRole('textbox', { name: 'Nachricht' });
        expect(feld.querySelector('[data-platzhalter="start"]')).toHaveTextContent('Beginn');
        expect(feld.querySelector('[data-platzhalter="start"]')).toHaveAttribute('contenteditable', 'false');
        const vorschau = screen.getByRole('region', { name: 'Vorschau' });
        expect(vorschau).toHaveTextContent('Ich bin vom 23.12.2099 bis 10.01.2100 nicht erreichbar.');
        expect(vorschau).toHaveTextContent('max@example.com');
        expect(vorschau).toHaveTextContent('Automatische Antwort: Frage zum Termin');
        expect(document.body.textContent).not.toContain('{{');
    });

    it('Vorschlag aus dem Urlaub: vorbefüllt mit Hinweis, sofort speicherbar, noch nichts gespeichert', async () => {
        const mock = await zeige({}, { vorbelegung: { von: '2099-12-23', bis: '2100-01-10' } });
        expect(await screen.findByText('Aus deinem genehmigten Urlaub übernommen')).toBeInTheDocument();
        expect(speichern()).toBeEnabled();
        expect(aufrufe(mock, MEINE, 'POST')).toHaveLength(0);
    });

    it('Vorschlag aus dem Urlaub: gibt es für die Tage schon eine, öffnet sich diese', async () => {
        await zeige({ person: person({ eintraege: [abwesenheit({ id: 5, von: '2100-01-05', bis: '2100-01-20' })] }) }, { vorbelegung: { von: '2099-12-23', bis: '2100-01-10' } });
        expect(await screen.findByText('Für diese Tage gibt es schon eine Abwesenheit. Hier kannst du sie ändern.')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Von' })).toHaveTextContent('05.01.2100');
    });

    it('Schalter an der Karte speichert sofort, „Rückgängig“ schaltet zurück', async () => {
        const mock = await zeige({ person: person({ eintraege: [abwesenheit({ status: 'AKTIV' })] }) });
        const schalter = await screen.findByRole('switch', { name: 'Automatisch antworten' });
        await user.click(schalter);
        expect(await screen.findByText('Automatische Antwort ausgeschaltet.')).toBeInTheDocument();
        expect(gesendeterBody(mock, MEINE, 'POST')).toMatchObject({ id: 21, aktiv: false });
        expect(screen.getByText('Ausgeschaltet: 23.12.2099 bis 10.01.2100')).toBeInTheDocument();
        await user.click(screen.getByRole('button', { name: 'Rückgängig' }));
        await waitFor(() => expect(gesendeterBody(mock, MEINE, 'POST')).toMatchObject({ id: 21, aktiv: true }));
        await waitFor(() => expect(schalter).toBeChecked());
    });

    it('Schalter springt bei einem Fehler zurück', async () => {
        await zeige({ person: person({ eintraege: [abwesenheit()] }), extra: (_p, m) => (m === 'POST' ? antwort({ message: 'Das ging schief.' }, 400) : undefined) });
        const schalter = await screen.findByRole('switch', { name: 'Automatisch antworten' });
        await user.click(schalter);
        expect(await screen.findByText('Das ging schief.')).toBeInTheDocument();
        await waitFor(() => expect(schalter).toBeChecked());
    });

    it('Fehler beim Speichern: Meldung im Formular, Eingaben bleiben', async () => {
        await zeige({ extra: (_p, m) => (m === 'POST' ? antwort({ message: 'In diesem Zeitraum gibt es schon eine Abwesenheit.' }, 400) : undefined) }, { vorbelegung: { von: '2099-12-23', bis: '2100-01-10' } });
        await screen.findByRole('textbox', { name: 'Nachricht' });
        await user.click(speichern());
        await waitFor(() => expect(screen.getAllByText('In diesem Zeitraum gibt es schon eine Abwesenheit.')).toHaveLength(2));
        expect(screen.getByRole('button', { name: 'Von' })).toHaveTextContent('23.12.2099');
        expect(speichern()).toBeEnabled();
    });

    it('Bearbeiten: Mehr Einstellungen zeigen zugeklappt den Stand; Betreff und Signatur lassen sich ändern', async () => {
        const mock = await zeige({ person: person({ eintraege: [abwesenheit()] }) });
        await user.click(await screen.findByRole('button', { name: 'Bearbeiten' }));
        const mehr = screen.getByRole('button', { name: /Mehr Einstellungen/ });
        expect(mehr).toHaveTextContent('Betreff „Automatische Antwort: [Betreff der Mail]“, mit Signatur');
        await user.click(mehr);
        const betreff = screen.getByRole('textbox', { name: 'Betreff' });
        await user.clear(betreff);
        await user.type(betreff, 'Weg bis ');
        await user.click(screen.getByRole('button', { name: 'Ende in den Betreff einfügen' }));
        await user.click(screen.getByRole('switch', { name: 'Meine Signatur anhängen' }));
        await user.click(speichern());
        await waitFor(() => expect(gesendeterBody(mock, MEINE, 'POST')).toMatchObject({ id: 21, betreff: 'Weg bis {{ende}}', signaturAnhaengen: false }));
    });

    it('fügt ein Datum als Chip in die Nachricht ein', async () => {
        const mock = await zeige({ person: person({ eintraege: [abwesenheit({ nachricht: '<p>Bin weg</p>' })] }) });
        await user.click(await screen.findByRole('button', { name: 'Bearbeiten' }));
        await user.click(screen.getByRole('button', { name: /Mehr Einstellungen/ }));
        await user.click(screen.getByRole('button', { name: 'Ende in die Nachricht einfügen' }));
        expect(screen.getByRole('textbox', { name: 'Nachricht' }).querySelector('[data-platzhalter="ende"]')).toHaveTextContent('Ende');
        await user.click(speichern());
        await waitFor(() => expect(String(gesendeterBody(mock, MEINE, 'POST').nachricht)).toContain('Bin weg{{ende}}'));
    });

    it('Löschen blendet sofort aus und bietet Rückgängig', async () => {
        const mock = await zeige({ person: person({ eintraege: [abwesenheit()] }) });
        await user.click(await screen.findByRole('button', { name: 'Löschen' }));
        expect(await screen.findByText('Keine Abwesenheit eingestellt')).toBeInTheDocument();
        await user.click(screen.getByRole('button', { name: 'Rückgängig' }));
        expect(await screen.findByRole('switch', { name: 'Automatisch antworten' })).toBeInTheDocument();
        expect(aufrufe(mock, `${MEINE}/21`, 'DELETE')).toHaveLength(0);
    });

    it('frühere Abwesenheiten laden erst beim Aufklappen, ihr Text füllt ein neues Formular', async () => {
        const mock = await zeige({ person: person({ vergangeneAnzahl: 1 }), vergangene: [abwesenheit({ id: 3, von: '2025-08-01', bis: '2025-08-14', status: 'ABGELAUFEN', nachricht: '<p>Sommerpause</p>' })] });
        const klappe = await screen.findByRole('button', { name: 'Frühere Abwesenheiten (1)' });
        expect(aufrufe(mock, `${MEINE}/vergangene`)).toHaveLength(0);
        await user.click(klappe);
        await user.click(await screen.findByRole('button', { name: 'Text übernehmen: 01.08.2025 bis 14.08.2025' }));
        expect(screen.getByRole('textbox', { name: 'Nachricht' })).toHaveTextContent('Sommerpause');
        expect(speichern()).toBeDisabled();
    });

    it('ohne Postfach: sagt, wer das ändert; Admins bekommen den Link', async () => {
        await zeige({ admin: true, person: person({ postfach: null, postfachHinweis: 'KEIN_POSTFACH' }) });
        expect(await screen.findByText('Dir ist noch kein Postfach zugeordnet. Das macht ein Admin in der Benutzerverwaltung.')).toBeInTheDocument();
        expect(await screen.findByRole('link', { name: 'Zur Benutzerverwaltung' })).toHaveAttribute('href', '/benutzer');
        expect(screen.queryByRole('button', { name: 'Neue Abwesenheit' })).not.toBeInTheDocument();
    });

    it('Postfach antwortet nicht: erklärt es, Neue Abwesenheit fehlt', async () => {
        await zeige({ person: person({ postfachHinweis: 'ANTWORTET_NICHT' }) });
        expect(await screen.findByText(/verschickt keine automatischen Antworten/)).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Neue Abwesenheit' })).not.toBeInTheDocument();
    });

    it('nennt Firmenurlaub und Mitbenutzer', async () => {
        await zeige({ person: person({ mitbenutzer: ['Erika Musterfrau'], firmenurlaub: { von: '2099-12-23', bis: '2100-01-06', status: 'GEPLANT' }, eintraege: [abwesenheit()] }) });
        expect(await screen.findByText(/Firmenurlaub 23.12.2099 bis 06.01.2100/)).toBeInTheDocument();
        expect(screen.getByText(/Auch Mails an Erika Musterfrau werden beantwortet/)).toBeInTheDocument();
    });

    it('Ladefehler steht sichtbar da und lässt sich wiederholen (früher nur in der Konsole)', async () => {
        let kaputt = true;
        await zeige({ extra: (pfad) => (pfad === MEINE && kaputt ? antwort({ message: 'Server macht Pause.' }, 500) : undefined) });
        expect((await screen.findAllByText('Server macht Pause.')).length).toBeGreaterThan(0);
        kaputt = false;
        await user.click(screen.getByRole('button', { name: 'Erneut versuchen' }));
        expect(await screen.findByText('Keine Abwesenheit eingestellt')).toBeInTheDocument();
    });

    it('Admin für einen anderen: eigener Weg, eigene Texte, Zurück', async () => {
        const zurueck = vi.fn();
        const mock = await zeige({ admin: true }, { ziel: 7, onZurueck: zurueck, vorbelegung: { von: '2099-12-23', bis: '2099-12-23' } });
        expect(await screen.findByRole('heading', { name: 'Wann ist Max Mustermann weg?' })).toBeInTheDocument();
        await user.click(speichern());
        await waitFor(() => expect(aufrufe(mock, '/api/email/abwesenheit/benutzer/7', 'POST')).toHaveLength(1));
        await user.click(await screen.findByRole('button', { name: 'Zurück zur Liste' }));
        expect(zurueck).toHaveBeenCalled();
    });
});
