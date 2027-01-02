import { apiJson } from './apiFehler';
import type { AusgangsGeschaeftsDokument } from '../types';
import type { SkontoVorgabe } from './skonto';
import type { SkontoZusage } from './skontoZusage';

const URL_VORGABE = '/api/firma/skonto';
const MODI: readonly unknown[] = ['AUS', 'FUER_ALLE', 'JE_KUNDE'];
const LADEFEHLER = 'Die Einstellung fürs Skonto konnte nicht geladen werden.';

export async function ladeSkontoVorgabe(signal: AbortSignal): Promise<SkontoVorgabe> {
    const vorgabe = await apiJson<SkontoVorgabe | null>(URL_VORGABE, { signal }, LADEFEHLER);
    if (!MODI.includes(vorgabe?.modus)) throw new Error(LADEFEHLER);
    return vorgabe as SkontoVorgabe;
}

/** Nur Admins; liefert den gespeicherten Stand. */
export const speichereSkontoVorgabe = (vorgabe: SkontoVorgabe): Promise<SkontoVorgabe> =>
    apiJson(URL_VORGABE, {
        method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(vorgabe),
    }, 'Das Skonto konnte nicht gespeichert werden.');

/** Was für ein neues Dokument dieses Kunden gilt; ohne Skonto beides `null`. */
export const ladeKundenSkonto = (kundeId: number | string, signal: AbortSignal): Promise<{ prozent: number | null; tage: number | null }> =>
    apiJson(`/api/kunden/${encodeURIComponent(String(kundeId))}/skonto`, { signal }, 'Das Skonto des Kunden konnte nicht geladen werden.');

/** Was dem Kunden zu diesem Dokument zugesagt ist; `null` = nichts. */
export const ladeSkontoZusage = (dokumentId: number): Promise<SkontoZusage | null> =>
    apiJson<AusgangsGeschaeftsDokument>(`/api/ausgangs-dokumente/${dokumentId}`, {}, 'Das zugesagte Skonto konnte nicht geladen werden.')
        .then(dokument => dokument.skontoZusage ?? null);
