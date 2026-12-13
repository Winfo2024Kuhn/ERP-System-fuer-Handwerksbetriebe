import { useCallback, useEffect, useMemo, useState } from 'react';
import { useToast } from '../../../components/ui/toast';
import { useHakenSpeichern } from '../../../hooks/useHakenSpeichern';
import { gruppiereNachLieferant } from './bedarfGruppen';
import type { Bestellung } from './bedarfTypen';

export const LADEFEHLER_TEXT = 'Offene Bestellungen konnten nicht geladen werden.';

/**
 * Offene Bestellpositionen (`GET /api/bestellungen/offen`), je Lieferant gruppiert.
 * Ladefehler: Toast und `fehler` (die Seite zeigt „Erneut versuchen“ statt einer leeren Liste).
 * Haken „Bestellt“ über `useHakenSpeichern`: Zeile gesperrt, Fehler als Toast, danach neu laden.
 */
export function useOffeneBestellungen() {
    const toast = useToast();
    const [bestellungen, setBestellungen] = useState<Bestellung[]>([]);
    const [loading, setLoading] = useState(true);
    const [fehler, setFehler] = useState(false);

    // Ergebnisse erst in den Promise-Callbacks übernehmen, nicht synchron im Effekt.
    const ladeBestellungen = useCallback(() =>
        fetch('/api/bestellungen/offen')
            .then(async (res) => {
                if (!res.ok) throw new Error(`HTTP ${res.status}`);
                const data = await res.json();
                setBestellungen(Array.isArray(data) ? data : []);
                setFehler(false);
            })
            .catch((err: unknown) => {
                console.error('Offene Bestellungen konnten nicht geladen werden:', err);
                setBestellungen([]);
                setFehler(true);
                toast.error(LADEFEHLER_TEXT);
            })
            .finally(() => {
                setLoading(false);
            }),
    [toast]);

    /** Neu laden (Knopf, „Erneut versuchen“, nach Haken und Versand) – mit Ladehinweis. */
    const neuLaden = useCallback(() => {
        setLoading(true);
        return ladeBestellungen();
    }, [ladeBestellungen]);

    useEffect(() => {
        void ladeBestellungen();
    }, [ladeBestellungen]);

    const gruppen = useMemo(() => gruppiereNachLieferant(bestellungen), [bestellungen]);

    // Nach dem Haken still nachladen: Die Liste bleibt stehen, nur die Zeile ist gesperrt.
    const haken = useHakenSpeichern(ladeBestellungen);
    const bestelltSetzen = (id: number, bestellt: boolean) => haken.speichern({
        id,
        senden: () => fetch(`/api/bestellungen/${id}?bestellt=${bestellt}`, { method: 'PATCH' }),
        fehlertext: 'Haken „Bestellt“ konnte nicht gespeichert werden.',
    });

    return { gruppen, loading, fehler, neuLaden, bestelltSetzen, inArbeit: haken.inArbeit };
}
