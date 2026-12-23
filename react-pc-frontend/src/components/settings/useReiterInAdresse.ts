import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react';

/** Rückfrage vor dem Verlassen des offenen Reiters. `true` = wechseln, `false` = bleiben. */
export type VerlassenPruefung = () => Promise<boolean>;

/**
 * Merkt sich den offenen Reiter in der Adresszeile (z. B. `/einstellungen#ki`).
 *
 * <p>Bewusst `replaceState` statt `pushState`: Sonst müsste man den
 * Zurück-Knopf für jeden angetippten Reiter einmal extra drücken, um die
 * Seite überhaupt zu verlassen. So bleibt die Adresse trotzdem teilbar und
 * ein Lesezeichen landet im richtigen Reiter.</p>
 *
 * <p>Hat der offene Reiter ungespeicherte Änderungen, meldet er über
 * `setVerlassenPruefung` eine Rückfrage an. Sie läuft vor jedem Wechsel, ob
 * per Klick, Pfeiltaste oder Link auf eine andere Adresse.</p>
 */
export function useReiterInAdresse<T extends string>(reiter: readonly T[], start: T) {
    const [aktiv, setAktiv] = useState<T>(() => reiterAusAdresse(reiter) ?? start);
    const aktivRef = useRef(aktiv);
    useLayoutEffect(() => { aktivRef.current = aktiv; }, [aktiv]);
    const pruefungRef = useRef<VerlassenPruefung | null>(null);

    /** `danach` läuft erst nach dem Wechsel, z. B. um den Fokus auf den neuen Reiter zu setzen. */
    const wechsle = useCallback((ziel: T, danach?: () => void) => {
        const umschalten = () => {
            setAktiv(ziel);
            window.history.replaceState(null, '', `${window.location.pathname}#${ziel}`);
            danach?.();
        };
        const pruefung = pruefungRef.current;
        if (!pruefung || ziel === aktivRef.current) {
            umschalten();
            return;
        }
        void pruefung().then((weiter) => { if (weiter) umschalten(); });
    }, []);

    // Links wie „Einstellungen → Abteilungen & Rechte“ (`href="#berechtigungen"`) wechseln den Reiter über die Adresse.
    useEffect(() => {
        const beiHashWechsel = () => {
            const ziel = reiterAusAdresse(reiter);
            if (!ziel || ziel === aktivRef.current) return;
            // Bis zur Antwort zeigt die Adresse weiter den offenen Reiter.
            if (pruefungRef.current) window.history.replaceState(null, '', `${window.location.pathname}#${aktivRef.current}`);
            wechsle(ziel);
        };
        window.addEventListener('hashchange', beiHashWechsel);
        return () => window.removeEventListener('hashchange', beiHashWechsel);
    }, [reiter, wechsle]);

    const setVerlassenPruefung = useCallback((pruefung: VerlassenPruefung | null) => { pruefungRef.current = pruefung; }, []);

    return { aktiv, wechsle, setVerlassenPruefung };
}

function reiterAusAdresse<T extends string>(reiter: readonly T[]): T | undefined {
    const roh = window.location.hash.replace(/^#/, '');
    return reiter.find((r) => r === roh);
}
