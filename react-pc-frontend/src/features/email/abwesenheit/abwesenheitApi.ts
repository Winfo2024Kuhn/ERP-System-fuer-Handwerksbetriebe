import type { ListenSeite } from '../../../hooks/useNachladeListe';
import { apiJson } from '../../../lib/apiFehler';
import { holeSeite, seitenAdresse } from '../../../lib/holeSeite';

/** Aufrufe rund um automatische Antworten bei Abwesenheit. Fehler kommen als `Error` mit einem Satz für den Toast. */

const BASIS = '/api/email/abwesenheit';
const SEITENGROESSE = 25;

/** Rechnet immer der Server: Er kennt den heutigen Tag des Betriebs, der letzte Tag zählt ganz mit. */
export type AbwesenheitStatus = 'AUS' | 'GEPLANT' | 'AKTIV' | 'ABGELAUFEN';

export interface Postfach {
    id: number;
    emailAdresse: string;
    anzeigename: string;
}

export interface Zeitraum {
    /** ISO-Datum, erster Tag. */
    von: string;
    /** ISO-Datum, letzter Tag. */
    bis: string;
}

export interface Abwesenheit extends Zeitraum {
    id: number;
    aktiv: boolean;
    status: AbwesenheitStatus;
    betreff: string;
    /** HTML mit Platzhaltern oder alter Klartext. */
    nachricht: string;
    signaturAnhaengen: boolean;
}

export interface Vorschlag {
    betreff: string;
    nachricht: string;
}

/** `ANTWORTET_NICHT`: Das Postfach ist da, verschickt aber keine automatischen Antworten. */
type PostfachHinweis = 'KEIN_POSTFACH' | 'ANTWORTET_NICHT';

export interface PersonAbwesenheit {
    profilId: number;
    name: string;
    postfach: Postfach | null;
    postfachHinweis: PostfachHinweis | null;
    /** Andere Benutzer desselben Postfachs. */
    mitbenutzer: string[];
    /** Laufende und künftige, auch ausgeschaltete. */
    eintraege: Abwesenheit[];
    vergangeneAnzahl: number;
    signaturHtml: string | null;
    vorschlag: Vorschlag;
    firmenurlaub: (Zeitraum & { status: 'GEPLANT' | 'AKTIV' }) | null;
}

export interface BenutzerZeile {
    profilId: number;
    name: string;
    emailAdresse: string | null;
    postfachHinweis: PostfachHinweis | null;
    naechste: (Zeitraum & { status: 'GEPLANT' | 'AKTIV' }) | null;
}

export interface BetriebsAbwesenheit extends Abwesenheit {
    titel: string;
    allePostfaecher: boolean;
    /** Leer und `allePostfaecher=false`: alter Eintrag, gilt für das Standard-Konto. */
    postfaecher: Postfach[];
}

export interface BetriebVorgaben {
    allePostfaecherErlaubt: boolean;
    postfaecher: Postfach[];
    signaturHtml: string | null;
    vorschlag: Vorschlag;
}

export interface AbwesenheitAnfrage extends Zeitraum {
    id: number | null;
    aktiv: boolean;
    betreff: string | null;
    nachricht: string;
    signaturAnhaengen: boolean;
}

export interface BetriebAnfrage extends AbwesenheitAnfrage {
    titel: string | null;
    allePostfaecher: boolean;
    postfachIds: number[];
}

/** Eigene Abwesenheit oder die eines anderen Benutzers (Profil-Id, nur Admins). */
export type AbwesenheitZiel = 'meine' | number;

const LADE_FEHLER = 'Abwesenheit konnte nicht geladen werden.';
const SPEICHER_FEHLER = 'Abwesenheit konnte nicht gespeichert werden.';
export const LOESCH_FEHLER = 'Abwesenheit konnte nicht gelöscht werden.';

const personPfad = (ziel: AbwesenheitZiel) => (ziel === 'meine' ? `${BASIS}/meine` : `${BASIS}/benutzer/${encodeURIComponent(ziel)}`);

const sende = <T,>(url: string, body: unknown) =>
    apiJson<T>(url, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) }, SPEICHER_FEHLER);

export const ladePerson = (ziel: AbwesenheitZiel, signal?: AbortSignal) =>
    apiJson<PersonAbwesenheit>(personPfad(ziel), { signal }, LADE_FEHLER);

export const speicherePerson = (ziel: AbwesenheitZiel, body: AbwesenheitAnfrage) => sende<Abwesenheit>(personPfad(ziel), body);

export const personLoeschUrl = (ziel: AbwesenheitZiel, id: number) => `${personPfad(ziel)}/${encodeURIComponent(id)}`;

export const ladeVergangene = (ziel: AbwesenheitZiel, seite: number, signal?: AbortSignal): Promise<ListenSeite<Abwesenheit>> =>
    holeSeite(seitenAdresse(`${personPfad(ziel)}/vergangene`, {}, seite, SEITENGROESSE), 'Frühere Abwesenheiten konnten nicht geladen werden.', signal);

export const ladeBenutzer = (suche: string, seite: number, signal?: AbortSignal): Promise<ListenSeite<BenutzerZeile>> =>
    holeSeite(seitenAdresse(`${BASIS}/benutzer`, { suche }, seite, SEITENGROESSE), 'Benutzer konnten nicht geladen werden.', signal);

export const ladeBetrieb = (seite: number, signal?: AbortSignal): Promise<ListenSeite<BetriebsAbwesenheit>> =>
    holeSeite(seitenAdresse(`${BASIS}/betrieb`, {}, seite, SEITENGROESSE), 'Firmenurlaub konnte nicht geladen werden.', signal);

export const ladeBetriebVorgaben = (signal?: AbortSignal) =>
    apiJson<BetriebVorgaben>(`${BASIS}/betrieb/vorgaben`, { signal }, 'Postfächer konnten nicht geladen werden.');

export const speichereBetrieb = (body: BetriebAnfrage) => sende<BetriebsAbwesenheit>(`${BASIS}/betrieb`, body);

export const betriebLoeschUrl = (id: number) => `${BASIS}/betrieb/${encodeURIComponent(id)}`;
