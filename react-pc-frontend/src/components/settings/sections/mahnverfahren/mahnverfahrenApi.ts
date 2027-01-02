import { apiJson } from '../../../../lib/apiFehler';

const ADRESSE = '/api/firma/mahnverfahren';
const LADEFEHLER = 'Die Einstellung für Mahnungen konnte nicht geladen werden.';

/** `GET`/`PUT /api/firma/mahnverfahren` (nur Admin). Alle Tage ganz, 1 bis 365. */
export interface Mahnverfahren {
    aktiv: boolean;
    /** Tage von der Fälligkeit der Rechnung bis zur Zahlungserinnerung. */
    tageBisZahlungserinnerung: number;
    /** Frist, die auf dem jeweiligen Schreiben steht. Am Tag danach kommt die nächste Stufe. */
    fristZahlungserinnerung: number;
    fristErsteMahnung: number;
    fristZweiteMahnung: number;
}

export async function ladeMahnverfahren(signal: AbortSignal): Promise<Mahnverfahren> {
    const stand = await apiJson<Mahnverfahren | null>(ADRESSE, { signal }, LADEFEHLER);
    if (typeof stand?.aktiv !== 'boolean') throw new Error(LADEFEHLER);
    return stand;
}

/** Liefert den gespeicherten Stand. */
export const speichereMahnverfahren = (stand: Mahnverfahren): Promise<Mahnverfahren> =>
    apiJson(ADRESSE, {
        method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(stand),
    }, 'Die Einstellung für Mahnungen konnte nicht gespeichert werden.');
