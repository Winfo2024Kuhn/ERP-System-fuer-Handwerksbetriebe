import { useCallback, useMemo, useState } from 'react';
import {
    bezuegeAusPositionen,
    istWare,
    offeneWarenpositionen,
    zuweisungenAusPositionen,
    type Aufteilungen,
    type Bezuege,
    type DokumentPosition,
    type ZielSchluessel,
} from './positionen';
import { aufteilungenAusPositionen, type TeilMenge } from './teilmengen';

interface Ziele {
    zuweisungen: Record<number, ZielSchluessel>;
    aufteilungen: Aufteilungen;
}

/** Wohin jede Position geht: ganz an ein Ziel, nach Menge auf mehrere oder noch offen. */
export interface PositionsWahl extends Ziele {
    /** Ganze Positionen an ein Ziel; `''` = wieder offen. Hebt eine Aufteilung nach Menge auf. */
    weiseZu: (positionIds: number[], ziel: ZielSchluessel) => void;
    /** Verteilt eine Position nach Menge auf mehrere Ziele. */
    teileAuf: (positionId: number, teile: TeilMenge[]) => void;
    /** Alle noch offenen Warenpositionen bekommen dieses Ziel. */
    weiseOffeneZu: (ziel: ZielSchluessel) => void;
    /** Nimmt ein entferntes Ziel von allen Positionen wieder herunter; damit aufgeteilte sind wieder offen. */
    entferneZiel: (ziel: ZielSchluessel) => void;
    anzahlOffen: number;
    anzahlWare: number;

    /** Wozu gehört welcher Zuschlag (Nebenkosten/Rabatt)? Leer = gilt für alle Positionen. */
    bezuege: Bezuege;
    /** Setzt den Bezug eines Zuschlags; `[]` = auf alle verteilen. Die Vorschau rechnet neu. */
    setzeBezug: (positionId: number, warenPositionIds: number[]) => void;
    /** Setzt den Stand frisch geladener Positionen; `vorbelegung` gibt allen offenen gleich dieses Ziel. */
    uebernehmen: (positionen: DokumentPosition[], vorbelegung?: ZielSchluessel) => void;
}

const ohne = <T,>(record: Record<number, T>, ids: number[]): Record<number, T> => {
    const neu = { ...record };
    for (const id of ids) delete neu[id];
    return neu;
};

const mitZiel = (alt: Ziele, positionen: DokumentPosition[], ziel: ZielSchluessel): Ziele => ({
    ...alt,
    zuweisungen: { ...alt.zuweisungen, ...Object.fromEntries(offeneWarenpositionen(positionen, alt.zuweisungen, alt.aufteilungen).map(p => [p.id, ziel])) },
});

/** Auswahl im Modus „Nach Positionen“; gespeichert wird sie in `usePositionsAufteilung`. */
export function usePositionsWahl(positionen: DokumentPosition[]): PositionsWahl {
    const [ziele, setZiele] = useState<Ziele>({ zuweisungen: {}, aufteilungen: {} });
    const [bezuege, setBezuege] = useState<Bezuege>({});

    const uebernehmen = useCallback((geladen: DokumentPosition[], vorbelegung?: ZielSchluessel) => {
        const gespeichert = { zuweisungen: zuweisungenAusPositionen(geladen), aufteilungen: aufteilungenAusPositionen(geladen) };
        setZiele(vorbelegung ? mitZiel(gespeichert, geladen, vorbelegung) : gespeichert);
        // Bezug der Zuschläge: gespeichert bzw. nach dem Auslesen frisch von der KI
        setBezuege(bezuegeAusPositionen(geladen));
    }, []);

    const weiseZu = useCallback((positionIds: number[], ziel: ZielSchluessel) => {
        setZiele(alt => ({
            zuweisungen: ziel
                ? { ...alt.zuweisungen, ...Object.fromEntries(positionIds.map(id => [id, ziel])) }
                : ohne(alt.zuweisungen, positionIds),
            aufteilungen: ohne(alt.aufteilungen, positionIds),
        }));
    }, []);

    const teileAuf = useCallback((positionId: number, teile: TeilMenge[]) => {
        setZiele(alt => ({
            zuweisungen: ohne(alt.zuweisungen, [positionId]),
            aufteilungen: { ...alt.aufteilungen, [positionId]: teile },
        }));
    }, []);

    const weiseOffeneZu = useCallback((ziel: ZielSchluessel) => {
        if (ziel) setZiele(alt => mitZiel(alt, positionen, ziel));
    }, [positionen]);

    const entferneZiel = useCallback((ziel: ZielSchluessel) => {
        setZiele(alt => ({
            zuweisungen: Object.fromEntries(Object.entries(alt.zuweisungen).filter(([, z]) => z !== ziel)),
            aufteilungen: Object.fromEntries(Object.entries(alt.aufteilungen).filter(([, teile]) => teile.every(t => t.ziel !== ziel))),
        }));
    }, []);

    const setzeBezug = useCallback((positionId: number, warenPositionIds: number[]) => {
        setBezuege(alt => ({ ...alt, [positionId]: [...new Set(warenPositionIds)] }));
    }, []);

    const anzahlWare = useMemo(() => positionen.filter(istWare).length, [positionen]);
    const anzahlOffen = useMemo(() => offeneWarenpositionen(positionen, ziele.zuweisungen, ziele.aufteilungen).length, [positionen, ziele]);

    return { ...ziele, weiseZu, teileAuf, weiseOffeneZu, entferneZiel, anzahlOffen, anzahlWare, bezuege, setzeBezug, uebernehmen };
}
