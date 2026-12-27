import { apiJson } from '../../lib/apiFehler';
import type { Ansprechpartner } from './ansprechpartnerEntwurf';

export const ANSPRECHPARTNER_LADEFEHLER = 'Ansprechpartner konnten nicht geladen werden.';

/** Ansprechpartner eines Kunden, Hauptperson zuerst (vom Server sortiert und auf 200 begrenzt). */
export async function ladeKundenAnsprechpartner(kundeId: number, signal?: AbortSignal): Promise<Ansprechpartner[]> {
    const daten = await apiJson<Ansprechpartner[]>(`/api/kunden/${kundeId}/ansprechpartner`, { signal }, ANSPRECHPARTNER_LADEFEHLER);
    return Array.isArray(daten) ? daten : [];
}

export function hauptansprechpartner(liste: readonly Ansprechpartner[]): Ansprechpartner | null {
    return liste.find(ap => ap.hauptansprechpartner) ?? null;
}
