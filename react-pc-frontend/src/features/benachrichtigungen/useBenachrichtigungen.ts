import { useCallback, useEffect, useRef, useState } from 'react';
import { refreshNotifications } from '../../lib/notificationRefresh';
import { normalisiere, summaryUrl, type NotificationSummary } from './meldungen';

export type Ladestatus = 'laden' | 'bereit' | 'fehler';

/** Eine POST-Anfrage an den Server. */
export interface Anfrage {
    url: string;
    body: unknown;
}

export type Ergebnis =
    | { ok: true; antworten: unknown[] }
    /** `grund`: Erklärung vom Server, falls er eine mitschickt. */
    | { ok: false; grund?: string };

/** Ändert Meldungen auf dem Server; `vorschau` zeigt das Ergebnis schon, bevor er geantwortet hat. */
export type Aendern = (anfragen: Anfrage[], vorschau?: (stand: NotificationSummary) => NotificationSummary) => Promise<Ergebnis>;

const NEU_LADEN_MS = 60_000;

async function sende({ url, body }: Anfrage): Promise<Ergebnis> {
    try {
        // Den CSRF-Header setzt der globale Interceptor in main.tsx.
        const res = await fetch(url, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) });
        // 204 hat keinen Inhalt, Fehlerseiten sind nicht immer JSON.
        const antwort: unknown = await res.json().catch(() => null);
        if (res.ok) return { ok: true, antworten: [antwort] };
        const grund = (antwort as { message?: unknown } | null)?.message;
        return { ok: false, grund: typeof grund === 'string' ? grund : undefined };
    } catch {
        return { ok: false };
    }
}

/**
 * Stand der Benachrichtigungen vom Server, gemeinsam für die Glocke und die
 * Seite. Lädt jede Minute nach, beim Zurückkehren in den Browser-Tab und bei
 * `notifications:refresh`. Scheitert das Nachladen, bleibt der letzte Stand stehen.
 *
 * @param alle alle Einträge laden (Seite) oder nur die ersten (Glocke)
 */
export function useBenachrichtigungen(alle: boolean) {
    const [data, setData] = useState<NotificationSummary | null>(null);
    const [status, setStatus] = useState<Ladestatus>('laden');
    const abruf = useRef<AbortController | null>(null);
    const aktiv = useRef(true);
    const letzterStand = useRef<NotificationSummary | null>(null);
    // Solange noch Änderungen unterwegs sind, keinen Zwischenstand vom Server
    // übernehmen: Gerade Weggeklicktes blitzte sonst kurz wieder auf.
    const laufendeAenderungen = useRef(0);
    const vorschauFalsch = useRef(false);
    // Das eigene notifications:refresh (für die Glocke) nicht selbst noch einmal beantworten.
    const eigenesEreignis = useRef(false);

    /** Lädt den Stand neu. `false` nur, wenn es wirklich gescheitert ist (nicht bei Abbruch). */
    const laden = useCallback((): Promise<boolean> => {
        if (laufendeAenderungen.current > 0) return Promise.resolve(true);
        // Laufenden Abruf abbrechen, sonst überholt ein alter Stand den neuen.
        abruf.current?.abort();
        const controller = new AbortController();
        abruf.current = controller;
        return fetch(summaryUrl(alle), { signal: controller.signal })
            .then(async res => {
                if (!res.ok) throw new Error(`Status ${res.status}`);
                const stand = normalisiere(await res.json());
                if (controller.signal.aborted) return true;
                letzterStand.current = stand;
                vorschauFalsch.current = false;
                setData(stand);
                setStatus('bereit');
                return true;
            })
            .catch(() => {
                if (controller.signal.aborted) return true;
                if (vorschauFalsch.current) setData(letzterStand.current);
                vorschauFalsch.current = false;
                setStatus(vorher => (vorher === 'bereit' ? vorher : 'fehler'));
                return false;
            });
    }, [alle]);

    useEffect(() => {
        aktiv.current = true;
        void laden();
        const intervall = setInterval(() => { void laden(); }, NEU_LADEN_MS);
        const beiSichtbarkeit = () => {
            if (document.visibilityState === 'visible') void laden();
        };
        const vonAussen = () => {
            if (!eigenesEreignis.current) void laden();
        };
        document.addEventListener('visibilitychange', beiSichtbarkeit);
        window.addEventListener('notifications:refresh', vonAussen);
        return () => {
            aktiv.current = false;
            abruf.current?.abort();
            clearInterval(intervall);
            document.removeEventListener('visibilitychange', beiSichtbarkeit);
            window.removeEventListener('notifications:refresh', vonAussen);
        };
    }, [laden]);

    /** Funktioniert auch, wenn die Seite schon verlassen ist („Rückgängig“ in der Meldung). */
    const aendern = useCallback<Aendern>(async (anfragen, vorschau) => {
        abruf.current?.abort();
        laufendeAenderungen.current += 1;
        if (vorschau) setData(stand => (stand ? vorschau(stand) : stand));
        let ergebnis: Ergebnis = { ok: true, antworten: [] };
        for (const anfrage of anfragen) {
            const einzeln = await sende(anfrage);
            if (!einzeln.ok) {
                ergebnis = einzeln;
                break;
            }
            ergebnis.antworten.push(...einzeln.antworten);
        }
        laufendeAenderungen.current -= 1;
        if (!ergebnis.ok) vorschauFalsch.current = true;
        if (aktiv.current) void laden();
        eigenesEreignis.current = true;
        refreshNotifications();
        eigenesEreignis.current = false;
        return ergebnis;
    }, [laden]);

    /** Nach einem Fehler: wieder mit Ladehinweis von vorn. */
    const neuVersuchen = useCallback(() => {
        setStatus('laden');
        return laden();
    }, [laden]);

    return { data, status, laden, neuVersuchen, aendern };
}
