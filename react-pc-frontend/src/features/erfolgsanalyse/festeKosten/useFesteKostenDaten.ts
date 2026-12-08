import { useCallback } from 'react';
import { useGeladeneDaten } from '../../../hooks/useGeladeneDaten';
import { useNachladeListe } from '../../../hooks/useNachladeListe';
import { ladeFesteKostenSeite, ladeFesteKostenSumme, ladeVorschlaege } from './festeKostenApi';

/**
 * Was der Dialog vom Server braucht: die festen Kosten (seitenweise), die Summe je Monat
 * und die Vorschläge des Steuerberaters. `aktiv = false` (Dialog zu) lädt nichts.
 */
export function useFesteKostenDaten(aktiv: boolean, meldeFehler: (text: string) => void) {
    const liste = useNachladeListe(aktiv ? 'feste-kosten' : null, ladeFesteKostenSeite, meldeFehler);
    const summe = useGeladeneDaten(aktiv ? 'summe' : null, ladeFesteKostenSumme, meldeFehler,
        'Die Summe der festen Kosten konnte nicht geladen werden.');
    const vorschlaege = useGeladeneDaten(aktiv ? 'vorschlaege' : null, ladeVorschlaege, meldeFehler,
        'Die Vorschläge des Steuerberaters konnten nicht geladen werden.');

    const { neuLaden: listeNeu } = liste;
    const { neuLaden: summeNeu } = summe;
    const { neuLaden: vorschlaegeNeu } = vorschlaege;
    /** Nach jeder Änderung: Liste, Summe und Vorschläge (übernommene fallen weg) neu holen. */
    const allesNeuLaden = useCallback(() => {
        listeNeu();
        summeNeu();
        vorschlaegeNeu();
    }, [listeNeu, summeNeu, vorschlaegeNeu]);

    return { liste, summe, vorschlaege, allesNeuLaden };
}
