import { apiAnfrage, KEINE_VERBINDUNG, leseFehlermeldung } from '../../lib/apiFehler';
import { formatDatum } from '../../lib/datum';
import { formatEur } from '../../lib/dezimalZahl';
import { pruefeEuroUeberNull } from './euroBetrag';

/**
 * Minijob-Grenzen (Firma → Lohn-Stammdaten): reine Regeln und Server-Aufrufe.
 * Gebraucht von der Karte „Minijob-Grenze“ und der Lohnart-Karte im Mitarbeiter.
 */

export interface MinijobGrenze {
    id: number;
    /** ISO-Datum, ab dem der Betrag gilt, z. B. `2026-01-01`. */
    gueltigAb: string;
    betragMonat: number;
}

export interface MinijobGrenzeAnfrage {
    gueltigAb: string;
    betragMonat: number;
}

export interface MinijobGrenzeEntwurf {
    id?: number;
    gueltigAb: string;
    betrag: string;
}

const API = '/api/lohn-stammdaten/minijob-grenzen';

/** Neueste Grenze, die am Stichtag (ISO) schon gilt, sonst `null`. */
export function gueltigeGrenze(grenzen: MinijobGrenze[], stichtag: string): MinijobGrenze | null {
    return grenzen
        .filter(g => g.gueltigAb <= stichtag)
        .reduce<MinijobGrenze | null>((beste, g) => (!beste || g.gueltigAb > beste.gueltigAb ? g : beste), null);
}

/** Prüft den Entwurf vor dem Speichern mit denselben Meldungen wie der Server. */
export function pruefeGrenzeEntwurf(entwurf: MinijobGrenzeEntwurf):
    { ok: true; anfrage: MinijobGrenzeAnfrage } | { ok: false; meldung: string } {
    if (!entwurf.gueltigAb) return { ok: false, meldung: 'Bitte ein Datum angeben.' };
    const betrag = pruefeEuroUeberNull(entwurf.betrag, { name: 'den Betrag', zuKlein: 'Der Betrag muss über 0 € liegen.' });
    if (!betrag.ok) return betrag;
    return { ok: true, anfrage: { gueltigAb: entwurf.gueltigAb, betragMonat: betrag.betrag } };
}

/** Text der Lösch-Rückfrage: nennt Datum, Betrag und was danach gilt. */
export function grenzeLoeschenText(grenze: MinijobGrenze): string {
    return `Die Minijob-Grenze ab ${formatDatum(grenze.gueltigAb)} (${formatEur(grenze.betragMonat)} im Monat) wird gelöscht. `
        + 'Ab diesem Datum gilt dann wieder die Grenze davor. Das lässt sich nicht rückgängig machen.';
}

/** Hinweis unter der Minijob-Frage, mit der heute gültigen Grenze, wenn sie bekannt ist. */
export function minijobFrageHinweis(betragMonat: number | null): string {
    const grund = 'Minijobs zahlen pauschal Sozialversicherung, der Mitarbeiter zahlt selbst nichts ein.';
    return betragMonat == null ? grund : `${grund} Zurzeit ${formatEur(betragMonat)} im Monat.`;
}

/** Der Benutzer darf die Lohn-Stammdaten nicht lesen (403). Kein Fehler für den Nutzer. */
export class KeinZugriffFehler extends Error {
    constructor() {
        super('Keine Berechtigung für die Lohn-Stammdaten.');
        this.name = 'KeinZugriffFehler';
    }
}

export async function ladeMinijobGrenzen(signal?: AbortSignal): Promise<MinijobGrenze[]> {
    const ersatz = 'Die Minijob-Grenzen konnten nicht geladen werden.';
    let res: Response;
    try {
        res = await fetch(API, { signal });
    } catch (err) {
        if (signal?.aborted) throw err;
        throw new Error(KEINE_VERBINDUNG, { cause: err });
    }
    if (res.status === 403) throw new KeinZugriffFehler();
    if (!res.ok) throw new Error(await leseFehlermeldung(res, ersatz));
    return res.json() as Promise<MinijobGrenze[]>;
}

export async function speichereMinijobGrenze(anfrage: MinijobGrenzeAnfrage, id?: number): Promise<void> {
    await apiAnfrage(id == null ? API : `${API}/${encodeURIComponent(String(id))}`, {
        method: id == null ? 'POST' : 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(anfrage),
    }, 'Die Minijob-Grenze konnte nicht gespeichert werden.');
}

export async function loescheMinijobGrenze(id: number): Promise<void> {
    await apiAnfrage(`${API}/${encodeURIComponent(String(id))}`, { method: 'DELETE' }, 'Die Minijob-Grenze konnte nicht gelöscht werden.');
}
