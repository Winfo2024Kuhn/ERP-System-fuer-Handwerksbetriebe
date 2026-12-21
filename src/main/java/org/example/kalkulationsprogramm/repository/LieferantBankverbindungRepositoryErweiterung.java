package org.example.kalkulationsprogramm.repository;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Natives Anlegen einer unbestätigten Bankverbindung ohne Fehler bei gleichzeitigem Einlesen. */
public interface LieferantBankverbindungRepositoryErweiterung {

    /**
     * Legt die Verbindung unbestätigt, aktiv und ohne Standard an – oder nichts, wenn es die IBAN beim
     * Lieferanten schon gibt (zwei Rechnungen mit derselben neuen IBAN gleichzeitig).
     *
     * @return 1, wenn angelegt, sonst 0
     */
    int legeUnbestaetigtAn(Long lieferantId, String iban, String bic, String kontoinhaber, String quelle,
            LocalDate gesehenAm, LocalDateTime erstelltAm);
}
