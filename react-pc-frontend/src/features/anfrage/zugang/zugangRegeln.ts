import type { AnfrageZugang } from './zugangApi';

export const KEINE_ADRESSE = 'In der Anfrage steht keine E-Mail-Adresse.';

export const hatFreienZugang = (zugang: AnfrageZugang): boolean => zugang.zugaenge.some(z => z.frei);

/** Warum gerade nicht freigegeben werden kann, als Satz für den Nutzer; `null` = es geht. */
export function sperrgrund(zugang: AnfrageZugang): string | null {
    if (zugang.stoerung) return zugang.stoerung;
    return zugang.zugaenge.length === 0 ? KEINE_ADRESSE : null;
}

/** Gibt es unten im Kopf etwas zu zeigen: einen freien Zugang oder einen Grund? */
export const zeigtStand = (zugang: AnfrageZugang): boolean => hatFreienZugang(zugang) || sperrgrund(zugang) !== null;
