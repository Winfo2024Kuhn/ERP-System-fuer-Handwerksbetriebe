import { useCallback, useMemo, useState } from 'react';

export interface Auswahl {
    ids: Set<number>;
    umschalten: (id: number) => void;
    /** Sind alle gewählt, wird geleert, sonst werden alle gewählt. */
    alleUmschalten: (alle: number[]) => void;
    alleGewaehlt: (alle: number[]) => boolean;
    leeren: () => void;
}

/** Angehakte Zeilen einer Rechnungstabelle (für das Gesamt-PDF). */
export function useAuswahl(): Auswahl {
    const [ids, setIds] = useState<Set<number>>(() => new Set());

    const umschalten = useCallback((id: number) => {
        setIds(alt => {
            const neu = new Set(alt);
            if (neu.has(id)) neu.delete(id); else neu.add(id);
            return neu;
        });
    }, []);
    const alleGewaehlt = useCallback((alle: number[]) => alle.length > 0 && alle.every(id => ids.has(id)), [ids]);
    const alleUmschalten = useCallback((alle: number[]) => {
        setIds(alleGewaehlt(alle) ? new Set() : new Set(alle));
    }, [alleGewaehlt]);
    const leeren = useCallback(() => setIds(new Set()), []);

    return useMemo(() => ({ ids, umschalten, alleUmschalten, alleGewaehlt, leeren }), [ids, umschalten, alleUmschalten, alleGewaehlt, leeren]);
}
