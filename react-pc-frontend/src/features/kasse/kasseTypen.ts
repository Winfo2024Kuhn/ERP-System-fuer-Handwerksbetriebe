import type { Beleg, EhegattengehaltZahlweg } from '../../types';

/** Kopfzahlen der Seite „Kasse“ (`GET /api/buchhaltung/kasse/uebersicht`). */
export interface KasseUebersicht {
    bestand: number;
    mindestbestand: number;
    mindestbestandUnterschritten: boolean;
    letzteZaehlung: { am: string; differenz: number } | null;
    barOffen: { anzahl: number; summe: number };
    ehegattengehalt: FaelligesGehalt | null;
}

export interface FaelligesGehalt {
    /** „JJJJ-MM“, für den gezahlt wird. */
    monat: string;
    name: string | null;
    betrag: number | null;
    faelligAm: string;
    zahlweg: EhegattengehaltZahlweg;
    fehlbetrag: number;
    /** Grund, warum sich das Gehalt noch nicht eintragen lässt, z. B. kein Lohn beim Mitarbeiter. */
    hindernis: string | null;
    weitereOffen: number;
}

export interface AbschlussVorschau {
    jahr: number;
    monat: number;
    zeitraumVon: string;
    zeitraumBis: string;
    bereitsAbgeschlossen: boolean;
    anzahlFestzuschreiben: number;
    anzahlUngeprueft: number;
    anzahlUngeprueftBar: number;
    anzahlUngeprueftSonstige: number;
    anzahlOhneDatum: number;
    /** Davon bar; der Rest ist nicht bar. */
    anzahlOhneDatumBar: number;
    anfangsbestand: number;
    endbestand: number;
    hindernisse: string[];
    abschlussMoeglich: boolean;
}

export type FehlbetragQuelle = 'EIGENES_GELD' | 'VON_DER_BANK';

export interface GehaltErgebnis {
    lohnBeleg: Beleg;
    ausgleichBeleg: Beleg | null;
    neuerBestand: number;
}

export interface OffeneAusgangsrechnung {
    id: number;
    dokumentNummer: string | null;
    datum: string | null;
    bruttoBetrag: number | null;
    kundeName: string | null;
    /** Rest nach Gutschriften. */
    offenerBetrag?: number | null;
    skontoProzent?: number | null;
    /** Letzter Tag mit Skonto, zählt mit. */
    skontoFrist?: string | null;
    /** Abzug vom offenen Betrag, unabhängig von der Frist. */
    skontoBetrag?: number | null;
}
