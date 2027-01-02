import { useEffect, useState } from 'react';

/** Blob-Adresse einer gewählten Datei für die Vorschau. Wird beim Wechsel und beim Schließen freigegeben. */
export function useDateiAdresse(datei: File | null, typ?: string): string | null {
    const [stand, setStand] = useState<{ datei: File; url: string } | null>(null);
    useEffect(() => {
        if (!datei) return;
        let weg = false;
        // Ohne Typ zeigt der Browser keine Vorschau (Windows kennt nicht jede Endung).
        const url = URL.createObjectURL(typ && typ !== datei.type ? new Blob([datei], { type: typ }) : datei);
        void Promise.resolve().then(() => { if (!weg) setStand({ datei, url }); });
        return () => { weg = true; URL.revokeObjectURL(url); };
    }, [datei, typ]);
    return stand && stand.datei === datei ? stand.url : null;
}
