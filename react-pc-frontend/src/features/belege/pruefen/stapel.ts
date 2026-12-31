import type { Beleg } from '../../../types';

/** Reine Logik des Stapels „Der Reihe nach prüfen“: was ist dran, was ist erledigt, was fehlt noch. */
export interface Stapel {
    belege: Beleg[];
    /** Nummer des Belegs, der gerade offen ist; `null` = keiner mehr. */
    aktiv: number | null;
    erledigt: number[];
    /** Zusammen gespeicherte Beträge für die Schlussmeldung. */
    summe: number;
    /** So viele Belege lagen beim Öffnen im Stapel, auch noch nicht geladene. */
    gesamt: number;
}

export function neuerStapel(belege: Beleg[], gesamt: number, start?: number): Stapel {
    const aktiv = belege.find(b => b.id === start) ?? belege[0];
    return { belege, aktiv: aktiv?.id ?? null, erledigt: [], summe: 0, gesamt: Math.max(gesamt, belege.length) };
}

export const aktueller = (s: Stapel): Beleg | null => s.belege.find(b => b.id === s.aktiv) ?? null;

export const offeneImStapel = (s: Stapel) => Math.max(0, s.gesamt - s.erledigt.length);

/** Nächster offener Beleg in Leserichtung, am Ende wieder von vorn. */
function naechster(s: Stapel, richtung: 1 | -1): number | null {
    const stelle = s.belege.findIndex(b => b.id === s.aktiv);
    for (let i = 1; i <= s.belege.length; i++) {
        const kandidat = s.belege[(stelle + richtung * i + s.belege.length * 2) % s.belege.length];
        if (kandidat && !s.erledigt.includes(kandidat.id)) return kandidat.id;
    }
    return null;
}

export function blaettere(s: Stapel, richtung: 1 | -1): Stapel {
    return { ...s, aktiv: naechster(s, richtung) };
}

/** `zaehlt = false`: verworfen, erledigt ist er trotzdem. */
export function nachSpeichern(s: Stapel, beleg: Beleg, zaehlt = true): Stapel {
    const danach = {
        ...s,
        erledigt: [...s.erledigt.filter(id => id !== beleg.id), beleg.id],
        summe: s.summe + (zaehlt ? beleg.betragBrutto ?? 0 : 0),
    };
    return { ...danach, aktiv: naechster(danach, 1) };
}

export function haengeAn(s: Stapel, weitere: Beleg[]): Stapel {
    const neu = weitere.filter(w => !s.belege.some(b => b.id === w.id));
    const belege = [...s.belege, ...neu];
    return { ...s, belege, aktiv: s.aktiv ?? neu[0]?.id ?? null, gesamt: Math.max(s.gesamt, belege.length) };
}
