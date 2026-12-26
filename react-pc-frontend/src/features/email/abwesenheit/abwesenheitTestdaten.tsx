import { vi } from 'vitest';
import { ADMIN_USER, antwort, aufrufe, gesendeterBody, MAX_USER, zeigeMitUmgebung } from '../signatur/signaturTestdaten';
import type { Abwesenheit, BenutzerZeile, BetriebsAbwesenheit, BetriebVorgaben, PersonAbwesenheit } from './abwesenheitApi';

/** Dummy-Daten und Fetch-Stub für die Abwesenheits-Tests. Nur erfundene Namen und Adressen (DSGVO). */

export { antwort, aufrufe, gesendeterBody, zeigeMitUmgebung };

const BASIS = '/api/email/abwesenheit';

export const VORSCHLAG = {
    betreff: 'Automatische Antwort: {{subject}}',
    nachricht: '<p>Guten Tag,</p><p>vielen Dank für Ihre Nachricht. Ich bin vom {{start}} bis {{ende}} nicht erreichbar. Danach melde ich mich so schnell wie möglich bei Ihnen.</p><p>Mit freundlichen Grüßen</p>',
};

export const abwesenheit = (teil: Partial<Abwesenheit> = {}): Abwesenheit => ({
    id: 21, von: '2099-12-23', bis: '2100-01-10', aktiv: true, status: 'GEPLANT', ...VORSCHLAG, signaturAnhaengen: true, ...teil,
});

export const person = (teil: Partial<PersonAbwesenheit> = {}): PersonAbwesenheit => ({
    profilId: 7, name: 'Max Mustermann', postfach: { id: 70, emailAdresse: 'max@example.com', anzeigename: 'Max Mustermann' }, postfachHinweis: null,
    mitbenutzer: [], eintraege: [], vergangeneAnzahl: 0, signaturHtml: '<p>Max Mustermann, Metallbau</p>', vorschlag: VORSCHLAG, firmenurlaub: null, ...teil,
});

export const INFO_POSTFACH = { id: 3, emailAdresse: 'info@example.com', anzeigename: 'Musterbetrieb' };

export const betrieb = (teil: Partial<BetriebsAbwesenheit> = {}): BetriebsAbwesenheit => ({
    ...abwesenheit({ id: 50, von: '2099-12-23', bis: '2100-01-06' }), titel: 'Weihnachten', allePostfaecher: true, postfaecher: [], ...teil,
});

export const vorgaben = (teil: Partial<BetriebVorgaben> = {}): BetriebVorgaben => ({
    allePostfaecherErlaubt: true, postfaecher: [INFO_POSTFACH, { id: 4, emailAdresse: 'werkstatt@example.com', anzeigename: 'Werkstatt' }],
    signaturHtml: '<p>Ihr Team</p>', vorschlag: { ...VORSCHLAG, nachricht: '<p>Guten Tag,</p><p>vielen Dank für Ihre Nachricht. Unser Betrieb ist vom {{start}} bis {{ende}} geschlossen. Danach melden wir uns so schnell wie möglich bei Ihnen.</p><p>Mit freundlichen Grüßen</p>' }, ...teil,
});

export const BENUTZER: BenutzerZeile[] = [
    { profilId: 1, name: 'Erika Admin', emailAdresse: 'erika@example.com', postfachHinweis: null, naechste: { von: '2026-12-20', bis: '2099-01-10', status: 'AKTIV' } },
    { profilId: 7, name: 'Max Mustermann', emailAdresse: 'max@example.com', postfachHinweis: null, naechste: { von: '2099-12-23', bis: '2100-01-10', status: 'GEPLANT' } },
    { profilId: 9, name: 'Moritz Muster', emailAdresse: null, postfachHinweis: 'KEIN_POSTFACH', naechste: null },
];

export interface AbwesenheitStub {
    admin?: boolean;
    person?: PersonAbwesenheit;
    vergangene?: Abwesenheit[];
    benutzer?: BenutzerZeile[];
    betrieb?: BetriebsAbwesenheit[];
    vorgaben?: BetriebVorgaben;
    /** Antwortet vor dem Stub; `undefined` = der Stub antwortet. */
    extra?: (pfad: string, methode: string, url: URL) => Response | undefined | Promise<Response | undefined>;
}

const seite = (eintraege: unknown[]) => antwort({ eintraege, gesamt: eintraege.length, seite: 0, seitenGroesse: 25 });

/** Speichern antwortet wie der Server: mit Id und gerechnetem Status. */
const gespeichert = (body: Record<string, unknown>) =>
    antwort({ ...body, id: body.id ?? 99, betreff: body.betreff ?? VORSCHLAG.betreff, status: body.aktiv ? 'GEPLANT' : 'AUS' });

export function stubbeAbwesenheit(stub: AbwesenheitStub = {}) {
    const mock = vi.fn(async (eingabe: RequestInfo | URL, init?: RequestInit) => {
        const url = new URL(String(eingabe), 'http://localhost');
        const methode = init?.method ?? 'GET';
        const body = init?.body ? JSON.parse(String(init.body)) as Record<string, unknown> : {};
        const extra = await stub.extra?.(url.pathname, methode, url);
        if (extra) return extra;
        if (url.pathname === '/api/auth/me') return antwort(stub.admin ? ADMIN_USER : MAX_USER);
        const teil = url.pathname.startsWith(BASIS) ? url.pathname.slice(BASIS.length) : '';
        if (methode === 'DELETE') return new Response(null, { status: 204 });
        if (teil === '/betrieb/vorgaben') return antwort(stub.vorgaben ?? vorgaben(stub.admin ? {} : { allePostfaecherErlaubt: false, postfaecher: [] }));
        if (teil === '/betrieb' && methode === 'GET') return seite(stub.betrieb ?? []);
        if (teil === '/betrieb') return gespeichert({ ...body, titel: body.titel ?? 'Firmenurlaub', postfaecher: [INFO_POSTFACH].filter((p) => (body.postfachIds as number[]).includes(p.id)) });
        if (teil === '/benutzer') return seite((stub.benutzer ?? BENUTZER).filter((b) => b.name.toLowerCase().includes((url.searchParams.get('suche') ?? '').toLowerCase())));
        if (teil.endsWith('/vergangene')) return seite(stub.vergangene ?? []);
        if (teil === '/meine' || /^\/benutzer\/\d+$/.test(teil)) return methode === 'POST' ? gespeichert(body) : antwort(stub.person ?? person());
        return antwort({ message: 'Nicht gefunden' }, 404);
    });
    vi.stubGlobal('fetch', mock);
    return mock;
}
