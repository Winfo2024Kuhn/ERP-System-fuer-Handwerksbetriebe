import { apiJson } from '../../lib/apiFehler';
import type {
    EinstellungenAnfrage, StundensatzErgebnis, UebernahmeErgebnis, ZusatzkostenAnfrage,
} from './stundensatzTypen';

/**
 * Server-Aufrufe des Stundensatz-Rechners. Jede Änderung liefert das neu
 * gerechnete Ergebnis zurück; Fehler kommen als `Error` mit dem Satz des Servers.
 */

const BASIS = '/api/verrechnungslohn';

const json = (method: string, body: unknown): RequestInit => ({
    method, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body),
});

export function ladeErgebnis(jahr: number, signal: AbortSignal): Promise<StundensatzErgebnis> {
    return apiJson(`${BASIS}?jahr=${encodeURIComponent(jahr)}`, { signal }, 'Der Stundensatz konnte nicht berechnet werden.');
}

export function speichereEinstellungen(jahr: number, anfrage: EinstellungenAnfrage): Promise<StundensatzErgebnis> {
    return apiJson(`${BASIS}/${jahr}/einstellungen`, json('PUT', anfrage), 'Die Einstellungen konnten nicht gespeichert werden.');
}

/** `betragJahr: null` = wieder den automatischen Wert nehmen. */
export function speichereGemeinkosten(jahr: number, schluessel: string, betragJahr: number | null): Promise<StundensatzErgebnis> {
    return apiJson(
        `${BASIS}/${jahr}/gemeinkosten/${encodeURIComponent(schluessel)}`,
        json('PUT', { betragJahr }),
        'Der Betrag konnte nicht gespeichert werden.',
    );
}

export function legeZusatzkostenAn(jahr: number, anfrage: ZusatzkostenAnfrage): Promise<StundensatzErgebnis> {
    return apiJson(`${BASIS}/${jahr}/zusatzkosten`, json('POST', anfrage), 'Die Kosten konnten nicht gespeichert werden.');
}

export function aendereZusatzkosten(jahr: number, id: number, anfrage: ZusatzkostenAnfrage): Promise<StundensatzErgebnis> {
    return apiJson(`${BASIS}/${jahr}/zusatzkosten/${id}`, json('PUT', anfrage), 'Die Kosten konnten nicht gespeichert werden.');
}

export function loescheZusatzkosten(jahr: number, id: number): Promise<StundensatzErgebnis> {
    return apiJson(`${BASIS}/${jahr}/zusatzkosten/${id}`, { method: 'DELETE' }, 'Die Kosten konnten nicht gelöscht werden.');
}

/** `nurErhoehen` = nur fehlende und zu niedrige Sätze schreiben, höhere bleiben stehen. */
export function uebernehmeStundensatz(jahr: number, nurErhoehen = false): Promise<UebernahmeErgebnis> {
    return apiJson(`${BASIS}/uebernehmen`, json('POST', nurErhoehen ? { jahr, nurErhoehen } : { jahr }), 'Der Stundensatz konnte nicht übernommen werden.');
}
