import { useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { brauchtEinzelabruf, mitHervorgehobenemOben } from './hervorgehobenerEintrag';

interface Optionen<T> {
    /** Gehört der geholte Eintrag hierher (z. B. zu diesem Kunden)? Sonst wird er nicht gezeigt. */
    passt?: (eintrag: T) => boolean;
    /** Der geholte Eintrag passt nicht: z. B. die Hervorhebung aus der Adresse nehmen. */
    onVerworfen?: () => void;
}

interface Liste<T> {
    eintraege: T[];
    laedt: boolean;
    fehler: string | null;
    ersetze: (eintrag: T) => void;
}

/**
 * Hervorgehobener Eintrag aus einem Link (Glocke: `?anruf=`, `?nachricht=`), der nicht auf der
 * geladenen ersten Seite steht: einmal einzeln holen und oben in die Liste stellen.
 * Fällt die Hervorhebung aus der Adresse (anderer Filter), verschwindet er wieder, damit die
 * Liste nur zeigt, was zum Filter passt. Fehler (z. B. gelöscht) kommen als Toast, die Liste bleibt.
 * Mit `passt` lassen sich geholte Einträge stumm verwerfen (Akte: Anruf eines anderen Kontakts).
 * `oben` ist der geholte Eintrag allein, für Listen, die selbst zusammenbauen (Zeitleiste der Akte).
 */
export function useHervorgehobenerEintrag<T extends { id: number }>(
    id: number | null,
    liste: Liste<T>,
    ladeEinzeln: (id: number, signal: AbortSignal) => Promise<T>,
    optionen: Optionen<T> = {},
) {
    const toast = useToast();
    const [geholt, setGeholt] = useState<T | null>(null);
    const versucht = useRef<number | null>(null);
    const laderRef = useRef(ladeEinzeln);
    const optionenRef = useRef(optionen);
    useLayoutEffect(() => {
        laderRef.current = ladeEinzeln;
        optionenRef.current = optionen;
    });

    const noetig = brauchtEinzelabruf(id, liste);
    useEffect(() => {
        if (!noetig || id === null || versucht.current === id) return;
        versucht.current = id;
        const abbruch = new AbortController();
        let fertig = false;
        laderRef.current(id, abbruch.signal)
            .then((eintrag) => {
                fertig = true;
                if (abbruch.signal.aborted) return;
                const { passt, onVerworfen } = optionenRef.current;
                if (passt && !passt(eintrag)) onVerworfen?.();
                else setGeholt(eintrag);
            })
            .catch((err: unknown) => {
                fertig = true;
                if (!abbruch.signal.aborted) toast.error(fehlerText(err, 'Der Eintrag konnte nicht geladen werden.'));
            });
        return () => {
            abbruch.abort();
            // Abgebrochen, bevor die Antwort kam: beim nächsten Mal erneut versuchen.
            if (!fertig) versucht.current = null;
        };
    }, [noetig, id, toast]);

    const oben = geholt && geholt.id === id ? geholt : null;
    const eintraege = useMemo(() => mitHervorgehobenemOben(liste.eintraege, oben), [liste.eintraege, oben]);

    const { ersetze: listeErsetze } = liste;
    const ersetze = useCallback((eintrag: T) => {
        setGeholt((vorher) => (vorher && vorher.id === eintrag.id ? eintrag : vorher));
        listeErsetze(eintrag);
    }, [listeErsetze]);

    return { eintraege, oben, ersetze };
}
