export interface Bon {
    datei: File | null;
    kein: boolean;
    grund: string;
}

export const KEIN_BON: Bon = { datei: null, kein: false, grund: '' };

/** Warum der Bon noch nicht geklärt ist; `null` = geklärt. */
export function bonFehlt({ datei, kein, grund }: Bon): string | null {
    if (!kein) return datei ? null : 'Häng den Bon an oder wähl „Kein Bon da“.';
    return grund.trim() ? null : 'Schreib kurz dazu, warum der Bon fehlt.';
}
