import type { ListenSeite } from '../../hooks/useNachladeListe';
import { apiJson } from '../../lib/apiFehler';
import { holeSeite, seitenAdresse } from '../../lib/holeSeite';
import type { Beleg } from '../../types';
import { alsJson, kasseJson } from '../kasse/anfrage';

const BASIS = '/api/buchhaltung/belege';

/** So viele Belege kommen je Seite. */
export const BELEGE_SEITENGROESSE = 50;

/** Längste Suche, die der Server annimmt. */
export const BELEG_SUCHE_MAX = 100;

/**
 * Stapel auf „Kasse“ und „Belege“. Zu prüfen: `bar` (Bar-Bons), `rechnungen` (von Lieferanten) und
 * `bons` (Kassenbons, Quittungen). Geprüft: `kassenbons`. Für den Abschluss:
 * `ohnedatum` (bar und nicht bar, geprüft und ungeprüft). Andere Werte lehnt der Server mit 400 ab.
 */
export type BelegAnsicht = 'bar' | 'rechnungen' | 'bons' | 'kassenbons' | 'ohnedatum';

export interface EingangAnzahl {
    bar: number;
    barSumme: number;
    rechnungen: number;
    bons: number;
}

export const KEIN_EINGANG: EingangAnzahl = { bar: 0, barSumme: 0, rechnungen: 0, bons: 0 };

export function ladeBelegSeite(ansicht: BelegAnsicht, suche: string, seite: number, signal?: AbortSignal): Promise<ListenSeite<Beleg>> {
    return holeSeite<Beleg>(seitenAdresse(BASIS, { ansicht, suche }, seite, BELEGE_SEITENGROESSE),
        'Die Belege konnten nicht geladen werden.', signal);
}

/** Wie viele Belege in jedem Stapel auf die Prüfung warten. */
export async function ladeEingangAnzahl(signal?: AbortSignal): Promise<EingangAnzahl> {
    const daten = await apiJson<Partial<EingangAnzahl>>(`${BASIS}/anzahl-eingang`, { signal }, 'Die Zahl der offenen Belege konnte nicht geladen werden.');
    return { ...KEIN_EINGANG, ...daten };
}

/** Ein Beleg mit allen Angaben, z. B. zum Öffnen aus dem Kassenbuch oder über `?belegId=`. */
export function ladeBeleg(id: number, signal?: AbortSignal): Promise<Beleg> {
    return apiJson<Beleg>(`${BASIS}/${encodeURIComponent(String(id))}`, { signal }, 'Der Beleg konnte nicht geöffnet werden.');
}

/** Lädt ein Foto oder PDF hoch. Der Beleg liegt danach schon im Eingang, die KI liest ihn im Hintergrund. */
export function ladeBelegHoch(datei: File): Promise<Beleg> {
    const daten = new FormData();
    daten.append('datei', datei);
    return apiJson(BASIS, { method: 'POST', body: daten }, 'Der Beleg konnte nicht hochgeladen werden.');
}

/** Beleg speichern; reicht das Bargeld nicht, trägt der Fehler die Zahlen dazu. */
export function speichereBeleg(id: number, anfrage: Record<string, unknown>): Promise<Beleg> {
    return kasseJson<Beleg>(`${BASIS}/${id}`, alsJson('PUT', anfrage), 'Der Beleg konnte nicht gespeichert werden.');
}

export function verwerfeBeleg(id: number, grund: string): Promise<void> {
    return kasseJson<void>(`${BASIS}/${id}?grund=${encodeURIComponent(grund)}`, { method: 'DELETE' }, 'Der Beleg konnte nicht verworfen werden.');
}

/** Gegenbuchung; `hinweis` sagt, was der Nutzer danach noch prüfen soll (z. B. die Rechnung bleibt bezahlt). */
export type StornoAntwort = Beleg & { hinweis?: string | null };

export function storniereBeleg(id: number, grund: string): Promise<StornoAntwort> {
    return kasseJson<StornoAntwort>(`/api/buchhaltung/kassenbuch/belege/${id}/storno`, alsJson('POST', { grund }), 'Die Buchung konnte nicht storniert werden.');
}

export const belegDateiUrl = (id: number) => `${BASIS}/${id}/datei`;
export const anhangUrl = (belegId: number, anhangId: number) => `${BASIS}/${belegId}/anhaenge/${anhangId}`;
