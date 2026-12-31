import { useEffect, useState } from 'react';
import type { LieferantSuchErgebnis } from '../../../components/LieferantSearchModal';
import { apiJson } from '../../../lib/apiFehler';
import { aehnlichster, suchwort } from './lieferantVorschlag';

/** Sucht zum gelesenen Namen den ähnlichsten vorhandenen Lieferanten; `undefined`, solange gesucht wird. */
export function useAehnlicherLieferant(name: string | null): LieferantSuchErgebnis | null | undefined {
    const [ergebnis, setErgebnis] = useState<{ name: string; treffer: LieferantSuchErgebnis | null } | null>(null);
    useEffect(() => {
        if (!name) return;
        const abbruch = new AbortController();
        apiJson<{ lieferanten?: LieferantSuchErgebnis[] }>(`/api/lieferanten?size=20&q=${encodeURIComponent(suchwort(name))}`, { signal: abbruch.signal }, '')
            .then((daten) => aehnlichster(name, daten.lieferanten ?? []))
            // Nur ein Vorschlag: Klappt er nicht, bleiben „Neuer Lieferant“ und „Anderen suchen“.
            .catch(() => null)
            .then((treffer) => { if (!abbruch.signal.aborted) setErgebnis({ name, treffer }); });
        return () => abbruch.abort();
    }, [name]);
    if (!name) return null;
    return ergebnis?.name === name ? ergebnis.treffer : undefined;
}
