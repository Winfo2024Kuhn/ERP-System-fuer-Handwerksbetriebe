import { KEINE_VERBINDUNG, apiAnfrage, apiJson, leseFehlermeldung } from '../../lib/apiFehler';
import type { Bwa, BwaKopfAnfrage, BwaPosition, BwaPositionAnfrage } from './bwaTypen';

/** Server-Aufrufe rund um die BWA. Fehler kommen als `Error` mit dem Satz des Servers. */

const BASIS = '/api/bwa';

const json = (method: string, body: unknown): RequestInit => ({
    method, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body),
});

export type HochladenErgebnis = { art: 'ok'; bwa: Bwa } | { art: 'monatJahrFehlt'; meldung: string };

/**
 * Lädt eine PDF hoch. Erkennt der Server Monat und Jahr nicht, kommt
 * `monatJahrFehlt` zurück; dann mit `angaben` erneut senden.
 */
export async function ladeBwaHoch(datei: File, angaben?: { jahr: number; monat: number | null }): Promise<HochladenErgebnis> {
    const formular = new FormData();
    formular.append('datei', datei);
    if (angaben) {
        formular.append('jahr', String(angaben.jahr));
        if (angaben.monat !== null) formular.append('monat', String(angaben.monat));
    }
    let res: Response;
    try {
        res = await fetch(`${BASIS}/hochladen`, { method: 'POST', body: formular });
    } catch {
        throw new Error(KEINE_VERBINDUNG);
    }
    if (res.ok) return { art: 'ok', bwa: await res.json() as Bwa };
    const meldung = await leseFehlermeldung(res, 'Die BWA konnte nicht hochgeladen werden.');
    // 422 = Monat und Jahr ließen sich nicht erkennen (eigener Status, kein Textvergleich).
    if (res.status === 422) return { art: 'monatJahrFehlt', meldung };
    throw new Error(meldung);
}

export function ladeBwa(id: number): Promise<Bwa> {
    return apiJson(`${BASIS}/${id}`, undefined, 'Die BWA konnte nicht geladen werden.');
}

/** Leere BWA zum Eintippen; `monat: null` = Jahreswerte. */
export function legeBwaVonHandAn(jahr: number, monat: number | null): Promise<Bwa> {
    return apiJson(`${BASIS}/hand`, json('POST', { jahr, monat }), 'Die BWA konnte nicht gespeichert werden.');
}

export function aendereBwaKopf(id: number, anfrage: BwaKopfAnfrage): Promise<Bwa> {
    return apiJson(`${BASIS}/${id}`, json('PUT', anfrage), 'Die Angaben zur BWA konnten nicht gespeichert werden.');
}

export function leseBwaNeu(id: number): Promise<Bwa> {
    return apiJson(`${BASIS}/${id}/neu-lesen`, { method: 'POST' }, 'Die BWA konnte nicht neu gelesen werden.');
}

export function legeBwaZeileAn(id: number, anfrage: BwaPositionAnfrage): Promise<BwaPosition> {
    return apiJson(`${BASIS}/${id}/positionen`, json('POST', anfrage), 'Die Zeile konnte nicht hinzugefügt werden.');
}

export function aendereBwaZeile(id: number, positionId: number, anfrage: BwaPositionAnfrage): Promise<BwaPosition> {
    return apiJson(`${BASIS}/${id}/positionen/${positionId}`, json('PUT', anfrage), 'Die Zeile konnte nicht gespeichert werden.');
}

export async function loescheBwaZeile(id: number, positionId: number): Promise<void> {
    await apiAnfrage(`${BASIS}/${id}/positionen/${positionId}`, { method: 'DELETE' }, 'Die Zeile konnte nicht gelöscht werden.');
}

/** Löscht die BWA samt Zeilen und hochgeladener Datei; ein E-Mail-Anhang bleibt in der E-Mail. */
export async function loescheBwa(id: number): Promise<void> {
    await apiAnfrage(`${BASIS}/${id}`, { method: 'DELETE' }, 'Die BWA konnte nicht gelöscht werden.');
}
