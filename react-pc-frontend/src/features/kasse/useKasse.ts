import { useCallback } from 'react';
import { useToast } from '../../components/ui/toast';
import { useGeladeneDaten } from '../../hooks/useGeladeneDaten';
import { KasseFehler } from './anfrage';
import { ladeKassenbuch, ladeUebersicht } from './kasseApi';
import type { Monat } from './monat';

const KEIN_RECHT = 'KEIN_RECHT';

/** 403 ist kein Fehler zum Wegklicken: Die Seite zeigt dann, wer helfen kann. */
const ohneRecht = (err: unknown) => {
    if (err instanceof KasseFehler && err.status === 403) return KEIN_RECHT as typeof KEIN_RECHT;
    throw err;
};

/** Kopfzahlen und Kassenbuch des Monats. `neuLaden` nach jeder Buchung; die alten Zahlen bleiben bis dahin stehen. */
export function useKasse(monat: Monat) {
    const toast = useToast();
    // Beide Abfragen scheitern meist zusammen: eine Meldung reicht.
    const melde = useCallback((text: string) => toast.error(text, { schluessel: 'kasse-laden' }), [toast]);
    const uebersicht = useGeladeneDaten('uebersicht', (signal) => ladeUebersicht(signal).catch(ohneRecht), melde);
    const buch = useGeladeneDaten(monat, (signal) => ladeKassenbuch(monat, signal).catch(ohneRecht), melde);

    const { neuLaden: uebersichtNeu } = uebersicht;
    const { neuLaden: buchNeu } = buch;
    const neuLaden = useCallback(() => { uebersichtNeu(); buchNeu(); }, [uebersichtNeu, buchNeu]);
    return {
        uebersicht: uebersicht.daten === KEIN_RECHT ? null : uebersicht.daten,
        /** Scheitert der neue Monat, verschwindet der alte: Sonst stünden falsche Zahlen unter dem neuen Namen. */
        kassenbuch: buch.daten === KEIN_RECHT || (buch.veraltet && buch.fehler) ? null : buch.daten,
        /** Das Kassenbuch zeigt noch den vorigen Monat. */
        veraltet: buch.veraltet,
        fehler: buch.fehler ?? uebersicht.fehler,
        keinRecht: uebersicht.daten === KEIN_RECHT || buch.daten === KEIN_RECHT,
        neuLaden,
    };
}
