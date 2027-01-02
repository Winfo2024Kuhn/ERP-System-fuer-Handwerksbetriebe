import type { AnalyzeResponse } from './dokumentFormular';

/** Wie das Lesen zu Ende ging. `SELBST`: Der Nutzer wollte nicht warten. */
export type LeseAusgang = 'GELESEN' | 'FEHLER' | 'ZEIT' | 'SELBST';

export interface LeseHinweisText {
    art: 'ki' | 'erechnung' | 'kiAus' | 'warnung';
    text: string;
}

const SELBST = 'Trag die Angaben selbst ein.';

export const hatGelesen = (analyse: AnalyzeResponse | null) => Boolean(analyse?.analyseQuelle) && analyse?.analyseQuelle !== 'KEINE';

/** Ein Satz über den Feldern: woher die Angaben kommen oder warum sie leer sind. */
export function leseHinweis(ausgang: LeseAusgang, analyse: AnalyzeResponse | null, kiAktiv: boolean): LeseHinweisText | null {
    switch (ausgang) {
        case 'SELBST': return null;
        case 'FEHLER': return { art: 'warnung', text: `Die Datei konnte nicht gelesen werden. ${SELBST}` };
        case 'ZEIT': return { art: 'warnung', text: `Das Lesen dauert zu lange. ${SELBST}` };
    }
    if (!hatGelesen(analyse)) {
        return kiAktiv ? { art: 'warnung', text: `Auf der Datei war nichts zu erkennen. ${SELBST}` } : { art: 'kiAus', text: `Die KI ist aus. ${SELBST}` };
    }
    return analyse?.analyseQuelle === 'KI' ? { art: 'ki', text: 'Von der KI gelesen, bitte prüfen.' } : { art: 'erechnung', text: 'Aus der E-Rechnung gelesen.' };
}
