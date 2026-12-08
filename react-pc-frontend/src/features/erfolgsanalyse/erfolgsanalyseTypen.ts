/**
 * Antwort-Typen von `GET /api/projekte/umsatz/statistiken`, soweit die
 * Erfolgsrechnung (Kennzahlen, Verlauf, Top-Kunden) sie braucht.
 */

export interface MonatsumsatzDto {
    /** 1–12 */
    monat: number;
    /** Brutto-Umsatz des Vorjahres in diesem Monat (bezahlte Kundenrechnungen). */
    letztesJahr: number;
    /** Brutto-Umsatz in diesem Monat (bezahlte Kundenrechnungen). */
    diesesJahr: number;
    /** Eingangsrechnungen netto. */
    lieferantenkosten: number;
    lieferantenkostenVorjahr: number;
    /**
     * Gezahlte Löhne laut Lohnabrechnung (Brutto + Arbeitgeberanteil + BG; BG für Jahre mit Bescheid genau laut Bescheid, nach Löhnen verteilt).
     * `0` ohne Abrechnung, `null`, wenn der Nutzer keine Löhne sehen darf (weder Admin noch Geschäftsführer).
     */
    lohnkosten: number | null;
    lohnkostenVorjahr: number | null;
    /**
     * Feste Kosten ohne Rechnung (Miete, Versicherung …) in diesem Monat: Summe der Monatsbeträge.
     * `null`, wenn der Nutzer „Finanzen & Controlling“ nicht sehen darf.
     */
    festeKosten: number | null;
    festeKostenVorjahr: number | null;
}

/** Alle derzeit nicht bezahlten Kundenrechnungen, egal aus welchem Jahr. */
export interface OffeneKundenrechnungen {
    anzahl: number;
    summeBrutto: number;
}

/** Ergebnis vor Steuern seit Jahresbeginn aus der neuesten Auswertung des Steuerberaters. */
export interface BwaAbgleich {
    jahr: number;
    bisMonat: number;
    ergebnisVorSteuern: number;
}

/** Eine erwartete, aber fehlende Lohnabrechnung (aktiver Mitarbeiter, abgelaufener Monat). */
export interface FehlendeLohnabrechnung {
    mitarbeiterId: number;
    mitarbeiterName: string;
    jahr: number;
    monat: number;
}

export interface TopKundeDto {
    /** Bei Altdaten ohne Kundenverknüpfung null. */
    kundenId?: number | null;
    kundenName: string;
    kundennummer?: string;
    /** Rechnungssumme inkl. Umsatzsteuer, nur aus fertigen Projekten. */
    umsatzBrutto: number;
    /** Rechnungssumme ohne Umsatzsteuer, nur aus fertigen Projekten. */
    umsatzNetto: number;
    projektAnzahl: number;
    /** Umsatz − gebuchte Stunden × Stundensatz − Projektmaterial (wie die Nachkalkulation). */
    ergebnisNachkalkulation: number;
}

export type KundenSortFeld = 'kundenName' | 'umsatzBrutto' | 'umsatzNetto' | 'projektAnzahl' | 'ergebnisNachkalkulation';
export type SortRichtung = 'asc' | 'desc';
