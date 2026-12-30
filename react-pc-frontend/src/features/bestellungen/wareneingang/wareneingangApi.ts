import { KEINE_VERBINDUNG, leseFehlermeldung } from '../../../lib/apiFehler';
import { holeSeite, seitenAdresse, SeitenFehler } from '../../../lib/holeSeite';
import { SEITEN_GROESSE } from '../bestellungenNachladen';
import type { KlaerungErgebnis, LieferungsZeile, LieferungStand, Nachweis, PositionsBerichtigung, VerlaufEintrag } from './wareneingangTypen';

const PFAD = '/api/bestellungen-uebersicht/wareneingang';
/** Wie viele Einträge des Verlaufs der Nachweis mitbringt. Weitere Seiten müssen gleich groß sein. */
export const VERLAUF_SEITE = 100;

export interface LieferungsFilter {
    stand: LieferungStand | '';
    suche: string;
    projektId?: number;
}

/** Offene Arbeit im Wareneingang. `erweitert`: Die Kontrolle am Handy ist eingeschaltet. */
export interface WareneingangZahl { zuTun: number; erweitert: boolean }

export const lieferungenAdresse = (filter: LieferungsFilter, seite: number) => seitenAdresse(PFAD, { ...filter }, seite, SEITEN_GROESSE);

/** Wie `apiJson`, aber der Fehler trägt den HTTP-Status: 403 und 409 brauchen eine eigene Anzeige. */
async function hole<T>(url: string, init: RequestInit, ersatz: string): Promise<T> {
    let res: Response;
    try {
        res = await fetch(url, init);
    } catch (err) {
        if (err instanceof DOMException && err.name === 'AbortError') throw err;
        throw new SeitenFehler(KEINE_VERBINDUNG, 0);
    }
    if (!res.ok) throw new SeitenFehler(await leseFehlermeldung(res, ersatz), res.status);
    return res.json() as Promise<T>;
}

const sende = (methode: 'POST' | 'PUT', body: unknown): RequestInit => ({ method: methode, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) });

export const wareneingangApi = {
    seite: (filter: LieferungsFilter, seite: number, signal: AbortSignal) =>
        holeSeite<LieferungsZeile>(lieferungenAdresse(filter, seite), 'Die Lieferungen konnten nicht geladen werden.', signal),
    zahl: (signal: AbortSignal) => hole<WareneingangZahl>(`${PFAD}/zahl`, { signal }, 'Die Zahl der offenen Lieferungen konnte nicht geladen werden.'),
    nachweis: (id: number, projektId: number | undefined, signal: AbortSignal) =>
        hole<Nachweis>(`${PFAD}/${id}${projektId === undefined ? '' : `?projektId=${projektId}`}`, { signal }, 'Die Lieferung konnte nicht geladen werden.'),
    verlauf: (id: number, seite: number) =>
        holeSeite<VerlaufEintrag>(seitenAdresse(`${PFAD}/${id}/verlauf`, {}, seite, VERLAUF_SEITE), 'Der ältere Verlauf konnte nicht geladen werden.'),
    klaere: (id: number, daten: { version: number; ergebnis: KlaerungErgebnis; bemerkung: string | null }) =>
        hole<Nachweis>(`${PFAD}/${id}/klaerung`, sende('POST', daten), 'Die Klärung konnte nicht gespeichert werden.'),
    berichtige: (id: number, daten: { version: number; grund: string; positionen: PositionsBerichtigung[] }) =>
        hole<Nachweis>(`${PFAD}/${id}/kontrolle`, sende('PUT', daten), 'Die Berichtigung konnte nicht gespeichert werden.'),
};

/** Jemand anders war schneller: Der angezeigte Stand gilt nicht mehr. */
export const istVeraltet = (err: unknown) => err instanceof SeitenFehler && err.status === 409;
export const istKeinRecht = (err: unknown) => err instanceof SeitenFehler && err.status === 403;
