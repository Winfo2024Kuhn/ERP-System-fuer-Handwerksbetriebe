import { useEffect, useState } from 'react';
import type { Urlaubsantrag } from './genehmigenApi';

async function ladeHinweise({ id, mitarbeiterId, von, bis }: Urlaubsantrag): Promise<[number, string[]]> {
    try {
        const params = new URLSearchParams({ mitarbeiterId: String(mitarbeiterId), von, bis });
        const res = await fetch(`/api/langzeitkrankmeldungen/urlaubs-hinweise?${params.toString()}`);
        if (!res.ok) return [id, []];
        const daten = await res.json() as { warnungen?: unknown };
        return [id, Array.isArray(daten.warnungen) ? daten.warnungen as string[] : []];
    } catch (err) {
        console.error('Krankmeldungs-Hinweis nicht geladen', err);
        return [id, []];
    }
}

/**
 * Hinweis auf eine laufende Krankmeldung je offenem Antrag, schon vor dem Klick auf „Genehmigen“.
 * Alle Abfragen laufen gemeinsam. Der Hinweis ist Beiwerk: Scheitert er, bleibt die Liste
 * bedienbar und der Kasten fehlt einfach. Eine Warnung, keine Sperre.
 */
export function useKrankmeldungsHinweise(antraege: Urlaubsantrag[]): Record<number, string[]> {
    const [hinweise, setHinweise] = useState<Record<number, string[]>>({});
    useEffect(() => {
        const offene = antraege.filter((a) => a.status === 'OFFEN');
        if (offene.length === 0) return;
        let abgebrochen = false;
        void Promise.all(offene.map(ladeHinweise)).then((ergebnisse) => {
            if (!abgebrochen) setHinweise(Object.fromEntries(ergebnisse));
        });
        return () => { abgebrochen = true; };
    }, [antraege]);
    // Nach Antrag sortiert: Beim Nachladen bleiben die Kästen stehen, statt kurz zu verschwinden.
    return hinweise;
}
