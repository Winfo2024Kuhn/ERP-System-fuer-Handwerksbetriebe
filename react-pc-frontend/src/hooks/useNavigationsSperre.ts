import { useEffect, useRef } from 'react';
import { useBlocker, type BlockerFunction } from 'react-router-dom';

export interface NavigationsSperreOptionen {
    /** Wann ein Seiten- oder Adresswechsel angehalten wird: immer (`true`), nie (`false`) oder je Wechsel. */
    sperren: boolean | BlockerFunction;
    /**
     * Wird beim angehaltenen Wechsel einmal aufgerufen. `true` lässt den Wechsel
     * durch, `false` bleibt auf der Seite (z. B. Rückfrage „Verwerfen?“ oder
     * erst den Entwurf sichern). `signal` bricht ab, wenn der Wechsel sich vorher
     * erledigt hat, z. B. weil ein anderer ihn ersetzt.
     */
    entscheiden: (signal: AbortSignal) => Promise<boolean>;
    /** Beim Schließen oder Neuladen des Browserfensters die Browser-Warnung zeigen. */
    beimSchliessenWarnen?: boolean;
}

/**
 * Hält Wechsel innerhalb der App (Links, Zurück/Vorwärts, Adressänderungen)
 * an, solange etwas Ungesichertes offen ist, und lässt `entscheiden` sagen, ob
 * es weitergeht. Braucht einen Data-Router (`createBrowserRouter`).
 *
 * Genutzt von „Leistungen & Kategorien“ (Rückfrage bei ungespeicherten
 * Änderungen), dem Fenster „Aufschläge“ (ebenso), dem E-Mail-Center
 * (Entwurf vor dem Wechsel sichern) und dem Dokument-Editor (solange ein PDF
 * entsteht).
 */
export function useNavigationsSperre({ sperren, entscheiden, beimSchliessenWarnen = false }: NavigationsSperreOptionen) {
    const blocker = useBlocker(sperren);

    // Immer die aktuelle Entscheidung nehmen, ohne bei jeder neuen Funktion erneut zu fragen.
    const entscheidenRef = useRef(entscheiden);
    useEffect(() => { entscheidenRef.current = entscheiden; }, [entscheiden]);

    useEffect(() => {
        if (blocker.state !== 'blocked') return;
        const abbruch = new AbortController();
        void entscheidenRef.current(abbruch.signal).then((weiter) => {
            if (abbruch.signal.aborted) return;
            if (weiter) blocker.proceed(); else blocker.reset();
        });
        return () => abbruch.abort();
    }, [blocker]);

    useEffect(() => {
        if (!beimSchliessenWarnen) return;
        const warnen = (e: BeforeUnloadEvent) => { e.preventDefault(); };
        window.addEventListener('beforeunload', warnen);
        return () => window.removeEventListener('beforeunload', warnen);
    }, [beimSchliessenWarnen]);
}
