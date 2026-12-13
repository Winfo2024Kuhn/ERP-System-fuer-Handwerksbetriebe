package org.example.kalkulationsprogramm.service.einordnung;

import java.time.LocalDateTime;

import org.example.kalkulationsprogramm.domain.Email;

/**
 * Nur für Tests: legt die Einordnung einer Mail direkt fest (im Produktivcode darf das allein der
 * {@link EinordnungService}). Ersetzt die früheren {@code setSpam}/{@code setNewsletter} in Tests.
 */
public final class EinordnungTestHilfe {

    private static final LocalDateTime ZEITPUNKT = LocalDateTime.of(2026, 12, 1, 8, 0);

    private EinordnungTestHilfe() {
    }

    /** Kategorie mit Quelle AUTOMATISCH. */
    public static Email setzeKategorie(Email email, EinordnungKategorie kategorie) {
        return setzeKategorie(email, kategorie, EinordnungQuelle.AUTOMATISCH);
    }

    public static Email setzeKategorie(Email email, EinordnungKategorie kategorie, EinordnungQuelle quelle) {
        return setzeKategorie(email, kategorie, quelle, ZEITPUNKT);
    }

    /** Kategorie mit Quelle und Zeitpunkt der Einordnung (für die 30-Tage-Frist der Ordner). */
    public static Email setzeKategorie(Email email, EinordnungKategorie kategorie, EinordnungQuelle quelle,
            LocalDateTime eingeordnetAm) {
        email.getEinordnung().setze(kategorie, quelle, "TEST", null, eingeordnetAm);
        return email;
    }

    /** Spam (true) oder Posteingang (false), wie früher {@code setSpam}. */
    public static Email spam(Email email, boolean spam) {
        return setzeKategorie(email, spam ? EinordnungKategorie.SPAM : EinordnungKategorie.POSTEINGANG);
    }

    /** Newsletter (true) oder Posteingang (false), wie früher {@code setNewsletter}. */
    public static Email newsletter(Email email, boolean newsletter) {
        return setzeKategorie(email, newsletter ? EinordnungKategorie.NEWSLETTER : EinordnungKategorie.POSTEINGANG);
    }

    /** Posteingang, automatisch, mit „Vielleicht Spam“ und den angegebenen Belegen. */
    public static Email setzeVerdacht(Email email, String belege) {
        email.getEinordnung().setze(EinordnungKategorie.POSTEINGANG, EinordnungQuelle.AUTOMATISCH, belege, null,
                ZEITPUNKT, EinordnungVerdacht.SPAM);
        return email;
    }
}
