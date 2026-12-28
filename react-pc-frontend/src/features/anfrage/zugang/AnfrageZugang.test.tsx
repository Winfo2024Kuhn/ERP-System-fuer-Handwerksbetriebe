import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { ConfirmProvider } from '../../../components/ui/confirm-dialog';
import { ToastProvider } from '../../../components/ui/toast';
import { AnfrageKopf, type AnfrageKopfProps } from '../AnfrageKopf';
import type { AnfrageZugang } from './zugangApi';

const MAX = 'max@example.com';
const ERIKA = 'erika@example.com';
const frei = (email: string, gueltigBis = '2027-01-27') => ({ email, frei: true, gueltigBis });
const zu = (email: string) => ({ email, frei: false, gueltigBis: null });
const stand = (teil: Partial<AnfrageZugang> = {}): AnfrageZugang =>
    ({ sichtbar: true, bezeichnung: 'Demo', stoerung: null, zugaenge: [zu(MAX)], mailVerschickt: null, ...teil });
const NICHT_SICHTBAR = stand({ sichtbar: false, bezeichnung: null, zugaenge: [] });

interface Aufruf { url: string; methode: string; body: unknown; antworte: (daten: unknown, status?: number) => void; scheitere: () => void }
let aufrufe: Aufruf[];

/** Jede Antwort wird im Test von Hand gegeben, damit Zwischenzustände prüfbar sind. */
beforeEach(() => {
    aufrufe = [];
    vi.stubGlobal('fetch', vi.fn((url: string, init?: RequestInit) => new Promise<Response>((fertig, fehler) => {
        aufrufe.push({
            url,
            methode: init?.method ?? 'GET',
            body: init?.body ? JSON.parse(init.body as string) : undefined,
            antworte: (daten, status = 200) => fertig(new Response(JSON.stringify(daten), { status })),
            scheitere: () => fehler(new TypeError('offline')),
        });
    })));
});
afterEach(() => { vi.unstubAllGlobals(); });

function kopf(teil: Partial<AnfrageKopfProps['anfrage']> = {}, onVerlaufGeaendert?: AnfrageKopfProps['onVerlaufGeaendert']) {
    return (
        <ConfirmProvider><ToastProvider>
            <AnfrageKopf
                anfrage={{ id: 8, bauvorhaben: 'Demo-Zugang - Metallbau', betrag: 0, kundenEmails: [MAX], ...teil }}
                onBack={vi.fn()} onEdit={vi.fn()} onLoeschen={vi.fn()} onVerlaufGeaendert={onVerlaufGeaendert}
            />
        </ToastProvider></ConfirmProvider>
    );
}

async function zeige(daten: unknown, onVerlaufGeaendert?: AnfrageKopfProps['onVerlaufGeaendert']) {
    const ansicht = render(kopf({}, onVerlaufGeaendert));
    aufrufe[0].antworte(daten);
    await waitFor(() => expect(aufrufe).toHaveLength(1));
    return ansicht;
}
const letzter = () => aufrufe[aufrufe.length - 1];
const knopf = (name: string | RegExp) => screen.findByRole('button', { name });
const knopfnamen = () => within(screen.getByRole('button', { name: 'Bearbeiten' }).parentElement!)
    .getAllByRole('button').map(b => b.textContent?.trim() || b.getAttribute('aria-label'));

describe('Zugang im Anfrage-Kopf: sichtbar oder nicht', () => {
    it('zeigt den Knopf mit dem Wort vom Server zwischen Baustellenblatt und Löschen', async () => {
        await zeige(stand({ bezeichnung: 'Kundenbereich' }));
        await knopf('Kundenbereich freigeben');
        expect(aufrufe[0]).toMatchObject({ url: '/api/anfragen/8/zugang', methode: 'GET' });
        expect(knopfnamen()).toEqual(['Bearbeiten', 'Baustellenblatt', 'Kundenbereich freigeben', 'Mehr zu: Kundenbereich freigeben', 'Löschen']);
    });

    it.each<[string, () => void]>([
        ['nicht eingerichtet', () => aufrufe[0].antworte(NICHT_SICHTBAR)],
        ['404', () => aufrufe[0].antworte({ message: 'Anfrage nicht gefunden.' }, 404)],
        ['Netzfehler', () => aufrufe[0].scheitere()],
    ])('zeigt bei „%s“ nichts, auch vorher nicht und keine Meldung', async (_fall, antworten) => {
        render(kopf());
        expect(knopfnamen()).toEqual(['Bearbeiten', 'Baustellenblatt', 'Löschen']);
        antworten();
        await new Promise(fertig => setTimeout(fertig, 0));
        expect(knopfnamen()).toEqual(['Bearbeiten', 'Baustellenblatt', 'Löschen']);
        expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    });

    it('verwirft die späte Antwort der vorigen Anfrage', async () => {
        const { rerender } = render(kopf());
        rerender(kopf({ id: 9 }));
        aufrufe[1].antworte(NICHT_SICHTBAR);
        aufrufe[0].antworte(stand());
        await new Promise(fertig => setTimeout(fertig, 0));
        expect(knopfnamen()).toEqual(['Bearbeiten', 'Baustellenblatt', 'Löschen']);
    });

    it('fragt neu, wenn sich beim Bearbeiten Titel oder E-Mail-Adressen ändern, sonst nicht', async () => {
        const { rerender } = await zeige(stand());
        await knopf('Demo freigeben');
        rerender(kopf({ betrag: 5 }));
        expect(aufrufe).toHaveLength(1);
        rerender(kopf({ kundenEmails: [ERIKA] }));
        expect(aufrufe).toHaveLength(2);
        rerender(kopf({ kundenEmails: [ERIKA], bauvorhaben: 'Vordach' }));
        expect(aufrufe).toHaveLength(3);
    });
});

describe('Zugang freigeben', () => {
    it('eine Adresse: Dialog nennt sie, danach steht der Zugang mit Datum im Kopf', async () => {
        const geaendert = vi.fn();
        await zeige(stand(), geaendert);
        await userEvent.click(await knopf('Demo freigeben'));
        const dialog = screen.getByRole('dialog', { name: 'Demo freigeben' });
        expect(within(dialog).getByText(MAX)).toBeInTheDocument();
        expect(dialog).toHaveTextContent('Ist eine Mail mit der Anleitung vorgesehen, geht sie gleich mit raus.');
        expect(aufrufe).toHaveLength(1);

        const bestaetigen = within(dialog).getByRole('button', { name: 'Demo freigeben' });
        await userEvent.dblClick(bestaetigen);
        expect(aufrufe).toHaveLength(2);
        expect(letzter()).toMatchObject({ url: '/api/anfragen/8/zugang', methode: 'POST', body: { email: MAX } });
        expect(bestaetigen).toBeDisabled();
        expect(within(dialog).getByRole('button', { name: 'Abbrechen' })).toBeDisabled();
        await userEvent.keyboard('{Escape}');
        expect(dialog).toBeInTheDocument();

        letzter().antworte(stand({ zugaenge: [frei(MAX)], mailVerschickt: true }));
        expect(await screen.findByText('Demo frei bis 27.01.2027')).toBeInTheDocument();
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
        expect(screen.getByText(`Demo für ${MAX} freigegeben bis 27.01.2027. Die Mail ist raus.`)).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Demo freigeben' })).not.toBeInTheDocument();
        expect(geaendert).toHaveBeenCalledExactlyOnceWith({ mailVerschickt: true });
    });

    it('mehrere Adressen: erste vorgewählt, andere wählbar', async () => {
        await zeige(stand({ zugaenge: [zu(MAX), zu(ERIKA)] }));
        await userEvent.click(await knopf('Demo freigeben'));
        const dialog = screen.getByRole('dialog', { name: 'Demo freigeben' });
        await userEvent.click(within(dialog).getByText(MAX));
        await userEvent.click(await screen.findByRole('option', { name: ERIKA }));
        await userEvent.click(within(dialog).getByRole('button', { name: 'Demo freigeben' }));
        expect(letzter().body).toEqual({ email: ERIKA });
    });

    it('warnt deutlich, wenn die Mail nicht rausging', async () => {
        await zeige(stand());
        await userEvent.click(await knopf('Demo freigeben'));
        await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Demo freigeben' }));
        letzter().antworte(stand({ zugaenge: [frei(MAX)], mailVerschickt: false }));
        expect(await screen.findByRole('alert')).toHaveTextContent(
            `Demo für ${MAX} freigegeben bis 27.01.2027, aber die Mail ging nicht raus. Mit „Verlängern“ geht sie noch einmal raus, oder du schreibst dem Interessenten selbst.`);
    });

    it('sagt kurz, dass keine Mail rausging, wenn der Dienst keine vorgesehen hat', async () => {
        await zeige(stand());
        await userEvent.click(await knopf('Demo freigeben'));
        await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Demo freigeben' }));
        letzter().antworte(stand({ zugaenge: [frei(MAX)] }));
        expect(await screen.findByText(`Demo für ${MAX} freigegeben bis 27.01.2027. Eine Mail war nicht vorgesehen.`)).toBeInTheDocument();
    });

    it.each([
        [502, 'Die Freigabe hat gerade nicht geklappt.'],
        [403, 'Dein Benutzer ist keinem Mitarbeiter zugeordnet.'],
        [400, 'Diese E-Mail-Adresse ist ungültig. Bitte zuerst in der Anfrage korrigieren.'],
    ])('zeigt bei %i die Meldung des Servers als Fehler, der Dialog bleibt für den nächsten Versuch offen', async (status, message) => {
        const geaendert = vi.fn();
        await zeige(stand(), geaendert);
        await userEvent.click(await knopf('Demo freigeben'));
        const bestaetigen = within(screen.getByRole('dialog')).getByRole('button', { name: 'Demo freigeben' });
        await userEvent.click(bestaetigen);
        letzter().antworte({ message }, status);
        expect(await screen.findByRole('alert')).toHaveTextContent(message);
        await waitFor(() => expect(bestaetigen).toBeEnabled());
        expect(geaendert).not.toHaveBeenCalled();
    });

    it('hat der Dienst trotz Fehler geschaltet, zeigt der still nachgeladene Stand den freien Zugang', async () => {
        await zeige(stand());
        await userEvent.click(await knopf('Demo freigeben'));
        await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Demo freigeben' }));
        letzter().antworte({ message: 'Die Freigabe hat gerade nicht geklappt.' }, 502);
        await waitFor(() => expect(aufrufe).toHaveLength(3));
        expect(letzter()).toMatchObject({ url: '/api/anfragen/8/zugang', methode: 'GET' });
        letzter().antworte(stand({ zugaenge: [frei(MAX)] }));
        expect(await screen.findByText('Demo frei bis 27.01.2027')).toBeInTheDocument();
        expect(screen.getByRole('alert')).toHaveTextContent('Die Freigabe hat gerade nicht geklappt.');
    });

    it('meldet nach dem Verlassen der Anfrage keine Änderung mehr an die Seite', async () => {
        const geaendert = vi.fn();
        const { rerender } = await zeige(stand(), geaendert);
        await userEvent.click(await knopf('Demo freigeben'));
        await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Demo freigeben' }));
        const freigabe = letzter();
        rerender(kopf({ id: 9 }, geaendert));
        letzter().antworte(NICHT_SICHTBAR);
        freigabe.antworte(stand({ zugaenge: [frei(MAX)], mailVerschickt: true }));
        await screen.findByText(/Die Mail ist raus/);
        expect(geaendert).not.toHaveBeenCalled();
        expect(screen.queryByText(/Demo frei bis/)).not.toBeInTheDocument();
    });
});

describe('Zugang gesperrt mit Grund', () => {
    it('ohne E-Mail-Adresse', async () => {
        await zeige(stand({ zugaenge: [] }));
        const gesperrt = await knopf('Demo freigeben');
        expect(gesperrt).toBeDisabled();
        expect(gesperrt).toHaveAccessibleDescription('In der Anfrage steht keine E-Mail-Adresse.');
        expect(screen.getByText('In der Anfrage steht keine E-Mail-Adresse.')).toBeVisible();
    });

    it('bei Störung, „Erneut versuchen“ fragt nach und gibt den Knopf frei', async () => {
        await zeige(stand({ stoerung: 'Der Dienst antwortet gerade nicht.' }));
        expect(await knopf('Demo freigeben')).toBeDisabled();
        expect(screen.getByText('Der Dienst antwortet gerade nicht.')).toBeVisible();

        const erneut = await knopf('Erneut versuchen');
        await userEvent.click(erneut);
        expect(erneut).toBeDisabled();
        letzter().scheitere();
        expect(await screen.findByRole('alert')).toHaveTextContent(/Keine Verbindung/);
        expect(screen.getByText('Der Dienst antwortet gerade nicht.')).toBeVisible();

        await userEvent.click(await knopf('Erneut versuchen'));
        letzter().antworte(stand());
        await waitFor(() => expect(screen.queryByText('Der Dienst antwortet gerade nicht.')).not.toBeInTheDocument());
        expect(await knopf('Demo freigeben')).toBeEnabled();
    });
});

describe('Freier Zugang', () => {
    it('Verlängern läuft über denselben Dialog und meldet das neue Datum', async () => {
        await zeige(stand({ zugaenge: [frei(MAX, '2027-01-05')] }));
        await userEvent.click(await knopf(`Verlängern für ${MAX}`));
        const dialog = screen.getByRole('dialog', { name: 'Demo verlängern' });
        await userEvent.click(within(dialog).getByRole('button', { name: 'Demo verlängern' }));
        expect(letzter()).toMatchObject({ url: '/api/anfragen/8/zugang', methode: 'POST', body: { email: MAX } });
        letzter().antworte(stand({ zugaenge: [frei(MAX)], mailVerschickt: true }));
        expect(await screen.findByText('Demo frei bis 27.01.2027')).toBeInTheDocument();
        expect(screen.getByText(`Demo für ${MAX} verlängert bis 27.01.2027. Die Mail ist raus.`)).toBeInTheDocument();
    });

    it('Entziehen fragt nach, Abbrechen ändert nichts', async () => {
        const geaendert = vi.fn();
        await zeige(stand({ zugaenge: [frei(MAX)] }), geaendert);
        await userEvent.click(await knopf(`Entziehen für ${MAX}`));
        await userEvent.click(within(screen.getByRole('dialog', { name: 'Demo entziehen?' })).getByRole('button', { name: 'Abbrechen' }));
        expect(aufrufe).toHaveLength(1);

        await userEvent.click(await knopf(`Entziehen für ${MAX}`));
        await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Demo entziehen' }));
        await waitFor(() => expect(aufrufe).toHaveLength(2));
        expect(letzter()).toMatchObject({ url: '/api/anfragen/8/zugang/entziehen', methode: 'POST', body: { email: MAX } });
        expect(await knopf(`Verlängern für ${MAX}`)).toBeDisabled();
        expect(await knopf(`Entziehen für ${MAX}`)).toHaveAttribute('aria-busy', 'true');
        letzter().antworte(stand());
        expect(await knopf('Demo freigeben')).toBeEnabled();
        expect(screen.getByText(`Demo für ${MAX} entzogen.`)).toBeInTheDocument();
        expect(geaendert).toHaveBeenCalledExactlyOnceWith({ mailVerschickt: false });
    });

    it('Entziehen klappt, nur der Stand fehlt danach: Erfolg melden, Störung als Hinweis zeigen', async () => {
        await zeige(stand({ zugaenge: [frei(MAX)] }));
        await userEvent.click(await knopf(`Entziehen für ${MAX}`));
        await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Demo entziehen' }));
        await waitFor(() => expect(aufrufe).toHaveLength(2));
        letzter().antworte(stand({ stoerung: 'Der Dienst antwortet gerade nicht.' }));
        expect(await screen.findByText(`Demo für ${MAX} entzogen.`)).toBeInTheDocument();
        expect(screen.getByText('Der Dienst antwortet gerade nicht.')).toBeVisible();
        expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    });

    const ENTZIEHEN_FEHLER = 'Das Entziehen hat gerade nicht geklappt, der Zugang kann noch frei sein. Bitte in ein paar Minuten noch einmal versuchen.';
    it.each<[number, object, string]>([
        [502, { message: ENTZIEHEN_FEHLER }, ENTZIEHEN_FEHLER],
        [500, {}, 'Demo konnte nicht entzogen werden. Bitte gleich noch einmal versuchen.'],
    ])('Entziehen scheitert mit %i: eine Meldung, der Zugang bleibt stehen, auch wenn das stille Neuladen scheitert', async (status, body, meldung) => {
        await zeige(stand({ zugaenge: [frei(MAX)] }));
        await userEvent.click(await knopf(`Entziehen für ${MAX}`));
        await userEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Demo entziehen' }));
        await waitFor(() => expect(aufrufe).toHaveLength(2));
        letzter().antworte(body, status);
        expect(await screen.findByRole('alert')).toHaveTextContent(meldung);
        await waitFor(() => expect(aufrufe).toHaveLength(3));
        expect(letzter()).toMatchObject({ url: '/api/anfragen/8/zugang', methode: 'GET' });
        letzter().scheitere();
        await new Promise(fertig => setTimeout(fertig, 0));
        expect(screen.getAllByRole('alert')).toHaveLength(1);
        expect(screen.getByText('Demo frei bis 27.01.2027')).toBeInTheDocument();
        await waitFor(async () => expect(await knopf(`Entziehen für ${MAX}`)).toBeEnabled());
    });

    it('Verlängern scheitert und der Dienst ist gestört: Der bekannte Stand und der Dialog bleiben stehen', async () => {
        await zeige(stand({ zugaenge: [frei(MAX)] }));
        await userEvent.click(await knopf(`Verlängern für ${MAX}`));
        const dialog = screen.getByRole('dialog', { name: 'Demo verlängern' });
        await userEvent.click(within(dialog).getByRole('button', { name: 'Demo verlängern' }));
        letzter().antworte({ message: 'Die Freigabe hat gerade nicht geklappt.' }, 502);
        await waitFor(() => expect(aufrufe).toHaveLength(3));
        letzter().antworte(stand({ stoerung: 'Der Dienst antwortet gerade nicht.' }));
        await new Promise(fertig => setTimeout(fertig, 0));
        expect(screen.getByText('Demo frei bis 27.01.2027')).toBeInTheDocument();
        expect(dialog).toBeInTheDocument();
        expect(screen.queryByText('Der Dienst antwortet gerade nicht.')).not.toBeInTheDocument();
    });

    it('mehrere freie Adressen sind einzeln bedienbar, eine weitere lässt sich freigeben', async () => {
        await zeige(stand({ zugaenge: [frei(MAX), frei(ERIKA, '2027-02-01'), zu('buero@example.com')] }));
        await knopf(`Verlängern für ${MAX}`);
        expect(screen.getByRole('button', { name: `Entziehen für ${ERIKA}` })).toBeInTheDocument();
        expect(screen.getByText('Demo frei bis 01.02.2027')).toBeInTheDocument();
        expect(screen.getAllByRole('button', { name: 'Mehr zu: Demo freigeben' })).toHaveLength(1);
        await userEvent.click(screen.getByRole('button', { name: 'Weitere Adresse freigeben' }));
        expect(within(screen.getByRole('dialog', { name: 'Demo freigeben' })).getByText('buero@example.com')).toBeInTheDocument();
    });

    it('erklärt im Info-Knopf, was passiert und was es bewirkt', async () => {
        await zeige(stand({ zugaenge: [frei(MAX)] }));
        await userEvent.click(await knopf('Mehr zu: Demo freigeben'));
        const info = screen.getByRole('dialog', { name: 'Demo freigeben' });
        expect(info).toHaveTextContent('Die E-Mail-Adresse aus der Anfrage wird freigeschaltet.');
        expect(info).toHaveTextContent('auch wenn die Anfrage vorher beendet oder zum Projekt wird');
        expect(info).toHaveTextContent('nach ‚Entziehen‘ ist keine neue Anmeldung mehr möglich');
        expect(info).toHaveTextContent('Entzieh den Zugang, bevor du Titel oder E-Mail-Adresse der Anfrage änderst');
        expect(info).not.toHaveTextContent(/ab heute neu|Ende seiner Anmeldung/);
    });
});
