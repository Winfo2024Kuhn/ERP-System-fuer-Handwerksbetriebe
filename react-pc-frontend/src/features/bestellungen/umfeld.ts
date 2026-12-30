import type { DokumentenKette, KartenOrt, KetteDokument } from './ketteTypen';
import type { Ansicht } from './useAnsicht';

/** Alles, was eine Bestellung auslösen kann. Die Seite gibt allen dasselbe Bündel. */
export interface BestellungsAktionen {
    oeffnePdf: (dokument: KetteDokument) => void;
    /** Die gefundene Rechnung zur Bestellung zuordnen. */
    rechnungZuordnen: (kette: DokumentenKette) => void;
    rechnungSuchen: (kette: DokumentenKette) => void;
    dokumentHinzufuegen: (kette: DokumentenKette) => void;
    projektZuordnen: (kette: DokumentenKette) => void;
    abhaengen: (kette: DokumentenKette, dokument: KetteDokument) => void;
    ablegen: (kette: DokumentenKette) => void;
    zurueckholen: (kette: DokumentenKette) => void;
    /** Nach dem Hochladen einer Rechnung: neu laden. */
    hochgeladen: () => void;
}

/** Was jede Bestellung braucht, egal in welcher Liste und Ansicht sie steht. */
export interface BestellungsUmfeld {
    heute: Date;
    aktionen: BestellungsAktionen;
    beschaeftigt: ReadonlySet<string>;
    ansicht: Ansicht;
    onAnsicht: (ansicht: Ansicht) => void;
    /** Aufgeklappte Bestellungen. Liegt auf der Seite, damit sie beim Wechsel der Ansicht offen bleiben. */
    offen: ReadonlySet<string>;
    onAufklappen: (ketteId: string) => void;
}

export interface BestellungAmOrt { kette: DokumentenKette; ort: KartenOrt }

/** Eine einzelne Bestellung, fertig für Karte oder Zeile. */
export interface EineBestellung extends BestellungAmOrt {
    heute: Date;
    aktionen: BestellungsAktionen;
    beschaeftigt: boolean;
    offen: boolean;
    onAufklappen: () => void;
    /** In der Suche: in welchem Reiter sie liegt. */
    fundort?: string;
    /** Zeigt den Liefertermin: bei „Bestellt“ und in der Suche. */
    mitLieferung: boolean;
}
