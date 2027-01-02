import type { DokumentenKette, FassungsVorschlag, GutschriftOption, KartenOrt, KetteDokument } from './ketteTypen';
import type { Ansicht } from './useAnsicht';
import type { FassungsEntscheidung } from './vorschlag/vorschlaegeApi';

/** Alles, was eine Bestellung auslösen kann. Die Seite gibt allen dasselbe Bündel. */
export interface BestellungsAktionen {
    oeffnePdf: (dokument: KetteDokument) => void;
    /** Die gefundene Rechnung zur Bestellung zuordnen. */
    rechnungZuordnen: (kette: DokumentenKette) => void;
    rechnungSuchen: (kette: DokumentenKette) => void;
    dokumentHinzufuegen: (kette: DokumentenKette) => void;
    /** Mit `startId` beginnt der Dialog bei diesem Beleg, sonst beim ersten offenen. */
    projektZuordnen: (kette: DokumentenKette, startId?: number) => void;
    abhaengen: (kette: DokumentenKette, dokument: KetteDokument) => void;
    ablegen: (kette: DokumentenKette) => void;
    zurueckholen: (kette: DokumentenKette) => void;
    /** Öffnet den Dialog „Neue Version festlegen“. */
    neueVersionFestlegen: (kette: DokumentenKette) => void;
    fassungEntscheiden: (kette: DokumentenKette, neu: KetteDokument, alt: KetteDokument, entscheidung: FassungsEntscheidung) => void;
    /** Öffnet beide ABs nebeneinander, mit denselben Antworten. */
    fassungVergleichen: (kette: DokumentenKette, frage: FassungsVorschlag) => void;
    /** Die bestätigte alte Version gilt wieder für sich. */
    fassungRueckgaengig: (kette: DokumentenKette, alt: KetteDokument) => void;
    gutschriftZuordnen: (kette: DokumentenKette, gutschrift: KetteDokument, option: GutschriftOption) => void;
    /** Die Gutschrift gehört nicht zu dieser Rechnung. */
    gutschriftAblehnen: (kette: DokumentenKette, gutschrift: KetteDokument, rechnung: KetteDokument) => void;
    rechnungZurGutschriftSuchen: (kette: DokumentenKette, gutschrift: KetteDokument) => void;
    /** Öffnet das Fenster; die Rechnung hängt danach an diesem Bestelldokument. */
    rechnungHochladen: (bestellDokumentId: number) => void;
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
