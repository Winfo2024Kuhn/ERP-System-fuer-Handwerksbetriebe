import { useEffect, useRef, useState } from 'react';
import { useToast } from '../../../components/ui/toast';
import { holeAntwortVorschlaege, type AntwortAnfrage, type AntwortVorschlag } from './kiAntworten';

const FEHLER = 'Die Vorschläge konnten nicht geholt werden. Versuch es noch einmal.';

interface Stand {
    laedt: boolean;
    vorschlaege: AntwortVorschlag[];
    /** Fehler oder begründete Ablehnung; alte Vorschläge bleiben dabei stehen. */
    fehler: string | null;
}

const LEER: Stand = { laedt: false, vorschlaege: [], fehler: null };

/** Holt Antwort-Vorschläge. Eine neue Abfrage oder `abbrechen` verwirft die laufende. */
export function useAntwortVorschlaege() {
    const toast = useToast();
    const [stand, setStand] = useState<Stand>(LEER);
    const laufend = useRef<AbortController | null>(null);
    useEffect(() => () => laufend.current?.abort(), []);

    const lade = async (anfrage: AntwortAnfrage) => {
        laufend.current?.abort();
        const abfrage = new AbortController();
        laufend.current = abfrage;
        setStand(vorher => ({ ...vorher, laedt: true, fehler: null }));
        const scheitern = (fehler: string) => {
            setStand(vorher => ({ ...vorher, laedt: false, fehler }));
            toast.error(fehler);
        };
        try {
            const ergebnis = await holeAntwortVorschlaege(anfrage, abfrage.signal);
            if (abfrage.signal.aborted) return;
            if (ergebnis.status === 'abgelehnt') scheitern(ergebnis.meldung);
            else setStand({ laedt: false, vorschlaege: ergebnis.vorschlaege, fehler: null });
        } catch (err) {
            if (abfrage.signal.aborted) return;
            console.error('Antwort-Vorschläge fehlgeschlagen:', err);
            scheitern(FEHLER);
        }
    };

    const abbrechen = () => {
        laufend.current?.abort();
        setStand(LEER);
    };

    return { ...stand, lade, abbrechen };
}
