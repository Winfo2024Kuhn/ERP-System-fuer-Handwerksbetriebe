package org.example.kalkulationsprogramm.domain;

/** Warum der Editor vorschlägt, die Umsatzsteuer eines Dokuments umzustellen. */
public enum SteuerartVorschlagGrund {

    /** Im selben Auftrag gibt es schon eine gestellte Rechnung mit anderer Umsatzsteuer. */
    VORGANG,

    /** Die Ersatzrechnung hat die Steuer der stornierten Rechnung, die Firmeneinstellung ist anders. */
    ERSATZRECHNUNG,

    /** Das Dokument weicht von der Firmeneinstellung ab. */
    FIRMENEINSTELLUNG
}
