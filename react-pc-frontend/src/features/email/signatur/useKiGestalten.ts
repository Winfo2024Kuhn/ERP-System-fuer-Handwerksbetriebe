import { useCallback, useEffect, useRef, useState } from 'react';
import { useToast } from '../../../components/ui/toast';
import { fehlerText } from '../../../lib/apiFehler';
import { gestalteMitKi, type GeprueftesHtml, type KiSchritt } from './signaturApi';
import type { Musterbild } from './musterBild';
import { EIGENES_HTML, type SignaturDaten } from './signaturDaten';

/** So viele Schritte nimmt der Server als Verlauf an. */
const MAX_VERLAUF = 10;

type Aufbau = Pick<SignaturDaten, 'vorlage' | 'eigenesHtml'>;

interface Schritt extends KiSchritt {
    id: number;
    vorher: Aufbau;
    /** Was die KI geliefert hat; weicht der Entwurf ab, wurde danach von Hand geändert. */
    ergebnis: string;
}

interface Optionen {
    daten: SignaturDaten;
    /** Zählt hoch, wenn der Entwurf ganz ersetzt wurde: Ältere Schritte gehören dann nicht mehr dazu. */
    fassung: number;
    aendere: (teil: Aufbau) => void;
    merkeHinweise: (ergebnis: GeprueftesHtml) => void;
}

/**
 * Gestalten mit der KI in Schritten. Jeder Schritt ändert nur den offenen
 * Entwurf (Aufbau und HTML) und merkt sich den Stand davor fürs Rückgängigmachen.
 */
export function useKiGestalten({ daten, fassung, aendere, merkeHinweise }: Optionen) {
    const toast = useToast();
    const [stand, setStand] = useState<{ fassung: number; schritte: Schritt[] }>({ fassung, schritte: [] });
    const schritte = stand.fassung === fassung ? stand.schritte : [];
    const [laedt, setLaedt] = useState(false);
    const laufend = useRef<AbortController | null>(null);
    const naechsteId = useRef(1);

    useEffect(() => () => laufend.current?.abort(), []);

    const abbrechen = useCallback(() => {
        laufend.current?.abort();
        laufend.current = null;
        setLaedt(false);
    }, []);

    /** `true`, wenn der Entwurf geändert wurde; sonst bleibt der Wunsch zum Nachbessern stehen. */
    const gestalte = async (wunsch: string, bilder: Musterbild[]): Promise<boolean> => {
        const abbruch = new AbortController();
        laufend.current?.abort();
        laufend.current = abbruch;
        setLaedt(true);
        try {
            const verlauf = schritte.slice(-MAX_VERLAUF).map((s) => ({ wunsch: s.wunsch, antwort: s.antwort }));
            const ergebnis = await gestalteMitKi({ wunsch, daten, verlauf, bilder }, abbruch.signal);
            if (abbruch.signal.aborted) return false;
            const vorher = { vorlage: daten.vorlage, eigenesHtml: daten.eigenesHtml };
            const id = naechsteId.current++;
            setStand({ fassung, schritte: [...schritte, { id, wunsch, antwort: ergebnis.antwort, vorher, ergebnis: ergebnis.html }] });
            merkeHinweise(ergebnis);
            aendere({ vorlage: EIGENES_HTML, eigenesHtml: ergebnis.html });
            setLaedt(false);
            return true;
        } catch (err) {
            if (abbruch.signal.aborted) return false;
            toast.error(fehlerText(err, 'Die KI konnte den Entwurf nicht ändern.'));
            setLaedt(false);
            return false;
        }
    };

    /** Zurück zum Stand vor diesem Schritt. Spätere Schritte bauen darauf auf und fallen mit weg. */
    const rueckgaengig = (id: number) => {
        const index = schritte.findIndex((s) => s.id === id);
        if (index < 0) return;
        aendere(schritte[index].vorher);
        setStand({ fassung, schritte: schritte.slice(0, index) });
    };

    const vonHandGeaendert = schritte.length > 0 && daten.eigenesHtml !== schritte[schritte.length - 1].ergebnis;

    return { schritte, laedt, gestalte, abbrechen, rueckgaengig, vonHandGeaendert };
}
