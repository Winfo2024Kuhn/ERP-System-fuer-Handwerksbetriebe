import type { BwaKostengruppe } from '../../bwa/bwaTypen';

/** Antworten und Eingaben von `/api/feste-kosten` (Kosten, die ohne Rechnung vom Konto gehen). */

export type Rhythmus = 'MONATLICH' | 'VIERTELJAEHRLICH' | 'JAEHRLICH';

export interface FesteKostenDto {
    id: number;
    bezeichnung: string;
    betrag: number;
    rhythmus: Rhythmus;
    kostengruppe: BwaKostengruppe;
    kostengruppeName: string;
    /** Erster Monat, „YYYY-MM“ (ein angehängter Tag wird ignoriert). */
    abMonat: string;
    bisMonat: string | null;
    bwaKontonummer: string | null;
    betragJeMonat: number;
    version: number;
}

export interface FesteKostenEingabe {
    bezeichnung: string;
    betrag: number;
    rhythmus: Rhythmus;
    kostengruppe: BwaKostengruppe;
    /** „YYYY-MM“ */
    abMonat: string;
    bisMonat: string | null;
    bwaKontonummer: string | null;
    /** Nur beim Ändern. */
    version?: number;
}

/** Vorschlag aus der neuesten Summen-und-Salden-Auswertung des Steuerberaters. */
export interface FesteKostenVorschlag {
    kontonummer: string;
    bezeichnung: string;
    kostengruppe: BwaKostengruppe;
    /** Seit Jahresbeginn. */
    betragBisher: number;
    monate: number;
    betragJeMonat: number;
    /** Kommt meist schon als Eingangsrechnung ins Programm (Strom, Tanken, Telefon …). */
    meistMitRechnung: boolean;
}

export interface VorschlaegeAntwort {
    quelle: { jahr: number; bisMonat: number } | null;
    vorschlaege: FesteKostenVorschlag[];
}

/** Eine Zeile im Dialog, so wie der Nutzer sie bearbeitet (Beträge als Text mit Dezimalkomma). */
export interface FesteKostenEntwurf {
    /** `id:7` für gespeicherte, `neu:3` für noch nicht gespeicherte Zeilen. */
    schluessel: string;
    id: number | null;
    version?: number;
    bezeichnung: string;
    betrag: string;
    rhythmus: Rhythmus;
    kostengruppe: BwaKostengruppe;
    abMonat: string;
    bisMonat: string | null;
    bwaKontonummer: string | null;
}
