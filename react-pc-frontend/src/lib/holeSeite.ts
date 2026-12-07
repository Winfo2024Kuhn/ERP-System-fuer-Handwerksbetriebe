import type { ListenSeite } from '../hooks/useNachladeListe';
import { KEINE_VERBINDUNG, leseFehlermeldung } from './apiFehler';

/**
 * Gemeinsamer Lader für seitenweise Listen. Jede Liste des Servers antwortet gleich:
 * `{ eintraege, gesamt, seite, seitenGroesse }`, Parameter immer `seite` (ab 0) und `groesse`.
 * Ergebnis passt direkt in `useNachladeListe`.
 */

/** Fehlgeschlagene Seitenabfrage: Text für den Toast und HTTP-Status (z. B. 403 für „kein Recht“). */
export class SeitenFehler extends Error {
    readonly status: number;

    constructor(message: string, status: number) {
        super(message);
        this.name = 'SeitenFehler';
        this.status = status;
    }
}

type FilterWert = string | number | boolean | null | undefined;

/**
 * Adresse einer Seite: nur gesetzte Filter (leere Texte, `false`, `null` fallen weg; Texte ohne
 * Leerzeichen am Rand), dahinter immer `seite` und `groesse`. Kodiert über `URLSearchParams`.
 */
export function seitenAdresse(pfad: string, filter: Record<string, FilterWert>, seite: number, groesse: number): string {
    const params = new URLSearchParams();
    for (const [name, wert] of Object.entries(filter)) {
        if (wert === null || wert === undefined || wert === false) continue;
        const text = String(wert).trim();
        if (text) params.set(name, text);
    }
    params.set('seite', String(seite));
    params.set('groesse', String(groesse));
    return `${pfad}?${params}`;
}

function istSeite(daten: unknown): daten is ListenSeite<unknown> {
    if (!daten || typeof daten !== 'object') return false;
    const { eintraege, gesamt } = daten as { eintraege?: unknown; gesamt?: unknown };
    return Array.isArray(eintraege) && typeof gesamt === 'number';
}

/**
 * Holt eine Seite. Fehler kommen als {@link SeitenFehler} mit der Meldung des Servers
 * (sonst `fehlertext`); ein Abbruch über `signal` wird unverändert weitergereicht.
 */
export async function holeSeite<T>(url: string, fehlertext: string, signal?: AbortSignal): Promise<ListenSeite<T>> {
    let res: Response;
    try {
        res = await fetch(url, { signal });
    } catch (err) {
        if (err instanceof DOMException && err.name === 'AbortError') throw err;
        throw new SeitenFehler(KEINE_VERBINDUNG, 0);
    }
    if (!res.ok) throw new SeitenFehler(await leseFehlermeldung(res, fehlertext), res.status);
    const daten: unknown = await res.json().catch(() => null);
    if (!istSeite(daten)) throw new SeitenFehler(fehlertext, res.status);
    return { eintraege: daten.eintraege as T[], gesamt: daten.gesamt };
}
