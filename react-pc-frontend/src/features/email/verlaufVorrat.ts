import type { EmailThread } from './thread/threadTypes';

/**
 * Gemeinsamer Vorrat der E-Mail-Verläufe (`GET /api/emails/{id}/thread`, rein lesend) für das
 * E-Mail-Center und den E-Mail-Reiter. Er liegt nur im Arbeitsspeicher, nie im Browser-Speicher,
 * und gehört zur Sitzung: Abmelden, Benutzerwechsel und 401 leeren ihn. Nach jeder schreibenden
 * E-Mail-Anfrage vergisst `auth/sessionInterceptor.ts` ihn über {@link vergissNachAenderung}.
 */

/** Verlauf, `null` = Mail weg oder gesperrt (404, 403), `undefined` = Störung oder keine Verbindung. */
export type VerlaufAntwort = EmailThread | null | undefined;

/** So lange gilt ein gemerkter Verlauf als frisch; danach wird er beim Öffnen still neu geholt. */
export const FRISCH_MS = 10_000;
export const HOECHSTENS_GEMERKT = 20;
const ABGELEHNT = new Set([403, 404]);
/** Gleichzeitige Vorlade-Abrufe; ein Klick wartet nie darauf. */
export const HOECHSTENS_VORLADEN = 2;

const gemerkt = new Map<number, { verlauf: EmailThread; geladenUm: number }>();
const laufend = new Map<number, Promise<VerlaufAntwort>>();
const vorladend = new Set<Promise<VerlaufAntwort>>();
/** Nur die zuletzt angefragte Mail wartet auf einen freien Platz: Dort ruht der Zeiger. */
let wartend: number | null = null;

/** Gemerkter Verlauf, auch wenn er nicht mehr frisch ist. */
export function gemerkterVerlauf(emailId: number): EmailThread | null {
    return gemerkt.get(emailId)?.verlauf ?? null;
}

function frischerVerlauf(emailId: number): EmailThread | null {
    const eintrag = gemerkt.get(emailId);
    return eintrag && Date.now() - eintrag.geladenUm <= FRISCH_MS ? eintrag.verlauf : null;
}

function merke(emailId: number, verlauf: EmailThread, geladenUm: number): void {
    gemerkt.delete(emailId);
    gemerkt.set(emailId, { verlauf, geladenUm });
    // Eine Map behält die Reihenfolge des Einfügens: vorn steht der älteste.
    if (gemerkt.size > HOECHSTENS_GEMERKT) gemerkt.delete(gemerkt.keys().next().value!);
}

function starteAbruf(emailId: number): Promise<VerlaufAntwort> {
    const gestartetUm = Date.now();
    const abruf: Promise<VerlaufAntwort> = fetch(`/api/emails/${emailId}/thread`)
        .then(res => (res.ok ? res.json() as Promise<EmailThread> : ABGELEHNT.has(res.status) ? null : undefined))
        .catch(() => undefined)
        .then(antwort => {
            // Inzwischen vergessen (gesendet, abgemeldet …): Diese Antwort ist zu alt für den Vorrat.
            if (laufend.get(emailId) !== abruf) return antwort;
            laufend.delete(emailId);
            if (antwort) merke(emailId, antwort, gestartetUm);
            else if (antwort === null) gemerkt.delete(emailId);
            return antwort;
        });
    laufend.set(emailId, abruf);
    return abruf;
}

/** Verlauf zum Anzeigen: frisch aus dem Vorrat, sonst vom Server. Läuft schon ein Abruf, wird er geteilt. */
export function holeVerlauf(emailId: number): Promise<VerlaufAntwort> {
    const frisch = frischerVerlauf(emailId);
    if (frisch) return Promise.resolve(frisch);
    return laufend.get(emailId) ?? starteAbruf(emailId);
}

/** Immer vom Server. Vergisst alles, weil jede Mail desselben Verlaufs den alten Stand trägt. */
export function holeVerlaufNeu(emailId: number): Promise<VerlaufAntwort> {
    vergissVerlaeufe();
    return starteAbruf(emailId);
}

/** Lädt einen Verlauf auf Verdacht vor. Rückgabe: sagt ab, falls er noch auf einen freien Platz wartet. */
export function ladeVerlaufVor(emailId: number): () => void {
    if (frischerVerlauf(emailId) || laufend.has(emailId)) return () => {};
    if (vorladend.size >= HOECHSTENS_VORLADEN) {
        wartend = emailId;
        return () => { if (wartend === emailId) wartend = null; };
    }
    const abruf = starteAbruf(emailId);
    vorladend.add(abruf);
    void abruf.then(() => {
        // Schon vergessen: Der Platz ist längst frei.
        if (!vorladend.delete(abruf)) return;
        const naechste = wartend;
        wartend = null;
        if (naechste !== null) ladeVerlaufVor(naechste);
    });
    return () => {};
}

/** Leert den Vorrat; noch laufende Antworten landen nicht mehr darin. */
export function vergissVerlaeufe(): void {
    gemerkt.clear();
    laufend.clear();
    vorladend.clear();
    wartend = null;
}

/** E-Mail-Schnittstelle und Mail an einen Lieferanten. */
const AENDERT_VERLAEUFE = /^\/api\/(?:emails\/|lieferanten\/\d+\/emails$|anfragen\/\d+\/zugang$)/;
const NUR_KENNZEICHEN = /\/(?:mark-read|mark-all-read|toggle-star)$/;

/**
 * Nach einer Anfrage an den Server: Hat sie an E-Mails etwas geändert (senden, Entwurf, zuordnen,
 * löschen, verschieben), stimmt kein gemerkter Verlauf mehr sicher. Gelesen und Stern zeigt der Verlauf nicht.
 */
export function vergissNachAenderung(pfad: string, methode: string): void {
    if (/^(?:GET|HEAD)$/i.test(methode)) return;
    if (!AENDERT_VERLAEUFE.test(pfad) || NUR_KENNZEICHEN.test(pfad)) return;
    vergissVerlaeufe();
}

if (typeof window !== 'undefined') window.addEventListener('auth:session-expired', vergissVerlaeufe);
