/**
 * Mitarbeiter-Übersicht in Seiten: Adresse (`?seite=&suche=`) als reine Funktionen und die Server-Aufrufe.
 * Die Seite steht in der Adresse ab 1, intern und beim Server ab 0.
 */
import { apiJson, KEINE_VERBINDUNG, leseFehlermeldung } from '../../lib/apiFehler';
import { MITARBEITER_API, type Mitarbeiter } from './mitarbeiterTypen';

export const MITARBEITER_JE_SEITE = 24;

export interface UebersichtStand {
    /** Ab 0. */
    seite: number;
    suche: string;
}

export interface MitarbeiterSeite {
    eintraege: Mitarbeiter[];
    gesamt: number;
    seite: number;
    seitenGroesse: number;
}

export function leseUebersichtAdresse(params: URLSearchParams): UebersichtStand {
    const roh = params.get('seite') ?? '';
    const seite = /^\d{1,6}$/.test(roh) ? Math.max(0, Number(roh) - 1) : 0;
    return { seite, suche: (params.get('suche') ?? '').trim() };
}

/** Neue Adressparameter: andere Parameter bleiben, Standardwerte (Seite 1, keine Suche) fallen weg. */
export function uebersichtParameter(alt: URLSearchParams, stand: UebersichtStand): URLSearchParams {
    const neu = new URLSearchParams(alt);
    neu.delete('seite');
    neu.delete('suche');
    if (stand.seite > 0) neu.set('seite', String(stand.seite + 1));
    if (stand.suche.trim()) neu.set('suche', stand.suche.trim());
    return neu;
}

export function mitarbeiterSeiteUrl({ seite, suche }: UebersichtStand): string {
    const parameter = new URLSearchParams({ page: String(seite), size: String(MITARBEITER_JE_SEITE) });
    if (suche.trim()) parameter.set('suche', suche.trim());
    return `${MITARBEITER_API}/seite?${parameter}`;
}

export function ladeMitarbeiterSeite(stand: UebersichtStand, signal?: AbortSignal): Promise<MitarbeiterSeite> {
    return apiJson<MitarbeiterSeite>(mitarbeiterSeiteUrl(stand), { signal }, 'Mitarbeiter konnten nicht geladen werden.');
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
