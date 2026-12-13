package org.example.kalkulationsprogramm.service.einordnung;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.EmailZuordnungTyp;

/**
 * Die Beleg-Kürzel zum Verdacht „Vielleicht Spam“ und der Satz, den das E-Mail-Center dazu zeigt
 * ({@code UnifiedEmailDto.spamVerdachtGrund}). Rein, ohne Spring.
 */
public final class SpamVerdachtGrund {

    /** Name passt nicht zur Adresse ({@link AbsenderNamePruefung}). */
    static final String ABSENDERNAME = "VERDACHT_ABSENDERNAME";
    /** Regeln unklar; die KI hat (noch) nicht geprüft – aus, Tagesgrenze, Fehler oder Nachlauf. */
    static final String UNKLAR = "VERDACHT_UNKLAR";
    /** Die KI hat geprüft, war sich aber nicht sicher. */
    static final String KI_UNSICHER = "VERDACHT_KI_UNSICHER";

    static final String TEXT_ABSENDERNAME = "Der Absendername passt nicht zur Adresse.";
    static final String TEXT_UNKLAR = "Die Prüfung war nicht eindeutig.";
    static final String TEXT_KI_UNSICHER = "Die KI war sich nicht sicher.";

    private SpamVerdachtGrund() {
    }

    public static boolean hatVerdacht(Einordnung einordnung) {
        return einordnung != null && einordnung.hatVerdacht();
    }

    /**
     * Offener Verdacht, wie ihn das E-Mail-Center und die Glocke zeigen: dieselben Bedingungen wie
     * {@code EmailRepository.findInboxMitVerdacht} (Posteingang, nicht gelöscht, nicht gesendet,
     * keinem Vorgang zugeordnet, keine mögliche Anfrage). Automatische Zuordnungen (Projekt,
     * Anfrage, Lieferant, Steuerberater) löschen den gespeicherten Verdacht nicht – eine solche Mail
     * zeigt ihn deshalb einfach nicht mehr.
     */
    public static boolean offen(Email email) {
        if (email == null || !hatVerdacht(email.getEinordnung())) {
            return false;
        }
        return email.getEinordnung().getKategorie() == EinordnungKategorie.POSTEINGANG
                && email.getDeletedAt() == null
                && email.getDirection() != EmailDirection.OUT
                && (email.getZuordnungTyp() == null || email.getZuordnungTyp() == EmailZuordnungTyp.KEINE)
                && !email.isPotentialInquiry()
                && !EinordnungService.istZugeordnet(email);
    }

    /** Satz zum offenen Verdacht ({@link #offen(Email)}), sonst {@code null}. */
    public static String textWennOffen(Email email) {
        return offen(email) ? text(email.getEinordnung()) : null;
    }

    /** Satz in Handwerker-Sprache, {@code null} ohne Verdacht. */
    public static String text(Einordnung einordnung) {
        if (!hatVerdacht(einordnung)) {
            return null;
        }
        String belege = einordnung.getBelege() == null ? "" : einordnung.getBelege();
        if (enthaelt(belege, ABSENDERNAME)) {
            return TEXT_ABSENDERNAME;
        }
        if (enthaelt(belege, KI_UNSICHER)) {
            return TEXT_KI_UNSICHER;
        }
        return TEXT_UNKLAR;
    }

    private static boolean enthaelt(String belege, String kuerzel) {
        for (String beleg : belege.split(",", -1)) {
            if (beleg.strip().equals(kuerzel)) {
                return true;
            }
        }
        return false;
    }
}
