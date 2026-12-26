package org.example.kalkulationsprogramm.event;

/**
 * Etwas hat sich geändert, das in automatisch erzeugten E-Mail-Signaturen steht. Nach dem Commit erneuert
 * {@code SignaturAbgleichListener} die Signaturen der betroffenen Benutzer.
 */
public record SignaturAngabenGeaendert(Quelle quelle, Long id) {

    /** Worauf sich {@link #id()} bezieht. */
    public enum Quelle {
        BENUTZER, MITARBEITER, ABTEILUNG, POSTFACH
    }

    public static SignaturAngabenGeaendert benutzer(Long id) {
        return new SignaturAngabenGeaendert(Quelle.BENUTZER, id);
    }

    public static SignaturAngabenGeaendert mitarbeiter(Long id) {
        return new SignaturAngabenGeaendert(Quelle.MITARBEITER, id);
    }

    public static SignaturAngabenGeaendert abteilung(Long id) {
        return new SignaturAngabenGeaendert(Quelle.ABTEILUNG, id);
    }

    public static SignaturAngabenGeaendert postfach(Long id) {
        return new SignaturAngabenGeaendert(Quelle.POSTFACH, id);
    }
}
