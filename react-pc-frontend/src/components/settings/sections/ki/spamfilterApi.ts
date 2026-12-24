import { apiJson } from '../../../../lib/apiFehler';

export const SPAMFILTER_PFAD = '/api/settings/anfrage-funnel-spamfilter';

export interface SpamfilterStand {
    aktiv: boolean;
}

/** Ohne klare Angabe vom Server gilt der Filter als eingeschaltet. */
export const ladeSpamfilter = (signal: AbortSignal): Promise<SpamfilterStand> =>
    apiJson<Partial<SpamfilterStand> | null>(SPAMFILTER_PFAD, { signal }, 'Der Stand des Spam-Filters konnte nicht geladen werden.')
        .then((daten) => ({ aktiv: daten?.aktiv !== false }));
