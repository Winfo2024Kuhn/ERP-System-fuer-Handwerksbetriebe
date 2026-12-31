import { rundeAufCent } from '../../../lib/dezimalZahl';

/** Reine Rechnung zum Zählen der Kasse: Stückzahlen je Schein und Münze, von groß nach klein. */
export const STUECKE = [200, 100, 50, 20, 10, 5, 2, 1, 0.5, 0.2, 0.1, 0.05, 0.02, 0.01] as const;

export const stueckName = (wert: number) => wert >= 1 ? `${wert} €` : `${Math.round(wert * 100)} ct`;

/** Getippte Stückzahlen, Schlüssel ist der Wert in Euro. */
export type Anzahlen = Record<string, string>;

export const LEERE_ZAEHLUNG: Anzahlen = Object.fromEntries(STUECKE.map((s) => [String(s), '']));

/** Leer zählt als 0, alles außer ganzen Zahlen ist ungültig. */
const stueckzahl = (text: string | undefined): number | null => {
    const klar = (text ?? '').trim();
    if (!klar) return 0;
    return /^\d{1,5}$/.test(klar) ? Number(klar) : null;
};

export function summeVon(anzahlen: Anzahlen): number | null {
    let summe = 0;
    for (const s of STUECKE) {
        const n = stueckzahl(anzahlen[String(s)]);
        if (n === null) return null;
        summe += n * s;
    }
    return rundeAufCent(summe);
}

export function stueckelungVon(anzahlen: Anzahlen): Record<string, number> {
    return Object.fromEntries(STUECKE.flatMap((s) => { const n = stueckzahl(anzahlen[String(s)]); return n ? [[String(s), n]] : []; }));
}

export const mitStueck = (anzahlen: Anzahlen, wert: number, um: 1 | -1): Anzahlen =>
    ({ ...anzahlen, [String(wert)]: String(Math.max(0, (stueckzahl(anzahlen[String(wert)]) ?? 0) + um)) });

export function unterschied(gezaehlt: number | null, erwartet: number | null): number | null {
    return gezaehlt === null || erwartet === null ? null : rundeAufCent(gezaehlt - erwartet);
}

/** `beruehrt`: es wurde schon etwas eingetragen, auch eine 0 bei leerer Kasse. */
export function zaehlHindernis({ anzahlen, differenz, grund, beruehrt }: { anzahlen: Anzahlen; differenz: number | null; grund: string; beruehrt: boolean }): string | null {
    if (summeVon(anzahlen) === null) return 'Trag nur ganze Stückzahlen ein.';
    if (!beruehrt) return 'Trag zuerst ein, was in der Kasse liegt.';
    return differenz !== null && differenz !== 0 && !grund.trim() ? 'Schreib dazu, woran der Unterschied liegt.' : null;
}
