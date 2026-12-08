import { holeSeite, seitenAdresse, SeitenFehler } from '../../../lib/holeSeite';
import { KEINE_VERBINDUNG, leseFehlermeldung } from '../../../lib/apiFehler';
import type { ListenSeite } from '../../../hooks/useNachladeListe';
import type { FesteKostenDto, FesteKostenEingabe, VorschlaegeAntwort } from './festeKostenTypen';

/** Server-Aufrufe für feste Kosten. Fehler kommen als {@link SeitenFehler} mit Meldung und Status (409 = Versionskonflikt). */

const PFAD = '/api/feste-kosten';
export const FESTE_KOSTEN_SEITENGROESSE = 50;

export function ladeFesteKostenSeite(seite: number, signal: AbortSignal, groesse = FESTE_KOSTEN_SEITENGROESSE): Promise<ListenSeite<FesteKostenDto>> {
    return holeSeite<FesteKostenDto>(seitenAdresse(PFAD, {}, seite, groesse), 'Die festen Kosten konnten nicht geladen werden.', signal);
}

/** Gibt es überhaupt schon feste Kosten? Eine Seite mit einem Eintrag reicht dafür. */
export async function ladeFesteKostenAnzahl(signal: AbortSignal): Promise<number> {
    return (await ladeFesteKostenSeite(0, signal, 1)).gesamt;
}

async function anfrage<T>(url: string, init: RequestInit, ersatz: string): Promise<T> {
    let res: Response;
    try {
        res = await fetch(url, init);
    } catch (err) {
        if (err instanceof DOMException && err.name === 'AbortError') throw err;
        throw new SeitenFehler(KEINE_VERBINDUNG, 0);
    }
    if (!res.ok) throw new SeitenFehler(await leseFehlermeldung(res, ersatz), res.status);
    return (res.status === 204 ? undefined : await res.json()) as T;
}

export async function ladeFesteKostenSumme(signal: AbortSignal): Promise<number> {
    const daten = await anfrage<{ jeMonatAktuell: number }>(`${PFAD}/summe`, { signal }, 'Die Summe der festen Kosten konnte nicht geladen werden.');
    return daten.jeMonatAktuell;
}

export function ladeVorschlaege(signal: AbortSignal): Promise<VorschlaegeAntwort> {
    return anfrage<VorschlaegeAntwort>(`${PFAD}/vorschlaege`, { signal }, 'Die Vorschläge des Steuerberaters konnten nicht geladen werden.');
}

export function speichereFesteKosten(eingabe: FesteKostenEingabe, id: number | null): Promise<FesteKostenDto> {
    return anfrage<FesteKostenDto>(id === null ? PFAD : `${PFAD}/${id}`, {
        method: id === null ? 'POST' : 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(eingabe),
    }, `„${eingabe.bezeichnung}“ konnte nicht gespeichert werden.`);
}

export function loescheFesteKosten(id: number, bezeichnung: string): Promise<void> {
    return anfrage<void>(`${PFAD}/${id}`, { method: 'DELETE' }, `„${bezeichnung}“ konnte nicht gelöscht werden.`);
}
