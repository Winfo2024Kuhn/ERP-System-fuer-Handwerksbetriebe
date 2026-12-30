import type { Page, Route } from '@playwright/test';
import { pdfDatei } from './firmendokumente';

// Dummy-Betrieb und Server für das Organigramm (DSGVO: nur Musternamen).

const ABTEILUNGEN = [{ id: 1, name: 'Büro' }, { id: 2, name: 'Konstruktion' }, { id: 3, name: 'Montage' }, { id: 4, name: 'Werkstatt' }];
const POSITIONEN = [{ id: 1, name: 'Bauleiter' }, { id: 2, name: 'Monteur' }, { id: 3, name: 'Schweißer' }, { id: 4, name: 'Technischer Zeichner' }, { id: 5, name: 'Werkstattleiter' }];

type Mensch = [name: string, abteilung: number | null, position: number | null];
const MENSCHEN: Mensch[] = [
    ['Max Mustermann', null, null], ['Erika Musterfrau', 1, null], ['Berta Beispiel', 1, null], ['Carl Beispiel', 2, 4], ['Dora Muster', 2, 4],
    ['Emil Beispiel', 3, 1], ['Frida Muster', 3, 2], ['Gustav Beispiel', 3, 2], ['Hanna Musterfrau-Beispielhausen', 3, 2], ['Ida Muster', 3, 2],
    ['Jakob Beispiel', 4, 5], ['Karla Muster', 4, 3], ['Ludwig Beispiel', 4, 3], ['Mia Muster', 4, null],
];

export const BAUSTEINE = {
    mitarbeiter: MENSCHEN.map(([name, abteilung, position], i) => ({
        id: i + 1, name, geschaeftsfuehrung: i === 0, positionId: position, positionName: POSITIONEN.find(p => p.id === position)?.name ?? null,
        abteilungen: ABTEILUNGEN.filter(a => a.id === abteilung),
    })),
    abteilungen: ABTEILUNGEN, positionen: POSITIONEN,
};

const KEINE_AENDERUNGEN = { neueMitarbeiter: [], ausgeschieden: 0, neueAbteilungen: [], entfallen: 0 };

interface KarteStub { id: string; art: string; x: number; y: number; breite: number; hoehe: number; titel: string | null; gesperrt: boolean; mitarbeiterId: number | null; abteilungId: number | null }
export interface InhaltStub { format: string; ausrichtung: string; titel: string; karten: KarteStub[]; verbindungen: { von: string; nach: string; linie: string; punkte: { x: number; y: number }[] }[] }

export interface OrganigrammServer {
    /** Gesendete Speicherstände (PUT). */
    gespeichert: { version: number; inhalt: InhaltStub; bekannt: { mitarbeiterIds: number[]; abteilungIds: number[] } }[];
    /** „GET /api/organigramm“ usw. in der Reihenfolge der Aufrufe. */
    aufrufe: string[];
    organigramm: Record<string, unknown> & { version: number; inhalt: InhaltStub | null };
    /** Was die linke Leiste beim nächsten Laden bekommt. */
    bausteine: typeof BAUSTEINE;
    /** Lehnt das nächste Speichern oder Wiederherstellen mit 409 ab. */
    konflikt: 'VERALTET' | 'BELEGT' | null;
}

/** Wie der Server: Namen kommen aus den Stammdaten dazu. */
function mitNamen(inhalt: InhaltStub): InhaltStub {
    return {
        ...inhalt,
        karten: inhalt.karten.map(k => {
            const mensch = BAUSTEINE.mitarbeiter.find(m => m.id === k.mitarbeiterId);
            return {
                ...k, stammName: mensch?.name ?? ABTEILUNGEN.find(a => a.id === k.abteilungId)?.name ?? null, stammRolle: mensch?.positionName ?? null,
                stammAbteilung: mensch?.abteilungen[0]?.name ?? null, offen: k.art === 'POSITION', stammFehlt: false,
            };
        }),
    };
}

export const karte = (id: string, x: number, y: number, mehr: Record<string, unknown> = {}): KarteStub => ({
    id, art: 'FREI', titel: `Feld ${id}`, rolle: null, mitarbeiterId: null, abteilungId: null, positionId: null, x, y, breite: 60, hoehe: 24, gesperrt: false, stil: 'SCHLICHT',
    stammName: null, stammRolle: null, stammAbteilung: null, offen: false, stammFehlt: false, ...mehr,
} as KarteStub);

function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

/** Beantwortet alles für Editor, Ansicht und Reiter „Organigramm“; Gespeichertes bleibt erhalten. */
export async function stubbeOrganigramm(page: Page, optionen: { karten?: KarteStub[]; verbindungen?: unknown[]; admin?: boolean; aenderungen?: Record<string, unknown> } = {}): Promise<OrganigrammServer> {
    const { karten, admin = true } = optionen;
    const server: OrganigrammServer = {
        gespeichert: [], aufrufe: [], bausteine: BAUSTEINE, konflikt: null,
        organigramm: {
            vorhanden: !!karten, version: karten ? 1 : 0, geaendertAm: karten ? '2026-12-28T09:15:00' : null, geaendertVon: karten ? 'Max Mustermann' : null,
            inhalt: karten ? { format: 'A3', ausrichtung: 'QUER', titel: 'Organigramm', schriftPt: 10, karten, verbindungen: optionen.verbindungen ?? [] } as InhaltStub : null,
            firma: { name: 'Mustermann Metallbau GmbH', farbe: '#500010', logoVorhanden: false }, aenderungen: { ...KEINE_AENDERUNGEN, ...optionen.aenderungen },
        },
    };
    const staende: Record<string, unknown>[] = [];
    await page.route('**/api/**', route => {
        const anfrage = route.request();
        const { pathname: pfad } = new URL(anfrage.url());
        const methode = anfrage.method();
        server.aufrufe.push(`${methode} ${pfad}`);
        if (pfad === '/api/auth/me') return json(route, { id: 1, username: 'test', displayName: 'Test Büro', active: true, roles: admin ? ['ADMIN'] : ['USER'], admin, requiresInitialSetup: false });
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/organigramm/bausteine') return json(route, server.bausteine);
        if (server.konflikt && (methode === 'PUT' || pfad.endsWith('/wiederherstellen'))) {
            const code = server.konflikt;
            server.konflikt = null;
            return json(route, { code, message: code === 'BELEGT' ? 'Das Organigramm wird gerade gespeichert. Versuch es gleich noch einmal.' : 'Jemand anderes hat das Organigramm inzwischen gespeichert.' }, 409);
        }
        if (pfad.endsWith('/pdf')) return route.fulfill({ status: 200, contentType: 'application/pdf', body: pdfDatei('organigramm.pdf').buffer });
        if (pfad === '/api/organigramm/staende') {
            if (methode === 'POST') {
                const { inhalt } = server.organigramm;
                staende.unshift({ id: staende.length + 1, nummer: staende.length + 1, erstelltAm: '2026-12-30T10:00:00', erstelltVon: 'Max Mustermann', notiz: (anfrage.postDataJSON() as { notiz: string }).notiz || null, anzahlKarten: inhalt!.karten.length, format: inhalt!.format, ausrichtung: inhalt!.ausrichtung });
                return json(route, staende[0], 201);
            }
            return json(route, { eintraege: staende, gesamt: staende.length, seite: 0, seitenGroesse: 25 });
        }
        if (/^\/api\/organigramm\/staende\/\d+$/.test(pfad)) return json(route, { ...staende[0], inhalt: server.organigramm.inhalt });
        if (pfad === '/api/organigramm') {
            if (methode === 'PUT') {
                const daten = anfrage.postDataJSON() as OrganigrammServer['gespeichert'][number];
                server.gespeichert.push(daten);
                server.organigramm = {
                    ...server.organigramm, vorhanden: true, version: daten.version + 1, inhalt: mitNamen(daten.inhalt), aenderungen: KEINE_AENDERUNGEN,
                    geaendertAm: '2026-12-30T10:00:00', geaendertVon: 'Test Büro',
                };
            }
            return json(route, server.organigramm);
        }
        if (pfad === '/api/positionen') {
            return json(route, POSITIONEN.map(p => ({ ...p, beschreibung: p.id === 5 ? 'Teilt die Werkstatt ein und prüft die Schweißnähte.' : null, anzahlMitarbeiter: BAUSTEINE.mitarbeiter.filter(m => m.positionId === p.id).length })));
        }
        return json(route, []);
    });
    return server;
}
