import type { AbschlussVorschau } from '../kasseTypen';
import { istMonat, verschiebeMonat, type Monat } from '../monat';

/** Reine Regeln zum Monatsabschluss: welcher Monat dran ist und was ihn noch aufhält. */

/** Die Monate folgen lückenlos aufeinander. `abWann` ist gesetzt, solange der Monat noch läuft. */
export function abschlussMonat(letzterAbschluss: string | null | undefined, heute: string): { monat: Monat; abWann: string | null } {
    const laufend = heute.slice(0, 7);
    const monat = istMonat(letzterAbschluss) ? verschiebeMonat(letzterAbschluss, 1) : verschiebeMonat(laufend, -1);
    return { monat, abWann: monat >= laufend ? `${verschiebeMonat(monat, 1)}-01` : null };
}

/** Stapel auf der Kasse, zu denen Schritt 1 führt; der Name steht als `?pruefen=` in der Adresse. */
export type AbschlussStapel = 'bar' | 'belege' | 'ohnedatum';

export interface OffenerPunkt {
    art: 'BAR' | 'SONSTIGE' | 'OHNE_DATUM' | 'ANDERES';
    text: string;
}

/** Diese zwei Sätze des Servers stehen schon als eigene Zeile mit Knopf da. */
const SCHON_GENANNT = [/ungeprüfte?r? Beleg/, /kein Datum/];

export function offenePunkte(v: AbschlussVorschau): OffenerPunkt[] {
    const { anzahlUngeprueftBar: bar, anzahlUngeprueftSonstige: sonst, anzahlOhneDatum: ohneDatum } = v;
    const punkte: OffenerPunkt[] = [];
    if (bar > 0) punkte.push({ art: 'BAR', text: bar === 1 ? '1 Bar-Bon ist nicht geprüft' : `${bar} Bar-Bons sind nicht geprüft` });
    if (sonst > 0) punkte.push({ art: 'SONSTIGE', text: sonst === 1 ? '1 Beleg, der nicht bar ist, ist nicht geprüft' : `${sonst} Belege, die nicht bar sind, sind nicht geprüft` });
    if (ohneDatum > 0) punkte.push({ art: 'OHNE_DATUM', text: ohneDatum === 1 ? '1 Beleg hat kein Datum' : `${ohneDatum} Belege haben kein Datum` });
    return [...punkte, ...v.hindernisse.filter((h) => !SCHON_GENANNT.some((muster) => muster.test(h))).map((text) => ({ art: 'ANDERES' as const, text }))];
}
