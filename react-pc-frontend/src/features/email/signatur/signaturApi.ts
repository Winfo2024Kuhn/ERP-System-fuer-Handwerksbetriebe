import { KEINE_VERBINDUNG, leseFehlermeldung } from '../../../lib/apiFehler';
import { holeSeite, seitenAdresse } from '../../../lib/holeSeite';
import type { ListenSeite } from '../../../hooks/useNachladeListe';
import type { EigenePerson, PersonSignatur } from './personSignatur';
import type { Musterbild } from './musterBild';
import { normalisiereDaten, type AufbauId, type SignaturDaten } from './signaturDaten';

/**
 * Aufrufe rund um Signaturen (`/api/email/signatures`). Jede Funktion wirft bei
 * einem Fehler einen `Error` mit einem Satz für den Toast, bevorzugt die
 * Meldung des Servers.
 */

const BASIS = '/api/email/signatures';
export const BENUTZER_SEITENGROESSE = 25;

export interface FirmenstandardEingabe {
    daten: SignaturDaten;
    handyAusMitarbeiter: boolean;
    festnetzAusMitarbeiter: boolean;
    /** Stand, auf dem die Eingaben beruhen; `null`, solange nichts gespeichert ist. */
    version: number | null;
}

export interface Firmenstandard extends FirmenstandardEingabe {
    vorhanden: boolean;
    geaendertAm: string | null;
    geaendertVon: string | null;
}

export interface AutomatischeMails {
    /** `false`: automatische E-Mails gehen ohne Signatur raus. */
    eingerichtet: boolean;
    /** `false`: ältere Signatur ohne Formulardaten, `daten` ist dann nur ein Vorschlag. */
    mitFormular: boolean;
    daten: SignaturDaten;
    html: string | null;
}

export interface SignaturBenutzer {
    profilId: number;
    name: string;
    mitarbeiterZugewiesen: boolean;
    hatPosition: boolean;
    hatFoto: boolean;
    /** Hat eigene Werte statt der automatischen eingetragen. */
    angepasst: boolean;
    email: string | null;
}

export interface AufbauBeispiel {
    id: AufbauId;
    html: string;
}

/** Eigene Signatur oder die eines anderen Benutzers (Profil-Id, nur Admins). */
export type SignaturZiel = 'meine' | number;

export class SignaturFehler extends Error {
    readonly status: number;

    constructor(message: string, status: number) {
        super(message);
        this.name = 'SignaturFehler';
        this.status = status;
    }
}

interface Anfrage {
    methode?: 'GET' | 'PUT' | 'POST';
    body?: unknown;
    signal?: AbortSignal;
}

async function anfrage<T>(pfad: string, fehlertext: string, { methode = 'GET', body, signal }: Anfrage = {}): Promise<T> {
    let res: Response;
    try {
        res = await fetch(`${BASIS}${pfad}`, {
            method: methode,
            signal,
            ...(body === undefined ? {} : { headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) }),
        });
    } catch (err) {
        if (err instanceof DOMException && err.name === 'AbortError') throw err;
        throw new SignaturFehler(KEINE_VERBINDUNG, 0);
    }
    if (!res.ok) {
        throw new SignaturFehler(await leseFehlermeldung(res, res.status === 403 ? 'Dafür fehlt dir die Berechtigung.' : fehlertext), res.status);
    }
    return await res.json().catch(() => { throw new SignaturFehler(fehlertext, res.status); }) as T;
}

const mitDaten = <T extends { daten: SignaturDaten }>(roh: T): T => ({ ...roh, daten: normalisiereDaten(roh.daten) });

const personPfad = (ziel: SignaturZiel) => (ziel === 'meine' ? '/meine' : `/benutzer/${encodeURIComponent(ziel)}`);

const VORSCHAU_FEHLER = 'Vorschau konnte nicht geladen werden.';

export async function ladeFirmenstandard(signal?: AbortSignal): Promise<Firmenstandard> {
    return mitDaten(await anfrage<Firmenstandard>('/firmenstandard', 'Firmenstandard konnte nicht geladen werden.', { signal }));
}

export async function speichereFirmenstandard(body: FirmenstandardEingabe): Promise<{ standard: Firmenstandard; aktualisiert: number }> {
    const antwort = await anfrage<{ standard: Firmenstandard; aktualisiert: number }>(
        '/firmenstandard', 'Firmenstandard konnte nicht gespeichert werden.', { methode: 'PUT', body },
    );
    return { ...antwort, standard: mitDaten(antwort.standard) };
}

export async function ladeAutomatischeMails(signal?: AbortSignal): Promise<AutomatischeMails> {
    return mitDaten(await anfrage<AutomatischeMails>('/automatische-mails', 'Signatur für automatische E-Mails konnte nicht geladen werden.', { signal }));
}

export async function speichereAutomatischeMails(daten: SignaturDaten): Promise<AutomatischeMails> {
    return mitDaten(await anfrage<AutomatischeMails>(
        '/automatische-mails', 'Signatur für automatische E-Mails konnte nicht gespeichert werden.', { methode: 'PUT', body: { daten } },
    ));
}

export function ladeSignaturBenutzer(seite: number, signal?: AbortSignal): Promise<ListenSeite<SignaturBenutzer>> {
    return holeSeite(seitenAdresse(`${BASIS}/benutzer`, {}, seite, BENUTZER_SEITENGROESSE), 'Benutzer konnten nicht geladen werden.', signal);
}

export function ladePersonSignatur(ziel: SignaturZiel, signal?: AbortSignal): Promise<PersonSignatur> {
    return anfrage(personPfad(ziel), 'Signatur konnte nicht geladen werden.', { signal });
}

export function speicherePersonSignatur(ziel: SignaturZiel, eigene: EigenePerson): Promise<PersonSignatur> {
    return anfrage(personPfad(ziel), 'Signatur konnte nicht gespeichert werden.', { methode: 'PUT', body: eigene });
}

export async function ladePersonVorschau(ziel: SignaturZiel, eigene: EigenePerson, signal?: AbortSignal): Promise<string> {
    return (await anfrage<{ html: string }>(`${personPfad(ziel)}/vorschau`, VORSCHAU_FEHLER, { methode: 'POST', body: eigene, signal })).html;
}

export async function ladeVorschau(daten: SignaturDaten, signal?: AbortSignal): Promise<string> {
    return (await anfrage<{ html: string }>('/vorschau', VORSCHAU_FEHLER, { methode: 'POST', body: { daten }, signal })).html;
}

/** Fünf Aufbauten mit Beispieldaten für die Auswahl. */
export function ladeAufbauten(signal?: AbortSignal): Promise<AufbauBeispiel[]> {
    return anfrage('/layouts', 'Beispiele für den Aufbau konnten nicht geladen werden.', { signal });
}

export interface GeprueftesHtml {
    /** Bereinigt: ohne Skripte und andere unsichere Teile, Platzhalter bleiben. */
    html: string;
    hinweise: string[];
}

export interface KiSchritt {
    wunsch: string;
    antwort: string;
}

export function pruefeHtml(html: string, signal?: AbortSignal): Promise<GeprueftesHtml> {
    return anfrage('/eigenes-html/pruefen', 'Das HTML konnte nicht geprüft werden.', { methode: 'POST', body: { html }, signal });
}

/** Fertigen Aufbau als HTML mit Platzhaltern, als Ausgangspunkt für eigenes HTML. */
export async function htmlAusAufbau(daten: SignaturDaten): Promise<string> {
    return (await anfrage<{ html: string }>('/eigenes-html/aus-aufbau', 'Der Aufbau konnte nicht als HTML geladen werden.', { methode: 'POST', body: { daten } })).html;
}

export interface KiStand {
    verfuegbar: boolean;
    /** Der eingestellte KI-Anbieter kann Musterbilder lesen. */
    bilderMoeglich: boolean;
    /** Grund, wenn etwas davon nicht geht. */
    hinweis: string | null;
}

export function ladeKiStand(signal?: AbortSignal): Promise<KiStand> {
    return anfrage('/ki/stand', 'Ob die KI Bilder lesen kann, ließ sich nicht prüfen.', { signal });
}

/** Lässt die KI den Aufbau ändern. Speichert nichts, auch die Musterbilder nicht. */
export function gestalteMitKi(body: { wunsch: string; daten: SignaturDaten; verlauf: KiSchritt[]; bilder: Musterbild[] }, signal?: AbortSignal): Promise<GeprueftesHtml & { antwort: string }> {
    return anfrage('/ki', 'Die KI konnte den Entwurf nicht ändern.', { methode: 'POST', body, signal });
}
