import type {
    AbholErgebnis,
    KontaktRufnummer,
    AktenTyp,
    KontaktTyp,
    KontaktUeberblick,
    Sprachnachricht,
    SteuerberaterAuswahl,
    TelefonAnruf,
    TelefonEinstellungen,
    TelefonStatus,
    TelefonbuchStatus,
    TelefonVerbindungstest,
    WaehlTelefon,
    ZuordnenZiel,
} from './types';
import { lieferantPfad } from '../../lib/navigationPfade';
import { holeSeite, SeitenFehler, seitenAdresse } from '../../lib/holeSeite';
import type { ListenSeite } from '../../hooks/useNachladeListe';

/**
 * Alle Aufrufe der Telefon-Schnittstelle an einer Stelle.
 *
 * <p>Fehler kommen als {@link Error} mit der Meldung des Backends
 * (`{message}`) heraus, damit die Oberfläche sie direkt im Toast zeigen kann.
 * Fehlt eine Meldung, greift der übergebene Ersatztext in Handwerker-Sprache.</p>
 */

const BASIS = '/api/telefon';

const RECHT_FEHLT = 'Dafür fehlt Ihnen das Recht „Anrufe & Anrufbeantworter“.';

async function meldungAus(res: Response, ersatz: string): Promise<string> {
    if (res.status === 403) return RECHT_FEHLT;
    try {
        const text = await res.text();
        const daten = JSON.parse(text);
        if (typeof daten?.message === 'string' && daten.message.trim()) return daten.message;
    } catch {
        // Kein JSON im Körper – dann bleibt es beim Ersatztext.
    }
    return ersatz;
}

async function holeJson<T>(url: string, ersatz: string, init?: RequestInit): Promise<T> {
    const res = await fetch(url, init);
    if (!res.ok) throw new Error(await meldungAus(res, ersatz));
    return res.json() as Promise<T>;
}

function jsonInit(method: string, body?: unknown): RequestInit {
    return {
        method,
        headers: { 'Content-Type': 'application/json' },
        body: body === undefined ? undefined : JSON.stringify(body),
    };
}

/**
 * Pfad zur Kunden- bzw. Lieferantenakte. Steuerberater haben keine eigene
 * Akte (nur Firma › Steuerberater für Administratoren) – dann `null` und
 * es gibt keinen Link.
 */
export function aktenPfad(typ: KontaktTyp, id: number): string | null {
    if (typ === 'KUNDE') return `/kunden?kundeId=${encodeURIComponent(String(id))}`;
    if (typ === 'LIEFERANT') return lieferantPfad(id);
    return null;
}

const ID_PARAMETER: Record<KontaktTyp, string> = {
    KUNDE: 'kundeId',
    LIEFERANT: 'lieferantId',
    STEUERBERATER: 'steuerberaterId',
};

/** Adresse der Aufnahme – als `<audio src>` und Download-Link nutzbar. */
export function audioPfad(id: number): string {
    return `${BASIS}/sprachnachrichten/${encodeURIComponent(String(id))}/audio`;
}

export async function ladeBerechtigung(signal?: AbortSignal): Promise<boolean> {
    const res = await fetch(`${BASIS}/berechtigung`, { signal });
    if (!res.ok) return false;
    const daten = await res.json();
    return daten?.darfTelefonSehen === true;
}

export function ladeStatus(): Promise<TelefonStatus> {
    return holeJson<TelefonStatus>(`${BASIS}/status`, 'Der Telefon-Stand konnte nicht geladen werden.');
}

/** Seitengrößen der Telefon-Listen – nur hier festgelegt. */
export const ANRUFE_SEITENGROESSE = 50;
export const NACHRICHTEN_SEITENGROESSE = 25;
/** Reiter „Anrufe“ in der Kunden- bzw. Lieferantenakte: Anrufe und Nachrichten je 50. */
export const KONTAKT_SEITENGROESSE = 50;

/** Eine Seite über den gemeinsamen Lader; fehlendes Recht wie bei den übrigen Telefon-Aufrufen. */
function telefonSeite<T>(url: string, ersatz: string, signal?: AbortSignal): Promise<ListenSeite<T>> {
    return holeSeite<T>(url, ersatz, signal).catch((err: unknown) => {
        if (err instanceof SeitenFehler && err.status === 403) throw new SeitenFehler(RECHT_FEHLT, 403);
        throw err;
    });
}

export interface AnrufFilter {
    art?: string;
    nurUnbekannt?: boolean;
    /** Nur verpasste Anrufe, um die sich noch keiner gekümmert hat (wie in der Glocke). */
    nurOffen?: boolean;
    suche?: string;
    /** ISO-Tag (`2026-09-29`): nur Anrufe dieses Tages. */
    tag?: string;
    /** Nur Anrufe von Kunden, Lieferanten oder Steuerberatern. */
    kontaktart?: KontaktTyp;
    kundeId?: number;
    lieferantId?: number;
}

export function ladeAnrufe(filter: AnrufFilter, seite: number, groesse: number, signal?: AbortSignal): Promise<ListenSeite<TelefonAnruf>> {
    const url = seitenAdresse(`${BASIS}/anrufe`, {
        art: filter.art,
        nurUnbekannt: filter.nurUnbekannt,
        nurOffen: filter.nurOffen,
        suche: filter.suche,
        tag: filter.tag,
        kontaktart: filter.kontaktart,
        kundeId: filter.kundeId,
        lieferantId: filter.lieferantId,
    }, seite, groesse);
    return telefonSeite<TelefonAnruf>(url, 'Die Anrufe konnten nicht geladen werden.', signal);
}

/** Ein einzelner Anruf, z. B. für den Link aus der Glocke, wenn er nicht auf der ersten Seite steht. */
export function ladeAnruf(id: number, signal?: AbortSignal): Promise<TelefonAnruf> {
    return holeJson<TelefonAnruf>(`${BASIS}/anrufe/${encodeURIComponent(String(id))}`, 'Der Anruf konnte nicht geladen werden.', { signal });
}

export interface NachrichtenFilter {
    nurNeue?: boolean;
    anrufbeantworter?: number | null;
    /** ISO-Tag (`2026-09-29`): nur Nachrichten dieses Tages. */
    tag?: string;
    kundeId?: number;
    lieferantId?: number;
}

export function ladeSprachnachrichten(filter: NachrichtenFilter, seite: number, groesse: number, signal?: AbortSignal): Promise<ListenSeite<Sprachnachricht>> {
    const url = seitenAdresse(`${BASIS}/sprachnachrichten`, {
        nurNeue: filter.nurNeue,
        anrufbeantworter: filter.anrufbeantworter,
        tag: filter.tag,
        kundeId: filter.kundeId,
        lieferantId: filter.lieferantId,
    }, seite, groesse);
    return telefonSeite<Sprachnachricht>(url, 'Die Nachrichten auf dem Anrufbeantworter konnten nicht geladen werden.', signal);
}

/** Eine einzelne Nachricht, z. B. für den Link aus der Glocke, wenn sie nicht auf der ersten Seite steht. */
export function ladeSprachnachricht(id: number, signal?: AbortSignal): Promise<Sprachnachricht> {
    return holeJson<Sprachnachricht>(`${BASIS}/sprachnachrichten/${encodeURIComponent(String(id))}`, 'Die Nachricht konnte nicht geladen werden.', { signal });
}

export async function ladeAnzahlNeueNachrichten(signal?: AbortSignal): Promise<number> {
    const res = await fetch(`${BASIS}/sprachnachrichten/anzahl-neu`, { signal });
    if (!res.ok) return 0;
    const daten = await res.json();
    return typeof daten?.anzahl === 'number' ? daten.anzahl : 0;
}

export function setzeAbgehoert(id: number, abgehoert: boolean): Promise<Sprachnachricht> {
    return holeJson<Sprachnachricht>(
        `${BASIS}/sprachnachrichten/${id}`,
        abgehoert ? 'Die Nachricht konnte nicht als abgehört markiert werden.' : 'Die Nachricht konnte nicht wieder als neu markiert werden.',
        jsonInit('PATCH', { abgehoert }));
}

/** Genau eins von kundeId/lieferantId/steuerberaterId ist gesetzt. */
export interface ZuordnenDaten {
    kundeId: number | null;
    lieferantId: number | null;
    steuerberaterId: number | null;
    nummerMerken: boolean;
    /** Nur bei Steuerberatern: Nummer bei diesem Ansprechpartner als Telefon eintragen. */
    ansprechpartnerId: number | null;
}

/**
 * Zuordnen-Daten für einen gewählten Kontakt. Mit `ansprechpartnerId` landet die
 * Nummer beim Ansprechpartner der Kanzlei – dafür muss `nummerMerken` gesetzt sein.
 */
export function zuordnenDaten(typ: KontaktTyp, id: number, nummerMerken: boolean, ansprechpartnerId: number | null = null): ZuordnenDaten {
    return {
        kundeId: typ === 'KUNDE' ? id : null,
        lieferantId: typ === 'LIEFERANT' ? id : null,
        steuerberaterId: typ === 'STEUERBERATER' ? id : null,
        nummerMerken,
        ansprechpartnerId: typ === 'STEUERBERATER' ? ansprechpartnerId : null,
    };
}

/** Kanzleien mit ihren Ansprechpartnern zur Auswahl beim Zuordnen (es sind nur wenige). */
export function ladeSteuerberaterAuswahl(signal?: AbortSignal): Promise<SteuerberaterAuswahl[]> {
    return holeJson<SteuerberaterAuswahl[]>(`${BASIS}/steuerberater`, 'Die Steuerberater konnten nicht geladen werden.', { signal });
}

function zuordnungsPfad(ziel: ZuordnenZiel): string {
    return ziel.art === 'anruf'
        ? `${BASIS}/anrufe/${ziel.id}/zuordnung`
        : `${BASIS}/sprachnachrichten/${ziel.id}/zuordnung`;
}

export function ordneZu<T extends TelefonAnruf | Sprachnachricht>(ziel: ZuordnenZiel, daten: ZuordnenDaten): Promise<T> {
    return holeJson<T>(zuordnungsPfad(ziel), 'Der Kontakt konnte nicht zugeordnet werden.', jsonInit('POST', daten));
}

export function hebeZuordnungAuf<T extends TelefonAnruf | Sprachnachricht>(ziel: ZuordnenZiel): Promise<T> {
    return holeJson<T>(zuordnungsPfad(ziel), 'Die Zuordnung konnte nicht aufgehoben werden.', jsonInit('DELETE'));
}

export function holeJetztAb(): Promise<AbholErgebnis> {
    return holeJson<AbholErgebnis>(`${BASIS}/abholen`, 'Die Anrufe konnten nicht von der FRITZ!Box abgeholt werden.', jsonInit('POST'));
}

// ── Zurückrufen ────────────────────────────────────────────────────────

/** Fehler beim Anrufen – mit HTTP-Status, damit die Oberfläche z. B. bei 400 die Telefon-Auswahl neu anbieten kann. */
export class AnrufenFehler extends Error {
    readonly status: number;

    constructor(message: string, status: number) {
        super(message);
        this.name = 'AnrufenFehler';
        this.status = status;
    }
}

/** Telefone der FRITZ!Box, die beim Zurückrufen zuerst klingeln können. */
export function ladeWaehlTelefone(signal?: AbortSignal): Promise<WaehlTelefon[]> {
    return holeJson<WaehlTelefon[]>(`${BASIS}/telefone`, 'Die Telefone der FRITZ!Box konnten nicht geladen werden.', { signal });
}

/**
 * Zurückrufen: Erst klingelt `telefon`, nach dem Abnehmen wählt die FRITZ!Box
 * `nummer`. Die Nummer geht so weg, wie sie angezeigt wird – der Server
 * bereinigt sie selbst.
 */
export async function rufeAn(telefon: string, nummer: string): Promise<void> {
    const res = await fetch(`${BASIS}/anrufen`, jsonInit('POST', { telefon, nummer }));
    if (!res.ok) throw new AnrufenFehler(await meldungAus(res, 'Der Anruf konnte nicht gestartet werden.'), res.status);
}

export async function ladeKontaktRufnummern(typ: AktenTyp, id: number, signal?: AbortSignal): Promise<KontaktRufnummer[]> {
    const param = typ === 'KUNDE' ? 'kundeId' : 'lieferantId';
    const res = await fetch(`${BASIS}/kontakt-rufnummern?${param}=${encodeURIComponent(String(id))}`, { signal });
    if (!res.ok) return [];
    const daten = await res.json();
    return Array.isArray(daten) ? daten : [];
}

/** Adresse, Ansprechpartner, Projekte und Anfragen des Anrufers für das Anruf-Fenster. */
export function ladeKontaktUeberblick(typ: KontaktTyp, id: number, signal?: AbortSignal): Promise<KontaktUeberblick> {
    const param = ID_PARAMETER[typ];
    return holeJson<KontaktUeberblick>(
        `${BASIS}/kontakt-ueberblick?${param}=${encodeURIComponent(String(id))}`,
        'Projekte und Anfragen konnten nicht geladen werden.', { signal });
}

export async function loescheKontaktRufnummer(id: number): Promise<void> {
    const res = await fetch(`${BASIS}/kontakt-rufnummern/${id}`, { method: 'DELETE' });
    if (!res.ok) throw new Error(await meldungAus(res, 'Die Rufnummer konnte nicht entfernt werden.'));
}

// ── Nur für Administratoren ────────────────────────────────────────────

export function ladeEinstellungen(): Promise<TelefonEinstellungen> {
    return holeJson<TelefonEinstellungen>(`${BASIS}/einstellungen`, 'Die Telefon-Einstellungen konnten nicht geladen werden.');
}

export interface EinstellungenSpeichern {
    aktiv: boolean;
    host: string;
    benutzer: string;
    /** null = unverändert lassen. */
    passwort: string | null;
    geschaeftsnummern: string[];
    anrufbeantworter: { index: number; name: string }[];
    aufbewahrungAnrufeMonate: number;
    aufbewahrungSprachnachrichtenMonate: number;
}

export function speichereEinstellungen(daten: EinstellungenSpeichern): Promise<TelefonEinstellungen> {
    return holeJson<TelefonEinstellungen>(`${BASIS}/einstellungen`, 'Die Telefon-Einstellungen konnten nicht gespeichert werden.', jsonInit('PUT', daten));
}

export function testeVerbindung(daten: { host?: string; benutzer?: string; passwort?: string }): Promise<TelefonVerbindungstest> {
    return holeJson<TelefonVerbindungstest>(`${BASIS}/einstellungen/test`, 'Die Verbindung zur FRITZ!Box konnte nicht geprüft werden.', jsonInit('POST', daten));
}

export function holeAeltereNach(tage: number): Promise<AbholErgebnis> {
    return holeJson<AbholErgebnis>(
        `${BASIS}/admin/nachholen?tage=${encodeURIComponent(String(tage))}`,
        'Ältere Anrufe konnten nicht nachgeholt werden.', jsonInit('POST'));
}

// ── FRITZ!Box-Telefonbuch (nur Administratoren) ─────────────────────────

const TELEFONBUCH = `${BASIS}/einstellungen/telefonbuch`;

export function ladeTelefonbuchStatus(): Promise<TelefonbuchStatus> {
    return holeJson<TelefonbuchStatus>(TELEFONBUCH, 'Der Stand des FRITZ!Box-Telefonbuchs konnte nicht geladen werden.');
}

export function schalteTelefonbuch(aktiv: boolean): Promise<TelefonbuchStatus> {
    return holeJson<TelefonbuchStatus>(TELEFONBUCH, 'Die Einstellung konnte nicht gespeichert werden.', jsonInit('PUT', { aktiv }));
}

/** Startet den Abgleich (bzw. eine offene Löschung) im Hintergrund; Antwort ist der Stand mit „läuft“. */
export function gleicheTelefonbuchAb(): Promise<TelefonbuchStatus> {
    return holeJson<TelefonbuchStatus>(`${TELEFONBUCH}/abgleichen`,
        'Das FRITZ!Box-Telefonbuch konnte nicht abgeglichen werden.', jsonInit('POST'));
}
