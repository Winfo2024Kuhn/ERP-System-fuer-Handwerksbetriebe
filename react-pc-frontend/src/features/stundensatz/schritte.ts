/** Die fünf Schritte des Stundensatz-Rechners und das Lesen von `?jahr=&schritt=`. */

export type SchrittId = 'leute' | 'kosten' | 'stunden' | 'gewinn' | 'ergebnis';

export const SCHRITTE: readonly { id: SchrittId; titel: string }[] = [
    { id: 'leute', titel: 'Meine Leute' },
    { id: 'kosten', titel: 'Laufende Kosten' },
    { id: 'stunden', titel: 'Verkaufbare Stunden' },
    { id: 'gewinn', titel: 'Gewinn & Wagnis' },
    { id: 'ergebnis', titel: 'Ergebnis' },
];

export const JAHR_MIN = 2000;
export const JAHR_MAX = 2100;

export function leseSchritt(wert: string | null): SchrittId {
    return SCHRITTE.find(s => s.id === wert)?.id ?? 'leute';
}

export function leseJahr(wert: string | null, aktuellesJahr: number): number {
    if (!wert || !/^\d{4}$/.test(wert)) return aktuellesJahr;
    const jahr = Number(wert);
    return jahr >= JAHR_MIN && jahr <= JAHR_MAX ? jahr : aktuellesJahr;
}

/** Schritt davor (-1) oder danach (+1); am Rand `null`. */
export function nachbarSchritt(id: SchrittId, richtung: -1 | 1): SchrittId | null {
    const index = SCHRITTE.findIndex(s => s.id === id) + richtung;
    return SCHRITTE[index]?.id ?? null;
}
