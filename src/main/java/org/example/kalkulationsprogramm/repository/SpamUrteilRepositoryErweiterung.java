package org.example.kalkulationsprogramm.repository;

import java.time.LocalDateTime;

/** Einfügen des stillen Urteils ohne Wettlauf (siehe Implementierung). */
public interface SpamUrteilRepositoryErweiterung {

    /**
     * Legt für die Mail das stille Urteil „kein Spam“ an, wenn sie noch keines hat. Ein vorhandenes
     * Urteil bleibt unverändert, ein gleichzeitiges Einfügen wirft keinen Fehler.
     *
     * @return 1, wenn das Urteil neu ist, sonst 0
     */
    int urteileStillFallsOhneUrteil(Long emailId, LocalDateTime jetzt);
}
