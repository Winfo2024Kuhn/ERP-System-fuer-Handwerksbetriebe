import { apiJson, KEINE_VERBINDUNG, leseFehlermeldung } from '../../../../lib/apiFehler';
import { holeSeite } from '../../../../lib/holeSeite';
import type { NummernBereich, NummernProtokollEintrag, NummernRegel, NummernVorschau } from './nummernTypen';

const BASIS = '/api/settings/nummern';
const PROTOKOLL_SEITE = 10;

const mitBody = (method: 'PUT' | 'POST', body: unknown): RequestInit =>
    ({ method, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) });

export async function ladeNummernRegeln(signal: AbortSignal): Promise<NummernRegel[]> {
    const ersatz = 'Die Einstellungen für die Nummern konnten nicht geladen werden.';
    const { regeln } = await apiJson<{ regeln?: NummernRegel[] }>(BASIS, { signal }, ersatz);
    if (!Array.isArray(regeln) || regeln.length === 0) throw new Error(ersatz);
    return regeln;
}

/** Der Server prüft den Entwurf und zeigt Beispiele. Verbraucht keine Nummer. */
export function holeVorschau(bereich: NummernBereich, regel: NummernRegel, signal: AbortSignal): Promise<NummernVorschau> {
    return apiJson(`${BASIS}/${bereich}/vorschau`, { ...mitBody('POST', regel), signal }, 'Die Vorschau konnte nicht geladen werden.');
}

export type SpeicherErgebnis = { regel: NummernRegel } | { fehler: string; veraltet: boolean };

/** `veraltet`: Jemand anders hat die Regel inzwischen gespeichert (409). */
export async function speichereNummernRegel(regel: NummernRegel): Promise<SpeicherErgebnis> {
    try {
        const res = await fetch(`${BASIS}/${regel.bereich}`, mitBody('PUT', regel));
        if (res.ok) return { regel: await res.json() as NummernRegel };
        return { fehler: await leseFehlermeldung(res, 'Die Nummern konnten nicht gespeichert werden.'), veraltet: res.status === 409 };
    } catch {
        return { fehler: KEINE_VERBINDUNG, veraltet: false };
    }
}

export const holeNummernProtokoll = (seite: number, signal: AbortSignal) =>
    holeSeite<NummernProtokollEintrag>(
        `${BASIS}/protokoll?${new URLSearchParams({ page: String(seite), size: String(PROTOKOLL_SEITE) })}`,
        'Die letzten Änderungen konnten nicht geladen werden.', signal);
