package org.example.kalkulationsprogramm.service.austritt;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;

/**
 * Ab wann jemand wegen seines Austrittsdatums nicht mehr aktiv ist. Einzige Stelle für diese Regel, genutzt beim
 * Speichern ({@code MitarbeiterService}) und vom {@link AustrittTageslauf}. Rein.
 */
public final class AustrittRegel {

    static final String DATUM_HERAUSNEHMEN =
            "Das Austrittsdatum ist schon vorbei. Nimm es heraus, um den Mitarbeiter wieder auf aktiv zu stellen.";
    static final String VOR_EINTRITT = "Das Austrittsdatum liegt vor dem Eintrittsdatum.";

    private AustrittRegel() {
    }

    /** Am Austrittsdatum selbst ist der Mitarbeiter noch im Betrieb, erst am Tag danach nicht mehr. */
    public static boolean ausgeschieden(LocalDate austritt, LocalDate heute) {
        return austritt != null && austritt.isBefore(heute);
    }

    public static void pruefeZeitraum(LocalDate eintritt, LocalDate austritt) {
        if (eintritt != null && austritt != null && austritt.isBefore(eintritt)) {
            throw new UngueltigeEingabeException(VOR_EINTRITT);
        }
    }

    /**
     * Ist der Mitarbeiter nach dem Speichern aktiv?
     *
     * @param gewuenscht der Schalter aus dem Formular
     * @param warAktiv   Stand vor dem Speichern
     * @throws UngueltigeEingabeException wenn ein Ausgeschiedener mit seinem alten Austrittsdatum wieder aktiv werden soll
     */
    public static boolean aktivNachSpeichern(boolean gewuenscht, boolean warAktiv, LocalDate bisher, LocalDate neu,
            LocalDate heute) {
        if (!gewuenscht || !ausgeschieden(neu, heute)) {
            return gewuenscht;
        }
        if (!warAktiv && neu.equals(bisher)) {
            throw new UngueltigeEingabeException(DATUM_HERAUSNEHMEN);
        }
        return false;
    }
}
