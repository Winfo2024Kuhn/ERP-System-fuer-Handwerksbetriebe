import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { MemoryRouter, useLocation, useNavigate } from 'react-router-dom';
import { NotificationBell } from './NotificationBell';
import { ALTE_SPEICHER_SCHLUESSEL, type NotificationSummary } from '../../features/benachrichtigungen/meldungen';
import { aufgabe, eintrag, kategorie, stand } from '../../features/benachrichtigungen/testdaten';

const mockFetch = vi.fn();
global.fetch = mockFetch as unknown as typeof fetch;

/** Antwortet auf GET /summary mit den übergebenen Ständen (der letzte bleibt stehen); Zahl = Fehlerstatus. */
function stubbeApi(...staende: (NotificationSummary | number)[]) {
    let abruf = 0;
    mockFetch.mockImplementation(() => {
        const antwort = staende[Math.min(abruf++, staende.length - 1)];
        return Promise.resolve(typeof antwort === 'number'
            ? new Response('kaputt', { status: antwort })
            : new Response(JSON.stringify(antwort), { status: 200 }));
    });
}

const abrufe = () => mockFetch.mock.calls.map(([u]) => String(u));
const methoden = () => mockFetch.mock.calls.map(([, init]) => (init as RequestInit | undefined)?.method ?? 'GET');

function Ort() {
    const { pathname, search } = useLocation();
    return <output data-testid="ort">{pathname + search}</output>;
}

/** Seitenwechsel ohne Klick auf einen Link, wie Browser-Zurück oder eine Weiterleitung. */
function Navigation() {
    const navigiere = useNavigate();
    return (
        <>
            <button type="button" onClick={() => { void navigiere(-1); }}>Browser-Zurück</button>
            <button type="button" onClick={() => { void navigiere('/kunden'); }}>Weiterleitung</button>
        </>
    );
}

function renderBell() {
    return render(
        <MemoryRouter initialEntries={['/projekte']}>
            <NotificationBell />
            <button type="button">Daneben</button>
            <p>Fläche</p>
            <Ort />
            <Navigation />
        </MemoryRouter>,
    );
}

const glocke = () => screen.getByRole('button', { name: /^Benachrichtigungen/ });
const fenster = () => screen.getByRole('dialog', { name: 'Benachrichtigungen' });
const neuLaden = () => act(() => { window.dispatchEvent(new Event('notifications:refresh')); });

/** Stand mit n Aufgaben und m Neuigkeiten, ohne mitgeschickte Einträge. */
const zahlen = (zuTun: number, neu: number) => stand([
    ...(zuTun ? [kategorie('VERPASSTE_ANRUFE', zuTun, { zuTunCount: zuTun })] : []),
    ...(neu ? [kategorie('EMAILS', neu, { link: '/emails' })] : []),
]);

const RECHNUNG = aufgabe('AUSGANG_UEBERFAELLIG:5', { title: 'RE-2026-014 überfällig', subtitle: 'Max Mustermann – seit 12 Tagen', dringend: true, link: '/offeneposten?tab=ausgang&dokumentId=5' });
const SICHERUNG = aufgabe('SICHERUNG:1', { title: 'Sicherung fehlgeschlagen', dringend: true });
const VOLL = stand([
    kategorie('AUSGANG_UEBERFAELLIG', 1, { zuTunCount: 1 }),
    kategorie('SICHERUNG', 1, { zuTunCount: 1 }),
    kategorie('VERPASSTE_ANRUFE', 6, { zuTunCount: 6 }),
    kategorie('EMAILS', 8, { link: '/emails' }),
    kategorie('EMAILS_PROJECTS', 4, { link: '/emails/projects' }),
    kategorie('LIEFERSCHEINE', 2, { link: '/lieferanten' }),
], [SICHERUNG, RECHNUNG, ...[1, 2, 3, 4, 5, 6].map(n => aufgabe(`VERPASSTER_ANRUF:${n}`, { title: `Anruf ${n}`, link: `/telefon/anrufe?anruf=${n}` })),
    eintrag('EMAIL:1', { title: 'Anfrage Treppe', link: '/emails/inbox/1' })]);

async function oeffne() {
    await waitFor(() => expect(glocke()).toHaveAccessibleName(/zu tun/));
    fireEvent.click(glocke());
    return within(fenster());
}

beforeEach(() => {
    sessionStorage.clear();
    localStorage.clear();
    mockFetch.mockReset();
});

describe('Zahl an der Glocke', () => {
    it('zählt nur Aufgaben, der Name nennt beides', async () => {
        stubbeApi(zahlen(3, 14));
        renderBell();
        await waitFor(() => expect(glocke()).toHaveTextContent('3'));
        expect(glocke()).toHaveAccessibleName('Benachrichtigungen: 3 zu tun, 14 Neuigkeiten');
        expect(glocke()).toHaveAttribute('title', 'Benachrichtigungen: 3 zu tun, 14 Neuigkeiten');
        expect(abrufe()).toEqual(['/api/notifications/summary']);
    });

    it.each([[99, '99'], [100, '99+']])('%i Aufgaben: „%s“', async (n, text) => {
        stubbeApi(zahlen(n, 0));
        renderBell();
        await waitFor(() => expect(glocke().textContent).toBe(text));
    });

    it('nur Neuigkeiten: Punkt ohne Zahl', async () => {
        stubbeApi(zahlen(0, 14));
        renderBell();
        expect(await screen.findByTestId('glocke-punkt')).toBeInTheDocument();
        expect(glocke().textContent).toBe('');
    });

    it('nichts offen: weder Zahl noch Punkt, auch ohne die neuen Felder', async () => {
        stubbeApi({ totalCount: 0, categories: [], recentItems: [] } as unknown as NotificationSummary);
        renderBell();
        await waitFor(() => expect(mockFetch).toHaveBeenCalled());
        expect(glocke()).toHaveAccessibleName('Benachrichtigungen');
        expect(glocke().textContent).toBe('');
        expect(screen.queryByTestId('glocke-punkt')).toBeNull();
    });

    it('schickt den gewählten Mitarbeiter mit und räumt alte Browser-Merker weg', async () => {
        localStorage.setItem('frontendUserSelection', JSON.stringify({ mitarbeiterId: 7 }));
        localStorage.setItem(ALTE_SPEICHER_SCHLUESSEL.eintraege, '["TERMIN::/kalender"]');
        stubbeApi(zahlen(0, 0));
        renderBell();
        await waitFor(() => expect(abrufe()).toEqual(['/api/notifications/summary?mitarbeiterId=7']));
        expect(localStorage.getItem(ALTE_SPEICHER_SCHLUESSEL.eintraege)).toBeNull();
    });

    it('wackelt, wenn eine Aufgabe dazukommt, auch bei der ersten', async () => {
        stubbeApi(zahlen(0, 2), zahlen(1, 2));
        renderBell();
        await screen.findByTestId('glocke-punkt');
        expect(glocke().className).not.toContain('animate-bell-shake');
        neuLaden();
        await waitFor(() => expect(glocke()).toHaveTextContent('1'));
        expect(glocke().className).toContain('animate-bell-shake');
    });

    it('wackelt nicht bei neuen Neuigkeiten oder weniger Aufgaben', async () => {
        stubbeApi(zahlen(3, 2), zahlen(2, 9));
        renderBell();
        await waitFor(() => expect(glocke()).toHaveTextContent('3'));
        neuLaden();
        await waitFor(() => expect(glocke()).toHaveTextContent('2'));
        expect(glocke().className).not.toContain('animate-bell-shake');
    });

    it('lädt beim Zurückkehren in den Tab neu und behält bei einem Serverfehler den letzten Stand', async () => {
        stubbeApi(zahlen(1, 0), zahlen(2, 0), 500);
        renderBell();
        await waitFor(() => expect(glocke()).toHaveTextContent('1'));
        act(() => { document.dispatchEvent(new Event('visibilitychange')); });
        await waitFor(() => expect(glocke()).toHaveTextContent('2'));
        neuLaden();
        await waitFor(() => expect(mockFetch).toHaveBeenCalledTimes(3));
        expect(glocke()).toHaveTextContent('2');
    });
});

describe('Fenster der Glocke', () => {
    it('zeigt die ersten fünf Aufgaben und Neuigkeiten je Art, ohne die Seite zu wechseln', async () => {
        stubbeApi(VOLL);
        renderBell();
        const f = await oeffne();
        expect(screen.getByTestId('ort')).toHaveTextContent('/projekte');
        expect(glocke()).toHaveAttribute('aria-expanded', 'true');

        const aufgaben = within(f.getByRole('region', { name: 'Zu tun' }));
        expect(aufgaben.getByText('Anruf 3')).toBeInTheDocument();
        expect(aufgaben.queryByText('Anruf 4')).toBeNull();
        expect(aufgaben.getByRole('link', { name: /RE-2026-014/ })).toHaveTextContent('Dringend');
        expect(aufgaben.getByRole('link', { name: '3 weitere' })).toHaveAttribute('href', '/benachrichtigungen');
        // Ohne Ziel (Sicherung) führt die Zeile zur Seite, dort steht der ganze Text.
        expect(aufgaben.getByRole('link', { name: /Sicherung fehlgeschlagen/ })).toHaveAttribute('href', '/benachrichtigungen?thema=betrieb');

        const neu = within(f.getByRole('region', { name: 'Neuigkeiten' }));
        expect(neu.getAllByRole('link').map(l => [l.textContent, l.getAttribute('href')])).toEqual([
            ['12 ungelesene E-Mails', '/emails'], ['2 neue Lieferscheine', '/lieferanten'],
        ]);
        expect(f.getByRole('link', { name: 'Alle anzeigen' })).toHaveAttribute('href', '/benachrichtigungen');
    });

    it('Klick auf eine Aufgabe springt hin, schließt das Fenster und hakt nichts ab', async () => {
        stubbeApi(VOLL);
        renderBell();
        const f = await oeffne();
        fireEvent.click(f.getByRole('link', { name: /RE-2026-014/ }));
        expect(screen.getByTestId('ort')).toHaveTextContent('/offeneposten?tab=ausgang&dokumentId=5');
        expect(screen.queryByRole('dialog')).toBeNull();
        expect(methoden().every(m => m === 'GET')).toBe(true);
    });

    it('bleibt nach Browser-Zurück zu', async () => {
        stubbeApi(VOLL);
        renderBell();
        const f = await oeffne();
        fireEvent.click(f.getByRole('link', { name: /RE-2026-014/ }));
        fireEvent.click(screen.getByRole('button', { name: 'Browser-Zurück' }));
        expect(screen.getByTestId('ort').textContent).toBe('/projekte');
        expect(screen.queryByRole('dialog')).toBeNull();
        expect(glocke()).toHaveAttribute('aria-expanded', 'false');
    });

    it('jeder andere Seitenwechsel schließt es auch, vor und zurück', async () => {
        stubbeApi(VOLL);
        renderBell();
        await oeffne();
        fireEvent.click(screen.getByRole('button', { name: 'Weiterleitung' }));
        expect(screen.queryByRole('dialog')).toBeNull();
        fireEvent.click(screen.getByRole('button', { name: 'Browser-Zurück' }));
        expect(screen.queryByRole('dialog')).toBeNull();
        fireEvent.click(glocke());
        expect(fenster()).toBeInTheDocument();
    });

    it('Fokus geht ins Fenster, Escape schließt und gibt ihn der Glocke zurück', async () => {
        stubbeApi(VOLL);
        renderBell();
        await oeffne();
        expect(fenster()).toHaveFocus();
        fireEvent.keyDown(document.activeElement!, { key: 'Escape' });
        expect(screen.queryByRole('dialog')).toBeNull();
        expect(glocke()).toHaveFocus();
        expect(glocke()).toHaveAttribute('aria-expanded', 'false');
    });

    it('zweiter Klick auf die Glocke und Klick auf leere Fläche schließen', async () => {
        stubbeApi(VOLL);
        renderBell();
        await oeffne();
        fireEvent.mouseDown(glocke());
        fireEvent.click(glocke());
        expect(screen.queryByRole('dialog')).toBeNull();

        fireEvent.click(glocke());
        fireEvent.mouseDown(screen.getByText('Fläche'));
        expect(screen.queryByRole('dialog')).toBeNull();
        expect(glocke()).toHaveFocus();
    });

    it('Klick auf einen anderen Knopf und Weitertabben schließen, ohne den Fokus zurückzuholen', async () => {
        stubbeApi(VOLL);
        renderBell();
        await oeffne();
        const daneben = screen.getByRole('button', { name: 'Daneben' });
        fireEvent.mouseDown(daneben);
        expect(screen.queryByRole('dialog')).toBeNull();
        expect(glocke()).not.toHaveFocus();

        fireEvent.click(glocke());
        act(() => daneben.focus());
        expect(screen.queryByRole('dialog')).toBeNull();
        expect(daneben).toHaveFocus();
    });

    it('Laden, Fehler mit „Neu laden“ und leer sehen verschieden aus', async () => {
        stubbeApi(500, 500, zahlen(0, 0));
        renderBell();
        fireEvent.click(glocke());
        expect(within(fenster()).getByRole('status', { name: 'Benachrichtigungen werden geladen' })).toBeInTheDocument();
        const fehler = await within(fenster()).findByRole('alert');
        expect(fehler).toHaveTextContent('Benachrichtigungen konnten nicht geladen werden.');
        fireEvent.click(within(fehler).getByRole('button', { name: 'Neu laden' }));
        expect(await within(fenster()).findByText('Alles erledigt.')).toBeInTheDocument();
        expect(fenster()).toHaveFocus();
    });

    it('nur Neuigkeiten: „Nichts zu tun.“ steht dabei', async () => {
        stubbeApi(zahlen(0, 2));
        renderBell();
        const f = await oeffne();
        expect(f.getByText('Nichts zu tun.')).toBeInTheDocument();
        expect(f.getByRole('link', { name: '2 ungelesene E-Mails' })).toBeInTheDocument();
    });
});
