import { useCallback, useMemo, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { SeitenFehler } from '../../lib/holeSeite';
import { useGeladeneDaten } from '../../hooks/useGeladeneDaten';
import { ladeAufschlaege, LADEFEHLER, speichereAufschlaege, SPEICHERFEHLER } from './aufschlaegeApi';
import { baueAufschlagBaum, werteAus, type AufschlagKategorie, type Eingaben, type ZeilenId } from './aufschlagRechnung';

const KEINE: AufschlagKategorie[] = [];

/** Lädt die Aufschläge, hält die ungespeicherten Eingaben und speichert alle Änderungen in einem Rutsch. */
export function useAufschlaege(onGespeichert: () => void) {
    const toast = useToast();
    const { daten, laedt, fehler, neuLaden } = useGeladeneDaten('aufschlaege', ladeAufschlaege, toast.error, LADEFEHLER);
    const [eingaben, setEingaben] = useState<Eingaben>({});
    const [speichert, setSpeichert] = useState(false);

    const kategorien = daten?.kategorien ?? KEINE;
    const allgemein = daten?.allgemein ?? null;
    const baum = useMemo(() => baueAufschlagBaum(kategorien), [kategorien]);
    const auswertung = useMemo(() => werteAus(allgemein, baum, eingaben), [allgemein, baum, eingaben]);
    const setzeEingabe = useCallback((id: ZeilenId, text: string) => setEingaben((alt) => ({ ...alt, [id]: text })), []);

    const speichern = async () => {
        setSpeichert(true);
        try {
            await speichereAufschlaege(auswertung.auftrag);
        } catch (e) {
            toast.error(fehlerText(e, SPEICHERFEHLER));
            setSpeichert(false);
            // Ein Ordner wurde inzwischen gelöscht: ohne neue Liste scheiterte jedes weitere Speichern daran.
            // Eingaben bleiben; die zum fehlenden Ordner zählt nicht mehr, weil nur Ordner der Liste ausgewertet werden.
            if (e instanceof SeitenFehler && e.status === 404) neuLaden();
            return;
        }
        toast.success('Aufschläge gespeichert.');
        onGespeichert();
    };

    return { geladen: daten !== null, laedt, fehler, neuLaden, baum, auswertung, setzeEingabe, speichert, speichern };
}
