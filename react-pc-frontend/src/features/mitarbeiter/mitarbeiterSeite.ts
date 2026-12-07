/**
 * Mitarbeiter-Übersicht in Seiten: Adresse (`?seite=&suche=&abteilung=&status=`) als reine Funktionen und die Server-Aufrufe.
 * Die Seite steht in der Adresse ab 1, intern und beim Server ab 0. Standardwerte (Seite 1, keine Suche,
 * alle Abteilungen, Status „Aktiv“) stehen nicht in der Adresse; ungültige Werte fallen still auf den Standard.
 */
import type { ListenSeite } from '../../hooks/useNachladeListe';
import { KEINE_VERBINDUNG, leseFehlermeldung } from '../../lib/apiFehler';
import { holeSeite, seitenAdresse } from '../../lib/holeSeite';
import { MITARBEITER_API, type Abteilung, type Mitarbeiter } from './mitarbeiterTypen';

export const MITARBEITER_JE_SEITE = 24;

export type StatusFilter = 'aktiv' | 'nicht-aktiv' | 'alle';

export const STATUS_OPTIONEN: { value: StatusFilter; label: string }[] = [
    { value: 'aktiv', label: 'Aktiv' },
    { value: 'nicht-aktiv', label: 'Nicht aktiv' },
    { value: 'alle', label: 'Alle' },
];

export interface UebersichtFilter {
    /** `null` = alle Abteilungen. */
    abteilungId: number | null;
    status: StatusFilter;
}

export interface UebersichtStand extends UebersichtFilter {
    /** Ab 0. */
    seite: number;
    suche: string;
}

export const STANDARD_FILTER: UebersichtFilter = { abteilungId: null, status: 'aktiv' };
export const STANDARD_STAND: UebersichtStand = { seite: 0, suche: '', ...STANDARD_FILTER };

function leseStatus(roh: string | null): StatusFilter {
    return STATUS_OPTIONEN.find(o => o.value === roh)?.value ?? STANDARD_FILTER.status;
}

function leseAbteilung(roh: string | null): number | null {
    if (!roh || !/^\d{1,9}$/.test(roh)) return null;
    const id = Number(roh);
    return id > 0 ? id : null;
}

export function leseUebersichtAdresse(params: URLSearchParams): UebersichtStand {
    const roh = params.get('seite') ?? '';
    const seite = /^\d{1,6}$/.test(roh) ? Math.max(0, Number(roh) - 1) : 0;
    return {
        seite,
        suche: (params.get('suche') ?? '').trim(),
        abteilungId: leseAbteilung(params.get('abteilung')),
        status: leseStatus(params.get('status')),
    };
}

/** Neue Adressparameter: andere Parameter bleiben, Standardwerte fallen weg. */
export function uebersichtParameter(alt: URLSearchParams, stand: UebersichtStand): URLSearchParams {
    const neu = new URLSearchParams(alt);
    for (const name of ['seite', 'suche', 'abteilung', 'status']) neu.delete(name);
    if (stand.seite > 0) neu.set('seite', String(stand.seite + 1));
    if (stand.suche.trim()) neu.set('suche', stand.suche.trim());
    if (stand.abteilungId !== null) neu.set('abteilung', String(stand.abteilungId));
    if (stand.status !== STANDARD_FILTER.status) neu.set('status', stand.status);
    return neu;
}

/** Weicht Suche, Abteilung oder Status vom Standard ab? (Die Seite zählt nicht.) */
export function filterGesetzt(stand: UebersichtStand): boolean {
    return !!stand.suche || stand.abteilungId !== STANDARD_FILTER.abteilungId || stand.status !== STANDARD_FILTER.status;
}

/** Satz für den Leer-Zustand, z. B. „Gefiltert nach: Abteilung „Werkstatt“, nur aktive, Suche „must“.“ */
export function filterBeschreibung(stand: UebersichtStand, abteilungen: Abteilung[]): string {
    const teile: string[] = [];
    if (stand.abteilungId !== null) {
        const name = abteilungen.find(a => a.id === stand.abteilungId)?.name;
        teile.push(name ? `Abteilung „${name}“` : 'gewählte Abteilung');
    }
    if (stand.status === 'aktiv') teile.push('nur aktive');
    if (stand.status === 'nicht-aktiv') teile.push('nur nicht aktive');
    if (stand.suche) teile.push(`Suche „${stand.suche}“`);
    return `Gefiltert nach: ${teile.join(', ')}.`;
}

function aktivParameter(status: StatusFilter): string | null {
    if (status === 'aktiv') return 'true';
    if (status === 'nicht-aktiv') return 'false';
    return null;
}

/** Adresse einer Seite in der gemeinsamen Form (`seite` ab 0, `groesse`), siehe `lib/holeSeite.ts`. */
export function mitarbeiterSeiteUrl({ seite, suche, abteilungId, status }: UebersichtStand, groesse = MITARBEITER_JE_SEITE): string {
    return seitenAdresse(`${MITARBEITER_API}/seite`, { suche, abteilungId, aktiv: aktivParameter(status) }, seite, groesse);
}

export function ladeMitarbeiterSeite(stand: UebersichtStand, signal?: AbortSignal): Promise<ListenSeite<Mitarbeiter>> {
    return holeSeite<Mitarbeiter>(mitarbeiterSeiteUrl(stand), 'Mitarbeiter konnten nicht geladen werden.', signal);
}

/** Ein Mitarbeiter per ID, z. B. aus einem Link, auch wenn er nicht auf der aktuellen Seite steht. */
export async function ladeEinenMitarbeiter(id: string, signal?: AbortSignal): Promise<Mitarbeiter> {
    let res: Response;
    try {
        res = await fetch(`${MITARBEITER_API}/${encodeURIComponent(id)}`, { signal });
    } catch (err) {
        if (signal?.aborted) throw err;
        throw new Error(KEINE_VERBINDUNG, { cause: err });
    }
    if (res.status === 404) throw new Error('Diesen Mitarbeiter gibt es nicht mehr.');
    if (!res.ok) throw new Error(await leseFehlermeldung(res, 'Der Mitarbeiter konnte nicht geladen werden.'));
    return res.json() as Promise<Mitarbeiter>;
}
