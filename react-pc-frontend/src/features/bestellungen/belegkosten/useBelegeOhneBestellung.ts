import { useCallback } from 'react';
import { useGeladeneDaten } from '../../../hooks/useGeladeneDaten';
import { useNachladeListe } from '../../../hooks/useNachladeListe';
import { ladeOffeneBelege, ladeOffeneBelegeAnzahl, type OffenerBeleg } from './belegkostenApi';

/**
 * Kassenbons (auch ungeprüfte) und geprüfte Rechnungen, die noch zu keinem Projekt und keiner Kostenstelle gehören. Die Zahl für den Reiter kommt
 * immer, die Liste nur, wenn sie zu sehen ist (`aktiv`). Ohne Recht auf Belege bleibt beides still weg.
 */
export function useBelegeOhneBestellung(aktiv: boolean, suche: string, meldeFehler: (text: string) => void) {
    const zahl = useGeladeneDaten('belege-offen', (signal) => ladeOffeneBelegeAnzahl(signal).then((anzahl) => ({ anzahl })), meldeFehler);
    const anzahl = zahl.daten?.anzahl ?? undefined;
    const liste = useNachladeListe<OffenerBeleg>(aktiv && anzahl !== undefined ? suche : null, (seite, signal) => ladeOffeneBelege(suche, seite, signal), meldeFehler);

    const { neuLaden: zahlNeu } = zahl;
    const { aktualisiere } = liste;
    const neuLaden = useCallback(() => { zahlNeu(); aktualisiere(); }, [zahlNeu, aktualisiere]);
    return {
        ...liste,
        /** Alle offenen Belege, unabhängig von der Suche. `undefined`: noch nicht geladen oder kein Recht. */
        anzahl,
        keinRecht: zahl.daten?.anzahl === null,
        laedt: liste.laedt || (zahl.laedt && zahl.daten === null),
        fehler: liste.fehler ?? (zahl.daten === null ? zahl.fehler : null),
        neuLaden,
    };
}

export type BelegeOhneBestellungStand = ReturnType<typeof useBelegeOhneBestellung>;
