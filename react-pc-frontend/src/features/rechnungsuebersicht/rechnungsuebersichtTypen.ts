/** Antwort-Typen von `GET /api/rechnungsuebersicht/ausgang` und `/eingang`. */

export interface AusgangsrechnungDto {
    id: number;
    storniert?: boolean;
    storno?: boolean;
    editorUrl?: string;
    dokumentid: string;
    geschaeftsdokumentart: string;
    rechnungsdatum: string | null;
    faelligkeitsdatum: string | null;
    /** Betrag ohne Umsatzsteuer; Gutschrift und Stornorechnung negativ. Fehlt bei Altdaten. */
    nettoBetrag?: number | null;
    /** Betrag mit Umsatzsteuer; Gutschrift und Stornorechnung negativ. */
    bruttoBetrag: number | null;
    bezahlt: boolean | null;
    originalDateiname: string;
    pdfUrl: string | null;
    projektId: number | null;
    projektAuftragsnummer: string | null;
    projektKunde: string | null;
}

export interface EingangsrechnungDto {
    id: number;
    dokumentId: number | null;
    lieferantId: number | null;
    lieferantName: string | null;
    dokumentNummer: string;
    dokumentDatum: string | null;
    betragNetto: number | null;
    betragBrutto: number | null;
    bezahlt: boolean;
    zahlungsart: string | null;
    originalDateiname: string | null;
    pdfUrl: string | null;
    /** Download-Adresse der Original-XML einer E-Rechnung; fehlt oder `null` = keine XML gespeichert. */
    originalXmlUrl?: string | null;
    /** `true` = `pdfUrl` zeigt auf die vom Programm erzeugte Lesefassung. */
    lesefassung?: boolean;
}
