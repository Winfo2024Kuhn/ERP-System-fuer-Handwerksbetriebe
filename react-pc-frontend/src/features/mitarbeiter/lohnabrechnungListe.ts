import type { Lohnabrechnung } from './mitarbeiterTypen';

/** Reine Regeln für den Reiter „Lohnabrechnungen“ am Mitarbeiter. Ohne React, einzeln getestet. */

const MONATSNAMEN = ['Januar', 'Februar', 'März', 'April', 'Mai', 'Juni', 'Juli', 'August', 'September', 'Oktober', 'November', 'Dezember'];

export const ALLE = 'alle';

export const MONAT_OPTIONEN = [
    { value: ALLE, label: 'Alle Monate' },
    ...MONATSNAMEN.map((name, i) => ({ value: String(i + 1), label: name })),
];

/** „März 2026“ */
export const lohnabrechnungTitel = (la: Pick<Lohnabrechnung, 'jahr' | 'monat'>) => `${MONATSNAMEN[la.monat - 1]} ${la.jahr}`;

export const filtereLohnabrechnungen = (liste: Lohnabrechnung[], jahr: string, monat: string) => liste.filter(la =>
    (jahr === ALLE || la.jahr === Number(jahr)) &&
    (monat === ALLE || la.monat === Number(monat))
);

/** Neuestes Jahr zuerst, darin neuester Monat zuerst. */
export function nachJahrGruppiert(liste: Lohnabrechnung[]): { jahr: number; eintraege: Lohnabrechnung[] }[] {
    const proJahr = new Map<number, Lohnabrechnung[]>();
    for (const la of liste) proJahr.set(la.jahr, [...(proJahr.get(la.jahr) ?? []), la]);
    return [...proJahr.keys()].sort((a, b) => b - a)
        .map(jahr => ({ jahr, eintraege: proJahr.get(jahr)!.sort((a, b) => b.monat - a.monat) }));
}

export const jahrOptionen = (liste: Lohnabrechnung[]) => [
    { value: ALLE, label: 'Alle Jahre' },
    ...Array.from(new Set(liste.map(la => la.jahr)))
        .sort((a, b) => b - a)
        .map(j => ({ value: String(j), label: String(j) })),
];
