package org.example.kalkulationsprogramm.domain;

/** Woher eine Bankverbindung eines Lieferanten stammt ({@code lieferant_bankverbindung.quelle}). */
public enum BankverbindungQuelle {
    /** Von Hand am Lieferanten eingetragen. */
    HAND,
    /** Von der KI aus einer PDF-Rechnung gelesen. */
    KI,
    /** Aus der eingebetteten XML eines ZUGFeRD-PDFs. */
    ZUGFERD,
    /** Aus einer reinen E-Rechnungs-XML (XRechnung, CII oder UBL). */
    XRECHNUNG
}
