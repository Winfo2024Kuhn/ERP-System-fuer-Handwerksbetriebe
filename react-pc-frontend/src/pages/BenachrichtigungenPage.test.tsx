import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import BenachrichtigungenPage from './BenachrichtigungenPage';
import { ToastProvider } from '../components/ui/toast';
import type { NotificationSummary } from '../features/benachrichtigungen/meldungen';
import { aufgabe, eintrag, kategorie, stand } from '../features/benachrichtigungen/testdaten';

const mockFetch = vi.fn();
global.fetch = mockFetch as unknown as typeof fetch;

const SICHERUNG = aufgabe('SICHERUNG:20261011-020017', {
    title: 'Sicherung nur teilweise', dringend: true,
    subtitle: 'Externe Festplatte nicht gefunden.\nDatenbank und Cloud-Ordner sind gesichert.',
});
const RECHNUNG = aufgabe('AUSGANG_UEBERFAELLIG:5', {
    title: 'RE-2026-014 überfällig', subtitle: 'Max Mustermann – seit 12 Tagen', dringend: true,
    timestamp: '2026-09-29', link: '/offeneposten?tab=ausgang&dokumentId=5',
});
const ANRUF = aufgabe('VERPASSTER_ANRUF:1', {
    title: 'Erika Mustermann', subtitle: 'Verpasst · gestern 14:12', wegklicken: 'ERLEDIGT', timestamp: '2026-10-10T14:12:00', link: '/telefon/anrufe?anruf=1',
});
const TERMIN = eintrag('TERMIN:123', { title: 'Aufmaß Bad', subtitle: 'Heute 14:00', timestamp: '2026-10-11', link: '/kalender?date=2026-10-11' });
const MAIL = eintrag('EMAIL:456', { title: 'Anfrage Treppe', subtitle: 'Von: max.mustermann@example.com', timestamp: '2026-10-10T14:12:00', link: '/emails/inbox/456' });
const PROJEKTMAIL = eintrag('EMAIL:789', { title: 'Werbung', subtitle: '<script>alert(1)</script>', link: '/emails/projects/789' });

const VOLL = stand([
    kategorie('EMAILS', 8, { link: '/emails' }),
    kategorie('EMAILS_PROJECTS', 4, { link: '/emails/projects' }),
    kategorie('AUSGANG_UEBERFAELLIG', 1, { zuTunCount: 1, link: '/offeneposten' }),
    kategorie('RECHNUNGEN', 2, { link: '/offeneposten?tab=eingang' }),
    kategorie('TERMINE', 1, { link: '/kalender' }),
    kategorie('VERPASSTE_ANRUFE', 1, { zuTunCount: 1, label: 'Verpasste Anrufe', link: '/telefon/anrufe' }),
    kategorie('SICHERUNG', 1, { zuTunCount: 1 }),
], [SICHERUNG, RECHNUNG, ANRUF, TERMIN, MAIL, PROJEKTMAIL]);

const LEER = stand([]);

interface Stub { staende: (NotificationSummary | number)[]; post?: (url: string, body: unknown) => Response }

/** GET /summary liefert die Stände der Reihe nach (der letzte bleibt stehen). */
function stubbeApi({ staende, post = () => new Response(null, { status: 204 }) }: Stub) {
    let abruf = 0;
    mockFetch.mockImplementation((url: string, init?: RequestInit) => {
        if (init?.method === 'POST') return Promise.resolve(post(String(url), JSON.parse(String(init.body))));
        const antwort = staende[Math.min(abruf, staende.length - 1)];
        abruf += 1;
        if (typeof antwort === 'number') return Promise.resolve(new Response('kaputt', { status: antwort }));
        return Promise.resolve(new Response(JSON.stringify(antwort), { status: 200 }));
    });
}

const postAufrufe = () => mockFetch.mock.calls
    .filter(([, init]) => (init as RequestInit | undefined)?.method === 'POST')
    .map(([url, init]) => ({ url: String(url), body: JSON.parse(String((init as RequestInit).body)) }));
const summaryAbrufe = () => mockFetch.mock.calls.map(([u]) => String(u)).filter(u => u.startsWith('/api/notifications/summary'));

const ERLEDIGT = '/api/notifications/erledigt';
const KATEGORIEN = '/api/notifications/erledigt/kategorien';
const ZURUECK = '/api/notifications/erledigt/zuruecknehmen';

function Ort() {
    const { pathname, search } = useLocation();
    return <output data-testid="ort">{pathname + search}</output>;
}

function renderSeite(pfad = '/benachrichtigungen') {
    return render(
        <MemoryRouter initialEntries={[pfad]}>
            <ToastProvider>
                <Routes>
                    <Route path="/benachrichtigungen" element={<BenachrichtigungenPage />} />
                    <Route path="*" element={<p>Andere Seite</p>} />
                </Routes>
                <Ort />
            </ToastProvider>
        </MemoryRouter>,
    );
}

const zuTun = () => screen.findByRole('region', { name: 'Zu tun' });
const neuigkeiten = () => screen.findByRole('region', { name: 'Neuigkeiten' });
const themen = () => within(screen.getByRole('group', { name: 'Nach Thema filtern' }));
const zeileMit = (text: string) => screen.getByText(text).closest('li') as HTMLElement;
const ereignis = (name: string) => {
    const spion = vi.fn();
    window.addEventListener(name, spion);
    aufraeumen.push(() => window.removeEventListener(name, spion));
    return spion;
};
const aufraeumen: (() => void)[] = [];

beforeEach(() => {
    localStorage.clear();
    mockFetch.mockReset();
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date(2026, 9, 11, 9, 30, 0));
});

afterEach(() => {
    aufraeumen.splice(0).forEach(f => f());
    vi.useRealTimers();
});

describe('Aufbau', () => {
    it('trennt „Zu tun“ und „Neuigkeiten“ und nennt beide Zahlen', async () => {
        stubbeApi({ staende: [VOLL] });
        renderSeite();

        expect(within(await zuTun()).getAllByRole('listitem')).toHaveLength(3);
        expect(screen.getAllByRole('heading', { level: 2 }).map(h => h.textContent)).toEqual(['Zu tun', 'Neuigkeiten']);
        expect(within(await zuTun()).getByText('Dringendes zuerst')).toBeInTheDocument();
        expect(screen.getByText('3 zu tun, 15 Neuigkeiten')).toBeInTheDocument();
        expect(summaryAbrufe()).toEqual(['/api/notifications/summary?alle=true']);
    });

    it('Dringendes trägt das Wort „Dringend“, anderes nicht', async () => {
        stubbeApi({ staende: [VOLL] });
        renderSeite();
        await zuTun();
        expect(within(zeileMit(RECHNUNG.title)).getByText('Dringend')).toBeInTheDocument();
        expect(within(zeileMit(ANRUF.title)).queryByText('Dringend')).toBeNull();
    });

    it('zeigt den Zeitpunkt in deutscher Schreibweise', async () => {
        stubbeApi({ staende: [VOLL] });
        renderSeite();
        await zuTun();
        expect(within(zeileMit(SICHERUNG.title)).getByText('heute, 02:00')).toHaveAttribute('dateTime', SICHERUNG.timestamp);
        // Die Fälligkeit ist nicht der Zeitpunkt der Meldung, und beim Anruf steht die Zeit schon da.
        expect(zeileMit(RECHNUNG.title).querySelector('time')).toBeNull();
        expect(zeileMit(ANRUF.title).querySelector('time')).toBeNull();
        expect(within(zeileMit(ANRUF.title)).getByText('Verpasst · gestern 14:12')).toBeInTheDocument();
    });

    it('einzelne Lieferscheine und Rechnungen sagen, was sie sind', async () => {
        const schein = eintrag('LIEFERSCHEIN:5', { title: 'LS-88213', subtitle: 'Musterstahl GmbH – von Max Mustermann', link: '/lieferanten' });
        stubbeApi({ staende: [stand([kategorie('LIEFERSCHEINE', 1)], [schein])] });
        renderSeite();
        await neuigkeiten();
        expect(zeileMit('LS-88213')).toHaveTextContent('Lieferschein · Musterstahl GmbH – von Max Mustermann');
    });

    it('Meldung ohne Ziel: kein Link, ganzer Text mehrzeilig, Info-Knopf daneben', async () => {
        stubbeApi({ staende: [VOLL] });
        renderSeite();
        await zuTun();
        const zeile = zeileMit(SICHERUNG.title);
        expect(within(zeile).queryByRole('link')).toBeNull();
        const text = within(zeile).getByText(/Externe Festplatte nicht gefunden/);
        expect(text.textContent).toBe(SICHERUNG.subtitle);
        expect(text.className).toContain('whitespace-pre-line');

        fireEvent.click(within(zeile).getByRole('button', { name: 'Mehr zu: Sicherung & Updates' }));
        const info = screen.getByRole('dialog', { name: 'Sicherung & Updates' });
        expect(info).toHaveTextContent(/„Später erinnern“ blendet nur die Meldung aus, das Problem bleibt/);
        expect(info).toHaveTextContent('Diese Meldungen sehen nur Admins.');
    });

    it('der ganze Text steht im Tooltip dort, wo die Maus ist: am Link über der Zeile, ohne Ziel am Text', async () => {
        stubbeApi({ staende: [VOLL] });
        renderSeite();
        expect(within(await zuTun()).getByRole('link', { name: RECHNUNG.title })).toHaveAttribute('title', RECHNUNG.subtitle);
        expect(screen.getByText(/Externe Festplatte nicht gefunden/).closest('p')).toHaveAttribute('title', SICHERUNG.subtitle);
    });

    it('erklärt neben „Zu tun“, was „Später erinnern“ und „Erledigt“ bewirken', async () => {
        stubbeApi({ staende: [VOLL] });
        renderSeite();
        fireEvent.click(within(await zuTun()).getByRole('button', { name: 'Mehr zu: Zu tun' }));
        const info = screen.getByRole('dialog', { name: 'Zu tun' });
        expect(info).toHaveTextContent('Nur vom Ansehen verschwindet nichts.');
        expect(info).toHaveTextContent('Die rote Zahl an der Glocke zählt nur diese Aufgaben.');
    });

    it('zeigt HTML im Text nur als Text an', async () => {
        stubbeApi({ staende: [VOLL] });
        const { container } = renderSeite();
        fireEvent.click(within(await neuigkeiten()).getByRole('button', { name: /^12 ungelesene E-Mails/ }));
        expect(screen.getByText('<script>alert(1)</script>')).toBeInTheDocument();
        expect(container.querySelector('script')).toBeNull();
    });
});

describe('Zustände', () => {
    it('Laden, dann leer', async () => {
        let antworte: (r: Response) => void = () => {};
        mockFetch.mockImplementation(() => new Promise<Response>(resolve => { antworte = resolve; }));
        renderSeite();
        expect(screen.getByRole('status', { name: 'Benachrichtigungen werden geladen' })).toBeInTheDocument();
        await act(async () => { antworte(new Response(JSON.stringify(LEER), { status: 200 })); });
        expect(await screen.findByText('Alles erledigt.')).toBeInTheDocument();
        expect(screen.queryByRole('region', { name: 'Zu tun' })).toBeNull();
        expect(screen.queryByRole('group', { name: 'Nach Thema filtern' })).toBeNull();
    });

    it('Fehler mit „Neu laden“', async () => {
        stubbeApi({ staende: [500, VOLL] });
        renderSeite();
        const fehler = await screen.findByRole('alert');
        expect(fehler).toHaveTextContent('Benachrichtigungen konnten nicht geladen werden.');
        fireEvent.click(within(fehler).getByRole('button', { name: 'Neu laden' }));
        expect(await zuTun()).toBeInTheDocument();
    });

    it('„Neu laden“ oben meldet Fehler und lässt die Liste stehen', async () => {
        stubbeApi({ staende: [VOLL, 503] });
        renderSeite();
        await zuTun();
        fireEvent.click(screen.getByRole('button', { name: 'Neu laden' }));
        expect(await screen.findByText('Benachrichtigungen konnten nicht geladen werden.')).toBeInTheDocument();
        expect(screen.getByText(RECHNUNG.title)).toBeInTheDocument();
    });

    it('nur Neuigkeiten: „Nichts zu tun.“', async () => {
        stubbeApi({ staende: [stand([kategorie('TERMINE', 1)], [TERMIN])] });
        renderSeite();
        expect(within(await zuTun()).getByText('Nichts zu tun.')).toBeInTheDocument();
        expect(within(await neuigkeiten()).getByText(TERMIN.title)).toBeInTheDocument();
    });

    it('nur Aufgaben: „Nichts Neues.“, kein „Alle als gelesen markieren“', async () => {
        stubbeApi({ staende: [stand([kategorie('VERPASSTE_ANRUFE', 1, { zuTunCount: 1 })], [ANRUF])] });
        renderSeite();
        expect(within(await neuigkeiten()).getByText('Nichts Neues.')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Alle als gelesen markieren' })).toBeNull();
    });

    it('sechs Aufgaben einer Art: die Zahl bleibt auch aufgeklappt sechs, der Knopf zählt nicht mit', async () => {
        const sechs = Array.from({ length: 6 }, (_, i) => aufgabe(`REKLAMATION:${i + 1}`, { title: `Reklamation ${i + 1}` }));
        stubbeApi({ staende: [stand([kategorie('REKLAMATIONEN', 6, { zuTunCount: 6, label: 'Reklamationen' })], sechs)] });
        renderSeite();
        const kopf = () => screen.getByRole('heading', { name: 'Zu tun' }).closest('section')!.firstElementChild as HTMLElement;
        await zuTun();
        expect(within(kopf()).getByText('6')).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: /^3 weitere anzeigen/ }));
        expect(screen.getByText('Reklamation 6')).toBeInTheDocument();
        expect(within(kopf()).getByText('6')).toBeInTheDocument();
        expect(screen.getByText('6 zu tun, 0 Neuigkeiten')).toBeInTheDocument();
    });

    it('kommt mit Antworten ohne die neuen Felder zurecht', async () => {
        const alt = { id: TERMIN.id, type: 'TERMIN', title: TERMIN.title, subtitle: '', timestamp: '2026-10-11', link: TERMIN.link };
        stubbeApi({ staende: [{ totalCount: 1, categories: [{ type: 'TERMINE', label: 'Termine', count: 1, icon: '', link: '/kalender' }], recentItems: [alt] } as unknown as NotificationSummary] });
        renderSeite();
        expect(within(await neuigkeiten()).getByText(TERMIN.title)).toBeInTheDocument();
        expect(screen.getByText('0 zu tun, 1 Neuigkeit')).toBeInTheDocument();
    });

    it('lädt neu, wenn eine andere Stelle „notifications:refresh“ meldet', async () => {
        stubbeApi({ staende: [VOLL, LEER] });
        renderSeite();
        await zuTun();
        act(() => { window.dispatchEvent(new Event('notifications:refresh')); });
        expect(await screen.findByText('Alles erledigt.')).toBeInTheDocument();
    });
});

describe('Öffnen', () => {
    it.each([['Titel', RECHNUNG.title], ['Knopf', `Rechnung ansehen: ${RECHNUNG.title}`]])('Aufgabe über %s: springt hin und hakt nichts ab', async (_, name) => {
        stubbeApi({ staende: [VOLL] });
        renderSeite();
        fireEvent.click(within(await zuTun()).getByRole('link', { name }));
        expect(screen.getByTestId('ort')).toHaveTextContent('/offeneposten?tab=ausgang&dokumentId=5');
        expect(postAufrufe()).toEqual([]);
    });

    it('Neuigkeit: springt hin, ist gelesen, ohne Meldung', async () => {
        stubbeApi({ staende: [VOLL] });
        renderSeite();
        fireEvent.click(within(await neuigkeiten()).getByRole('link', { name: TERMIN.title }));
        expect(screen.getByTestId('ort')).toHaveTextContent('/kalender?date=2026-10-11');
        await waitFor(() => expect(postAufrufe()).toEqual([{ url: ERLEDIGT, body: { ids: [TERMIN.id] } }]));
        expect(screen.queryByText('Als gelesen markiert.')).toBeNull();
    });

    it('E-Mail: lässt danach das E-Mail-Center neu laden', async () => {
        const emails = ereignis('emails:refresh');
        stubbeApi({ staende: [VOLL] });
        renderSeite();
        fireEvent.click(within(await neuigkeiten()).getByRole('button', { name: /^12 ungelesene E-Mails/ }));
        fireEvent.click(screen.getByRole('link', { name: MAIL.title }));
        expect(screen.getByTestId('ort')).toHaveTextContent('/emails/inbox/456');
        await waitFor(() => expect(emails).toHaveBeenCalledTimes(1));
    });
});

describe('Wegklicken und Rückgängig', () => {
    it('„Später erinnern“: sofort weg, Meldung mit „Rückgängig“, das holt sie zurück', async () => {
        const glocke = ereignis('notifications:refresh');
        const ohne = stand(VOLL.categories.filter(c => c.type !== 'AUSGANG_UEBERFAELLIG'), VOLL.recentItems.filter(i => i !== RECHNUNG));
        stubbeApi({ staende: [VOLL, ohne, VOLL] });
        renderSeite();
        const knopf = within(await zuTun()).getByRole('button', { name: `Später erinnern: ${RECHNUNG.title}` });
        expect(knopf).toHaveAttribute('title', 'Kommt in 7 Tagen wieder, wenn es dann noch offen ist');
        fireEvent.click(knopf);

        expect(screen.queryByText(RECHNUNG.title)).toBeNull();
        expect(await screen.findByText('Erinnerung in 7 Tagen.')).toBeInTheDocument();
        await waitFor(() => expect(glocke).toHaveBeenCalledTimes(1));
        // Das eigene Ereignis löst kein zweites Neuladen aus.
        expect(summaryAbrufe()).toHaveLength(2);

        fireEvent.click(screen.getByRole('button', { name: 'Rückgängig' }));
        expect(await screen.findByText(RECHNUNG.title)).toBeInTheDocument();
        expect(postAufrufe()).toEqual([
            { url: ERLEDIGT, body: { ids: [RECHNUNG.id] } },
            { url: ZURUECK, body: { ids: [RECHNUNG.id] } },
        ]);
        await waitFor(() => expect(glocke).toHaveBeenCalledTimes(2));
    });

    it('„Erledigt“ und „Als gelesen markieren“ sagen, was geschehen ist', async () => {
        stubbeApi({ staende: [VOLL] });
        renderSeite();
        fireEvent.click(within(await zuTun()).getByRole('button', { name: `Erledigt: ${ANRUF.title}` }));
        expect(await screen.findByText('Als erledigt markiert.')).toBeInTheDocument();
        const gelesen = await screen.findByRole('button', { name: `Als gelesen markieren: ${TERMIN.title}` });
        fireEvent.click(gelesen);
        expect(await screen.findByText('Als gelesen markiert.')).toBeInTheDocument();
    });

    it('der Vorschlag zur Abwesenheit geht mit „Nicht nötig“ weg', async () => {
        const vorschlag = aufgabe('ABWESENHEIT_VORSCHLAG:3', { title: 'Dein Urlaub ist genehmigt', link: '/email-einstellungen?reiter=abwesenheit&von=2026-12-23&bis=2027-01-10' });
        stubbeApi({ staende: [stand([kategorie('MEIN_URLAUB', 1, { zuTunCount: 1 })], [vorschlag]), LEER] });
        renderSeite();
        expect(within(await zuTun()).getByRole('link', { name: 'Abwesenheit einstellen: Dein Urlaub ist genehmigt' })).toHaveAttribute('href', vorschlag.link);
        fireEvent.click(screen.getByRole('button', { name: 'Nicht nötig: Dein Urlaub ist genehmigt' }));
        await waitFor(() => expect(postAufrufe()).toEqual([{ url: ERLEDIGT, body: { ids: [vorschlag.id] } }]));
        expect(await screen.findByText('Alles erledigt.')).toBeInTheDocument();
    });

    it('der Fokus springt nach dem Wegklicken auf die nächste Meldung', async () => {
        stubbeApi({ staende: [VOLL] });
        renderSeite();
        const knopf = within(await zuTun()).getByRole('button', { name: `Später erinnern: ${RECHNUNG.title}` });
        knopf.focus();
        fireEvent.click(knopf);
        expect(screen.getByRole('button', { name: `Erledigt: ${ANRUF.title}` })).toHaveFocus();
        await screen.findByText('Erinnerung in 7 Tagen.');
    });

    it('nach der letzten Meldung steht der Fokus auf dem Hinweis, nicht irgendwo', async () => {
        stubbeApi({ staende: [stand([kategorie('TERMINE', 1)], [TERMIN]), LEER] });
        renderSeite();
        const knopf = within(await neuigkeiten()).getByRole('button', { name: `Als gelesen markieren: ${TERMIN.title}` });
        knopf.focus();
        fireEvent.click(knopf);
        expect(screen.getByRole('group', { name: 'Alles erledigt.' })).toHaveFocus();
        await screen.findByText('Als gelesen markiert.');
    });

    it.each([
        ['Haken', `Als gelesen markieren: ${TERMIN.title}`],
        ['„Alle als gelesen markieren“', 'Alle als gelesen markieren'],
    ])('dasselbe bei der letzten Meldung im Thema über %s', async (_, name) => {
        stubbeApi({ staende: [VOLL], post: () => new Response(JSON.stringify({ erledigt: 1, ids: [TERMIN.id] })) });
        renderSeite('/benachrichtigungen?thema=termine');
        const knopf = within(await neuigkeiten()).getByRole('button', { name });
        knopf.focus();
        fireEvent.click(knopf);
        expect(screen.getByRole('group', { name: 'In diesem Thema ist alles erledigt.' })).toHaveFocus();
        await screen.findByText(/als gelesen markiert\.$/i);
    });

    it('ist von vornherein nichts da, bleibt der Fokus, wo er ist', async () => {
        stubbeApi({ staende: [LEER] });
        renderSeite();
        await screen.findByText('Alles erledigt.');
        expect(document.body).toHaveFocus();
    });

    it('Fehler beim Abhaken: Meldung, kein „Rückgängig“, der Eintrag ist wieder da', async () => {
        stubbeApi({ staende: [VOLL], post: () => new Response(null, { status: 500 }) });
        renderSeite();
        fireEvent.click(within(await zuTun()).getByRole('button', { name: `Erledigt: ${ANRUF.title}` }));
        expect(await screen.findByRole('alert')).toHaveTextContent('Die Meldung konnte nicht ausgeblendet werden.');
        expect(await screen.findByText(ANRUF.title)).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Rückgängig' })).toBeNull();
    });

    it('ist auch das Nachladen nicht möglich, steht der letzte Stand vom Server wieder da', async () => {
        stubbeApi({ staende: [VOLL, 503], post: () => new Response(null, { status: 503 }) });
        renderSeite();
        fireEvent.click(within(await zuTun()).getByRole('button', { name: `Erledigt: ${ANRUF.title}` }));
        expect(await screen.findByText(ANRUF.title)).toBeInTheDocument();
    });

    it('Fehler beim Rückgängigmachen wird gemeldet', async () => {
        stubbeApi({
            staende: [VOLL],
            post: url => (url === ZURUECK ? new Response(JSON.stringify({ message: 'Bitte melde dich neu an.' }), { status: 401 }) : new Response(null, { status: 204 })),
        });
        renderSeite();
        fireEvent.click(within(await zuTun()).getByRole('button', { name: `Erledigt: ${ANRUF.title}` }));
        fireEvent.click(await screen.findByRole('button', { name: 'Rückgängig' }));
        expect(await screen.findByText('Bitte melde dich neu an.')).toBeInTheDocument();
    });
});

describe('Alle als gelesen markieren', () => {
    it('hakt nur Neuigkeiten ab; „Rückgängig“ holt auch über 200 in Stücken zurück', async () => {
        const emails = ereignis('emails:refresh');
        const ids = Array.from({ length: 450 }, (_, i) => `EMAIL:${i + 1}`);
        const nurAufgaben = stand(VOLL.categories.filter(c => c.zuTunCount > 0), [SICHERUNG, RECHNUNG, ANRUF]);
        stubbeApi({
            staende: [VOLL, nurAufgaben, VOLL],
            post: url => (url === KATEGORIEN ? new Response(JSON.stringify({ erledigt: 450, ids })) : new Response(null, { status: 204 })),
        });
        renderSeite();
        fireEvent.click(within(await neuigkeiten()).getByRole('button', { name: 'Alle als gelesen markieren' }));

        expect(screen.queryByText(TERMIN.title)).toBeNull();
        expect(screen.getByText(RECHNUNG.title)).toBeInTheDocument();
        expect(await screen.findByText('450 Neuigkeiten als gelesen markiert.')).toBeInTheDocument();
        expect(postAufrufe()).toEqual([{ url: KATEGORIEN, body: { kategorien: ['EMAILS', 'EMAILS_PROJECTS', 'RECHNUNGEN', 'TERMINE'] } }]);
        expect(emails).toHaveBeenCalledTimes(1);

        fireEvent.click(screen.getByRole('button', { name: 'Rückgängig' }));
        expect(await screen.findByText(TERMIN.title)).toBeInTheDocument();
        const zurueck = postAufrufe().filter(a => a.url === ZURUECK).map(a => a.body.ids as string[]);
        expect(zurueck.map(s => s.length)).toEqual([200, 200, 50]);
        expect(zurueck.flat()).toEqual(ids);
        await waitFor(() => expect(emails).toHaveBeenCalledTimes(2));
    });

    it('schickt denselben Mitarbeiter mit wie der Abruf', async () => {
        localStorage.setItem('frontendUserSelection', JSON.stringify({ mitarbeiterId: 7 }));
        stubbeApi({ staende: [VOLL], post: () => new Response(JSON.stringify({ erledigt: 1, ids: [TERMIN.id] })) });
        renderSeite('/benachrichtigungen?thema=termine');
        fireEvent.click(within(await neuigkeiten()).getByRole('button', { name: 'Alle als gelesen markieren' }));
        await screen.findByText('1 Neuigkeit als gelesen markiert.');
        expect(postAufrufe()).toEqual([{ url: KATEGORIEN, body: { kategorien: ['TERMINE'], mitarbeiterId: 7 } }]);
        expect(summaryAbrufe()[0]).toBe('/api/notifications/summary?mitarbeiterId=7&alle=true');
    });

    it('hat der Server nichts markiert, meldet die Seite keinen Erfolg und lädt neu', async () => {
        stubbeApi({ staende: [VOLL], post: () => new Response(JSON.stringify({ erledigt: 0, ids: [] })) });
        renderSeite();
        fireEvent.click(within(await neuigkeiten()).getByRole('button', { name: 'Alle als gelesen markieren' }));
        expect(await screen.findByText('Nichts als gelesen markiert. Steht unten noch etwas, versuch es noch einmal.')).toBeInTheDocument();
        expect(screen.queryByText('Als gelesen markiert.')).toBeNull();
        expect(screen.queryByRole('button', { name: 'Rückgängig' })).toBeNull();
        expect(await screen.findByText(TERMIN.title)).toBeInTheDocument();
        expect(summaryAbrufe()).toHaveLength(2);
    });

    it('bei gewähltem Thema nur für dieses Thema', async () => {
        stubbeApi({ staende: [VOLL], post: () => new Response(JSON.stringify({ erledigt: 1, ids: [TERMIN.id] })) });
        renderSeite('/benachrichtigungen?thema=termine');
        fireEvent.click(within(await neuigkeiten()).getByRole('button', { name: 'Alle als gelesen markieren' }));
        expect(await screen.findByText('1 Neuigkeit als gelesen markiert.')).toBeInTheDocument();
        expect(postAufrufe()).toEqual([{ url: KATEGORIEN, body: { kategorien: ['TERMINE'] } }]);
    });

    it('Einträge ohne bekannte Kategorie gehen über ihre Kennung', async () => {
        stubbeApi({ staende: [stand([], [eintrag('NEU:1', { title: 'Neue Art' })]), LEER] });
        renderSeite();
        fireEvent.click(await screen.findByRole('button', { name: 'Alle als gelesen markieren' }));
        await waitFor(() => expect(postAufrufe()).toEqual([{ url: ERLEDIGT, body: { ids: ['NEU:1'] } }]));
    });

    it('Fehler: Meldung, alles wieder da', async () => {
        stubbeApi({ staende: [VOLL], post: () => new Response(null, { status: 500 }) });
        renderSeite();
        fireEvent.click(within(await neuigkeiten()).getByRole('button', { name: 'Alle als gelesen markieren' }));
        expect(await screen.findByText('Die Neuigkeiten konnten nicht als gelesen markiert werden.')).toBeInTheDocument();
        expect(await screen.findByText(TERMIN.title)).toBeInTheDocument();
    });
});

describe('Zusammenfassen', () => {
    it('E-Mails stehen in einer Zeile, aufgeklappt einzeln mit Weg zu den übrigen', async () => {
        stubbeApi({ staende: [VOLL] });
        renderSeite();
        const kopf = within(await neuigkeiten()).getByRole('button', { name: /^12 ungelesene E-Mails/ });
        expect(kopf).toHaveAttribute('aria-expanded', 'false');
        expect(screen.getByText('Posteingang 8, Projekte 4')).toBeInTheDocument();
        expect(screen.queryByText(MAIL.title)).toBeNull();

        fireEvent.click(kopf);
        expect(kopf).toHaveAttribute('aria-expanded', 'true');
        expect(screen.getByText(MAIL.title)).toBeInTheDocument();
        fireEvent.click(screen.getByRole('link', { name: 'Posteingang: zur Übersicht' }));
        expect(screen.getByTestId('ort')).toHaveTextContent('/emails');
        expect(postAufrufe()).toEqual([]);
    });

    it('der Haken der Sammelzeile markiert genau diese Art als gelesen', async () => {
        stubbeApi({ staende: [VOLL], post: () => new Response(JSON.stringify({ erledigt: 12, ids: ['EMAIL:456'] })) });
        renderSeite();
        fireEvent.click(within(await neuigkeiten()).getByRole('button', { name: 'Als gelesen markieren: 12 ungelesene E-Mails' }));
        expect(await screen.findByText('12 Neuigkeiten als gelesen markiert.')).toBeInTheDocument();
        expect(postAufrufe()).toEqual([{ url: KATEGORIEN, body: { kategorien: ['EMAILS', 'EMAILS_PROJECTS'] } }]);
    });

    it('viele Aufgaben einer Art: drei stehen da, der Knopf zeigt den Rest', async () => {
        const anrufe = Array.from({ length: 7 }, (_, i) => aufgabe(`VERPASSTER_ANRUF:${i + 1}`, { title: `Anruf ${i + 1}` }));
        stubbeApi({ staende: [stand([kategorie('VERPASSTE_ANRUFE', 9, { zuTunCount: 9, label: 'Verpasste Anrufe', link: '/telefon/anrufe' })], anrufe)] });
        renderSeite();
        const mehr = within(await zuTun()).getByRole('button', { name: /^4 weitere anzeigen/ });
        expect(screen.queryByText('Anruf 4')).toBeNull();
        fireEvent.click(mehr);
        expect(screen.getByText('Anruf 7')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: /^Weniger anzeigen/ })).toHaveAttribute('aria-expanded', 'true');
        expect(screen.getByRole('link', { name: 'Verpasste Anrufe: zur Übersicht' })).toHaveAttribute('href', '/telefon/anrufe');
    });
});

describe('Themen', () => {
    it('filtert per Klick, zählt je Thema und schreibt das Thema in die Adresse', async () => {
        stubbeApi({ staende: [VOLL] });
        renderSeite();
        await zuTun();
        expect(themen().getAllByRole('button').map(b => b.textContent)).toEqual([
            'Alle18', 'Sicherung & Updates1', 'Telefon1', 'Posteingänge12', 'Finanzen3', 'Termine1',
        ]);
        fireEvent.click(themen().getByRole('button', { name: /^Finanzen/ }));
        expect(screen.getByTestId('ort')).toHaveTextContent('/benachrichtigungen?thema=finanzen');
        expect(themen().getByRole('button', { name: /^Finanzen/ })).toHaveAttribute('aria-pressed', 'true');
        expect(screen.getByText(RECHNUNG.title)).toBeInTheDocument();
        expect(screen.queryByText(ANRUF.title)).toBeNull();
        fireEvent.click(themen().getByRole('button', { name: /^Alle/ }));
        expect(screen.getByTestId('ort').textContent).toBe('/benachrichtigungen');
    });

    it('übernimmt das Thema aus der Adresse, ein unbekanntes zeigt alles', async () => {
        stubbeApi({ staende: [VOLL] });
        const { unmount } = renderSeite('/benachrichtigungen?thema=termine');
        expect(within(await neuigkeiten()).getAllByRole('listitem')).toHaveLength(1);
        unmount();
        renderSeite('/benachrichtigungen?thema=%3Cscript%3E');
        expect(within(await zuTun()).getAllByRole('listitem')).toHaveLength(3);
    });

    it('ein inzwischen leeres Thema sagt das und führt zurück zu allen', async () => {
        stubbeApi({ staende: [stand([kategorie('TERMINE', 1)], [TERMIN])] });
        renderSeite('/benachrichtigungen?thema=betrieb');
        expect(await screen.findByText('In diesem Thema ist alles erledigt.')).toBeInTheDocument();
        expect(themen().getByRole('button', { name: /^Sicherung & Updates/ })).toHaveTextContent('0');
        fireEvent.click(screen.getByRole('button', { name: 'Alle Themen zeigen' }));
        expect(screen.getByText(TERMIN.title)).toBeInTheDocument();
    });
});
