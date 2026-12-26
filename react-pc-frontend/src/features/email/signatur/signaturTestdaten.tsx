import type { ReactNode } from 'react';
import { render } from '@testing-library/react';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { vi } from 'vitest';
import { AuthProvider } from '../../../auth/AuthContext';
import { ConfirmProvider } from '../../../components/ui/confirm-dialog';
import { ToastProvider } from '../../../components/ui/toast';
import type { EigenePerson, PersonSignatur } from './personSignatur';
import type { AutomatischeMails, Firmenstandard, SignaturBenutzer } from './signaturApi';
import { leereSignaturDaten } from './signaturDaten';

/** Dummy-Daten und Fetch-Stub für die Signatur-Tests. Nur erfundene Namen und Adressen (DSGVO). */

const BASIS = '/api/email/signatures';
export const MAX_USER = { id: 7, displayName: 'Max Mustermann', username: 'max', active: true, roles: ['USER'], admin: false, requiresInitialSetup: false };
export const ADMIN_USER = { ...MAX_USER, id: 1, displayName: 'Erika Admin', username: 'erika', roles: ['ADMIN'], admin: true };

export const FIRMENDATEN = {
    ...leereSignaturDaten(), firma: 'Mustermann Metallbau GmbH', telefon: '0931 123456', email: 'info@example.com',
    website: 'www.mustermann-metallbau.example', adresse: 'Musterstraße 1, 12345 Musterstadt', akzentfarbe: '#7c2d12',
};

export const standard = (teil: Partial<Firmenstandard> = {}): Firmenstandard => ({
    vorhanden: true, daten: FIRMENDATEN, handyAusMitarbeiter: false, festnetzAusMitarbeiter: false,
    geaendertAm: '2026-12-12T10:15:00', geaendertVon: 'Erika Admin', version: 3, ...teil,
});
export const OHNE_STANDARD = standard({ vorhanden: false, geaendertAm: null, geaendertVon: null, version: null });

export const ohneEigene = (): EigenePerson =>
    ({ name: null, position: null, abteilung: null, telefon: null, mobil: null, email: null, fotoUrl: null });

export const personSignatur = (teil: Partial<PersonSignatur> = {}): PersonSignatur => ({
    profilId: 7, firmenstandardVorhanden: true, mitarbeiterZugewiesen: true, fotoMoeglich: true,
    vorgabe: { name: 'Max Mustermann', position: '', abteilung: 'Werkstatt', telefon: '0931 123456', mobil: '', email: 'max@example.com', fotoUrl: '' },
    eigene: ohneEigene(), html: null, ...teil,
});

export const automatisch = (teil: Partial<AutomatischeMails> = {}): AutomatischeMails => ({
    eingerichtet: true, mitFormular: true, daten: { ...FIRMENDATEN, name: 'Ihr Team von Mustermann Metallbau' }, html: '<p>Ihr Team</p>', ...teil,
});

export const BENUTZER: SignaturBenutzer[] = [
    { profilId: 1, name: 'Erika Admin', mitarbeiterZugewiesen: true, hatPosition: true, hatFoto: true, angepasst: true, email: 'erika@example.com' },
    { profilId: 7, name: 'Max Mustermann', mitarbeiterZugewiesen: true, hatPosition: false, hatFoto: true, angepasst: false, email: 'max@example.com' },
    { profilId: 9, name: 'Moritz Muster', mitarbeiterZugewiesen: false, hatPosition: false, hatFoto: false, angepasst: false, email: 'info@example.com' },
];

const AUFBAUTEN = ['klassisch-foto', 'modern-balken', 'kompakt', 'banner', 'schlicht'].map((id) => ({ id, html: `<p>${id}</p>` }));

export function antwort(body: unknown, status = 200): Response {
    return new Response(body === undefined ? null : JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

export interface StubOptionen {
    admin?: boolean;
    /** KI-Funktion in den Einstellungen aus. */
    kiAus?: boolean;
    standard?: Firmenstandard;
    person?: PersonSignatur;
    automatisch?: AutomatischeMails;
    benutzer?: SignaturBenutzer[];
    /** Antwortet vor dem Stub; `undefined` = der Stub antwortet. */
    extra?: (pfad: string, methode: string, body: Record<string, unknown> | null) => Response | undefined | Promise<Response | undefined>;
}

export function stubbeSignaturApi(optionen: StubOptionen = {}) {
    const mock = vi.fn(async (eingabe: RequestInfo | URL, init?: RequestInit) => {
        const pfad = new URL(String(eingabe), 'http://localhost').pathname;
        const methode = init?.method ?? 'GET';
        const body = init?.body ? JSON.parse(String(init.body)) as Record<string, unknown> : null;
        const extra = await optionen.extra?.(pfad, methode, body);
        if (extra) return extra;
        if (pfad === '/api/auth/me') return antwort(optionen.admin ? ADMIN_USER : MAX_USER);
        if (pfad === '/api/firma') return antwort({ firmenname: 'Mustermann Metallbau GmbH', firmenfarbe: '#7c2d12' });
        const teil = pfad.slice(BASIS.length);
        const adminTeil = /^\/(firmenstandard|automatische-mails|benutzer|eigenes-html|ki(\/|$))/.test(teil);
        if (adminTeil && !optionen.admin) return antwort({ message: 'Kein Recht' }, 403);
        if (teil === '/firmenstandard') {
            return methode === 'PUT'
                ? antwort({ standard: { ...standard(), ...body, version: 4 }, aktualisiert: 4 })
                : antwort(optionen.standard ?? standard());
        }
        if (teil === '/automatische-mails') {
            return antwort(methode === 'PUT' ? automatisch({ daten: body?.daten as AutomatischeMails['daten'] }) : optionen.automatisch ?? automatisch());
        }
        if (teil === '/benutzer') {
            const eintraege = optionen.benutzer ?? BENUTZER;
            return antwort({ eintraege, gesamt: eintraege.length, seite: 0, seitenGroesse: 25 });
        }
        if (teil === '/eigenes-html/pruefen') return antwort({ html: body?.html, hinweise: String(body?.html).includes('{{NAME}}') ? [] : ['{{NAME}} fehlt: In der Signatur steht dann kein Name.'] });
        if (teil === '/eigenes-html/aus-aufbau') return antwort({ html: `<p>${(body?.daten as { vorlage: string }).vorlage} {{NAME}}</p>` });
        if (teil === '/ki/stand') return antwort({ verfuegbar: !optionen.kiAus, bilderMoeglich: !optionen.kiAus, hinweis: optionen.kiAus ? 'Für den gewählten KI-Anbieter ist kein Schlüssel hinterlegt.' : null });
        if (teil === '/ki') return antwort({ html: `<p>{{NAME}} ${String(body?.wunsch)}</p>`, antwort: `Erledigt: ${String(body?.wunsch)}`, hinweise: [] });
        if (teil === '/layouts') return antwort(AUFBAUTEN);
        if (teil.endsWith('/vorschau')) return antwort({ html: '<p>Neue Vorschau</p>' });
        if (teil === '/meine' || /^\/benutzer\/\d+$/.test(teil)) {
            const person = optionen.person ?? personSignatur();
            return antwort(methode === 'PUT' ? { ...person, eigene: body, html: '<p>Gespeichert</p>' } : person);
        }
        return antwort({ message: 'Nicht gefunden' }, 404);
    });
    vi.stubGlobal('fetch', mock);
    return mock;
}

export function aufrufe(mock: ReturnType<typeof stubbeSignaturApi>, pfad: string, methode?: string) {
    return mock.mock.calls.filter(([eingabe, init]) =>
        new URL(String(eingabe), 'http://localhost').pathname === pfad && (!methode || (init?.method ?? 'GET') === methode));
}

export function gesendeterBody(mock: ReturnType<typeof stubbeSignaturApi>, pfad: string, methode = 'PUT'): Record<string, unknown> {
    const letzter = aufrufe(mock, pfad, methode).at(-1);
    return JSON.parse(String(letzter?.[1]?.body)) as Record<string, unknown>;
}

/** Zeigt ein Element mit allem, was die Signatur-Ansichten brauchen (Data-Router für die Verlassen-Rückfrage). */
export function zeigeMitUmgebung(element: ReactNode, adresse = '/') {
    const router = createMemoryRouter([{ path: '/', element }, { path: '*', element: <p>Andere Seite</p> }], { initialEntries: [adresse] });
    render(<ToastProvider><ConfirmProvider><AuthProvider><RouterProvider router={router} /></AuthProvider></ConfirmProvider></ToastProvider>);
    return router;
}
