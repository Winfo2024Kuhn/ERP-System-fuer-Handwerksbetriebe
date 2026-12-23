import { apiJson, KEINE_VERBINDUNG, leseFehlermeldung } from '../../lib/apiFehler';
import { SeitenFehler } from '../../lib/holeSeite';
import type { AufschlagUebersicht, SpeicherAuftrag } from './aufschlagRechnung';

const ADRESSE = '/api/aufschlaege';
export const LADEFEHLER = 'Die Aufschläge konnten nicht geladen werden.';
export const SPEICHERFEHLER = 'Die Aufschläge konnten nicht gespeichert werden.';

export const ladeAufschlaege = (signal: AbortSignal) => apiJson<AufschlagUebersicht>(ADRESSE, { signal }, LADEFEHLER);

/**
 * Speichert alle Änderungen in einem Rutsch: Lehnt der Server eine ab, ist nichts gespeichert.
 * Wirft `SeitenFehler` mit Status; 404 heißt, einen der Ordner gibt es nicht mehr.
 */
export async function speichereAufschlaege(auftrag: SpeicherAuftrag): Promise<void> {
    let res: Response;
    try {
        res = await fetch(ADRESSE, { method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(auftrag) });
    } catch {
        throw new SeitenFehler(KEINE_VERBINDUNG, 0);
    }
    if (!res.ok) throw new SeitenFehler(await leseFehlermeldung(res, SPEICHERFEHLER), res.status);
}
