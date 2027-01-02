/**
 * Antwort-Typen der Erfolgsanalyse: `GET /api/projekte/umsatz/statistiken` (`UmsatzStatistiken`)
 * und die übrigen vier Abrufe aus `useErfolgsanalyseDaten`.
 */

export interface MonatsumsatzDto {
    /** 1–12 */
    monat: number;
    /** Umsatz netto des Vorjahres in diesem Monat (wie `diesesJahr`). */
    letztesJahr: number;
    /**
     * Umsatz netto in diesem Monat: alle gebuchten oder verschickten Kundenrechnungen nach Rechnungsdatum,
     * auch wenn noch nicht bezahlt. Gutschriften ziehen ab; eine Stornorechnung zieht den Betrag im Monat
     * ihres Datums (Stornotag) wieder ab.
     */
    diesesJahr: number;
    /** Eingangsrechnungen netto. */
    lieferantenkosten: number;
    lieferantenkostenVorjahr: number;
    /**
     * Kassenbons & Barausgaben: geprüfte Belege ohne Lieferantenrechnung, netto nach Belegdatum
     * (Kleinunternehmer: mit Umsatzsteuer). `0` ohne Belege.
     */
    belegausgaben: number;
    belegausgabenVorjahr: number;
    /** Skonto und Nachlässe der Kunden, netto im Monat der Zahlung. Im Umsatz nicht verrechnet. */
    kundenabzuege: number;
    kundenabzuegeVorjahr: number;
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
    /** Rechnungssumme ohne Umsatzsteuer aus Rechnungen fertiger Projekte und Rechnungen ohne Projekt. */
    umsatzNetto: number;
    projektAnzahl: number;
    /** Summe der Projektergebnisse fertiger Projekte: Auftragspreis netto − Stunden × Stundensatz − Material − Skonto und Nachlässe. */
    ergebnisNachkalkulation: number;
}

export type KundenSortFeld = 'kundenName' | 'umsatzNetto' | 'projektAnzahl' | 'ergebnisNachkalkulation';
export type SortRichtung = 'asc' | 'desc';

export interface KategorieUmsatzVergleich {
    kategorie: string;
    letztesJahr: number;
    diesesJahr: number;
    verrechnungseinheit?: string;
}

export interface KostenstelleVergleich {
    id: number;
    bezeichnung: string;
    typ: string;
    summeDiesesJahr: number;
    summeVorjahr: number;
    anzahlDiesesJahr: number;
}

export interface ConversionRateDto {
    jahr: number;
    anfragenGesamt: number;
    anfragenZuProjekt: number;
    conversionRate: number;
}

export interface OrtHeatmapDto {
    ort: string;
    plz: string;
    projekte: number;
    umsatz: number;
    anteil: number;
}

export interface LieferantenkostenJahr {
    jahr: number;
    bestellungen: number;
    netto: number;
}

export interface LieferantPerformance {
    name: string;
    bestellungen: number;
    netto: number;
}

export interface UmsatzStatistiken {
    kategorien: KategorieUmsatzVergleich[];
    monatsUmsaetze: MonatsumsatzDto[];
    konversion: ConversionRateDto;
    ortHeatmap: OrtHeatmapDto[];
    topKunden: TopKundeDto[];
    /** `null`: der Benutzer darf keine Löhne sehen. */
    fehlendeLohnabrechnungen?: FehlendeLohnabrechnung[] | null;
    keineLohnabrechnungenImJahr?: boolean | null;
    offeneKundenrechnungen?: OffeneKundenrechnungen | null;
    bwaAbgleich?: BwaAbgleich | null;
}

export interface WebsiteAnalyticsSnapshotDto {
    schemaVersion: number;
    snapshotDate: string;
    generatedAt: string;
    receivedAt: string;
    totals: {
        visitors: number;
        pageviews: number;
        leadsPhone: number;
        leadsMail: number;
        submissions: number;
    };
    visitorsToday: number;
    visitorsYesterday: number;
    conversion: number;
    funnel: { name: string; label: string; count: number }[];
    topPages: { path: string; count: number }[];
    devices: { device: string; count: number }[];
    browsers: { browser: string; count: number }[];
    cities: { city: string; country: string; count: number }[];
}
