import { act, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ChartData, ChartOptions } from 'chart.js';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../components/ui/confirm-dialog';
import { ToastProvider } from '../components/ui/toast';
import { antwort, stubbeFetch } from '../features/telefon/telefonTestdaten';
import { KOSTENSTELLEN, LIEFERANTEN, LIEFERANTENKOSTEN, STATISTIKEN, WEBSITE } from '../test/erfolgsanalyseTestdaten';
import ErfolgsanalyseEditor from './ErfolgsanalyseEditor';

interface DiagrammProps { data: ChartData; options: ChartOptions }

const diagramme = vi.hoisted(() => ({ props: new Map<string, unknown>() }));

// jsdom hat kein Canvas: Jedes Diagramm wird ein Platzhalter, seine Daten und Optionen werden gemerkt.
vi.mock('react-chartjs-2', () => {
    const attrappe = (art: string) => function Diagramm(props: DiagrammProps) {
        const name = `${art}: ${props.data.datasets.map(d => d.label ?? '').join(' | ')}`;
        diagramme.props.set(name, props);
        return <div role="img" aria-label={name} />;
    };
    return { Bar: attrappe('Bar'), Line: attrappe('Line'), Doughnut: attrappe('Doughnut'), Chart: attrappe('Chart') };
});

vi.mock('../auth/AuthContext', () => ({ useOptionalAuth: () => ({ isAdmin: true }) }));

const PFADE = {
    statistiken: '/api/projekte/umsatz/statistiken',
    jahre: '/api/projekte/umsatz/lieferantenkosten-jahresuebersicht',
    lieferanten: '/api/projekte/umsatz/lieferanten-performance',
    website: '/api/website-analytics/latest',
    kostenstellen: '/api/bestellungen-uebersicht/kostenstellen/auswertung',
};
const STANDARD: Record<string, unknown> = {
    [PFADE.statistiken]: STATISTIKEN,
    [PFADE.jahre]: LIEFERANTENKOSTEN,
    [PFADE.lieferanten]: LIEFERANTEN,
    [PFADE.website]: WEBSITE,
    [PFADE.kostenstellen]: KOSTENSTELLEN,
};

/** Eigene Antworten je Pfad; alles andere kommt aus den Dummy-Daten. */
function stubbe(eigene: Record<string, () => Response | Promise<Response>> = {}) {
    return stubbeFetch(url => {
        if (eigene[url.pathname]) return eigene[url.pathname]();
        if (url.pathname in STANDARD) return antwort(STANDARD[url.pathname]);
        if (url.pathname === '/api/lohnabrechnungen/kein-lohn') return new Response(null, { status: 204 });
        return undefined;
    });
}

const abrufe = (mock: ReturnType<typeof stubbe>) => mock.mock.calls.map(([url]) => String(url));
const spinner = (container: HTMLElement) => container.querySelector('.py-12 .animate-spin.w-8');
const diagramm = (name: string) => diagramme.props.get(name) as DiagrammProps;

function zeichne() {
    return render(<ToastProvider><ConfirmProvider><ErfolgsanalyseEditor /></ConfirmProvider></ToastProvider>);
}

async function zeichneGeladen(eigene?: Parameters<typeof stubbe>[0]) {
    const mock = stubbe(eigene);
    const { container } = zeichne();
    await screen.findByRole('heading', { name: 'Regionale Verteilung' });
    return { mock, container, user: userEvent.setup() };
}

const MIT_ZUSATZ = 'Bar: Gesamtkosten (Netto €) | Muster-Lieferant 11 (Platz 11)';

/** Holt den Lieferanten auf Platz 11 über das Details-Fenster in die Grafik. */
async function holeZusatzLieferant(user: ReturnType<typeof userEvent.setup>) {
    await user.click(screen.getByRole('button', { name: 'Details' }));
    await user.click(screen.getByRole('button', { name: 'Muster-Lieferant 11 in Grafik zeigen' }));
    await user.click(screen.getByRole('button', { name: 'Schließen' }));
    expect(screen.getByRole('img', { name: MIT_ZUSATZ })).toBeInTheDocument();
}

beforeEach(() => {
    vi.useFakeTimers({ toFake: ['Date'], now: new Date('2026-11-15T10:00:00') });
    diagramme.props.clear();
});
afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
});

describe('ErfolgsanalyseEditor: Laden', () => {
    it('holt fünf Auswertungen für das laufende Jahr', async () => {
        const { mock, container } = await zeichneGeladen();

        expect(abrufe(mock)).toEqual([
            `${PFADE.statistiken}?jahr=2026`,
            PFADE.jahre,
            `${PFADE.lieferanten}?jahr=2026`,
            PFADE.website,
            `${PFADE.kostenstellen}?jahr=2026`,
        ]);
        expect(screen.getByText('Geschäftsentwicklung im Überblick für 2026')).toBeInTheDocument();
        expect(spinner(container)).toBeNull();
    });

    it('zeigt beim ersten Laden die Ladeanzeige und sperrt „Neu laden“', async () => {
        let fertig: (antwort: Response) => void = () => {};
        stubbe({ [PFADE.kostenstellen]: () => new Promise<Response>(r => { fertig = r; }) });
        const { container } = zeichne();

        expect(spinner(container)).not.toBeNull();
        expect(screen.getByRole('button', { name: 'Neu laden' })).toBeDisabled();
        expect(screen.queryByRole('heading', { name: 'Regionale Verteilung' })).toBeNull();

        await act(async () => fertig(antwort([])));
        await screen.findByRole('heading', { name: 'Regionale Verteilung' });
        expect(screen.getByRole('button', { name: 'Neu laden' })).toBeEnabled();
    });

    it('meldet, wenn die Statistik nicht kommt, und zeigt die übrigen Auswertungen trotzdem', async () => {
        await zeichneGeladen({ [PFADE.statistiken]: () => antwort({}, 500) });

        expect(screen.getByText('Die Zahlen für Umsatz und Ausgaben konnten nicht geladen werden. Bitte „Neu laden“ klicken.')).toBeInTheDocument();
        expect(screen.getByRole('heading', { name: 'Entwicklung: Umsatz' })).toBeInTheDocument();
        expect(screen.getByText('Daten fehlen')).toBeInTheDocument();
        expect(screen.getByRole('img', { name: 'Bar: Gesamtkosten (Netto €)' })).toBeInTheDocument();
    });

    it('meldet einen Verbindungsfehler und beendet die Ladeanzeige', async () => {
        const { container } = await zeichneGeladen({ [PFADE.jahre]: () => Promise.reject(new TypeError('Failed to fetch')) });

        expect(screen.getByText('Die Erfolgsanalyse konnte nicht geladen werden. Bitte Verbindung prüfen und „Neu laden“ klicken.')).toBeInTheDocument();
        expect(spinner(container)).toBeNull();
    });

    it('zeigt ohne Website-Snapshot (204) und bei einem Fehler der Website-Daten den Hinweis, ohne Meldung', async () => {
        const antworten = [new Response(null, { status: 204 }), antwort({}, 500)];
        const { user } = await zeichneGeladen({ [PFADE.website]: () => antworten.shift()! });
        expect(screen.getByText('Noch kein Website-Snapshot vorhanden')).toBeInTheDocument();

        await user.click(screen.getByRole('button', { name: 'Neu laden' }));
        expect(await screen.findByText('Noch kein Website-Snapshot vorhanden')).toBeInTheDocument();
        expect(antworten).toHaveLength(0);
        expect(screen.queryByRole('alert')).toBeNull();
    });

    it('behält Lieferantenzahlen bei einem Fehler, leert aber die Kostenstellen', async () => {
        let kaputt = false;
        const oder = (daten: unknown) => () => (kaputt ? antwort({}, 500) : antwort(daten));
        const { user } = await zeichneGeladen({
            [PFADE.jahre]: oder(LIEFERANTENKOSTEN), [PFADE.lieferanten]: oder(LIEFERANTEN), [PFADE.kostenstellen]: oder(KOSTENSTELLEN),
        });
        kaputt = true;
        await user.click(screen.getByRole('button', { name: 'Neu laden' }));

        expect(await screen.findByText('Keine Kostenstellen-Daten verfügbar')).toBeInTheDocument();
        expect(screen.getByRole('img', { name: 'Bar: Gesamtkosten (Netto €)' })).toBeInTheDocument();
        expect(screen.getByRole('img', { name: 'Chart: Bestellungen | Kosten (Netto €)' })).toBeInTheDocument();
    });
});

describe('ErfolgsanalyseEditor: Zeitraum', () => {
    it('lädt beim Monatswechsel mit Monat neu, zeigt die Ladeanzeige und vergisst den Zusatz-Lieferanten', async () => {
        const { mock, container, user } = await zeichneGeladen();
        await holeZusatzLieferant(user);
        mock.mockClear();

        let fertig = () => {};
        const warten = new Promise<void>(r => { fertig = r; });
        const alt = mock.getMockImplementation()!;
        mock.mockImplementation(async (...a) => { await warten; return alt(...a); });
        await user.click(screen.getByRole('combobox'));
        await user.click(screen.getByRole('option', { name: 'März' }));

        expect(spinner(container)).not.toBeNull();
        expect(abrufe(mock)).toEqual([
            `${PFADE.statistiken}?jahr=2026&monat=3`,
            PFADE.jahre,
            `${PFADE.lieferanten}?jahr=2026&monat=3`,
            PFADE.website,
            `${PFADE.kostenstellen}?jahr=2026&monat=3`,
        ]);
        await act(async () => fertig());
        expect(await screen.findByRole('heading', { name: 'Top 10 Lieferanten' })).toBeInTheDocument();
        await user.click(screen.getByRole('button', { name: 'Details' }));
        expect(screen.getByText(/Was du März 2026 bei welchem Lieferanten/)).toBeInTheDocument();
    });

    // Der erste Abruf (ganzes Jahr) antwortet erst, wenn der Monat schon gewählt und geladen ist.
    it.each([
        ['eine Antwort', () => antwort([{ name: 'Veralteter Lieferant', bestellungen: 1, netto: 1 }])],
        ['ein Fehler', () => Promise.reject(new TypeError('Failed to fetch'))],
    ])('verwirft %s zum vorigen Zeitraum, wenn sie zu spät kommt', async (_, spaeteAntwort) => {
        let spaet = () => {};
        const warten = new Promise<void>(r => { spaet = r; });
        let abruf = 0;
        stubbe({
            [PFADE.lieferanten]: async () => {
                abruf += 1;
                if (abruf > 1) return antwort(LIEFERANTEN);
                await warten;
                return spaeteAntwort();
            },
        });
        const { container } = zeichne();
        const user = userEvent.setup();
        await user.click(screen.getByRole('combobox'));
        await user.click(screen.getByRole('option', { name: 'März' }));
        await screen.findByRole('heading', { name: 'Regionale Verteilung' });

        await act(async () => { spaet(); await new Promise(r => setTimeout(r, 0)); });

        expect(diagramm('Bar: Gesamtkosten (Netto €)').data.labels).not.toContain('Veralteter Lieferant');
        expect(screen.queryByText(/Die Erfolgsanalyse konnte nicht geladen werden/)).toBeNull();
        expect(screen.getByRole('heading', { name: 'Entwicklung: Umsatz und was übrig bleibt' })).toBeInTheDocument();
        expect(spinner(container)).toBeNull();
    });

    it('zeigt die Ladeanzeige weiter, wenn nur die Antwort zum vorigen Zeitraum da ist', async () => {
        const fertig: (() => void)[] = [];
        stubbe({ [PFADE.website]: () => new Promise<Response>(r => { fertig.push(() => r(antwort(WEBSITE))); }) });
        const { container } = zeichne();
        const user = userEvent.setup();
        await user.click(screen.getByRole('combobox'));
        await user.click(screen.getByRole('option', { name: 'März' }));
        await waitFor(() => expect(fertig).toHaveLength(2));

        await act(async () => { fertig[0](); await new Promise(r => setTimeout(r, 0)); });
        expect(spinner(container)).not.toBeNull();

        await act(async () => fertig[1]());
        expect(await screen.findByRole('heading', { name: 'Regionale Verteilung' })).toBeInTheDocument();
    });

    it('setzt mit „Reset“ auf das laufende Jahr ohne Monat zurück', async () => {
        const { mock, user } = await zeichneGeladen();
        await user.click(screen.getByRole('combobox'));
        await user.click(screen.getByRole('option', { name: 'März' }));
        await user.click(screen.getByRole('button', { name: '2026' }));
        await user.click(screen.getByRole('button', { name: '2024' }));
        await waitFor(() => expect(abrufe(mock)).toContain(`${PFADE.statistiken}?jahr=2024&monat=3`));
        mock.mockClear();

        await user.click(screen.getByRole('button', { name: 'Reset' }));

        await waitFor(() => expect(abrufe(mock)).toContain(`${PFADE.statistiken}?jahr=2026`));
        expect(mock).toHaveBeenCalledTimes(5);
        await screen.findByRole('heading', { name: 'Regionale Verteilung' });
    });

    it.each(['Neu laden', 'Filtern'])('„%s“ holt alles neu, zeigt die Ladeanzeige und vergisst den Zusatz-Lieferanten', async knopf => {
        const { mock, container, user } = await zeichneGeladen();
        await holeZusatzLieferant(user);
        mock.mockClear();
        let fertig = () => {};
        const warten = new Promise<void>(r => { fertig = r; });
        const alt = mock.getMockImplementation()!;
        mock.mockImplementation(async (...a) => { await warten; return alt(...a); });

        await user.click(screen.getByRole('button', { name: knopf }));

        expect(spinner(container)).not.toBeNull();
        expect(mock).toHaveBeenCalledTimes(5);
        await act(async () => fertig());
        expect(await screen.findByRole('heading', { name: 'Top 10 Lieferanten' })).toBeInTheDocument();
    });

    it('lädt nach „Kein Lohn“ still nach: keine Ladeanzeige, der Zusatz-Lieferant bleibt', async () => {
        const { mock, container, user } = await zeichneGeladen();
        await holeZusatzLieferant(user);
        mock.mockClear();
        let fertig = () => {};
        const warten = new Promise<void>(r => { fertig = r; });
        const alt = mock.getMockImplementation()!;
        mock.mockImplementation(async (...a) => {
            if (String(a[0]).startsWith(PFADE.statistiken)) await warten;
            return alt(...a);
        });

        await user.click(screen.getByRole('button', { name: 'Für Max Mustermann im April 2026 keinen Lohn erwarten' }));
        await waitFor(() => expect(abrufe(mock)).toContain(`${PFADE.statistiken}?jahr=2026`));

        expect(spinner(container)).toBeNull();
        expect(screen.getByRole('img', { name: MIT_ZUSATZ })).toBeInTheDocument();
        await act(async () => fertig());
        expect(screen.getByRole('heading', { name: 'Top 10 Lieferanten + 1' })).toBeInTheDocument();
    });

    it('lädt bei „Rückgängig“ nach einem Monatswechsel den gewählten Monat, nicht den alten Zeitraum', async () => {
        const { mock, user } = await zeichneGeladen();
        await user.click(screen.getByRole('button', { name: 'Für Max Mustermann im April 2026 keinen Lohn erwarten' }));
        const rueckgaengig = await screen.findByRole('button', { name: 'Rückgängig' });
        await user.click(screen.getByRole('combobox'));
        await user.click(screen.getByRole('option', { name: 'März' }));
        await screen.findByRole('heading', { name: 'Regionale Verteilung' });
        mock.mockClear();

        await user.click(rueckgaengig);

        await waitFor(() => expect(abrufe(mock).some(url => url.startsWith(PFADE.statistiken))).toBe(true));
        expect(abrufe(mock).filter(url => url.startsWith(PFADE.statistiken))).toEqual([`${PFADE.statistiken}?jahr=2026&monat=3`]);
    });
});

describe('ErfolgsanalyseEditor: Jahresauswahl', () => {
    const jahre = () => screen.getAllByRole('button', { name: /^20\d\d$/ }).slice(1).map(b => b.textContent);

    it('zeigt die Jahre des Jahrzehnts bis nächstes Jahr und lädt das gewählte Jahr', async () => {
        const { mock, user } = await zeichneGeladen();
        await user.click(screen.getByRole('button', { name: '2026' }));

        expect(screen.getByText('2020 - 2031')).toBeInTheDocument();
        expect(jahre()).toEqual(['2020', '2021', '2022', '2023', '2024', '2025', '2026', '2027']);
        await user.click(screen.getByRole('button', { name: '2025' }));

        expect(screen.queryByText('2020 - 2031')).toBeNull();
        await waitFor(() => expect(abrufe(mock)).toContain(`${PFADE.statistiken}?jahr=2025`));
        expect(await screen.findByText('Geschäftsentwicklung im Überblick für 2025')).toBeInTheDocument();
    });

    it('blättert zurück bis 2015, springt auf das aktuelle Jahr und schließt per Knopf oder Klick daneben', async () => {
        const { user } = await zeichneGeladen();
        await user.click(screen.getByRole('button', { name: '2026' }));
        const [zurueck, vor] = within(screen.getByText('2020 - 2031').parentElement!).getAllByRole('button');
        expect(vor).toBeDisabled();
        await user.click(zurueck);
        expect(screen.getByText('2015 - 2026')).toBeInTheDocument();
        expect(zurueck).toBeDisabled();
        await user.click(screen.getByRole('button', { name: '2018' }));
        await user.click(await screen.findByRole('button', { name: '2018' }));
        await user.click(screen.getByRole('button', { name: 'Aktuelles Jahr' }));
        expect(await screen.findByText('Geschäftsentwicklung im Überblick für 2026')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Aktuelles Jahr' })).toBeNull();

        await user.click(screen.getByRole('button', { name: '2026' }));
        await user.click(screen.getByRole('button', { name: 'Schließen' }));
        expect(screen.queryByRole('button', { name: 'Aktuelles Jahr' })).toBeNull();

        await user.click(screen.getByRole('button', { name: '2026' }));
        await new Promise(r => setTimeout(r, 0));
        await user.click(screen.getByRole('heading', { name: 'Erfolgsanalyse' }));
        expect(screen.queryByRole('button', { name: 'Aktuelles Jahr' })).toBeNull();
        await screen.findByRole('heading', { name: 'Regionale Verteilung' });
    });
});

describe('ErfolgsanalyseEditor: Diagramme', () => {
    it('zeigt alle neun Diagramme mit den Zahlen aus den Antworten', async () => {
        await zeichneGeladen();

        expect(screen.getAllByRole('img').map(d => d.getAttribute('aria-label'))).toEqual([
            'Line: Umsatz netto dieses Jahr | Umsatz netto letztes Jahr | Bleibt übrig | Einkauf',
            'Doughnut: Projekte',
            'Chart: Bestellungen | Kosten (Netto €)',
            'Bar: Gesamtkosten (Netto €)',
            'Doughnut: ',
            'Bar: Dieses Jahr | Letztes Jahr',
            'Bar: Dieses Jahr | Letztes Jahr',
            'Bar: Besucher',
            'Doughnut: ',
        ]);
        expect(diagramm('Doughnut: Projekte').data.labels).toHaveLength(10);
        expect(diagramm('Chart: Bestellungen | Kosten (Netto €)').data.labels).toEqual(['2024', '2025', '2026']);
        expect(diagramm('Bar: Besucher').options.indexAxis).toBe('y');
        expect(screen.getByRole('heading', { name: 'Entwicklung: Umsatz und was übrig bleibt' })).toBeInTheDocument();
        expect(screen.getByText('62,5 %')).toBeInTheDocument();
        expect(screen.getByText('25 von 40 Projekten')).toBeInTheDocument();
    });

    it('zeigt die Website-Zahlen, höchstens acht Seiten und Ersatznamen', async () => {
        await zeichneGeladen();

        expect(screen.getByText(/Stand 14\.11\.2026 \(12\.345 Besucher gesamt\)/)).toBeInTheDocument();
        expect(screen.getByText('2.5%')).toBeInTheDocument();
        expect(screen.getByText('1.111')).toBeInTheDocument();
        const seiten = screen.getByRole('heading', { name: 'Top-Seiten' }).parentElement!;
        expect(within(seiten).getAllByRole('listitem')).toHaveLength(8);
        expect(within(seiten).getAllByRole('listitem')[0]).toHaveTextContent('/5.000');
        const staedte = screen.getByRole('heading', { name: 'Top-Städte' }).parentElement!;
        expect(within(staedte).getAllByRole('listitem').map(e => e.textContent)).toEqual(['Musterstadt(DE)640', 'Unbekannt12']);
        const browser = screen.getByRole('heading', { name: 'Browser' }).parentElement!;
        expect(within(browser).getAllByRole('listitem')[1]).toHaveTextContent('Unbekannt7');
    });

    it('hängt einen Lieferanten ab Platz 11 mit eigener Legende an und nimmt ihn wieder heraus', async () => {
        const { user } = await zeichneGeladen();
        await holeZusatzLieferant(user);

        const { data, options } = diagramm(MIT_ZUSATZ);
        expect(data.labels).toHaveLength(11);
        expect(data.datasets[1].data.at(-1)).toBe(2_000);
        expect(options.plugins?.legend).toEqual({ display: true, position: 'top' });
        expect(screen.getByRole('heading', { name: 'Top 10 Lieferanten + 1' })).toBeInTheDocument();

        await user.click(screen.getByRole('button', { name: 'Details' }));
        await user.click(screen.getByRole('button', { name: 'Muster-Lieferant 11 aus Grafik entfernen' }));
        await user.keyboard('{Escape}');
        expect(screen.queryByRole('dialog')).toBeNull();
        expect(screen.getByRole('heading', { name: 'Top 10 Lieferanten' })).toBeInTheDocument();
    });

    it('zeigt ohne Daten je Diagramm einen Hinweis', async () => {
        await zeichneGeladen({
            [PFADE.statistiken]: () => antwort({
                ...STATISTIKEN, kategorien: [], monatsUmsaetze: [], ortHeatmap: [], topKunden: [],
                konversion: { jahr: 2026, anfragenGesamt: 0, anfragenZuProjekt: 0, conversionRate: 0 },
            }),
            [PFADE.jahre]: () => antwort({ unerwartet: true }),
            [PFADE.lieferanten]: () => antwort(null),
            [PFADE.kostenstellen]: () => antwort([KOSTENSTELLEN[2]]),
            [PFADE.website]: () => antwort({ ...WEBSITE, funnel: [], devices: [], topPages: [], browsers: [], cities: [] }),
        });

        expect(screen.queryByRole('img')).toBeNull();
        expect(screen.getAllByText('Keine Daten verfügbar')).toHaveLength(5);
        expect(screen.getByText('Daten fehlen')).toBeInTheDocument();
        expect(screen.getByText('0 von 0 Projekten')).toBeInTheDocument();
        expect(screen.getByText('Keine Kostenstellen-Daten verfügbar')).toBeInTheDocument();
        expect(screen.getByText('Keine Funnel-Daten')).toBeInTheDocument();
        expect(screen.getAllByText('Keine Daten')).toHaveLength(4);
    });
});
