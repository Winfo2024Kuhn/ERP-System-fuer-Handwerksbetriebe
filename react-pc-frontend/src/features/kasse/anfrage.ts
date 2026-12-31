import { KEINE_VERBINDUNG } from '../../lib/apiFehler';

/** Zahlen des Servers, wenn das Bargeld für eine Buchung nicht reicht. */
export interface Kassenkonflikt {
    projizierterSaldo: number;
    mindestbestand: number;
}

/**
 * Fehler aus Kasse und Belegen: ein Satz für den Nutzer (samt Rat des Servers), dazu Status
 * und Zahlen, mit denen das Fenster eine Lösung anbieten kann.
 */
export class KasseFehler extends Error {
    readonly status: number;
    readonly konflikt: Kassenkonflikt | null;
    readonly fehlbetrag: number | null;
    /** Gesperrt mit Rat des Servers, z. B. abgeschlossener Monat: Die Meldung gehört dauerhaft ans Fenster. */
    readonly gesperrt: boolean;

    constructor(message: string, status: number, konflikt: Kassenkonflikt | null = null, fehlbetrag: number | null = null, gesperrt = false) {
        super(message);
        this.name = 'KasseFehler';
        this.status = status;
        this.konflikt = konflikt;
        this.fehlbetrag = fehlbetrag;
        this.gesperrt = gesperrt;
    }
}

const satz = (wert: unknown) => typeof wert === 'string' && wert.trim() ? wert.trim() : null;
const zahl = (wert: unknown) => wert == null || !Number.isFinite(Number(wert)) ? null : Number(wert);

async function alsFehler(res: Response, ersatz: string): Promise<KasseFehler> {
    const daten = await res.json().catch(() => null) as Record<string, unknown> | null;
    // Spring antwortet bei Abstürzen mit `path` und englischem Statustext; der hilft niemandem.
    const meldung = daten && !('path' in daten && 'timestamp' in daten) ? satz(daten.message) ?? satz(daten.error) : null;
    const saldo = zahl(daten?.projizierterSaldo);
    const hinweis = satz(daten?.hinweis);
    return new KasseFehler([meldung ?? ersatz, hinweis].filter(Boolean).join(' '), res.status,
        saldo === null ? null : { projizierterSaldo: saldo, mindestbestand: zahl(daten?.mindestbestand) ?? 0 }, zahl(daten?.fehlbetrag), res.status === 409 && hinweis !== null);
}

/** JSON-Anfrage an die Kasse; jeder Fehlschlag wird ein {@link KasseFehler}, ein Abbruch bleibt ein Abbruch. */
export async function kasseJson<T>(url: string, init: RequestInit | undefined, ersatz: string): Promise<T> {
    let res: Response;
    try {
        res = await fetch(url, init);
    } catch (err) {
        if (err instanceof DOMException && err.name === 'AbortError') throw err;
        throw new KasseFehler(KEINE_VERBINDUNG, 0);
    }
    if (!res.ok) throw await alsFehler(res, ersatz);
    if (res.status === 204) return undefined as T;
    return await res.json().catch(() => undefined) as T;
}

export const alsJson = (methode: 'POST' | 'PUT', inhalt: unknown): RequestInit =>
    ({ method: methode, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(inhalt) });
