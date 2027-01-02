import type { Page, Route } from '@playwright/test';

/**
 * Nachgebauter Server für Glocke und Seite „Benachrichtigungen“: merkt sich
 * Weggeklicktes, nimmt es mit „zuruecknehmen“ wieder auf und zählt selbst.
 * Nur Dummy-Daten (DSGVO).
 */

export interface Meldung {
    id: string;
    type: string;
    title: string;
    subtitle: string;
    timestamp: string;
    link: string;
    art: 'ZU_TUN' | 'NEUIGKEIT';
    dringend: boolean;
    wegklicken: 'SPAETER' | 'ERLEDIGT' | 'GELESEN';
    /** Kategorie, zu der die Meldung zählt. */
    kategorie: string;
}

type Teil = Pick<Meldung, 'title' | 'subtitle' | 'timestamp' | 'link'> & Partial<Meldung>;

const meldung = (id: string, kategorie: string, teil: Teil): Meldung => ({
    id, type: id.split(':')[0], kategorie, art: 'NEUIGKEIT', dringend: false, wegklicken: 'GELESEN', ...teil,
});
const aufgabe = (id: string, kategorie: string, teil: Teil): Meldung => meldung(id, kategorie, { art: 'ZU_TUN', wegklicken: 'SPAETER', ...teil });

export const HEUTE = '2026-12-10';

/** Wortlaut und Reihenfolge wie vom Server (`service/benachrichtigung/`): Dringendes zuerst, sonst das Neueste. */
export const AUFGABEN: Meldung[] = [
    aufgabe('AUSGANG_UEBERFAELLIG:14', 'AUSGANG_UEBERFAELLIG', {
        title: 'RE-2026-014 überfällig', subtitle: 'Max Mustermann – seit 12 Tagen', dringend: true,
        timestamp: '2026-11-28', link: '/offeneposten?tab=ausgang&dokumentId=14',
    }),
    aufgabe('SICHERUNG:20261210-020017', 'SICHERUNG', {
        title: 'Sicherung nur teilweise', dringend: true, timestamp: `${HEUTE}T02:00:17`, link: '',
        subtitle: 'Externe Festplatte nicht gefunden. Bitte anschließen und den Rechner neu starten.\nDatenbank und Cloud-Ordner sind gesichert.',
    }),
    aufgabe('URLAUBSANTRAG:8', 'URLAUBSANTRAEGE', {
        title: 'Moritz Muster beantragt Urlaub', subtitle: '21.12.2026 bis 30.12.2026',
        timestamp: '2026-12-21', link: '/urlaubsantraege?status=OFFEN&antragId=8',
    }),
    aufgabe('VERPASSTER_ANRUF:1', 'VERPASSTE_ANRUFE', {
        title: 'Erika Mustermann', subtitle: 'Verpasst · heute 08:41', wegklicken: 'ERLEDIGT',
        timestamp: `${HEUTE}T08:41:00`, link: '/telefon/anrufe?anruf=1',
    }),
    aufgabe('WERKSTOFFZEUGNIS_PRUEFEN:42-1', 'WERKSTOFFZEUGNISSE_PRUEFEN', {
        title: 'Musterstahl GmbH – WZ-2026-9', subtitle: 'Das Zeugnis konnte nicht gelesen werden. Teile es von Hand auf.',
        timestamp: '2026-12-08T11:05:00', link: '/lieferanten?lieferantId=7&tab=dokumente&dokument=42',
    }),
    aufgabe('MONATSABSCHLUSS:2026-11', 'MONATSABSCHLUSS', {
        title: '11/2026 abschließen', subtitle: '3 Mitarbeiter noch zu prüfen',
        timestamp: '2026-11-01T00:00', link: '/monatsabschluss?jahr=2026&monat=11',
    }),
];

export const NEUIGKEITEN: Meldung[] = [
    meldung('TERMIN:123', 'TERMINE', { title: 'Aufmaß Balkon', subtitle: 'Heute 14:00', timestamp: HEUTE, link: `/kalender?date=${HEUTE}` }),
    meldung('EMAIL:456', 'EMAILS', { title: 'Anfrage Treppengeländer', subtitle: 'Von: max.mustermann@example.com', timestamp: `${HEUTE}T09:05:00`, link: '/emails/inbox/456' }),
    meldung('EMAIL:457', 'EMAILS', { title: 'Rückfrage zum Liefertermin', subtitle: 'Von: erika.mustermann@example.com', timestamp: `${HEUTE}T08:12:00`, link: '/emails/inbox/457' }),
    meldung('EMAIL:789', 'EMAILS_PROJECTS', { title: 'Pläne Hallenanbau', subtitle: 'Von: planung@example.com', timestamp: '2026-12-09T17:30:00', link: '/emails/projects/789' }),
    meldung('LIEFERSCHEIN:6', 'LIEFERSCHEINE', { title: 'LS-88240', subtitle: 'Musterstahl GmbH – von Max Mustermann', timestamp: '2026-12-09T13:40:00', link: '/lieferanten?lieferantId=7&tab=dokumente' }),
    meldung('LIEFERSCHEIN:5', 'LIEFERSCHEINE', { title: 'LS-88213', subtitle: 'Musterstahl GmbH – von Max Mustermann', timestamp: '2026-12-09T10:15:00', link: '/lieferanten?lieferantId=7&tab=dokumente' }),
];

export const OHNE_EMAILS = NEUIGKEITEN.filter(m => m.type !== 'EMAIL');

const KATEGORIEN: Record<string, { label: string; link: string }> = {
    SICHERUNG: { label: 'Sicherung', link: '' },
    EMAILS: { label: 'Ungelesene E-Mails', link: '/emails' },
    EMAILS_PROJECTS: { label: 'Projekte', link: '/emails/projects' },
    AUSGANG_UEBERFAELLIG: { label: 'Ausgangsrechnungen überfällig', link: '/offeneposten?tab=ausgang' },
    VERPASSTE_ANRUFE: { label: 'Verpasste Anrufe', link: '/telefon/anrufe?offen=1' },
    URLAUBSANTRAEGE: { label: 'Urlaubsanträge', link: '/urlaubsantraege' },
    MONATSABSCHLUSS: { label: 'Monate abschließen', link: '/monatsabschluss' },
    WERKSTOFFZEUGNISSE_PRUEFEN: { label: 'Werkstoffzeugnisse prüfen', link: '/benachrichtigungen?thema=lieferanten' },
    TERMINE: { label: 'Bevorstehende Termine', link: '/kalender' },
    LIEFERSCHEINE: { label: 'Neue Lieferscheine', link: '/lieferanten' },
};

const json = (route: Route, body: unknown, status = 200) => route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });

export interface BenachrichtigungenStub {
    /** Alles Geschriebene in Reihenfolge, z. B. `{ weg: 'erledigt', body: { ids: [...] } }`. */
    geschrieben: { weg: string; body: Record<string, string[]> }[];
    /** Solange `true`, scheitert jeder Abruf. */
    gestoert: boolean;
}

export async function stubbeBenachrichtigungen(page: Page, optionen: {
    meldungen?: Meldung[];
    /** Meldungen, die der Server nur zählt und nicht mitschickt (Neuigkeiten). */
    nichtMitgeschickt?: Record<string, number>;
} = {}): Promise<BenachrichtigungenStub> {
    const stub: BenachrichtigungenStub = { geschrieben: [], gestoert: false };
    const meldungen = optionen.meldungen ?? [...AUFGABEN, ...NEUIGKEITEN];
    const rest = optionen.nichtMitgeschickt ?? {};
    const weg = new Set<string>();
    const restIds = (kategorie: string) => Array.from({ length: rest[kategorie] ?? 0 }, (_, i) => `${kategorie.startsWith('EMAILS') ? 'EMAIL' : kategorie}:9${kategorie.length}${i}`);

    await page.clock.setFixedTime(new Date(`${HEUTE}T09:30:00`));
    await page.route('**/api/**', async route => {
        const anfrage = route.request();
        const pfad = new URL(anfrage.url()).pathname;
        if (pfad === '/api/auth/me') {
            return json(route, { id: 1, username: 'max', displayName: 'Max Mustermann', active: true, roles: ['ADMIN'], admin: true, requiresInitialSetup: false });
        }
        if (pfad.startsWith('/api/notifications/erledigt')) {
            const art = pfad.replace('/api/notifications/', '');
            const body = anfrage.postDataJSON() as Record<string, string[]>;
            stub.geschrieben.push({ weg: art, body });
            if (art === 'erledigt/kategorien') {
                const ids = body.kategorien.flatMap(k => [
                    ...meldungen.filter(m => m.kategorie === k && m.art === 'NEUIGKEIT').map(m => m.id), ...restIds(k),
                ]).filter(id => !weg.has(id));
                ids.forEach(id => weg.add(id));
                return json(route, { erledigt: ids.length, ids });
            }
            body.ids.forEach(id => (art === 'erledigt' ? weg.add(id) : weg.delete(id)));
            return route.fulfill({ status: 204 });
        }
        if (pfad === '/api/notifications/summary') {
            if (stub.gestoert) return json(route, { message: 'Fehler' }, 500);
            const offen = meldungen.filter(m => !weg.has(m.id));
            const categories = Object.entries(KATEGORIEN).map(([type, angaben]) => {
                const eigene = offen.filter(m => m.kategorie === type);
                return {
                    type, icon: '', ...angaben,
                    count: eigene.length + restIds(type).filter(id => !weg.has(id)).length,
                    zuTunCount: eigene.filter(m => m.art === 'ZU_TUN').length,
                };
            }).filter(c => c.count > 0);
            const totalCount = categories.reduce((s, c) => s + c.count, 0);
            const zuTunCount = categories.reduce((s, c) => s + c.zuTunCount, 0);
            return json(route, { totalCount, zuTunCount, neuigkeitenCount: totalCount - zuTunCount, categories, recentItems: offen });
        }
        if (pfad === '/api/emails/stats') return json(route, { inboxCount: 0, inboxTotal: 0 });
        if (pfad === '/api/emails/drafts/count') return json(route, { count: 0 });
        return json(route, []);
    });
    return stub;
}
