import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { antwort, aufrufe, gesendeterBody, zeigeMitUmgebung } from '../email/signatur/signaturTestdaten';
import type { MeinAntrag, MeinUrlaub, UrlaubsVorschau } from './meinUrlaubApi';
import { MeineUrlaubsansicht } from './MeineUrlaubsansicht';

const BASIS = '/api/mein-urlaub';
const user = userEvent.setup();
const antrag = (teil: Partial<MeinAntrag> = {}): MeinAntrag => ({
    id: 3, typ: 'URLAUB', von: '2099-12-23', bis: '2100-01-10', status: 'OFFEN', bemerkung: null, rueckzug: 'SOFORT', abwesenheitVorschlagen: false, ...teil,
});

interface Stub { konto?: Partial<MeinUrlaub>; antraege?: MeinAntrag[]; vorschau?: UrlaubsVorschau; neu?: Partial<MeinAntrag>; neuFehler?: string; admin?: boolean }

function zeige(stub: Stub = {}) {
    let antraege = stub.antraege ?? [];
    const mock = vi.fn(async (eingabe: RequestInfo | URL, init?: RequestInit) => {
        const url = new URL(String(eingabe), 'http://localhost');
        const pfad = url.pathname;
        if (pfad === '/api/auth/me') return antwort({ id: 1, displayName: 'Max Mustermann', username: 'max', active: true, roles: [], admin: !!stub.admin, requiresInitialSetup: false });
        if (pfad === BASIS) return antwort({ mitarbeiterZugeordnet: true, jahr: 2026, verbleibend: 20, ausVorjahrOffen: 3, verfallen: 0, verfallsdatum: '2027-03-31', ...stub.konto });
        if (pfad === `${BASIS}/vorschau`) return antwort(stub.vorschau ?? { arbeitstage: 8, verbleibend: 20, reicht: true });
        if (pfad.endsWith('/zurueckziehen')) {
            antraege = antraege.map((a) => (a.rueckzug === 'MIT_GENEHMIGUNG' ? { ...a, rueckzug: 'BEANTRAGT' } : { ...a, status: 'STORNIERT', rueckzug: null }));
            return antwort(antraege[0]);
        }
        if (pfad === `${BASIS}/antraege` && init?.method === 'POST') {
            if (stub.neuFehler) return antwort({ message: stub.neuFehler }, 409);
            const neu = antrag({ ...JSON.parse(String(init.body)) as Partial<MeinAntrag>, ...stub.neu });
            antraege = [neu, ...antraege];
            return antwort(neu);
        }
        if (pfad === `${BASIS}/antraege`) {
            const passend = antraege.filter((a) => !url.searchParams.has('status') || a.status === url.searchParams.get('status'));
            const seite = Number(url.searchParams.get('seite') ?? 0);
            return antwort({ eintraege: passend.slice(seite * 25, (seite + 1) * 25), gesamt: passend.length, seite, seitenGroesse: 25 });
        }
        return antwort({ message: 'Nicht gefunden' }, 404);
    });
    vi.stubGlobal('fetch', mock);
    zeigeMitUmgebung(<MeineUrlaubsansicht />);
    return mock;
}

async function waehleDatum(feld: 'Von' | 'Bis', datum: string) {
    await user.click(screen.getByRole('button', { name: feld }));
    await user.type(within(await screen.findByRole('dialog', { name: `${feld} auswählen` })).getByLabelText('Datum eingeben'), `${datum}{Enter}`);
}
async function fuelleZeitraum() {
    await screen.findByText('20');
    await waehleDatum('Von', '23.12.2099');
    await waehleDatum('Bis', '10.01.2100');
}

describe('MeineUrlaubsansicht', () => {
    afterEach(() => vi.unstubAllGlobals());

    it('zeigt den Resturlaub groß mit Hinweis zum Vorjahr und einen Leer-Zustand für die Anträge', async () => {
        zeige();
        expect(await screen.findByText('20')).toBeInTheDocument();
        expect(screen.getByText(/davon 3 Tage aus dem Vorjahr/)).toBeInTheDocument();
        expect(await screen.findByText('Du hast noch keinen Antrag gestellt.')).toBeInTheDocument();
    });

    it('rechnet live vor, was der Urlaub kostet, und schickt den Antrag', async () => {
        const mock = zeige();
        await fuelleZeitraum();
        expect(await screen.findByText('Kostet 8 Urlaubstage, danach bleiben 12.')).toBeInTheDocument();
        await user.type(screen.getByLabelText(/Bemerkung/), 'Weihnachten');
        await user.click(screen.getByRole('button', { name: 'Antrag stellen' }));
        expect(await screen.findByText('Antrag gestellt. Du bekommst Bescheid, sobald ein Admin entschieden hat.')).toBeInTheDocument();
        expect(gesendeterBody(mock, `${BASIS}/antraege`, 'POST')).toEqual({ typ: 'URLAUB', von: '2099-12-23', bis: '2100-01-10', bemerkung: 'Weihnachten' });
        expect(await within(screen.getByRole('region', { name: 'Meine Anträge' })).findByText('Weihnachten')).toBeInTheDocument();
        expect(screen.getByLabelText(/Bemerkung/)).toHaveValue('');
    });

    it('reicht der Resturlaub nicht, ist der Knopf gesperrt und sagt warum', async () => {
        zeige({ vorschau: { arbeitstage: 25, verbleibend: 20, reicht: false } });
        await fuelleZeitraum();
        expect(await screen.findByText('Das reicht nicht: Du brauchst 25 Urlaubstage, hast aber nur noch 20.')).toBeInTheDocument();
        const knopf = screen.getByRole('button', { name: 'Antrag stellen' });
        expect(knopf).toBeDisabled();
        expect(knopf).toHaveAttribute('title', 'Dein Resturlaub reicht nicht.');
    });

    it('fragt bei anderen Arten keine Urlaubstage ab', async () => {
        const mock = zeige();
        await screen.findByText('20');
        await user.click(screen.getByRole('radio', { name: 'Fortbildung' }));
        await fuelleZeitraum();
        await user.click(screen.getByRole('button', { name: 'Antrag stellen' }));
        await waitFor(() => expect(gesendeterBody(mock, `${BASIS}/antraege`, 'POST')).toMatchObject({ typ: 'FORTBILDUNG', bemerkung: null }));
        expect(aufrufe(mock, `${BASIS}/vorschau`)).toHaveLength(0);
    });

    it('sofort genehmigt: weist gleich auf die automatische Antwort hin', async () => {
        zeige({ neu: { status: 'GENEHMIGT', rueckzug: null, abwesenheitVorschlagen: true } });
        await fuelleZeitraum();
        await user.click(await screen.findByRole('button', { name: 'Antrag stellen' }));
        const hinweis = await screen.findByRole('region', { name: 'Dein Urlaub ist genehmigt' });
        expect(within(hinweis).getByRole('link', { name: 'Abwesenheit einstellen' })).toHaveAttribute('href', '/email-einstellungen?reiter=abwesenheit&von=2099-12-23&bis=2100-01-10');
        await user.click(within(hinweis).getByRole('button', { name: 'Nicht nötig' }));
        expect(screen.queryByRole('region', { name: 'Dein Urlaub ist genehmigt' })).not.toBeInTheDocument();
    });

    it('Fehler vom Server steht am Formular, die Eingaben bleiben', async () => {
        zeige({ neuFehler: 'In diesem Zeitraum hast du schon Urlaub beantragt (03.08.2099 bis 14.08.2099).' });
        await fuelleZeitraum();
        await user.click(await screen.findByRole('button', { name: 'Antrag stellen' }));
        expect((await screen.findAllByText(/hast du schon Urlaub beantragt/)).length).toBe(2);
        expect(screen.getByRole('button', { name: 'Von' })).toHaveTextContent('23.12.2099');
    });

    it('zieht einen offenen Antrag nach Rückfrage zurück', async () => {
        const mock = zeige({ antraege: [antrag()] });
        await user.click(await screen.findByRole('button', { name: 'Zurückziehen: Urlaub 23.12.2099 bis 10.01.2100' }));
        const dialog = await screen.findByRole('dialog');
        expect(within(dialog).getByText(/Deinen Urlaubsantrag vom 23.12.2099 bis 10.01.2100 zurückziehen\?/)).toBeInTheDocument();
        await user.click(within(dialog).getByRole('button', { name: 'Zurückziehen' }));
        expect(await screen.findByText('Antrag zurückgezogen.')).toBeInTheDocument();
        expect(aufrufe(mock, `${BASIS}/antraege/3/zurueckziehen`, 'POST')).toHaveLength(1);
        expect(within(await screen.findByRole('listitem')).getByText('Storniert')).toBeInTheDocument();
    });

    it('filtert die Anträge auf dem Server, beginnt dabei vorn und sagt je Filter, dass nichts da ist', async () => {
        const viele = Array.from({ length: 30 }, (_, i) => antrag({ id: 100 + i, von: '2025-03-03', bis: '2025-03-03', status: 'GENEHMIGT', rueckzug: null }));
        const mock = zeige({ antraege: [antrag(), ...viele] });
        await user.click(await screen.findByRole('button', { name: /laden/ }));
        await waitFor(() => expect(screen.getAllByRole('listitem')).toHaveLength(31));
        await user.click(screen.getByRole('radio', { name: 'Genehmigt' }));
        await waitFor(() => expect(screen.getAllByRole('listitem')).toHaveLength(25));
        expect(String(mock.mock.calls.at(-1)![0])).toMatch(/status=GENEHMIGT/);
        expect(String(mock.mock.calls.at(-1)![0])).toMatch(/seite=0/);
        await user.click(screen.getByRole('radio', { name: 'Abgelehnt' }));
        expect(await screen.findByText('Kein Antrag wurde abgelehnt.')).toBeInTheDocument();
        await user.click(screen.getByRole('radio', { name: 'Storniert' }));
        expect(await screen.findByText('Kein Antrag ist storniert.')).toBeInTheDocument();
    });

    it('ein zurückgezogener Antrag verschwindet aus dem Filter „Offen“', async () => {
        zeige({ antraege: [antrag()] });
        await user.click(await screen.findByRole('radio', { name: 'Offen' }));
        await user.click(await screen.findByRole('button', { name: /^Zurückziehen: Urlaub/ }));
        await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Zurückziehen' }));
        expect(await screen.findByText('Du hast keinen offenen Antrag.')).toBeInTheDocument();
    });

    it('nach einem neuen Antrag zeigt die Liste wieder alle, damit er zu sehen ist', async () => {
        zeige();
        await user.click(await screen.findByRole('radio', { name: 'Abgelehnt' }));
        await fuelleZeitraum();
        await user.click(await screen.findByRole('button', { name: 'Antrag stellen' }));
        expect(await screen.findByRole('listitem')).toHaveTextContent('23.12.2099 bis 10.01.2100');
        expect(screen.getByRole('radio', { name: 'Alle' })).toBeChecked();
    });

    it('Genehmigtes: beantragt das Zurückziehen, der Antrag bleibt genehmigt, bis ein Admin zustimmt', async () => {
        const mock = zeige({ antraege: [antrag({ status: 'GENEHMIGT', rueckzug: 'MIT_GENEHMIGUNG' })] });
        await user.click(await screen.findByRole('button', { name: 'Zurückziehen beantragen: Urlaub 23.12.2099 bis 10.01.2100' }));
        const dialog = await screen.findByRole('dialog', { name: 'Zurückziehen beantragen?' });
        expect(within(dialog).getByText('Dein Urlaub vom 23.12.2099 bis 10.01.2100 bleibt bestehen, bis ein Admin zustimmt.')).toBeInTheDocument();
        await user.click(within(dialog).getByRole('button', { name: 'Zurückziehen beantragen' }));
        await waitFor(() => expect(aufrufe(mock, `${BASIS}/antraege/3/zurueckziehen`, 'POST')).toHaveLength(1));
        const zeile = screen.getByRole('listitem');
        expect(await within(zeile).findByText('Zurückziehen beantragt')).toBeInTheDocument();
        expect(within(zeile).getByText('Genehmigt')).toBeInTheDocument();
        expect(within(zeile).queryByRole('button')).not.toBeInTheDocument();
        expect(screen.getByText('Zurückziehen beantragt. Ein Admin entscheidet darüber.')).toBeInTheDocument();
    });

    it('Abgelehntes und Storniertes lässt sich nicht zurückziehen', async () => {
        zeige({ antraege: [antrag({ id: 6, status: 'ABGELEHNT', rueckzug: null }), antrag({ id: 7, status: 'STORNIERT', rueckzug: null })] });
        expect(await screen.findAllByRole('listitem')).toHaveLength(2);
        expect(screen.queryByRole('button', { name: /^Zurückziehen/ })).not.toBeInTheDocument();
    });

    it('ohne Mitarbeiter: sagt, wer das einrichtet, Admins bekommen den Weg dorthin', async () => {
        const mock = zeige({ admin: true, konto: { mitarbeiterZugeordnet: false, verbleibend: null, ausVorjahrOffen: null, verfallen: null, verfallsdatum: null } });
        expect(await screen.findByText('Dir ist noch kein Mitarbeiter zugeordnet. Das macht ein Admin in der Benutzerverwaltung.')).toBeInTheDocument();
        expect(await screen.findByRole('link', { name: 'Zur Benutzerverwaltung' })).toHaveAttribute('href', '/benutzer');
        expect(screen.queryByRole('button', { name: 'Antrag stellen' })).not.toBeInTheDocument();
        expect(aufrufe(mock, `${BASIS}/antraege`)).toHaveLength(0);
    });
});
