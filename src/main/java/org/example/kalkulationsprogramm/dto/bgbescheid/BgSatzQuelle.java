package org.example.kalkulationsprogramm.dto.bgbescheid;

/** Woher der BG-Satz eines Jahres kommt ({@code service.bgbescheid.BgSatzRegel}). */
public enum BgSatzQuelle {
    /** Aus einem eingetragenen Beitragsbescheid (Beitrag ÷ Lohnsumme). */
    BESCHEID,
    /** Eigener Satz der Firma ({@code Firmeninformation.bgSatzOverride}). */
    EIGENER_SATZ,
    /** Standard-Satz des Gewerks. */
    GEWERK,
    /** Nichts hinterlegt: 0 %. */
    KEINER
}
